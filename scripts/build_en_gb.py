#!/usr/bin/env python3
"""Builds the English (UK) model from the bundled English (US) one: same words, same
probabilities, British spellings.

UK English was asked for on Reddit (2026-12-20). A separate model from scratch would start out
weaker than the US one, which has had far more tuning, so this re-spells it instead:

  * Each US spelling with a preferred British one in VarCon ("color" -> "colour", "organize" ->
    "organise", "traveled" -> "travelled") is renamed, in the vocabulary and in every bigram and
    trigram that uses it. Typing "colour" is then a word, "colou" completes to it, and "color" is
    a typo like any other.
  * A US spelling that is also British in another sense is left alone: VarCon lists "meter"
    (the device) as British too, so "gas meter" must not become "gas metre". Same for "check",
    "program", "tire", "curb".
  * Where both spellings were already in the vocabulary they merge into the British one:
    unigram probabilities add, each n-gram keeps the more likely of the two.

Everything else (words, order of continuations, quantisation) round-trips unchanged, so English
(UK) behaves like English (US) apart from spelling. VarCon: http://wordlist.aspell.net/varcon/
(copyright Kevin Atkinson and Benjamin Titze; permission notice in languages/en_GB/).

Usage:
    scripts/build_en_gb.py [--us core/src/main/assets/lm_en_us.bin] [--out build/packs/en_GB/lm.bin]
"""
from __future__ import annotations

import argparse
import math
import struct
import sys
from collections import defaultdict
from datetime import date
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import build_lm  # noqa: E402  (same directory; shares the binary format)

REPO = Path(__file__).resolve().parent.parent
VARCON_URL = "https://raw.githubusercontent.com/en-wl/wordlist/master/varcon/varcon.txt"


def read_v2(data: bytes) -> build_lm.Sections:
    """Parses a format-2 model, the inverse of build_lm.write_binary."""
    (magic, version, vocab, blob_bytes, bigrams, contexts, trigrams, tops, alphabet_size,
     metadata_bytes) = struct.unpack_from("<4sIIIIIIIII", data, 0)
    if magic != build_lm.MAGIC or version != 2:
        raise SystemExit(f"not a format-2 omakey model (magic={magic!r}, version={version})")
    offset = build_lm.HEADER_BYTES

    def take(count: int, fmt: str, size: int):
        nonlocal offset
        values = list(struct.unpack_from(f"<{count}{fmt}", data, offset))
        offset += count * size + (-(count * size) % 4)
        return values

    alphabet = [chr(c) for c in take(alphabet_size, "H", 2)]
    offset += metadata_bytes + (-metadata_bytes % 4)
    blob = data[offset:offset + blob_bytes]
    offset += blob_bytes + (-blob_bytes % 4)
    offsets = take(vocab + 1, "I", 4)
    vocabulary = ["".join(alphabet[b] for b in blob[offsets[i]:offsets[i + 1]]) for i in range(vocab)]
    return build_lm.Sections(
        vocabulary=vocabulary,
        unigram_logp=take(vocab, "h", 2),
        top_unigrams=take(tops, "I", 4),
        bigram_start=take(vocab + 1, "I", 4),
        bigram_word=take(bigrams, "I", 4),
        bigram_logp=take(bigrams, "h", 2),
        trigram_a=take(contexts, "I", 4),
        trigram_b=take(contexts, "I", 4),
        trigram_start=take(contexts + 1, "I", 4),
        trigram_word=take(trigrams, "I", 4),
        trigram_logp=take(trigrams, "h", 2),
    )


def to_model(sections: build_lm.Sections) -> dict:
    """Sections back into the dict build_lm.pack takes; probabilities from their quantised logs."""
    vocabulary = sections.vocabulary

    def p(q: int) -> float:
        return math.exp(q / build_lm.LOGP_SCALE)

    unigram = {w: p(q) for w, q in zip(vocabulary, sections.unigram_logp)}
    bigram: dict[str, dict[str, float]] = {}
    for word_id, word in enumerate(vocabulary):
        start, end = sections.bigram_start[word_id], sections.bigram_start[word_id + 1]
        if end > start:
            bigram[word] = {vocabulary[sections.bigram_word[i]]: p(sections.bigram_logp[i]) for i in range(start, end)}
    trigram: dict[tuple[str, str], dict[str, float]] = {}
    for ctx in range(len(sections.trigram_a)):
        start, end = sections.trigram_start[ctx], sections.trigram_start[ctx + 1]
        key = (vocabulary[sections.trigram_a[ctx]], vocabulary[sections.trigram_b[ctx]])
        trigram[key] = {vocabulary[sections.trigram_word[i]]: p(sections.trigram_logp[i]) for i in range(start, end)}
    return {"vocabulary": vocabulary, "unigram": unigram, "bigram": bigram, "trigram": trigram}


def british_spellings(varcon: Path) -> dict[str, str]:
    """US spelling -> preferred British ("B") spelling, from VarCon. Lowercase words only (no
    names), and never a US spelling that is British in some sense of its own."""
    pairs: dict[str, str] = {}
    also_british: set[str] = set()
    # VarCon is Latin-1 (accented loanwords such as "Führer").
    for raw in varcon.read_text(encoding="latin-1").splitlines():
        line = raw.split("|", 1)[0].strip()
        if not line or line.startswith("#"):
            continue
        american = british = None
        for group in line.split(" / "):
            if ": " not in group:
                continue
            tags, word = group.split(": ", 1)
            tags, word = tags.split(), word.strip()
            if "A" in tags:
                american = word
            if "B" in tags:
                british = word
            if any(t.startswith("B") for t in tags):
                also_british.add(word)
        if american and british and american != british and american.islower() and british.islower():
            pairs.setdefault(american, british)
    return {us: uk for us, uk in pairs.items() if us not in also_british}


def respell(model: dict, spelling: dict[str, str]) -> tuple[dict, dict[str, str], int]:
    """[model] with every word in [spelling] renamed; merges where both spellings existed."""
    rename = {w: spelling[w] for w in model["vocabulary"] if w in spelling}
    merged = sum(1 for uk in rename.values() if uk in model["unigram"])

    def r(word: str) -> str:
        return rename.get(word, word)

    unigram: dict[str, float] = defaultdict(float)
    for word, probability in model["unigram"].items():
        unigram[r(word)] += probability

    def merge_rows(rows) -> dict:
        out: dict = {}
        for key, row in rows:
            target = out.setdefault(key, {})
            for word, probability in row.items():
                word = r(word)
                if probability > target.get(word, 0.0):
                    target[word] = probability
        return out

    bigram = merge_rows((r(prev), row) for prev, row in model["bigram"].items())
    trigram = merge_rows(((r(a), r(b)), row) for (a, b), row in model["trigram"].items())
    vocabulary = sorted(unigram)
    out = {
        "vocabulary": vocabulary,
        "index": {w: i for i, w in enumerate(vocabulary)},
        "unigram": dict(unigram),
        "bigram": bigram,
        "trigram": trigram,
    }
    return out, rename, merged


def check(model: dict) -> None:
    """British where it should be, unchanged where it must be."""
    unigram = model["unigram"]
    for word in ("colour", "favourite", "organise", "travelled", "centre", "realise", "behaviour"):
        if word not in unigram:
            raise build_lm.ValidationError(f"{word!r} missing: the British spellings did not apply")
    for word in ("color", "favorite", "organize", "center"):
        if word in unigram:
            raise build_lm.ValidationError(f"{word!r} still in the vocabulary: autocorrect would leave it")
    # British in another sense, so kept: the gas meter, a bank check, a computer program.
    for word in ("meter", "check", "program", "the", "keyboard"):
        if word not in unigram:
            raise build_lm.ValidationError(f"{word!r} was renamed or dropped and must not be")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--us", type=Path, default=REPO / "core/src/main/assets/lm_en_us.bin")
    parser.add_argument("--out", type=Path, default=REPO / "build/packs/en_GB/lm.bin")
    parser.add_argument("--cache", type=Path, default=REPO / "build/lm-cache/en_GB")
    args = parser.parse_args()

    varcon = build_lm.fetch(VARCON_URL, args.cache, verbose=True)
    spelling = british_spellings(varcon)
    model, renamed, merged = respell(to_model(read_v2(args.us.read_bytes())), spelling)
    print(f"{len(spelling):,} VarCon pairs; {len(renamed):,} words re-spelled ({merged:,} merged with an existing British form)")
    try:
        build_lm.validate(model)
        check(model)
    except build_lm.ValidationError as error:
        print(f"REFUSING TO WRITE: {error}", file=sys.stderr)
        return 1

    metadata = {
        "locale": "en_GB",
        "built": date.today().isoformat(),
        "sources": build_lm.ENGLISH_METADATA["sources"] + [
            {"name": "VarCon (British spellings)", "url": "http://wordlist.aspell.net/varcon/",
             "license": "Permission notice (Kevin Atkinson, Benjamin Titze)"},
        ],
    }
    payload = build_lm.pack(model, metadata)
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_bytes(payload)
    # The re-spelled words, for the pack: typing the US spelling is fixed on space with certainty
    # (LanguageProfile.respellings) rather than left to autocorrect's guessing gates.
    respellings = args.out.parent / "respellings.tsv"
    respellings.write_text("".join(f"{us}\t{uk}\n" for us, uk in sorted(renamed.items())), encoding="utf-8")
    print(f"wrote {respellings} ({len(renamed):,} spellings)")
    print(f"wrote {args.out} ({len(payload) / 1e6:.1f} MB, {len(model['vocabulary']):,} words)")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
