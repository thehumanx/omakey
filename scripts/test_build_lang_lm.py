"""Tests for build_lang_lm.py: Turkish casing, hyphenated words. Run: uv run --with pytest pytest scripts/test_build_lang_lm.py -v"""
import sys
from collections import Counter
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from build_lang_lm import LANGS, turkish_lower  # noqa: E402


def test_turkish_lower_keeps_both_is_apart():
    assert turkish_lower("ILIK İSTANBUL") == "ılık istanbul"


def test_turkish_lower_leaves_no_combining_dot():
    assert "̇" not in turkish_lower("İ")


def test_turkish_accepts_turkish_words_only():
    tr = LANGS["tr_TR"]
    assert tr.accept("günaydın")
    assert not tr.accept("i̇yi")


def test_turkish_tokens_use_turkish_lowercase():
    assert LANGS["tr_TR"].tokens("IŞIK İyi") == ["ışık", "iyi"]


def test_turkish_strip_folds_dotless_i():
    tr = LANGS["tr_TR"]
    assert tr.strip("sıkıldım") == "sikildim"
    assert tr.strip("günaydın") == "gunaydin"


def admits(code, word, frequency=0, conversational=0, known=(), counts=None, pairs=None):
    return LANGS[code].admits_hyphenated(word, frequency, conversational, set(known), Counter(counts or {}), Counter(pairs or {}))


def test_hyphenated_words_are_one_token():
    assert LANGS["ru_RU"].tokens("Кто-то всё\u2011таки пришёл - да!") == ["кто-то", "всё-таки", "пришёл", "да"]
    assert LANGS["fr_FR"].tokens("L'après-midi, peut-être") == ["l'", "après-midi", "peut-être"]


def test_languages_without_hyphens_still_drop_them():
    assert LANGS["es_ES"].tokens("una e-mail") == ["una"]


def test_common_hyphenated_word_is_admitted():
    assert admits("ru_RU", "кто-то", frequency=71353, known=["кто", "то"])


def test_stutter_needs_proofread_text():
    assert not admits("ru_RU", "не-не", frequency=900, known=["не"])
    assert admits("ru_RU", "чуть-чуть", frequency=4084, conversational=103, known=["чуть"])


def test_misspellings_with_a_stray_hyphen_are_refused():
    # Written joined ("чтобы"), and written apart ("как будто").
    assert not admits("ru_RU", "что-бы", frequency=336, known=["что", "бы", "чтобы"], counts={"чтобы": 900000})
    assert not admits("ru_RU", "как-будто", frequency=1349, known=["как", "будто"], pairs={("как", "будто"): 700})


def test_rare_word_of_a_safe_pattern_is_admitted():
    assert admits("ru_RU", "по-тайски", frequency=17, known=["по", "тайски"])
    assert not admits("ru_RU", "по-почему", frequency=19, known=["по", "почему"])


def test_ukrainian_subtitles_admit_nothing_alone():
    assert not admits("uk_UA", "кого-то", frequency=371, known=["кого", "то"])
    assert admits("uk_UA", "коли-небудь", conversational=259, known=["коли"])
