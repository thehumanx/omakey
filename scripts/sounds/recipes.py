"""Pack recipes for build_sounds.py.

Each entry in PACKS maps a pack id to a function (rng) -> {event: [takes]}. A recorded pack returns
None while its source files (sounds/src/<pack>/, see sounds/SOURCES.md) aren't present, and the
builder skips it. INTERFACE is the shared, quiet family for panels, pages, toggles and cursor.

The Keyboards packs are omakey's original clicks (sounds/src/legacy/), re-cut rather than
synthesized: the developer rejected the synthesized boards on 2026-12-02 ("nothing sounds like
I am typing on a keyboard") and asked for the old ones back, improved.

Every take is drawn from the seeded rng, so builds reproduce, but takes within an event differ:
real keys never sound twice the same.
"""
from __future__ import annotations

import numpy as np

from pathlib import Path

from build_sounds import SR, decode, delay, env_exp, fade_tail, mix, mode, noise_burst, t

Events = dict[str, list[np.ndarray]]

# C major pentatonic, two octaves from C5. Kalimba letter take i is note i, so any key mash stays
# in tune; the app maps a key's column/row to the take (TakePicker.kalimba).
PENTATONIC_HZ = [523.25 * 2 ** (s / 12) for s in (0, 2, 4, 7, 9, 12, 14, 16, 19, 21)]


def _cents(rng: np.random.Generator, spread: float) -> float:
    return 2 ** (rng.uniform(-spread, spread) / 1200)


def _chirp(f0: float, f1: float, ms: float, decay_ms: float, amp: float = 1.0, curve: float = 1.0) -> np.ndarray:
    """A sine gliding from f0 to f1 (curve > 1 glides late), with an exponential decay."""
    tt = t(ms)
    frac = (tt / tt[-1]) ** curve if len(tt) > 1 else tt
    freq = f0 + (f1 - f0) * frac
    phase = 2 * np.pi * np.cumsum(freq) / SR
    return (amp * np.sin(phase) * env_exp(ms, decay_ms)).astype(np.float32)


def _square(f: float, ms: float, decay_ms: float, duty: float = 0.5, top_hz: float = 7000) -> np.ndarray:
    """Band-limited pulse wave (additive), so the 8-bit blip isn't harsh on phone speakers."""
    tt = t(ms)
    x = np.zeros(len(tt))
    k = 1
    while k * f < top_hz:
        x += (2 / (k * np.pi)) * np.sin(np.pi * k * duty) * np.cos(2 * np.pi * k * f * tt)
        k += 1
    return (x * env_exp(ms, decay_ms, attack_ms=1.0)).astype(np.float32)


def _slide_square(f0: float, f1: float, ms: float, decay_ms: float) -> np.ndarray:
    tt = t(ms)
    freq = np.linspace(f0, f1, len(tt))
    phase = 2 * np.pi * np.cumsum(freq) / SR
    x = np.zeros(len(tt))
    for k in (1, 3, 5, 7):
        x += np.sin(k * phase) / k
    return (x * env_exp(ms, decay_ms, attack_ms=1.0)).astype(np.float32)


# ---- Kalimba -----------------------------------------------------------------------------------

def _tine(rng: np.random.Generator, f: float, decay_ms: float = 320, ms: float = 380) -> np.ndarray:
    """A plucked metal tine: strong fundamental, a fast-dying inharmonic partial near 5.9x
    (what makes a kalimba not a sine), and a soft thumb noise at the attack."""
    f = f * _cents(rng, 3)
    body = mode(f, decay_ms * rng.uniform(0.9, 1.1), ms, 1.0)
    bell = mode(f * 5.93, 35, ms, 0.22)
    octave = mode(f * 2.0, decay_ms / 3, ms, 0.12)
    thumb = noise_burst(rng, ms, 6, 300, 2500) * 0.08
    return fade_tail(mix(body, bell, octave, thumb), 20)


def kalimba(rng: np.random.Generator) -> Events:
    c4, e5, g4, g5 = 261.63, 659.25, 392.0, 783.99
    return {
        "letter": [_tine(rng, f) for f in PENTATONIC_HZ],
        "space": [_tine(rng, c4, 340) for _ in range(3)],
        "enter": [fade_tail(mix(_tine(rng, PENTATONIC_HZ[0], 300, 380), delay(_tine(rng, g5, 280, 350), 25)), 20) for _ in range(2)],
        "backspace": [_tine(rng, e5, 110, 200) for _ in range(3)],
        "modifier": [_tine(rng, g4, 90, 160) for _ in range(3)],
        "swipe": [fade_tail(mix(*[delay(_tine(rng, PENTATONIC_HZ[i], 150, 250), 22 * k) for k, i in enumerate((0, 2, 4))]), 20) for _ in range(2)],
        "swipe_delete": [fade_tail(mix(*[delay(_tine(rng, PENTATONIC_HZ[i], 150, 250), 22 * k) for k, i in enumerate((4, 2, 0))]), 20) for _ in range(2)],
        # The interface in tines: open climbs a fifth, close falls back.
        "panel_open": [fade_tail(mix(_tine(rng, 523.25, 120, 200), delay(_tine(rng, 783.99, 150, 250), 45)), 20) for _ in range(2)],
        "panel_close": [fade_tail(mix(_tine(rng, 783.99, 120, 200), delay(_tine(rng, 523.25, 150, 250), 45)), 20) for _ in range(2)],
        "toggle_on": [_tine(rng, 1318.5, 100, 160) for _ in range(2)],
        "toggle_off": [_tine(rng, 523.25, 100, 160) for _ in range(2)],
        "action": [_tine(rng, 783.99, 80, 140) for _ in range(3)],
        "page_swipe": [_tine(rng, 880.0, 60, 120) for _ in range(3)],
        "cursor_step": [_tine(rng, 2093.0, 25, 50) for _ in range(3)],
        "variant_pick": [_tine(rng, 1174.7, 50, 100) for _ in range(3)],
    }


# ---- Bubble ------------------------------------------------------------------------------------

def _pop(rng: np.random.Generator, f0: float, rise: float = 1.8, ms: float = 70, decay_ms: float = 16) -> np.ndarray:
    """A bubble pop: a sine whose pitch rises as it shrinks, gone in well under 80 ms."""
    f0 *= rng.uniform(0.9, 1.1)
    return fade_tail(_chirp(f0, f0 * rise, ms, decay_ms, curve=0.5), 8)


def bubble(rng: np.random.Generator) -> Events:
    return {
        "letter": [_pop(rng, rng.uniform(420, 700)) for _ in range(5)],
        "space": [_pop(rng, 240, 1.6, 75, 26) for _ in range(3)],
        "enter": [fade_tail(mix(_pop(rng, 300, 1.6, 75, 22), delay(_pop(rng, 600), 60)), 8) for _ in range(2)],
        "backspace": [_pop(rng, 700, 0.6, 60, 14) for _ in range(3)],
        "modifier": [_pop(rng, 950, 1.5, 45, 10) for _ in range(3)],
        "swipe": [fade_tail(mix(*[delay(_pop(rng, f, 1.7, 60, 12), 28 * k) for k, f in enumerate((450, 600, 800))]), 8) for _ in range(2)],
        "swipe_delete": [fade_tail(mix(*[delay(_pop(rng, f, 0.7, 60, 12), 24 * k) for k, f in enumerate((800, 650, 520, 420))]), 8) for _ in range(2)],
        # The interface in pops: open rises, close falls.
        "panel_open": [fade_tail(mix(_pop(rng, 400, 1.5), delay(_pop(rng, 700, 1.6), 45)), 8) for _ in range(2)],
        "panel_close": [fade_tail(mix(_pop(rng, 700, 1.5), delay(_pop(rng, 400, 1.4), 45)), 8) for _ in range(2)],
        "toggle_on": [_pop(rng, 900) for _ in range(2)],
        "toggle_off": [_pop(rng, 450) for _ in range(2)],
        "action": [_pop(rng, 600, 1.6, 60, 12) for _ in range(3)],
        "page_swipe": [_pop(rng, 350, 1.4, 60, 14) for _ in range(3)],
        "cursor_step": [_pop(rng, 1200, 1.3, 30, 6) for _ in range(3)],
        "variant_pick": [_pop(rng, 800, 1.5, 45, 10) for _ in range(3)],
    }


# ---- Interface family --------------------------------------------------------------------------

def _soft_pluck(rng: np.random.Generator, f: float, decay_ms: float = 40, ms: float = 120) -> np.ndarray:
    """A rounded glass/wood pluck: no noise, so it never reads as a keystroke."""
    f *= _cents(rng, 4)
    return mix(mode(f, decay_ms, ms, 1.0), mode(f * 2.01, decay_ms / 2.5, ms, 0.18))


def interface(rng: np.random.Generator) -> Events:
    def pair(f1: float, f2: float) -> np.ndarray:
        return fade_tail(mix(_soft_pluck(rng, f1, 30, 160), delay(_soft_pluck(rng, f2, 45, 115), 45)), 15)

    return {
        "panel_open": [pair(660, 990) for _ in range(2)],
        "panel_close": [pair(990, 660) for _ in range(2)],
        "page_swipe": [fade_tail(mix(noise_burst(rng, 50, 2.5, 300, 2000) * 0.5, mode(420 * _cents(rng, 20), 12, 50, 0.8)), 6) for _ in range(3)],
        "toggle_on": [fade_tail(_soft_pluck(rng, 1180, 45, 130), 12) for _ in range(2)],
        "toggle_off": [fade_tail(_soft_pluck(rng, 780, 45, 130), 12) for _ in range(2)],
        "action": [fade_tail(mix(_soft_pluck(rng, 900, 22, 80), noise_burst(rng, 80, 1.5, 1500, 6000) * 0.2), 8) for _ in range(3)],
        "cursor_step": [fade_tail(mix(noise_burst(rng, 25, 1.2, 3000, 9000) * 0.6, mode(2500 * _cents(rng, 30), 5, 25, 0.5)), 4) for _ in range(3)],
        "variant_pick": [fade_tail(_soft_pluck(rng, 1400, 20, 70), 8) for _ in range(3)],
    }


# ---- The original clicks, improved -------------------------------------------------------------

LEGACY_DIR = Path(__file__).resolve().parents[2] / "sounds" / "src" / "legacy"


def _resample(x: np.ndarray, rate: float) -> np.ndarray:
    """Plays [x] at [rate] (< 1 = lower and a little longer), like a tape slowed down: the
    natural way a bigger key or another switch of the same model sounds different."""
    pos = np.arange(0, len(x) - 1, rate)
    return np.interp(pos, np.arange(len(x)), x).astype(np.float32)


def _clean(x: np.ndarray) -> np.ndarray:
    """What the original cut got wrong. Starts 1 ms before the click (the old clips had up to
    26 ms of dead air, felt as lag), and fades out where the click has died away instead of
    running on into hiss."""
    a = np.abs(x)
    onset = int(np.argmax(a > 0.1 * a.max()))
    x = x[max(0, onset - int(0.001 * SR)):]
    env = np.convolve(np.abs(x), np.ones(int(0.004 * SR)) / int(0.004 * SR), mode="same")
    peak_at = int(np.argmax(env))
    # -48 dB: keep the whole natural decay (the body is the sound), drop only the hiss after it.
    below = np.nonzero(env[peak_at:] < env.max() * 10 ** (-48 / 20))[0]
    end = peak_at + (int(below[0]) if len(below) else len(x) - peak_at)
    fade = int(0.025 * SR)
    x = x[: min(len(x), end + fade)].copy()
    n = min(fade, len(x))
    x[-n:] *= np.exp(-np.linspace(0, 6, n)).astype(np.float32)  # about -52 dB at the very end
    return x


def _soften(x: np.ndarray, taps: int = 6) -> np.ndarray:
    """Takes the edge off a click (a short moving average: a gentle low-pass), for the quieter,
    rounder interface taps."""
    return np.convolve(x, np.ones(taps) / taps, mode="same").astype(np.float32)


def _shorten(x: np.ndarray, ms: float) -> np.ndarray:
    """Just the attack of a click, faded: a tick."""
    return fade_tail(x[: int(SR * ms / 1000)].copy(), min(8.0, ms / 3))


def legacy(name: str):
    def recipe(rng: np.random.Generator) -> Events | None:
        src = LEGACY_DIR / f"{name}.ogg"
        if not src.exists():
            return None
        click = _clean(decode(src))
        swoosh = _clean(decode(LEGACY_DIR / "swipe_swoosh.ogg"))

        def at(rate: float) -> np.ndarray:
            return _clean(_resample(click, rate * float(rng.uniform(0.995, 1.005))))

        def pair(first: float, second: float) -> np.ndarray:
            return mix(at(first), delay(at(second) * 0.85, 45))

        return {
            # One real click, five slightly different strikes of it.
            "letter": [at(r) for r in (1.0, 0.985, 1.015, 0.975, 1.025)],
            # Wider keys: the same click, a little lower and fuller.
            "space": [at(0.86), at(0.875), at(0.85)],
            "enter": [at(0.9), at(0.89), at(0.91)],
            "backspace": [at(0.94), at(0.93), at(0.95)],
            "modifier": [at(1.04), at(1.05), at(1.03)],
            "swipe": [at(0.98), at(1.02)],
            "swipe_delete": [swoosh, _clean(_resample(swoosh, 1.03))],
            # The interface, made from the same click so it belongs to the sound you chose:
            # open is a low-then-high double click, close the reverse; a toggle clicks higher
            # turning on than off; tools and pages are a softer click; a cursor step a tick.
            "panel_open": [pair(0.9, 1.15) for _ in range(2)],
            "panel_close": [pair(1.15, 0.9) for _ in range(2)],
            "toggle_on": [at(1.15) for _ in range(2)],
            "toggle_off": [at(0.88) for _ in range(2)],
            "action": [_soften(at(1.02)) for _ in range(3)],
            "page_swipe": [_soften(at(0.95)) for _ in range(3)],
            "cursor_step": [_shorten(at(1.2), 25) for _ in range(3)],
            "variant_pick": [_shorten(at(1.1), 60) for _ in range(3)],
        }

    return recipe


# ---- Pencil ------------------------------------------------------------------------------------

def _scratch(rng: np.random.Generator, ms: float, lo: float, hi: float, grain_ms: float = 2.0) -> np.ndarray:
    """Graphite over paper fibres: band-limited noise roughened in tiny grains, swelling and fading
    like a stroke."""
    n = len(t(ms))
    x = noise_burst(rng, ms, ms * 10, lo, hi)
    g = max(1, int(SR * grain_ms / 1000))
    grains = np.repeat(rng.uniform(0.4, 1.0, n // g + 1), g)[:n]
    return (x * grains * np.sin(np.linspace(0, np.pi, n)) ** 0.7).astype(np.float32)


def pencil(rng: np.random.Generator) -> Events:
    def tap(f: float = 2500) -> np.ndarray:
        return mode(f * float(rng.uniform(0.95, 1.05)), 3, 30, 0.4)

    def mark(ms: float) -> np.ndarray:
        return fade_tail(mix(tap(), _scratch(rng, ms * float(rng.uniform(0.85, 1.15)), 1500, 7000)), 10)

    return {
        "letter": [mark(70) for _ in range(5)],
        "space": [mark(120) for _ in range(3)],
        "enter": [fade_tail(mix(mark(90), delay(mark(110), 120)), 10) for _ in range(2)],
        "backspace": [fade_tail(_scratch(rng, 120, 600, 3000, 4.0), 10) for _ in range(3)],
        "modifier": [fade_tail(tap(), 5) for _ in range(3)],
        "swipe": [mark(150) for _ in range(2)],
        "swipe_delete": [fade_tail(_scratch(rng, 180, 600, 3000, 4.0), 10) for _ in range(2)],
        # The interface as pencil taps: open taps low then high, close the reverse.
        "panel_open": [mix(tap(1800), delay(tap(3000), 45)) for _ in range(2)],
        "panel_close": [mix(tap(3000), delay(tap(1800), 45)) for _ in range(2)],
        "toggle_on": [tap(3200) for _ in range(2)],
        "toggle_off": [tap(1800) for _ in range(2)],
        "action": [tap(2500) for _ in range(3)],
        "page_swipe": [fade_tail(_scratch(rng, 60, 1500, 7000), 8) for _ in range(3)],
        "cursor_step": [fade_tail(tap(3500)[: int(0.02 * SR)].copy(), 5) for _ in range(3)],
        "variant_pick": [tap(2800) for _ in range(3)],
    }


# Shelf order (SoundPacks.all in core).
PACKS = {
    "click_deep": legacy("click_deep"),
    "click_crisp": legacy("click_crisp"),
    "click_soft": legacy("click_soft"),
    "click_classic": legacy("key_click"),
    "kalimba": kalimba,
    "bubble": bubble,
    "pencil": pencil,
}
INTERFACE = interface
