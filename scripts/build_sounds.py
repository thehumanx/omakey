# /// script
# requires-python = ">=3.11"
# dependencies = ["numpy"]
# ///
"""Builds omakey's key-sound packs.

Run:  uv run scripts/build_sounds.py            (writes app/src/main/assets/sounds/)
Test: uv run --with numpy --with pytest pytest scripts/test_build_sounds.py -v

Every pack is a set of short mono takes per feedback event (letter, space, enter, panel_open, …)
plus `manifest.json`, which the app reads (`SoundManifest`). Recipes live in `sounds/recipes.py`:
each one either synthesises its takes or cuts them from a licensed recording in `sounds/src/`
(see `sounds/SOURCES.md`).

**Levels live here, not in the app.** Every take is normalised to the letter target plus its
event's offset (`EVENT_OFFSET_DB`), so a pack switch never jumps in loudness and an interface sound
is always quieter than typing. The app only applies the user's volume and the held-key step-down.

**Loudness** is the RMS of the loudest 50 ms window, in dBFS. True LUFS integrates over seconds
and is meaningless for a 100 ms one-shot; the loudest-window RMS is what the ear compares between
two clicks.

**Every output is verified** (`verify`) and refuses digital silence, clipping and overlong takes.
The 1.1.1 "silent sounds" bug (decisions.md §11) was a pipeline that wrote silence and still
"played"; this script fails loudly instead. Encoding is a separate ffmpeg pass on an already-cut
WAV, for the same reason.
"""
from __future__ import annotations

import json
import re
import shutil
import subprocess
import sys
import tempfile
import wave
import zlib
from pathlib import Path

import numpy as np

SR = 44100
LETTER_TARGET_DB = -22.0
PEAK_CEILING_DB = -1.0

# Loudness of each event relative to the pack's letter sound, in dB.
EVENT_OFFSET_DB: dict[str, float] = {
    "letter": 0.0, "space": 1.5, "enter": 1.5, "backspace": 0.0, "modifier": -3.0, "release": -8.0,
    "swipe": 2.0, "swipe_delete": 0.0,
    "cursor_step": -12.0, "variant_pick": -8.0, "page_swipe": -9.0,
    "panel_open": -6.0, "panel_close": -6.0, "toggle_on": -6.0, "toggle_off": -6.0, "action": -6.0,
}

# A whole pack's level against the others. Pencil is "nearly silent" by design (approved shelf
# copy); everything else sits at the same loudness so switching packs never jumps.
PACK_OFFSET_DB: dict[str, float] = {"pencil": -10.0}

ROOT = Path(__file__).resolve().parent.parent
DEFAULT_OUT = ROOT / "app" / "src" / "main" / "assets" / "sounds"


# ---- measurement -------------------------------------------------------------------------------

def _db(v: float) -> float:
    return -200.0 if v <= 0 else 20.0 * float(np.log10(v))


def measured_lufs(x: np.ndarray) -> float:
    """Loudest-50 ms-window RMS in dBFS (see module doc for why not true LUFS)."""
    win = max(1, int(0.05 * SR))
    if len(x) <= win:
        return _db(float(np.sqrt(np.mean(np.square(x, dtype=np.float64)))))
    sq = np.square(x.astype(np.float64))
    csum = np.concatenate([[0.0], np.cumsum(sq)])
    means = (csum[win:] - csum[:-win]) / win
    return _db(float(np.sqrt(means.max())))


def peak_db(x: np.ndarray) -> float:
    return _db(float(np.max(np.abs(x))) if len(x) else 0.0)


def normalise(x: np.ndarray, target_lufs: float) -> np.ndarray:
    """Scales to the target loudness, then down again if that would push the peak past the
    ceiling (a click's transient is far above its RMS)."""
    y = x * (10 ** ((target_lufs - measured_lufs(x)) / 20))
    over = peak_db(y) - PEAK_CEILING_DB
    if over > 0:
        y = y * (10 ** (-(over + 0.1) / 20))
    return y.astype(np.float32)


def verify(x: np.ndarray, *, min_rms_db: float = -60.0, max_peak_db: float = PEAK_CEILING_DB, max_ms: int = 400) -> None:
    if len(x) == 0 or measured_lufs(x) < min_rms_db:
        raise ValueError(f"silent: loudest window {measured_lufs(x):.1f} dB < {min_rms_db} dB")
    if peak_db(x) > max_peak_db + 0.01:
        raise ValueError(f"peak {peak_db(x):.2f} dB above {max_peak_db} dB")
    ms = len(x) * 1000 / SR
    if ms > max_ms:
        raise ValueError(f"too long: {ms:.0f} ms > {max_ms} ms")


# ---- encode ------------------------------------------------------------------------------------

def _write_wav(x: np.ndarray, path: Path) -> None:
    pcm = (np.clip(x, -1, 1) * 32767).astype("<i2")
    with wave.open(str(path), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes(pcm.tobytes())


def encode_ogg(x: np.ndarray, path: Path) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        wav = Path(tmp) / "take.wav"
        _write_wav(x, wav)
        subprocess.run(
            ["ffmpeg", "-v", "error", "-y", "-i", str(wav), "-c:a", "libvorbis", "-q:a", "3",
             "-ac", "1", "-ar", str(SR), str(path)],
            check=True,
        )


def ffmpeg_mean_volume_db(path: Path) -> float:
    out = subprocess.run(
        ["ffmpeg", "-hide_banner", "-i", str(path), "-af", "volumedetect", "-f", "null", "-"],
        capture_output=True, text=True, check=True,
    ).stderr
    m = re.search(r"mean_volume:\s*(-?[\d.]+) dB", out)
    if not m:
        raise ValueError(f"no mean_volume for {path}")
    return float(m.group(1))


def decode(path: Path) -> np.ndarray:
    """Any file ffmpeg reads -> mono float32 at SR."""
    raw = subprocess.run(
        ["ffmpeg", "-v", "error", "-i", str(path), "-ac", "1", "-ar", str(SR), "-f", "f32le", "-"],
        capture_output=True, check=True,
    ).stdout
    return np.frombuffer(raw, dtype="<f4").copy()


# ---- synthesis building blocks (recipes compose these) -----------------------------------------

def t(ms: float) -> np.ndarray:
    return np.arange(int(SR * ms / 1000)) / SR


def env_exp(ms: float, decay_ms: float, attack_ms: float = 0.5) -> np.ndarray:
    tt = t(ms)
    a = np.clip(tt / (attack_ms / 1000), 0, 1)
    return (a * np.exp(-tt / (decay_ms / 1000))).astype(np.float32)


def fade_tail(x: np.ndarray, ms: float = 8.0) -> np.ndarray:
    n = min(len(x), int(SR * ms / 1000))
    y = x.copy()
    if n:
        y[-n:] *= np.linspace(1, 0, n, dtype=np.float32)
    return y


def mode(freq: float, decay_ms: float, ms: float, amp: float = 1.0, phase: float = 0.0) -> np.ndarray:
    """One damped resonance: the building block of a struck object."""
    return (amp * np.sin(2 * np.pi * freq * t(ms) + phase) * env_exp(ms, decay_ms)).astype(np.float32)


def noise_burst(rng: np.random.Generator, ms: float, decay_ms: float, lo: float, hi: float) -> np.ndarray:
    """Band-limited noise with an exponential decay: the 'tick' of contact."""
    n = len(t(ms))
    spec = np.fft.rfft(rng.standard_normal(n))
    f = np.fft.rfftfreq(n, 1 / SR)
    spec[(f < lo) | (f > hi)] = 0
    x = np.fft.irfft(spec, n)
    x /= (np.max(np.abs(x)) or 1)
    return (x * env_exp(ms, decay_ms, attack_ms=0.2)).astype(np.float32)


def mix(*parts: np.ndarray) -> np.ndarray:
    n = max(len(p) for p in parts)
    out = np.zeros(n, dtype=np.float32)
    for p in parts:
        out[: len(p)] += p
    return out


def delay(x: np.ndarray, ms: float) -> np.ndarray:
    return np.concatenate([np.zeros(int(SR * ms / 1000), dtype=np.float32), x])


def synth_click(rng: np.random.Generator | None = None) -> np.ndarray:
    rng = rng or np.random.default_rng(0)
    return fade_tail(mix(noise_burst(rng, 60, 4, 2000, 9000), mode(900, 12, 60, 0.6)))


def cut_takes(path: Path, max_ms: int = 220, min_gap_ms: int = 60, threshold_db: float = -30.0) -> list[np.ndarray]:
    """Cuts isolated keystrokes out of a recording: each onset where the 2 ms envelope rises above
    `threshold_db` relative to the file's peak starts a take of up to `max_ms`, ending early at the
    next onset. Takes start 2 ms before the onset so the transient isn't clipped."""
    x = decode(path)
    if not len(x):
        return []
    hop = int(0.002 * SR)
    frames = np.array([np.max(np.abs(x[i:i + hop])) for i in range(0, len(x) - hop, hop)])
    ref = frames.max() or 1.0
    above = 20 * np.log10(np.maximum(frames / ref, 1e-9)) > threshold_db
    onsets: list[int] = []
    for i in range(1, len(above)):
        if above[i] and not above[i - 1]:
            s = i * hop
            if not onsets or s - onsets[-1] > SR * min_gap_ms / 1000:
                onsets.append(s)
    takes = []
    for k, s in enumerate(onsets):
        start = max(0, s - hop)
        end = min(len(x), start + int(SR * max_ms / 1000))
        if k + 1 < len(onsets):
            end = min(end, onsets[k + 1] - hop)
        takes.append(fade_tail(x[start:end], 12))
    return takes


# ---- build -------------------------------------------------------------------------------------

def _seed(name: str) -> np.random.Generator:
    return np.random.default_rng(zlib.crc32(name.encode()))


def _write_family(out_dir: Path, folder: str, events: dict[str, list[np.ndarray]]) -> dict[str, list[str]]:
    pack_db = PACK_OFFSET_DB.get(folder, 0.0)
    takes: dict[str, list[str]] = {}
    for event, xs in events.items():
        if event not in EVENT_OFFSET_DB:
            raise ValueError(f"{folder}: unknown event {event!r}")
        if not xs:
            raise ValueError(f"{folder}/{event}: no takes")
        rel = []
        for i, x in enumerate(xs):
            y = normalise(fade_tail(np.asarray(x, dtype=np.float32)), LETTER_TARGET_DB + EVENT_OFFSET_DB[event] + pack_db)
            try:
                verify(y)
            except ValueError as e:
                raise ValueError(f"{folder}/{event}_{i}: {e}") from None
            name = f"{folder}/{event}_{i}.ogg"
            encode_ogg(y, out_dir / name)
            rel.append(name)
        takes[event] = rel
    return takes


def build(out_dir: Path = DEFAULT_OUT) -> dict:
    sys.path.insert(0, str(Path(__file__).resolve().parent))
    from sounds import recipes  # noqa: PLC0415  (recipes import this module's helpers)

    if out_dir.exists():
        shutil.rmtree(out_dir)
    out_dir.mkdir(parents=True)
    manifest: dict = {"version": 1, "packs": [], "interface": {}}
    for pack_id, recipe in recipes.PACKS.items():
        events = recipe(_seed(pack_id))
        if events is None:  # a recorded pack whose source files aren't present yet
            print(f"skip {pack_id}: sources missing", file=sys.stderr)
            continue
        manifest["packs"].append({"id": pack_id, "takes": _write_family(out_dir, pack_id, events)})
    manifest["interface"] = _write_family(out_dir, "interface", recipes.INTERFACE(_seed("interface")))
    (out_dir / "manifest.json").write_text(json.dumps(manifest, indent=1) + "\n")
    return manifest


if __name__ == "__main__":
    m = build(Path(sys.argv[1]) if len(sys.argv) > 1 else DEFAULT_OUT)
    size = sum(p.stat().st_size for p in (Path(sys.argv[1]) if len(sys.argv) > 1 else DEFAULT_OUT).rglob("*") if p.is_file())
    print(f"{len(m['packs'])} packs, {size / 1024:.0f} KB")
