#!/usr/bin/env python3
"""Builds the language model for a downloadable language pack (AGENTS.md §66 Phases 6, 8, 9).

English is built by `build_lm.py`, which this reuses but deliberately does not change: English's
behaviour is pinned by the golden tests, and every language added here would otherwise be a chance
to disturb it.

Same design as English — a curated vocabulary (Hunspell ∪ words attested in proofread text), web or
subtitle unigram counts blended with conversational unigrams, bigrams and trigrams from Tatoeba —
driven by a per-language `Lang` config instead of module constants. Like `build_lm.py`, it refuses to
write a model that fails its language's probes.

It also holds out every HELDOUT_MODULO-th Tatoeba sentence from training and writes those to
`core/src/test/resources/eval/<code>/sentences.txt`, so the evaluation harness measures the model on
text it has never seen.

Usage:
    scripts/build_lang_lm.py es_ES --out build/packs/es_ES/lm.bin
"""
from __future__ import annotations

import argparse
import bz2
import re
import sys
import unicodedata
from collections import Counter
from dataclasses import dataclass, field
from datetime import date
from pathlib import Path
from typing import Callable

sys.path.insert(0, str(Path(__file__).parent))
import build_lm  # noqa: E402
from build_lm import ValidationError, fetch, log, to_probabilities  # noqa: E402

REPO = Path(__file__).resolve().parent.parent
HELDOUT_MODULO = 50
HELDOUT_LIMIT = 3000
PUNCTUATION = ".,!?;:\"()[]{}¿¡«»…—–-“”„‘"
#: Subtitle count that makes a hyphenated word admissible when the proofread text is too small to have
#: it. Subtitles are where stutters ("п-привет") and misspellings ("что-бы") live, hence the extra
#: conditions in [Lang.admits_hyphenated].
HYPHENATED_MIN_FREQUENCY = 30
#: The same for a word of a language's own [Lang.hyphen_pattern].
HYPHENATED_PATTERN_FREQUENCY = 10


@dataclass
class Lang:
    code: str
    name: str
    #: Lowercase letters a word may contain.
    letters: str
    #: Running text for n-grams: a Tatoeba sentence export, or (where Tatoeba has too little, as for
    #: Nepali) a Wikipedia pages-articles dump.
    tatoeba: str | None
    hunspell: tuple[str, str]
    #: "word count" per line (FrequencyWords format), or None to use Tatoeba unigrams alone.
    frequency_list: str | None
    probes: Callable[[dict], None]
    sources: list[dict]
    #: Whether words may contain an internal apostrophe ("aujourd'hui").
    apostrophes: bool = False
    #: Extra check a token must pass to be a word, beyond its letters (Devanagari's sign order).
    well_formed: Callable[[str], bool] | None = None
    #: Whether a word may also *end* in one — Italian truncation ("po'", "va'"). Needs [apostrophes].
    trailing_apostrophe: bool = False
    #: Combining marks treated as accents by the accent-typo rule in `build` (None = all of them).
    #: Russian narrows this to the diaeresis: ё/е is the optional-accent pair, but й is a letter of
    #: its own, not и with a breve, and "мой"/"мои" are different words.
    accent_marks: frozenset[str] | None = None
    #: Elided forms to record in `tokenizer_cases.txt` for `CliticTokenizerTest`.
    clitic_cases: tuple[str, ...] = ()
    #: Elided forms split off as their own token ("l'homme" → "l'", "homme"), identically to the
    #: keyboard's runtime tokeniser (see `LanguageProfile` / the French pack's profile).
    clitics: tuple[str, ...] = ()
    min_evidence: int = 5
    weight_frequency_unigram: float = 0.5
    weight_conversational_unigram: float = 0.5
    vocab: int = 150_000
    wikipedia: str | None = None
    #: Whether words written with a hyphen ("кто-то", "peut-être") are words of their own. Without it
    #: each one is dropped from the counts whole: in Russian that lost "что-то", the 60th most common
    #: word, and left "чтото" with nothing to be corrected to (user report, 2026-12-30).
    hyphens: bool = False
    #: Whether subtitle counts alone may admit one. Off where the subtitles are mixed with another
    #: language: Ukrainian's are full of Russian ("кого-то", "погоди-ка").
    hyphens_from_subtitles: bool = True
    #: Hyphenated words safe to admit on a few sightings, because the pattern only makes real ones.
    hyphen_pattern: re.Pattern | None = None
    #: Parts that mark a hyphenated token as scanning noise (French "agit-ii" for "agit-il"), and
    #: whole misspellings made of real words ("es-ce" for "est-ce").
    hyphen_noise: frozenset[str] = frozenset()
    #: How text is lowercased. `str.lower` everywhere but Turkish ([turkish_lower]).
    lower: Callable[[str], str] = str.lower
    #: Extra folding after accents are stripped, for a letter that is not a base letter plus a
    #: combining mark: Turkish ı, typed as i without the Turkish keyboard.
    fold: Callable[[str], str] | None = None
    word_re: re.Pattern = field(init=False)

    def __post_init__(self):
        body = f"[{re.escape(self.letters)}]+"
        tail = "'?" if self.trailing_apostrophe else ""
        word = f"{body}(?:'{body})*{tail}" if self.apostrophes else body
        self.word_re = re.compile(f"^{word}(?:-{word})*$" if self.hyphens else f"^{word}$")

    def accept(self, word: str) -> bool:
        return (bool(word) and len(word) <= build_lm.MAX_WORD_LEN
                and (word in self.clitics or bool(self.word_re.match(word)))
                and (self.well_formed is None or self.well_formed(word)))

    def admits_hyphenated(self, word: str, frequency: int, conversational: int, known: set[str],
                          counts: Counter, pairs: Counter) -> bool:
        """Whether [word] ("кто-то"), not in the dictionary, is written that way on purpose.

        [frequency] and [conversational] are how often the subtitles and the proofread text have it;
        [counts] the subtitles' counts, [pairs] the proofread text's word pairs, [known] the words
        without a hyphen. Refused:
         - a stutter ("я-я", "не-не"), unless proofread text has it ("чуть-чуть");
         - a word written joined ("что-бы" for "чтобы") or apart ("как-будто" for "как будто"):
           admitting one would make that misspelling a correction target.
        """
        parts = word.split("-")
        if self.hyphen_noise.intersection([word, *parts]):
            return False
        if conversational < self.min_evidence:
            needed = HYPHENATED_PATTERN_FREQUENCY if self.hyphen_pattern and self.hyphen_pattern.match(word) else HYPHENATED_MIN_FREQUENCY
            if not self.hyphens_from_subtitles or frequency < needed or any(p not in known for p in parts):
                return False
            if any(b.startswith(a) or a.startswith(b) for a, b in zip(parts, parts[1:])):
                return False
        joined = "".join(parts)
        if joined in known and counts[joined] >= frequency:
            return False
        return not (len(parts) == 2 and pairs[(parts[0], parts[1])] > conversational)

    def strip(self, word: str) -> str:
        """[word] as typed without this language's accents ("günaydın" → "gunaydin")."""
        stripped = strip_accents(word, self.accent_marks)
        return self.fold(stripped) if self.fold else stripped

    def tokens(self, text: str) -> list[str]:
        """Lowercase NFC tokens of [text], clitics split off, non-words dropped."""
        out = []
        for raw in unicodedata.normalize("NFC", self.lower(text)).replace("’", "'").replace("\u2011", "-").split():
            token = raw.strip(PUNCTUATION)
            for clitic in self.clitics:
                if token.startswith(clitic) and len(token) > len(clitic):
                    out.append(clitic)
                    token = token[len(clitic):]
                    break
            if self.accept(token):
                out.append(token)
        return out


def turkish_lower(text: str) -> str:
    """Lowercase the Turkish way: I → ı and İ → i, then the rest as usual. `str.lower` turns "I"
    into "i" and "İ" into "i" plus a combining dot (U+0307), which no Turkish word contains."""
    return text.replace("I", "ı").replace("İ", "i").lower()


def strip_accents(word: str, marks: frozenset[str] | None = None) -> str:
    """[word] with combining marks removed ("también" → "tambien", "niño" → "nino"), NFC again
    afterwards; with [marks], only those marks."""
    kept = (c for c in unicodedata.normalize("NFD", word)
            if not (unicodedata.combining(c) and (marks is None or c in marks)))
    return unicodedata.normalize("NFC", "".join(kept))


def read_frequency_list(path: Path, lang: Lang, verbose: bool) -> Counter:
    counts: Counter = Counter()
    with open(path, encoding="utf-8", errors="replace") as handle:
        for line in handle:
            parts = line.split()
            if len(parts) != 2 or not parts[1].isdigit():
                continue
            for token in lang.tokens(parts[0]):
                counts[token] += int(parts[1])
    log(verbose, f"        {len(counts):,} frequency-list unigrams")
    return counts


def read_tatoeba(path: Path, lang: Lang, verbose: bool):
    """Unigram/bigram/trigram counts plus held-out sentences. Held out by sentence id, so the split
    is stable across rebuilds and across Tatoeba export dates."""
    unigrams, bigrams, trigrams = Counter(), Counter(), Counter()
    heldout: list[list[str]] = []
    sentences = 0
    with bz2.open(path, "rt", encoding="utf-8", errors="replace") as handle:
        for line in handle:
            parts = line.rstrip("\n").split("\t")
            if len(parts) < 3 or not parts[0].isdigit():
                continue
            words = lang.tokens(parts[2])
            if not words:
                continue
            if int(parts[0]) % HELDOUT_MODULO == 0:
                heldout.append(words)
                continue
            sentences += 1
            unigrams.update(words)
            bigrams.update(zip(words, words[1:]))
            trigrams.update(zip(words, words[1:], words[2:]))
    log(verbose, f"        {sentences:,} sentences -> {len(unigrams):,} uni / {len(bigrams):,} bi / "
                 f"{len(trigrams):,} tri; {len(heldout):,} held out")
    return unigrams, bigrams, trigrams, heldout


WIKI_DROP = [
    re.compile(r"<ref[^>]*/>"), re.compile(r"<ref[^>]*>.*?</ref>", re.S), re.compile(r"<!--.*?-->", re.S),
    re.compile(r"\{\|.*?\|\}", re.S), re.compile(r"<[^>]+>"),
]
WIKI_TEMPLATE = re.compile(r"\{\{[^{}]*\}\}")
WIKI_FILE = re.compile(r"\[\[(?:File|Image|चित्र|फाइल|श्रेणी|Category):[^\]]*\]\]", re.I)
WIKI_LINK = re.compile(r"\[\[(?:[^\]|]*\|)?([^\]]*)\]\]")
SENTENCE_SPLIT = re.compile(r"[।॥?!\n]+")
WIKI_EMPHASIS = re.compile(r"'{2,}")


def read_wikipedia(path: Path, lang: Lang, verbose: bool):
    """N-gram counts from a Wikipedia pages-articles dump: article text only (namespace 0), markup
    stripped, split into sentences at the danda as well as Latin punctuation. Every
    HELDOUT_MODULO-th sentence is held out, counted in dump order."""
    unigrams, bigrams, trigrams = Counter(), Counter(), Counter()
    heldout: list[list[str]] = []
    sentences = 0
    counter = 0
    in_text = False
    namespace = None
    buffer: list[str] = []

    def flush(text: str):
        nonlocal sentences, counter
        for _ in range(3):  # nested templates, innermost first
            text = WIKI_TEMPLATE.sub(" ", text)
        text = WIKI_FILE.sub(" ", text)
        for pattern in WIKI_DROP:
            text = pattern.sub(" ", text)
        text = WIKI_LINK.sub(r"\1", text)
        text = WIKI_EMPHASIS.sub("", text)
        for sentence in SENTENCE_SPLIT.split(text):
            words = lang.tokens(sentence)
            if len(words) < 2:
                continue
            counter += 1
            if counter % HELDOUT_MODULO == 0:
                heldout.append(words)
                continue
            sentences += 1
            unigrams.update(words)
            bigrams.update(zip(words, words[1:]))
            trigrams.update(zip(words, words[1:], words[2:]))

    with bz2.open(path, "rt", encoding="utf-8", errors="replace") as handle:
        for line in handle:
            if "<ns>" in line:
                namespace = line.strip().removeprefix("<ns>").removesuffix("</ns>")
            if not in_text:
                start = line.find("<text")
                if start < 0:
                    continue
                in_text = True
                line = line[line.find(">", start) + 1:]
            end = line.find("</text>")
            if end >= 0:
                buffer.append(line[:end])
                if namespace == "0":
                    flush("".join(buffer))
                buffer.clear()
                in_text = False
            else:
                buffer.append(line)
    log(verbose, f"        {sentences:,} sentences -> {len(unigrams):,} uni / {len(bigrams):,} bi / "
                 f"{len(trigrams):,} tri; {len(heldout):,} held out")
    return unigrams, bigrams, trigrams, heldout


def build(lang: Lang, cache: Path, verbose: bool):
    cache = cache / lang.code
    log(verbose, f"[{lang.code}] reading running text")
    if lang.tatoeba:
        conv_uni, conv_bi, conv_tri, heldout = read_tatoeba(fetch(lang.tatoeba, cache, verbose), lang, verbose)
    else:
        conv_uni, conv_bi, conv_tri, heldout = read_wikipedia(fetch(lang.wikipedia, cache, verbose), lang, verbose)
    log(verbose, "reading dictionary")
    dic_url, aff_url = lang.hunspell
    dic_path = fetch(dic_url, cache / "dic", verbose)
    aff_path = fetch(aff_url, cache / "aff", verbose)
    dictionary = {
        unicodedata.normalize("NFC", w)
        for w in build_lm.read_hunspell(dic_path, aff_path, verbose,
                                        accept=lambda w: lang.accept(unicodedata.normalize("NFC", w)), lower=lang.lower)
    }
    attested = {w for w, c in conv_uni.items() if c >= lang.min_evidence}
    # Proofread is not perfect: Tatoeba has "tambien" six times. An attested word that isn't in the
    # dictionary but *is* a dictionary word with its accents removed is an accent-dropping typo by
    # construction — and admitting it would make exactly that typo uncorrectable, since autocorrect
    # never touches a word it believes is real. Legitimate pairs ("esta"/"está") survive, because
    # both halves are in the dictionary.
    # Generalised for Italian (2026-10-02): a wrong accent ("perchè" for "perché") is the same typo
    # as a missing one, so the test is "same letters as a dictionary word once accents are
    # removed", not just "is the accentless form".
    def strip(w: str) -> str:
        return lang.strip(w)
    stripped_dictionary = {strip(w) for w in dictionary}
    accent_typos = {w for w in attested - dictionary if strip(w) in stripped_dictionary}
    attested -= accent_typos
    # Same reasoning for a missing space ("porfavor"): the two halves are dictionary words that the
    # same corpus writes apart far more often than together.
    space_typos = set()
    for w in attested - dictionary:
        for i in range(2, len(w) - 1):
            a, b = w[:i], w[i:]
            if a in dictionary and b in dictionary and conv_bi[(a, b)] >= 10 * conv_uni[w]:
                space_typos.add(w)
                break
    attested -= space_typos
    accent_typos |= space_typos
    freq = Counter()
    if lang.frequency_list:
        freq = read_frequency_list(fetch(lang.frequency_list, cache, verbose), lang, verbose)
    if lang.hyphens:
        plain = {w for w in dictionary | attested if "-" not in w}
        hyphenated = {w for w in (set(freq) | attested) - dictionary - accent_typos if "-" in w}
        refused = {w for w in hyphenated if strip(w) in stripped_dictionary or not lang.admits_hyphenated(
            w, freq[w], conv_uni[w], plain, freq, conv_bi)}
        attested = (attested | hyphenated) - refused
    allowed = dictionary | attested | set(lang.clitics)
    log(verbose, f"        {len(dictionary):,} dictionary + {len(attested):,} attested "
                 f"({len(accent_typos):,} accent-dropped or run-together typos refused) -> {len(allowed):,} admissible")

    w_freq = lang.weight_frequency_unigram if freq else 0.0
    w_conv = 1.0 - w_freq

    def blend(admit: Callable[[str], bool]) -> list[tuple[str, float]]:
        """The allowed words [admit] takes, most likely first."""
        freq_p = to_probabilities(Counter({w: c for w, c in freq.items() if admit(w)})) if freq else {}
        conv_p = to_probabilities(Counter({w: c for w, c in conv_uni.items() if admit(w)}))
        blended = {w: w_freq * freq_p.get(w, 0.0) + w_conv * conv_p.get(w, 0.0)
                   for w in (set(freq_p) | set(conv_p)) & allowed if admit(w)}
        # Equal chances in word order: in set order, thousands of words at the limit came and went
        # from one build to the next.
        return sorted(blended.items(), key=lambda kv: (-kv[1], kv[0]))

    # Hyphenated words come on top of the size limit, and the others are chosen without looking at
    # them, so adding them takes no other word away.
    chosen = {w for w, _ in blend(lambda w: "-" not in w)[:lang.vocab]}
    ranked = [(w, p) for w, p in blend(lambda w: True) if w in chosen or "-" in w]
    mass = sum(p for _, p in ranked)
    unigram = {w: p / mass for w, p in ranked}
    vocabulary = sorted(unigram)
    index = {w: i for i, w in enumerate(vocabulary)}
    log(verbose, f"vocabulary: {len(vocabulary):,} words")

    rows: dict = {}
    for (a, b), c in conv_bi.items():
        if c >= build_lm.MIN_CONV_BIGRAM_COUNT and a in index and b in index:
            rows.setdefault(a, Counter())[b] = c
    bigram = {a: to_probabilities(row) for a, row in rows.items()}
    trigram_rows: dict = {}
    for (a, b, c), n in conv_tri.items():
        if n >= build_lm.MIN_CONV_TRIGRAM_COUNT and a in index and b in index and c in index:
            trigram_rows.setdefault((a, b), Counter())[c] = n
    trigram = {k: to_probabilities(r) for k, r in trigram_rows.items()}
    log(verbose, f"bigrams: {sum(map(len, bigram.values())):,}; trigrams: {sum(map(len, trigram.values())):,}")
    model = {"vocabulary": vocabulary, "index": index, "unigram": unigram, "bigram": bigram, "trigram": trigram}
    return model, heldout


# --- Validation ----------------------------------------------------------------------------------


def common_checks(model: dict, contexts: list[str], required: list[str], misspellings: list[str]) -> None:
    """The checks every language shares: the English builder's, with the language's own words."""
    vocabulary, unigram, bigram = model["vocabulary"], model["unigram"], model["bigram"]
    if vocabulary != sorted(vocabulary) or len(set(vocabulary)) != len(vocabulary):
        raise ValidationError("vocabulary is not sorted and unique")
    for context in contexts:
        row = bigram.get(context)
        if not row:
            raise ValidationError(f"no bigram continuations for {context!r}")
        top = [w for w, _ in sorted(row.items(), key=lambda kv: -kv[1])[:10]]
        if len(top) >= 5 and top == sorted(row)[:10]:
            raise ValidationError(f"top continuations of {context!r} are alphabetical")
    for word in required:
        if word not in unigram:
            raise ValidationError(f"{word!r} missing from vocabulary")
    for word in misspellings:
        if word in unigram:
            raise ValidationError(f"{word!r} is a misspelling but is in the vocabulary, so autocorrect "
                                  f"could never fix it — the curation gate is not working")


def expect_top(model: dict, context: str, word: str, within: int) -> None:
    row = model["bigram"].get(context, {})
    top = [w for w, _ in sorted(row.items(), key=lambda kv: -kv[1])[:within]]
    if word not in top:
        raise ValidationError(f"{word!r} not in the top {within} after {context!r}: {top}")


def spanish_probes(model: dict) -> None:
    common_checks(
        model,
        contexts=["de", "que", "la", "el", "no"],
        required=["que", "de", "no", "sí", "qué", "también", "está", "canción", "niño", "año", "gracias",
                  "hola", "por", "favor", "después", "aquí", "así", "adiós"],
        # Accentless forms people type — must be absent, or accent restoration can never fire.
        misspellings=["tambien", "despues", "aqui", "cancion", "adios", "porfavor", "ningun"],
    )
    expect_top(model, "por", "favor", 5)
    expect_top(model, "buenos", "días", 3)
    if model["unigram"]["de"] <= model["unigram"]["canción"]:
        raise ValidationError("unigram probabilities are not frequency-ordered")


def french_probes(model: dict) -> None:
    common_checks(
        model,
        contexts=["je", "de", "la", "le", "c'"],
        required=["je", "tu", "est", "être", "très", "déjà", "français", "ça", "où", "à", "c'", "l'", "j'",
                  "qu'", "d'", "aujourd'hui", "merci", "bonjour",
                  "peut-être", "est-ce", "rendez-vous", "là-bas", "après-midi", "grand-mère", "a-t-il", "vas-y"],
        misspellings=["etre", "tres", "deja", "francais", "aujourdhui", "peut-etre", "la-bas", "es-ce"],
    )
    expect_top(model, "c'", "est", 3)
    expect_top(model, "je", "suis", 5)


def nepali_probes(model: dict) -> None:
    common_checks(
        model,
        contexts=["नेपाल", "र", "को", "यो"],
        required=["र", "छ", "को", "मा", "हो", "नेपाल", "म", "मेरो", "तपाईं", "गर्न", "थियो", "भएको", "काठमाडौं"],
        misspellings=[],
    )
    # Not "को" — in Nepali that postposition is written joined ("नेपालको"), never as its own word.
    expect_top(model, "नेपाल", "सरकार", 10)
    if model["unigram"]["र"] <= model["unigram"]["काठमाडौं"]:
        raise ValidationError("unigram probabilities are not frequency-ordered")


def portuguese_probes(model: dict) -> None:
    common_checks(
        model,
        contexts=["de", "que", "não", "eu", "o"],
        required=["que", "de", "não", "é", "você", "está", "também", "então", "obrigado", "olá", "coração",
                  "mãe", "até", "já", "pão", "português", "ação", "informação", "amanhã"],
        # Accentless forms people type — must be absent, or accent restoration can never fire.
        # Not "amanha": it is a real word (amanhar, "to till"), so "amanhã" can only be offered.
        misspellings=["nao", "voce", "tambem", "entao", "coracao", "portugues", "informacao"],
    )
    expect_top(model, "por", "favor", 5)
    expect_top(model, "bom", "dia", 3)
    if model["unigram"]["de"] <= model["unigram"]["coração"]:
        raise ValidationError("unigram probabilities are not frequency-ordered")


def italian_probes(model: dict) -> None:
    common_checks(
        model,
        contexts=["di", "che", "non", "il", "la"],
        required=["che", "di", "non", "è", "perché", "più", "già", "città", "può", "anche", "ciao", "grazie",
                  "sono", "l'", "un'", "c'", "dell'", "all'", "po'", "così", "università"],
        # Accentless and wrong-accent forms people type — must be absent, or restoration can't fire.
        # Not "cosi": it is a real word (plural of "coso"), so "così" can only be offered.
        misspellings=["perche", "perchè", "piu", "gia", "citta", "puo", "universita"],
    )
    expect_top(model, "c'", "è", 3)
    expect_top(model, "per", "favore", 5)
    if model["unigram"]["di"] <= model["unigram"]["università"]:
        raise ValidationError("unigram probabilities are not frequency-ordered")


def russian_probes(model: dict) -> None:
    common_checks(
        model,
        contexts=["я", "не", "что", "это", "в"],
        required=["я", "ты", "он", "не", "что", "это", "привет", "спасибо", "пожалуйста", "хорошо",
                  "здравствуйте", "сегодня", "ещё", "еще", "всё", "все", "мой", "мои", "надо",
                  "кто-то", "как-то", "всё-таки", "все-таки", "по-моему", "когда-нибудь", "что-нибудь", "кое-что",
                  "из-за", "по-русски", "во-первых", "какому-либо"],
        # The last eight: written without the hyphen, or with one that doesn't belong.
        misspellings=["превет", "спосибо", "харашо", "пожалуйсто", "здраствуйте", "севодня",
                      "ктото", "чтото", "всетаки", "помоему", "когданибудь", "по-этому", "что-бы", "как-будто"],
    )
    expect_top(model, "доброе", "утро", 3)
    expect_top(model, "добрый", "день", 5)
    if model["unigram"]["не"] <= model["unigram"]["здравствуйте"]:
        raise ValidationError("unigram probabilities are not frequency-ordered")


def german_probes(model: dict) -> None:
    common_checks(
        model,
        contexts=["ich", "das", "nicht", "und", "ist"],
        required=["ich", "nicht", "und", "das", "danke", "bitte", "für", "über", "müssen", "schön", "heute",
                  "straße", "größer", "tschüss", "morgen"],
        # Umlauts typed out ("ue" for ü): must be absent, or umlaut restoration can never fire.
        misspellings=["ueber", "muessen", "schoen", "tschuess", "groesser"],
    )
    expect_top(model, "vielen", "dank", 3)
    if model["unigram"]["ich"] <= model["unigram"]["tschüss"]:
        raise ValidationError("unigram probabilities are not frequency-ordered")


def polish_probes(model: dict) -> None:
    common_checks(
        model,
        contexts=["nie", "to", "jest", "się", "w"],
        required=["nie", "jest", "się", "że", "dziękuję", "proszę", "cześć", "już", "może", "też", "będzie",
                  "dzień", "dobry", "człowiek"],
        # Diacritics left off, as people type in a hurry: must be absent so they get restored.
        misspellings=["dziekuje", "prosze", "juz", "moze", "bedzie", "czlowiek"],
    )
    expect_top(model, "dzień", "dobry", 3)
    if model["unigram"]["nie"] <= model["unigram"]["człowiek"]:
        raise ValidationError("unigram probabilities are not frequency-ordered")


def turkish_probes(model: dict) -> None:
    common_checks(
        model,
        contexts=["bir", "ve", "bu", "ne", "ben"],
        required=["ve", "bir", "bu", "için", "günaydın", "teşekkürler", "ılık", "ışık", "iyi", "istanbul",
                  "çok", "güzel", "değil", "sıkıldım"],
        # Typed without the Turkish letters: must be absent so they get restored.
        misspellings=["gunaydin", "tesekkurler", "guzel", "degil"],
    )
    # "I" and "İ" lowercased the English way leave "i" + U+0307, which is no Turkish letter.
    dotted = [w for w in model["vocabulary"] if "\u0307" in w]
    if dotted:
        raise ValidationError(f"{len(dotted)} words carry a combining dot (wrong lowercasing): {dotted[:5]}")
    top = sorted(model["unigram"], key=lambda w: -model["unigram"][w])[:50]
    for word in ("ve", "bir"):
        if word not in top:
            raise ValidationError(f"{word!r} is not among the 50 most common words")


def ukrainian_probes(model: dict) -> None:
    common_checks(
        model,
        contexts=["я", "не", "що", "це", "в"],
        required=["я", "не", "що", "це", "привіт", "дякую", "будь", "ласка", "добре", "сьогодні", "її", "є",
                  "м'ясо", "здоров'я", "будь-який", "коли-небудь", "по-моєму", "врешті-решт"],
        # Russian spellings typed on a Ukrainian keyboard: the dictionary gate must keep them out.
        misspellings=["спасибо", "сегодня", "хорошо", "пожалуйста", "что-то", "кого-то", "будь-ласка"],
    )
    # "доброго ранку" (good morning), not "добрий день": in Tatoeba's Ukrainian "добрий день" is
    # rare (8 sentences, 2026-12-11) and "добрий" mostly precedes people ("добрий учитель"),
    # while "доброго ранку" appears 29 times. The probe tests the pair the data actually teaches.
    expect_top(model, "доброго", "ранку", 5)
    if model["unigram"]["не"] <= model["unigram"]["сьогодні"]:
        raise ValidationError("unigram probabilities are not frequency-ordered")


def devanagari_well_formed(word: str) -> bool:
    """Whether [word] is written the way Devanagari is written: it starts with a consonant or an
    independent vowel, and every dependent sign follows what it belongs to. The same rule as the
    keyboard's `core/.../translit/Devanagari.isWellFormed` — keep the two in step.

    Without it, Wikipedia's editing debris became "words": a lone visarga ः, a bare vowel sign ा,
    a chandrabindu ँ, हो् — 26 in pack 1.0.1. Rare, but ः outranked the real words sharing its
    romanization ("haha" → ः), and 31 were next-word predictions (after अँ, ँ).
    """
    def consonant(c): return "\u0915" <= c <= "\u0939" or "\u0958" <= c <= "\u095F" or "\u0978" <= c <= "\u097F"
    def independent(c): return "\u0904" <= c <= "\u0914" or "\u0960" <= c <= "\u0961" or "\u0972" <= c <= "\u0977"
    def vowel_sign(c): return ("\u093A" <= c <= "\u093B" or "\u093E" <= c <= "\u094C" or "\u094E" <= c <= "\u094F"
                               or "\u0955" <= c <= "\u0957" or "\u0962" <= c <= "\u0963")
    virama, nukta, joiners = "\u094D", "\u093C", "\u200C\u200D"
    if not word or not (consonant(word[0]) or independent(word[0])) or word[-1] in joiners:
        return False
    for before, c in zip(word, word[1:]):
        if consonant(c) or independent(c):
            continue
        if c == nukta:
            ok = consonant(before)
        elif vowel_sign(c) or c == virama:
            ok = consonant(before) or before == nukta
        elif "\u0900" <= c <= "\u0903":
            ok = consonant(before) or independent(before) or vowel_sign(before) or before == nukta
        elif c in joiners:
            ok = before == virama or consonant(before)
        else:
            ok = False
        if not ok:
            return False
    return True


#: Every Devanagari letter, vowel sign, virama and nasal sign Nepali uses (U+0900–0963, U+0971–097F),
#: plus ZWNJ/ZWJ, which control conjunct rendering inside a word. Not digits, not the danda.
DEVANAGARI = "".join(chr(c) for c in list(range(0x0900, 0x0964)) + list(range(0x0971, 0x0980))) + "‌‍"

LANGS = {
    "es_ES": Lang(
        code="es_ES",
        name="Spanish",
        letters="abcdefghijklmnopqrstuvwxyzáéíóúüñ",
        tatoeba="https://downloads.tatoeba.org/exports/per_language/spa/spa_sentences.tsv.bz2",
        hunspell=(
            "https://raw.githubusercontent.com/wooorm/dictionaries/main/dictionaries/es/index.dic",
            "https://raw.githubusercontent.com/wooorm/dictionaries/main/dictionaries/es/index.aff",
        ),
        frequency_list="https://raw.githubusercontent.com/hermitdave/FrequencyWords/master/content/2018/es/es_full.txt",
        probes=spanish_probes,
        sources=[
            {"name": "Tatoeba Spanish sentences", "url": "https://tatoeba.org", "license": "CC BY 2.0 FR"},
            {"name": "Hunspell es_ES (LibreOffice, via wooorm/dictionaries)", "url": "https://github.com/wooorm/dictionaries",
             "license": "GPL-3.0-or-later OR LGPL-3.0-or-later OR MPL-1.1"},
            {"name": "FrequencyWords es (OpenSubtitles 2018)", "url": "https://github.com/hermitdave/FrequencyWords",
             "license": "CC BY-SA 3.0"},
        ],
    ),
    "ne_NP": Lang(
        code="ne_NP",
        name="Nepali",
        letters=DEVANAGARI,
        well_formed=devanagari_well_formed,
        tatoeba=None,
        wikipedia="https://dumps.wikimedia.org/newiki/latest/newiki-latest-pages-articles.xml.bz2",
        hunspell=(
            "https://raw.githubusercontent.com/wooorm/dictionaries/main/dictionaries/ne/index.dic",
            "https://raw.githubusercontent.com/wooorm/dictionaries/main/dictionaries/ne/index.aff",
        ),
        frequency_list=None,
        # Wikipedia is edited text, and a Devanagari keyboard's worst misspellings (short/long vowel
        # swaps) are corrected by the equivalent-letter channel rather than by keeping them out.
        min_evidence=3,
        probes=nepali_probes,
        sources=[
            {"name": "Nepali Wikipedia", "url": "https://ne.wikipedia.org", "license": "CC BY-SA 4.0"},
            {"name": "Nepali spell-checking dictionary, Madan Puraskar Pustakalaya (via wooorm/dictionaries)",
             "url": "https://github.com/wooorm/dictionaries", "license": "LGPL-2.1"},
        ],
    ),
    "pt_BR": Lang(
        code="pt_BR",
        name="Portuguese (Brazil)",
        letters="abcdefghijklmnopqrstuvwxyzáàâãçéêíóôõúü",
        # Tatoeba's Portuguese export mixes Brazilian and European sentences; the dictionary gate
        # and the Brazilian subtitle counts keep the vocabulary and ranking Brazilian.
        tatoeba="https://downloads.tatoeba.org/exports/per_language/por/por_sentences.tsv.bz2",
        hunspell=(
            "https://raw.githubusercontent.com/wooorm/dictionaries/main/dictionaries/pt/index.dic",
            "https://raw.githubusercontent.com/wooorm/dictionaries/main/dictionaries/pt/index.aff",
        ),
        frequency_list="https://raw.githubusercontent.com/hermitdave/FrequencyWords/master/content/2018/pt_br/pt_br_full.txt",
        probes=portuguese_probes,
        sources=[
            {"name": "Tatoeba Portuguese sentences", "url": "https://tatoeba.org", "license": "CC BY 2.0 FR"},
            {"name": "VERO Brazilian Portuguese dictionary (LibreOffice, via wooorm/dictionaries)",
             "url": "https://github.com/wooorm/dictionaries", "license": "LGPL-3.0 OR MPL-2.0"},
            {"name": "FrequencyWords pt_br (OpenSubtitles 2018)", "url": "https://github.com/hermitdave/FrequencyWords",
             "license": "CC BY-SA 3.0"},
        ],
    ),
    "fr_FR": Lang(
        code="fr_FR",
        name="French",
        letters="abcdefghijklmnopqrstuvwxyzàâæçéèêëîïôœùûüÿ",
        hyphens=True,
        hyphen_noise=frozenset({"ii", "ya", "es-ce", "peux-être"}),
        apostrophes=True,
        clitics=("jusqu'", "lorsqu'", "puisqu'", "quoiqu'", "qu'", "l'", "d'", "j'", "n'", "s'", "c'", "m'", "t'"),
        clitic_cases=("l'homme", "L'Homme", "qu'il", "jusqu'à", "lorsqu'on", "c'est", "j'ai", "d'accord",
                      "aujourd'hui", "presqu'île", "l’amour", "s'il", "n'est", "m'appelle", "t'aime", "l'", "maison"),
        tatoeba="https://downloads.tatoeba.org/exports/per_language/fra/fra_sentences.tsv.bz2",
        hunspell=(
            "https://raw.githubusercontent.com/wooorm/dictionaries/main/dictionaries/fr/index.dic",
            "https://raw.githubusercontent.com/wooorm/dictionaries/main/dictionaries/fr/index.aff",
        ),
        frequency_list="https://raw.githubusercontent.com/hermitdave/FrequencyWords/master/content/2018/fr/fr_full.txt",
        probes=french_probes,
        sources=[
            {"name": "Tatoeba French sentences", "url": "https://tatoeba.org", "license": "CC BY 2.0 FR"},
            {"name": "Grammalecte French dictionary (via wooorm/dictionaries)", "url": "https://grammalecte.net",
             "license": "MPL-2.0"},
            {"name": "FrequencyWords fr (OpenSubtitles 2018)", "url": "https://github.com/hermitdave/FrequencyWords",
             "license": "CC BY-SA 3.0"},
        ],
    ),
    "it_IT": Lang(
        code="it_IT",
        name="Italian",
        letters="abcdefghijklmnopqrstuvwxyzàèéìíîòóùú",
        apostrophes=True,
        trailing_apostrophe=True,
        # Longest first, as the keyboard's runtime split does (`LanguageProfile.splitClitic`).
        clitics=("quell'", "quest'", "nessun'", "dell'", "dall'", "nell'", "sull'", "coll'", "anch'", "tutt'",
                 "all'", "dov'", "com'", "cos'", "un'", "l'", "d'", "c'", "m'", "t'", "s'", "v'"),
        clitic_cases=("l'uomo", "L'Uomo", "c'è", "dell'anno", "all'improvviso", "un'altra", "dov'è",
                      "anch'io", "quell'anno", "l’amica", "d'accordo", "po'", "l'", "casa"),
        tatoeba="https://downloads.tatoeba.org/exports/per_language/ita/ita_sentences.tsv.bz2",
        hunspell=(
            "https://raw.githubusercontent.com/wooorm/dictionaries/main/dictionaries/it/index.dic",
            "https://raw.githubusercontent.com/wooorm/dictionaries/main/dictionaries/it/index.aff",
        ),
        frequency_list="https://raw.githubusercontent.com/hermitdave/FrequencyWords/master/content/2018/it/it_full.txt",
        probes=italian_probes,
        sources=[
            {"name": "Tatoeba Italian sentences", "url": "https://tatoeba.org", "license": "CC BY 2.0 FR"},
            {"name": "Italian Writing Aids dictionary (LibreOffice, via wooorm/dictionaries)",
             "url": "https://github.com/wooorm/dictionaries", "license": "GPL-3.0"},
            {"name": "FrequencyWords it (OpenSubtitles 2018)", "url": "https://github.com/hermitdave/FrequencyWords",
             "license": "CC BY-SA 3.0"},
        ],
    ),
    "ru_RU": Lang(
        code="ru_RU",
        name="Russian",
        letters="абвгдеёжзийклмнопрстуфхцчшщъыьэюя",
        hyphens=True,
        # что-то, кому-нибудь, чьих-либо; по-тайски, по-волчьи. Not "по-…ому": "по-этому", a common
        # misspelling, has the same shape.
        hyphen_pattern=re.compile(
            "^(?:кто|кого|кому|кем|ком|что|чего|чему|чем|чём|как|где|куда|откуда|когда|почему|зачем|отчего|сколько"
            "|как(?:ой|ая|ое|ие|ого|ому|им|ом|ую|их|ими)|чей|чья|чь(?:ё|е|и|его|ему|им|ём|ем|их|ими|ю|ей))-(?:то|нибудь|либо)$"
            "|^по-[а-яё]+(?:ски|цки|ьи)$"),
        accent_marks=frozenset("\u0308"),
        # Russian inflects heavily: a 150k list leaves out forms people type every day.
        vocab=200_000,
        tatoeba="https://downloads.tatoeba.org/exports/per_language/rus/rus_sentences.tsv.bz2",
        hunspell=(
            "https://raw.githubusercontent.com/wooorm/dictionaries/main/dictionaries/ru/index.dic",
            "https://raw.githubusercontent.com/wooorm/dictionaries/main/dictionaries/ru/index.aff",
        ),
        frequency_list="https://raw.githubusercontent.com/hermitdave/FrequencyWords/master/content/2018/ru/ru_full.txt",
        probes=russian_probes,
        sources=[
            {"name": "Tatoeba Russian sentences", "url": "https://tatoeba.org", "license": "CC BY 2.0 FR"},
            {"name": "Russian spelling dictionary, Alexander I. Lebedev (via wooorm/dictionaries)",
             "url": "https://github.com/wooorm/dictionaries", "license": "BSD-style (see source)"},
            {"name": "FrequencyWords ru (OpenSubtitles 2018)", "url": "https://github.com/hermitdave/FrequencyWords",
             "license": "CC BY-SA 3.0"},
        ],
    ),
    "de_DE": Lang(
        code="de_DE",
        name="German",
        letters="abcdefghijklmnopqrstuvwxyzäöüß",
        # German compounds and inflection: a 150k list leaves out everyday forms, as for Russian.
        vocab=200_000,
        tatoeba="https://downloads.tatoeba.org/exports/per_language/deu/deu_sentences.tsv.bz2",
        hunspell=(
            "https://raw.githubusercontent.com/wooorm/dictionaries/main/dictionaries/de/index.dic",
            "https://raw.githubusercontent.com/wooorm/dictionaries/main/dictionaries/de/index.aff",
        ),
        frequency_list="https://raw.githubusercontent.com/hermitdave/FrequencyWords/master/content/2018/de/de_full.txt",
        probes=german_probes,
        sources=[
            {"name": "Tatoeba German sentences", "url": "https://tatoeba.org", "license": "CC BY 2.0 FR"},
            {"name": "German Hunspell dictionary, igerman98 (via wooorm/dictionaries)",
             "url": "https://github.com/wooorm/dictionaries", "license": "GPL-2.0 OR GPL-3.0"},
            {"name": "FrequencyWords de (OpenSubtitles 2018)", "url": "https://github.com/hermitdave/FrequencyWords",
             "license": "CC BY-SA 3.0"},
        ],
    ),
    "pl_PL": Lang(
        code="pl_PL",
        name="Polish",
        letters="abcdefghijklmnopqrstuvwxyząćęłńóśźż",
        # Seven cases and rich verb forms: the same reason Russian keeps 200k.
        vocab=200_000,
        tatoeba="https://downloads.tatoeba.org/exports/per_language/pol/pol_sentences.tsv.bz2",
        hunspell=(
            "https://raw.githubusercontent.com/wooorm/dictionaries/main/dictionaries/pl/index.dic",
            "https://raw.githubusercontent.com/wooorm/dictionaries/main/dictionaries/pl/index.aff",
        ),
        frequency_list="https://raw.githubusercontent.com/hermitdave/FrequencyWords/master/content/2018/pl/pl_full.txt",
        probes=polish_probes,
        sources=[
            {"name": "Tatoeba Polish sentences", "url": "https://tatoeba.org", "license": "CC BY 2.0 FR"},
            {"name": "Polish Hunspell dictionary, Polish Native Lang Project (via wooorm/dictionaries)",
             "url": "https://github.com/wooorm/dictionaries", "license": "GPL-3.0 OR LGPL-3.0 OR MPL-2.0"},
            {"name": "FrequencyWords pl (OpenSubtitles 2018)", "url": "https://github.com/hermitdave/FrequencyWords",
             "license": "CC BY-SA 3.0"},
        ],
    ),
    "tr_TR": Lang(
        code="tr_TR",
        name="Turkish",
        # Turkish letters, the circumflex vowels of loanwords (kâğıt, hâlâ), and q w x for foreign
        # names and words.
        letters="abcçdefgğhıijklmnoöprsştuüvyzâîûqwx",
        lower=turkish_lower,
        # ı has no combining mark to strip: typed without the Turkish keyboard it is i.
        fold=lambda w: w.replace("ı", "i"),
        # Endings stack ("evlerimizden"): a large list, as for the other inflecting languages.
        vocab=250_000,
        tatoeba="https://downloads.tatoeba.org/exports/per_language/tur/tur_sentences.tsv.bz2",
        hunspell=(
            "https://raw.githubusercontent.com/wooorm/dictionaries/main/dictionaries/tr/index.dic",
            "https://raw.githubusercontent.com/wooorm/dictionaries/main/dictionaries/tr/index.aff",
        ),
        frequency_list="https://raw.githubusercontent.com/hermitdave/FrequencyWords/master/content/2018/tr/tr_full.txt",
        probes=turkish_probes,
        sources=[
            {"name": "Tatoeba Turkish sentences", "url": "https://tatoeba.org", "license": "CC BY 2.0 FR"},
            {"name": "Turkish spelling dictionary (via wooorm/dictionaries)",
             "url": "https://github.com/wooorm/dictionaries", "license": "MIT"},
            {"name": "FrequencyWords tr (OpenSubtitles 2018)", "url": "https://github.com/hermitdave/FrequencyWords",
             "license": "CC BY-SA 3.0"},
        ],
    ),
    "uk_UA": Lang(
        code="uk_UA",
        name="Ukrainian",
        letters="абвгґдеєжзиіїйклмнопрстуфхцчшщьюя",
        hyphens=True,
        hyphens_from_subtitles=False,
        # The apostrophe is part of the spelling: м'ясо, здоров'я.
        apostrophes=True,
        vocab=200_000,
        tatoeba="https://downloads.tatoeba.org/exports/per_language/ukr/ukr_sentences.tsv.bz2",
        hunspell=(
            "https://raw.githubusercontent.com/wooorm/dictionaries/main/dictionaries/uk/index.dic",
            "https://raw.githubusercontent.com/wooorm/dictionaries/main/dictionaries/uk/index.aff",
        ),
        frequency_list="https://raw.githubusercontent.com/hermitdave/FrequencyWords/master/content/2018/uk/uk_full.txt",
        probes=ukrainian_probes,
        sources=[
            {"name": "Tatoeba Ukrainian sentences", "url": "https://tatoeba.org", "license": "CC BY 2.0 FR"},
            {"name": "Ukrainian Hunspell dictionary (via wooorm/dictionaries)",
             "url": "https://github.com/wooorm/dictionaries", "license": "GPL-3.0"},
            {"name": "FrequencyWords uk (OpenSubtitles 2018)", "url": "https://github.com/hermitdave/FrequencyWords",
             "license": "CC BY-SA 3.0"},
        ],
    ),
}


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("lang", choices=sorted(LANGS))
    parser.add_argument("--out", type=Path, required=True)
    parser.add_argument("--cache", type=Path, default=REPO / "build/lm-cache")
    parser.add_argument("--quiet", action="store_true")
    args = parser.parse_args()
    lang = LANGS[args.lang]
    verbose = not args.quiet

    model, heldout = build(lang, args.cache, verbose)
    try:
        lang.probes(model)
    except ValidationError as error:
        print(f"REFUSING TO WRITE: {error}", file=sys.stderr)
        return 1
    log(verbose, "validation passed")

    metadata = {"locale": lang.code, "built": date.today().isoformat(), "sources": lang.sources}
    payload = build_lm.pack(model, metadata)
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_bytes(payload)

    eval_dir = REPO / "core/src/test/resources/eval" / lang.code
    eval_dir.mkdir(parents=True, exist_ok=True)
    stride = max(1, len(heldout) // HELDOUT_LIMIT)
    (eval_dir / "sentences.txt").write_text("\n".join(" ".join(s) for s in heldout[::stride][:HELDOUT_LIMIT]) + "\n", encoding="utf-8")
    if lang.clitics:
        # How this builder tokenises elided forms, for CliticTokenizerTest to hold the keyboard's
        # runtime split to. One case per line: the raw word, a tab, its tokens space-separated.
        cases = lang.clitic_cases
        (eval_dir / "tokenizer_cases.txt").write_text(
            "\n".join(f"{case}\t{' '.join(lang.tokens(case))}" for case in cases) + "\n", encoding="utf-8")
    print(f"wrote {args.out} ({len(payload) / 1e6:.1f} MB, {len(model['vocabulary']):,} words) and {eval_dir}/sentences.txt")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
