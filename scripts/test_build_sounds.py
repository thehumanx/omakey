"""Tests for build_sounds.py. Run: uv run --with numpy --with pytest pytest scripts/test_build_sounds.py -v"""
import sys
from pathlib import Path

import numpy as np
import pytest

sys.path.insert(0, str(Path(__file__).parent))
from build_sounds import (  # noqa: E402
    build, encode_ogg, ffmpeg_mean_volume_db, measured_lufs, normalise, synth_click, verify,
)


def test_verify_rejects_digital_silence():
    with pytest.raises(ValueError, match="silent"):
        verify(np.zeros(4410, dtype=np.float32))


def test_verify_rejects_clipping():
    with pytest.raises(ValueError, match="peak"):
        verify(np.ones(4410, dtype=np.float32))


def test_verify_rejects_too_long():
    x = 0.1 * np.sin(np.linspace(0, 20000, 44100)).astype(np.float32)  # 1 s
    with pytest.raises(ValueError, match="long"):
        verify(x)


def test_normalise_hits_target_within_1db():
    x = 0.01 * np.sin(np.linspace(0, 2000, 4410)).astype(np.float32)
    assert abs(measured_lufs(normalise(x, -20.0)) - -20.0) < 1.0


def test_encoded_file_is_not_silent(tmp_path):
    p = tmp_path / "t.ogg"
    encode_ogg(synth_click(), p)
    assert ffmpeg_mean_volume_db(p) > -60.0  # the decisions.md §11 incident check


def test_manifest_lists_every_written_file(tmp_path):
    m = build(tmp_path)
    assert m["packs"], "at least one pack"
    for pack in m["packs"]:
        for files in pack["takes"].values():
            for f in files:
                assert (tmp_path / f).exists(), f
    for files in m["interface"].values():
        for f in files:
            assert (tmp_path / f).exists(), f
    assert (tmp_path / "manifest.json").exists()
