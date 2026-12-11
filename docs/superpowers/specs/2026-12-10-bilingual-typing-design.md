# Bilingual typing without switching (research 3.12): design spec

Status: **spec only** (the developer's choice, 2026-12-10: "spec first, build later"). Nothing here
is built yet.

## Goal

Type in two languages on one layout without touching the globe key. Corrections and predictions
come from both languages, so "kal milte hain, see you" and "voy al gym later" work in one message.
Gboard calls this multilingual typing. SwiftKey runs up to five languages at once. Finish line for
v1: **two languages that share a letter layout**, chosen by the user, with no change to how one
language types today.

## Scope

- **In:** a "Type in two languages" pairing in Settings → Languages. Only languages whose letter
  layouts share a script and the same base keys can be paired: English + Spanish, French, Italian,
  Portuguese, German or Polish, and romanized Nepali (`qwerty_ne`) + English.
- **Out (v1):** pairs across scripts (Russian + English); more than two languages; mixing inside
  one word.

## How it works

1. **Two models loaded.** `LocaleManager` loads the primary language as now, plus the secondary
   language's `LanguageModel` (memory-mapped, so a second one costs address space, not heap) and
   its learned words.
2. **One scorer over both.** A `BilingualPredictionEngine` wraps two `NgramPredictionEngine`s.
   - Every candidate keeps its language.
   - Scores are compared as log-probabilities. Each model's unigram scale differs, so each side
     is normalised by its own vocabulary entropy before comparison.
3. **Which language is in play.** A per-message language posterior is updated on each committed
   word: did it score higher in A or in B? Next-word predictions come from the language the last
   two words were in, and corrections weigh the current posterior. This is how Gboard avoids
   correcting "hain" into "gain".
4. **Autocorrect is stricter across languages.** A word valid in *either* language is never
   corrected. A correction may only cross languages when the typed word is valid in neither, and
   then only with the stricter of the two thresholds.
5. **Learning.** A learned word is stored under the language its context scored in. Ties go to
   the primary language.
6. **Profiles.** Word characters, contractions and clitics are the union of both profiles. Sentence
   punctuation, auto-capitalisation and digits follow the primary language.

## Risks

- **English regressions.** `GoldenBehaviourTest` pins English, and a paired mode must not move it
  when off. Add a bilingual golden file (`golden/en_es.txt`) and keep `en_us.txt` unchanged.
- **Cost.** Two candidate scans per keystroke. Budget: under 8 ms at p95 on the developer's phone,
  measured with the existing benchmark (load a non-Latin-1 string first, `core/AGENTS.md`).
- **Evaluation.** `predict/eval` needs a mixed corpus. Tatoeba has few code-switched sentences, so
  build one by alternating sentences from each language's held-out set, plus a small hand-written
  Hinglish/Nepanglish set.

## Steps when built

1. `BilingualPredictionEngine` in `core` with unit tests: a word valid in either language is kept,
   predictions follow the posterior. Measured on the mixed corpus: report both "fixed" and
   "wrongly changed".
2. `LocaleManager` loads the pair. Settings → Languages gets the pairing. Mock first.
3. Golden companion file and benchmark.

---

# Languages that need core work first (research 6.6)

German, Polish and Ukrainian are ready as pack sources (`languages/<id>/` plus `Lang` in
`scripts/build_lang_lm.py`). Their models still need a build, which downloads Tatoeba, Hunspell and
FrequencyWords data, then the pack evaluation, then publishing, each on the developer's say.
Before publishing, check the Hunspell licences marked "see source".

## Turkish (`tr_TR`)

- **Blocker: casing.** Turkish has dotted and dotless i (i/İ and ı/I). The keyboard upper-cases
  with `Char.uppercaseChar()` in `KeyboardViewModel.commitTypedText`, the key labels and
  `WordCasing`, and that turns i into I.
  - Needs a `ProfileSpec.caseLocale` (for example "tr").
  - Every upper/lower-case call must go through `LanguageProfile.upper/lower`.
  - Add a test that shift+i types İ, and that "istanbul" capitalised is "İstanbul".
- Layout: Turkish Q (`q w e r t y u ı o p ğ ü` / `a s d f g h j k l ş i` / `z x c v b n m ö ç`).
- Data: Tatoeba `tur`, Hunspell `tr` (wooorm), FrequencyWords `tr`. Agglutinative, so vocab
  around 250k.

## Hindi (`hi_IN`)

- **Blocker: how people type it.** Most Hindi on phones is typed romanized (Hinglish), as with
  Nepali. A useful pack needs:
  - A `HindiScheme` in `core/translit` like `NepaliScheme`. Schwa deletion differs: "kamal" →
    कमल, but the word-final schwa is dropped far more often in Hindi.
  - A Devanagari layout: InScript, the Indian standard, or the Nepali pack's phonetic layout
    adapted.
- **Data:** wooorm/dictionaries has no Hindi Hunspell. Options:
  - Gate on a Wikipedia-derived vocabulary with a higher evidence floor, as Nepali does
    (`min_evidence=3`).
  - Or use the Hindi wordlist from the AI4Bharat IndicCorp project. Check its licence first.
- Romanized-to-Devanagari candidates need an eval set: about 300 common Hinglish words with
  their Devanagari forms, written by hand.
