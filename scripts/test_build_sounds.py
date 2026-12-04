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


# ---- Task 3: the shipped packs -----------------------------------------------------------------

from build_sounds import decode  # noqa: E402

TYPING = ["letter", "space", "enter", "backspace", "modifier", "swipe", "swipe_delete"]
INTERFACE = ["panel_open", "panel_close", "page_swipe", "toggle_on", "toggle_off", "action", "cursor_step", "variant_pick"]
SYNTH_PACKS = {"kalimba", "bubble", "pencil"}
# C major pentatonic, two octaves from C5.
PENTATONIC_HZ = [523.25 * 2 ** (s / 12) for s in (0, 2, 4, 7, 9, 12, 14, 16, 19, 21)]


@pytest.fixture(scope="module")
def built(tmp_path_factory):
    out = tmp_path_factory.mktemp("sounds")
    m = build(out)
    m["_dir"] = out
    return m


def _audio(built, rel):
    return decode(built["_dir"] / rel)


def _pack(built, pid):
    return next(p for p in built["packs"] if p["id"] == pid)


def _dominant_hz(x):
    spec = np.abs(np.fft.rfft(x * np.hanning(len(x))))
    f = np.fft.rfftfreq(len(x), 1 / 44100)
    spec[f < 80] = 0
    return f[int(np.argmax(spec))]


def _centroid(x):
    spec = np.abs(np.fft.rfft(x))
    f = np.fft.rfftfreq(len(x), 1 / 44100)
    return float((spec * f).sum() / (spec.sum() or 1))


def test_synth_packs_are_built(built):
    assert SYNTH_PACKS <= {p["id"] for p in built["packs"]}


def test_every_pack_covers_typing_events(built):
    for pack in built["packs"]:
        for e in TYPING:
            assert pack["takes"].get(e), f"{pack['id']} lacks {e}"


def test_interface_family_is_complete(built):
    for e in INTERFACE:
        assert built["interface"].get(e), f"interface lacks {e}"


def test_letters_have_four_to_six_takes_except_kalimba(built):
    for pack in built["packs"]:
        n = len(pack["takes"]["letter"])
        if pack["id"] == "kalimba":
            assert n == 10
        else:
            assert 4 <= n <= 6, f"{pack['id']}: {n}"


def test_interface_quieter_than_typing(built):
    letter = measured_lufs(_audio(built, built["packs"][0]["takes"]["letter"][0]))
    for e in INTERFACE:
        lvl = measured_lufs(_audio(built, built["interface"][e][0]))
        assert lvl <= letter - 5.5, f"{e}: {lvl:.1f} vs letter {letter:.1f}"


def test_kalimba_pitches_are_pentatonic(built):
    for i, rel in enumerate(_pack(built, "kalimba")["takes"]["letter"]):
        hz = _dominant_hz(_audio(built, rel)[: 44100 // 5])
        cents = 1200 * np.log2(hz / PENTATONIC_HZ[i])
        assert abs(cents) < 15, f"take {i}: {hz:.1f} Hz is {cents:.0f} cents off"


def test_panel_open_rises_and_close_falls(built):
    # Pitch of the first note (0-40 ms) against the second (60-120 ms). A spectral centroid over
    # halves measured the codec's noise floor in the quiet tail instead.
    def notes(rel):
        x = _audio(built, rel)
        return _dominant_hz(x[: int(0.04 * 44100)]), _dominant_hz(x[int(0.06 * 44100): int(0.12 * 44100)])
    a, b = notes(built["interface"]["panel_open"][0])
    assert b > a, (a, b)
    a, b = notes(built["interface"]["panel_close"][0])
    assert b < a, (a, b)


def test_toggle_on_is_higher_than_off(built):
    on = _dominant_hz(_audio(built, built["interface"]["toggle_on"][0]))
    off = _dominant_hz(_audio(built, built["interface"]["toggle_off"][0]))
    assert on > off


def test_takes_differ_from_each_other(built):
    for pack in built["packs"]:
        xs = [_audio(built, r) for r in pack["takes"]["letter"]]
        n = min(len(x) for x in xs)
        assert not np.allclose(xs[0][:n], xs[1][:n], atol=1e-3), pack["id"]


def test_total_asset_size_under_budget(built):
    size = sum(p.stat().st_size for p in built["_dir"].rglob("*") if p.is_file())
    assert size <= 2_500_000, size


# ---- The original clicks, re-cut (developer, 2026-12-02: synthesized boards rejected) ----------

LEGACY = ["click_deep", "click_crisp", "click_soft", "click_classic"]


def _mean_centroid(built, pid, event="letter"):
    return float(np.mean([_centroid(_audio(built, r)) for r in _pack(built, pid)["takes"][event]]))


def test_original_clicks_are_back(built):
    ids = [p["id"] for p in built["packs"]]
    assert ids == LEGACY + ["kalimba", "bubble", "pencil"], ids


def test_clicks_start_on_the_touch(built):
    # The old clips had up to 26 ms of dead air before the click: felt as lag.
    for pid in LEGACY:
        for files in _pack(built, pid)["takes"].values():
            for r in files:
                x = np.abs(_audio(built, r))
                onset_ms = np.argmax(x > 0.1 * x.max()) / 44.1
                assert onset_ms <= 3.0, (r, onset_ms)


def test_clicks_fade_out_instead_of_cutting_off(built):
    # The old clips ended on audible hiss (-23 to -38 dB) instead of silence.
    for pid in LEGACY:
        for r in _pack(built, pid)["takes"]["letter"]:
            tail = _audio(built, r)[-int(0.005 * 44100):]
            assert 20 * np.log10(np.sqrt(np.mean(tail ** 2)) + 1e-9) <= -50, r


def test_big_keys_sound_lower_than_letters(built):
    for pid in LEGACY:
        assert _mean_centroid(built, pid, "space") < _mean_centroid(built, pid, "letter"), pid


def test_no_pack_has_a_release_yet(built):
    for pack in built["packs"]:
        assert "release" not in pack["takes"], pack["id"]


def test_pencil_is_nearly_silent(built):
    pencil = measured_lufs(_audio(built, _pack(built, "pencil")["takes"]["letter"][0]))
    deep = measured_lufs(_audio(built, _pack(built, "click_deep")["takes"]["letter"][0]))
    assert pencil <= deep - 8, (pencil, deep)


# ---- Each sound voices the interface in its own style (developer, 2026-12-03) -----------------

def _part_centroid(built, rel, a_ms, b_ms):
    x = _audio(built, rel)
    return _centroid(x[int(a_ms * 44.1): int(b_ms * 44.1)])


def test_every_pack_voices_the_interface_itself(built):
    for pack in built["packs"]:
        for e in INTERFACE:
            assert pack["takes"].get(e), f"{pack['id']} has no own {e}"


def test_interface_sounds_differ_between_packs(built):
    for e in INTERFACE:
        firsts = {}
        for pack in built["packs"]:
            x = _audio(built, pack["takes"][e][0])
            firsts[pack["id"]] = x
        ids = list(firsts)
        for i in range(len(ids)):
            for j in range(i + 1, len(ids)):
                a, b = firsts[ids[i]], firsts[ids[j]]
                n = min(len(a), len(b))
                assert not np.allclose(a[:n], b[:n], atol=1e-3), (e, ids[i], ids[j])


def _part_pitch(built, rel, a_ms, b_ms):
    x = _audio(built, rel)
    return _dominant_hz(x[int(a_ms * 44.1): int(b_ms * 44.1)])


def test_panel_open_rises_and_close_falls_in_every_pack(built):
    for pack in built["packs"]:
        # Kalimba is tonal: compare its notes' pitch. A tine's bright attack partial makes
        # brightness the wrong measure there; for clicks, pops and taps brightness is the pitch.
        part = _part_pitch if pack["id"] == "kalimba" else _part_centroid
        o = pack["takes"]["panel_open"][0]
        c = pack["takes"]["panel_close"][0]
        assert part(built, o, 45, 85) > part(built, o, 0, 40), (pack["id"], "open")
        assert part(built, c, 45, 85) < part(built, c, 0, 40), (pack["id"], "close")


def test_toggle_on_is_brighter_than_off_in_every_pack(built):
    for pack in built["packs"]:
        on = _centroid(_audio(built, pack["takes"]["toggle_on"][0]))
        off = _centroid(_audio(built, pack["takes"]["toggle_off"][0]))
        assert on > off, (pack["id"], on, off)


def test_interface_is_quieter_than_typing_in_every_pack(built):
    for pack in built["packs"]:
        letter = measured_lufs(_audio(built, pack["takes"]["letter"][0]))
        for e in INTERFACE:
            lvl = measured_lufs(_audio(built, pack["takes"][e][0]))
            assert lvl <= letter - 4.5, (pack["id"], e, lvl, letter)
