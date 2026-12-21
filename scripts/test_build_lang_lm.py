"""Tests for build_lang_lm.py's Turkish support. Run: uv run --with pytest pytest scripts/test_build_lang_lm.py -v"""
import sys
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
