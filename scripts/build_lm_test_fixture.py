#!/usr/bin/env python3
"""Writes the small non-English models tests run against, in core/src/test/resources/lm/:
tiny_multiscript.bin (LanguageModelV2Test, the equivalent letters) and tiny_russian.bin (words with
a hyphen, which the app's typing tests read too).

Built with build_lm.write_binary — the same serialiser real models use — so the tests exercise the
exact bytes a language pack would contain, not a hand-rolled imitation. Regenerate after any format
change: `python3 scripts/build_lm_test_fixture.py`.
"""
import math
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import build_lm  # noqa: E402



def q(p: float) -> int:
    return int(round(max(math.log(p), build_lm.LOGP_MIN) * build_lm.LOGP_SCALE))


def write(name: str, counts: dict, bigrams: dict) -> None:
    vocabulary = sorted(counts)
    index = {w: i for i, w in enumerate(vocabulary)}
    total = sum(counts.values())
    bigram_start, bigram_word, bigram_logp = [0] * (len(vocabulary) + 1), [], []
    for i, w in enumerate(vocabulary):
        bigram_start[i] = len(bigram_word)
        for second, p in sorted(bigrams.get(w, {}).items(), key=lambda kv: -kv[1]):
            bigram_word.append(index[second])
            bigram_logp.append(q(p))
    bigram_start[len(vocabulary)] = len(bigram_word)
    sections = build_lm.Sections(
        vocabulary=vocabulary,
        unigram_logp=[q(counts[w] / total) for w in vocabulary],
        top_unigrams=[index[w] for w in sorted(vocabulary, key=lambda w: -counts[w])],
        bigram_start=bigram_start, bigram_word=bigram_word, bigram_logp=bigram_logp,
        trigram_a=[], trigram_b=[], trigram_start=[0], trigram_word=[], trigram_logp=[],
    )
    out = Path(__file__).resolve().parent.parent / "core/src/test/resources/lm" / name
    out.write_bytes(build_lm.write_binary(sections, {"locale": "test", "sources": []}))
    print(f"wrote {out}")


# Word -> relative frequency. Spanish with accents and ñ, plus Devanagari with vowel signs,
# a halant conjunct and anusvara — the characters the old ASCII-only format could not hold.
write("tiny_multiscript.bin", {
    "el": 900, "él": 150, "la": 800, "mi": 500, "casa": 300, "como": 250, "cómo": 200, "canción": 120,
    "cancha": 60, "niño": 90, "año": 110,
    "मेरो": 400, "नमस्ते": 150, "किताब": 100, "संसार": 50,
}, {"mi": {"canción": 0.6, "casa": 0.4}, "मेरो": {"किताब": 1.0}})

# Counts from the Russian subtitle list, rounded. "нибудь" and "кое" are words of their own there.
write("tiny_russian.bin", {
    "не": 90000, "что": 80000, "то": 30000, "я": 95000, "это": 60000, "как": 40000, "все": 20000, "всё": 18000,
    "по": 15000, "кто": 12000, "когда": 11000, "моему": 900, "нибудь": 55, "кое": 78, "таки": 300, "бы": 15000,
    "чтобы": 9000, "поэтому": 3000, "будто": 1500, "был": 9000, "здесь": 8000, "пришёл": 900, "мама": 3000,
    "сказал": 5000, "кафе": 400, "бар": 500, "де": 100, "рио": 60, "жанейро": 20, "город": 700,
    "что-то": 1630, "кто-то": 710, "когда-нибудь": 230, "кто-нибудь": 280, "кто-либо": 20, "кое-что": 500,
    "как-то": 210, "по-моему": 140, "всё-таки": 50, "все-таки": 63, "рио-де-жанейро": 15,
}, {
    "кто-то": {"сказал": 0.5, "пришёл": 0.3}, "по": {"моему": 0.02}, "бар": {"был": 0.9},
})
