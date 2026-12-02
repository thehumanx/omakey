"""Pack recipes for build_sounds.py.

Each entry in PACKS maps a pack id to a function (rng) -> {event: [takes]}. A recorded pack returns
None while its source files (sounds/src/<pack>/, see sounds/SOURCES.md) aren't present, and the
builder skips it. INTERFACE is the shared, quiet family for panels, pages, toggles and cursor.

Every take is drawn from the seeded rng, so builds reproduce, but takes within an event differ:
real keys never sound twice the same.
"""
from __future__ import annotations

import numpy as np

from build_sounds import SR, delay, env_exp, fade_tail, mix, mode, noise_burst, t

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
    }


# ---- Raindrop ----------------------------------------------------------------------------------

def _drop(rng: np.random.Generator, f0: float, decay_ms: float = 28, ms: float = 110) -> np.ndarray:
    """A droplet on glass: a tiny bright tick, then a resonant ping whose pitch falls."""
    f0 *= rng.uniform(0.92, 1.08)
    tick = noise_burst(rng, ms, 1.5, 2500, 9000) * 0.35
    ping = _chirp(f0, f0 * 0.72, ms, decay_ms, curve=0.6)
    return fade_tail(mix(tick, ping), 10)


def raindrop(rng: np.random.Generator) -> Events:
    def heavy() -> np.ndarray:
        return fade_tail(mix(_drop(rng, 950, 55, 180), mode(170, 30, 180, 0.5)), 15)

    return {
        "letter": [_drop(rng, rng.uniform(1900, 2600)) for _ in range(5)],
        "space": [heavy() for _ in range(3)],
        "enter": [fade_tail(mix(heavy(), delay(_drop(rng, 2200), 70)), 15) for _ in range(2)],
        "backspace": [_drop(rng, 1300, 20, 90) for _ in range(3)],
        "modifier": [_drop(rng, 3100, 14, 70) for _ in range(3)],
        "swipe": [fade_tail(mix(*[delay(_drop(rng, f, 20, 90), 30 * k) for k, f in enumerate((2600, 2200, 1900))]), 10) for _ in range(2)],
        "swipe_delete": [fade_tail(mix(*[delay(_drop(rng, f, 18, 80), 22 * k) for k, f in enumerate((2400, 2000, 1700, 1400, 1200))]), 10) for _ in range(2)],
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
    }


# ---- Retro -------------------------------------------------------------------------------------

def retro(rng: np.random.Generator) -> Events:
    def blip(f: float, ms: float = 45, decay: float = 18) -> np.ndarray:
        return fade_tail(_square(f * _cents(rng, 10), ms, decay, duty=rng.choice([0.125, 0.25, 0.5])), 5)

    def chirp3(notes: tuple[float, ...]) -> np.ndarray:
        return fade_tail(mix(*[delay(_square(f, 55, 30, 0.25), 45 * k) for k, f in enumerate(notes)]), 8)

    return {
        "letter": [blip(1046.5) for _ in range(5)],
        "space": [blip(523.25, 60, 26) for _ in range(3)],
        "enter": [chirp3((523.25, 659.25, 783.99)) for _ in range(2)],
        "backspace": [fade_tail(_slide_square(784, 523, 60, 30), 5) for _ in range(3)],
        "modifier": [blip(1568, 30, 10) for _ in range(3)],
        "swipe": [fade_tail(_slide_square(600, 1400, 70, 40), 5) for _ in range(2)],
        "swipe_delete": [fade_tail(mix(_slide_square(1400, 300, 140, 80), noise_burst(rng, 140, 40, 500, 4000) * 0.15), 8) for _ in range(2)],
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


from sounds import boards  # noqa: E402

# Shelf order (SoundPacks.all in core). The keyboards are synthesized too: the developer chose
# generation over recordings (2026-12-02), see sounds/boards.py.
PACKS = {
    "thock": boards.thock,
    "creamy": boards.creamy,
    "clack": boards.clack,
    "clicky": boards.clicky,
    "typewriter": boards.typewriter,
    "kalimba": kalimba,
    "raindrop": raindrop,
    "bubble": bubble,
    "retro": retro,
    "pencil": boards.pencil,
}
INTERFACE = interface
