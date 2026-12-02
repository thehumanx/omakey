"""Synthesized keyboards: Thock, Creamy, Clack, Clicky, Typewriter, and Pencil.

The developer chose generation over recordings (2026-12-02). Each board is modelled on what makes
a real keystroke sound the way it does, so its character comes from physical knobs rather than a
filter on one click:

- **Bottom-out impact.** The keycap stem hits the housing: a short band-limited noise burst.
  Thick PBT and a gasket mount give a soft, low, slower burst; thin ABS on an aluminium plate
  gives a hard, bright, fast one.
- **Body.** Case cavity, plate and keycap resonate as damped modes. Foam and a heavy case
  (Thock) give low modes that die fast. A hollow, stiff build (Clack) gives high modes.
- **Stabilisers.** Space, Enter, Backspace and Shift are wide keys on a wire. They bottom out
  lower, a little smeared across two contact points, and unlubed stabilisers (Clack) add a
  faint rattle.
- **Spring ping.** An unlubed spring adds a thin high ring (Clack).
- **Click jacket.** Clicky switches snap a few ms before bottom-out, and faintly again on the
  way up.
- **Release.** The key returning to the top housing: higher, shorter and much quieter.
- **Room.** A few early reflections, so a board sounds like an object on a desk, not a dry
  sample.

Every take jitters each knob a little. That's why no two strokes sound alike, before the app
adds its own pitch and level jitter on top.
"""
from __future__ import annotations

import numpy as np

from build_sounds import SR, delay, fade_tail, mix, mode, noise_burst, t

Events = dict[str, list[np.ndarray]]


# ---- signal helpers ----------------------------------------------------------------------------

def shape(x: np.ndarray, lp: float | None = None, hp: float | None = None, order: int = 2) -> np.ndarray:
    """Gentle Butterworth-shaped low/high-pass in the frequency domain (zero-padded, so a
    one-shot's tail never wraps into its attack)."""
    n = len(x)
    spec = np.fft.rfft(x, 2 * n)
    f = np.fft.rfftfreq(2 * n, 1 / SR)
    h = np.ones_like(f)
    if lp:
        h /= np.sqrt(1 + (f / lp) ** (2 * order))
    if hp:
        with np.errstate(divide="ignore"):
            h /= np.sqrt(1 + (hp / np.maximum(f, 1e-9)) ** (2 * order))
    return np.fft.irfft(spec * h, 2 * n)[:n].astype(np.float32)


def room(x: np.ndarray, amount: float, rng: np.random.Generator) -> np.ndarray:
    """A handful of early reflections off a desk and nearby walls, each a little darker."""
    if amount <= 0:
        return x
    taps = [(2.3, 0.30), (3.7, 0.22), (5.9, 0.17), (8.1, 0.12), (11.3, 0.08), (16.0, 0.05)]
    out = x.copy()
    dark = shape(x, lp=4000)
    pad = int(SR * 0.02)
    out = np.concatenate([out, np.zeros(pad, dtype=np.float32)])
    for ms, g in taps:
        d = int(SR * ms * rng.uniform(0.92, 1.08) / 1000)
        out[d: d + len(dark)] += dark * g * amount
    return out


def _j(rng: np.random.Generator, spread: float) -> float:
    return float(rng.uniform(1 - spread, 1 + spread))


# ---- one keystroke -----------------------------------------------------------------------------

def stroke(rng: np.random.Generator, p: dict, *, low: float = 1.0, release: bool = False, amp: float = 1.0) -> np.ndarray:
    """One bottom-out (or, with release=True, top-out) of a key built from board params [p].
    [low] < 1 lowers the body: a wider, stabilised key."""
    ms = p["ms"] * (0.7 if release else 1.0)
    up = 1.35 if release else 1.0
    lo, hi = p["imp"]
    impact = noise_burst(rng, ms, p["imp_decay"] * _j(rng, 0.2) * (0.8 if release else 1.0), lo * up, min(hi * up, 16000))
    impact *= p["imp_amp"] * (0.6 if release else 1.0) * _j(rng, 0.15)
    att = int(SR * p["attack"] / 1000)
    if att > 1:
        impact[:att] *= np.linspace(0, 1, att, dtype=np.float32) ** 1.5
    parts = [impact]
    for f, decay, a in p["modes"]:
        parts.append(mode(
            f * low * up * _j(rng, 0.03),
            decay * _j(rng, 0.15) * (0.7 if release else 1.0),
            ms,
            a * _j(rng, 0.2),
            phase=float(rng.uniform(0, 2 * np.pi)),
        ))
    if p.get("spring") and not release:
        f, decay, a = p["spring"]
        parts.append(mode(f * _j(rng, 0.04), decay, ms, a * _j(rng, 0.3)))
    x = mix(*parts)
    x = shape(x, lp=p["lp"] * (1.1 if release else 1.0), hp=p["hp"])
    return (room(x, p["room"], rng) * amp).astype(np.float32)


def stabilised(rng: np.random.Generator, p: dict, low: float) -> np.ndarray:
    """A wide key: the stem's bottom-out plus the wire's two ends landing a moment apart."""
    a = stroke(rng, p, low=low)
    b = stroke(rng, p, low=low * 1.08, amp=0.55)
    x = mix(a, delay(b, rng.uniform(1.5, 3.5)))
    if p.get("rattle"):
        tick = noise_burst(rng, 30, 0.7, 3000, 9000) * p["rattle"]
        x = mix(x, delay(tick, rng.uniform(9, 14)))
    return fade_tail(x, 15)


def brush(rng: np.random.Generator, p: dict, n: int, spacing_ms: float, falling: bool) -> np.ndarray:
    """A swipe: the finger skimming keycap edges, a few light ticks and a faint slide."""
    ticks = []
    for k in range(n):
        low = (1.1 - 0.25 * k / max(1, n - 1)) if falling else (0.9 + 0.2 * k / max(1, n - 1))
        ticks.append(delay(stroke(rng, p, low=low, release=True, amp=0.6), k * spacing_ms * _j(rng, 0.1)))
    slide = noise_burst(rng, spacing_ms * n + 30, spacing_ms * n / 2, 1000, 5000) * 0.08
    return fade_tail(mix(*ticks, slide), 12)


def board(rng: np.random.Generator, p: dict, click: dict | None = None) -> Events:
    def key(low: float = 1.0) -> np.ndarray:
        x = stroke(rng, p, low=low)
        if click:  # click jacket snaps first, bottom-out follows
            snap = mix(
                noise_burst(rng, 40, click["decay"], click["lo"], click["hi"]) * click["amp"],
                mode(click["f"] * _j(rng, 0.03), 2.5, 40, click["amp"] * 0.5),
            )
            x = mix(shape(snap, hp=1500), delay(x, rng.uniform(5.0, 7.0)))
        return fade_tail(x, 15)

    def release() -> np.ndarray:
        x = stroke(rng, p, release=True)
        if click:
            x = mix(x, noise_burst(rng, 30, 0.5, click["lo"], click["hi"]) * click["amp"] * 0.25)
        return fade_tail(x, 12)

    return {
        "letter": [key() for _ in range(6)],
        "space": [stabilised(rng, p, 0.72) for _ in range(3)],
        "enter": [stabilised(rng, p, 0.82) for _ in range(3)],
        "backspace": [stabilised(rng, p, 0.9) for _ in range(3)],
        "modifier": [stabilised(rng, p, 0.88) for _ in range(3)],
        "release": [release() for _ in range(4)],
        "swipe": [brush(rng, p, 3, 22, falling=False) for _ in range(2)],
        "swipe_delete": [brush(rng, p, 4, 20, falling=True) for _ in range(2)],
    }


# ---- the boards --------------------------------------------------------------------------------

# A heavy, foam-filled case with thick PBT caps: deep, rounded, quickly damped.
THOCK = dict(imp=(250, 3500), imp_decay=2.2, imp_amp=0.55, attack=0.6, ms=170,
             modes=[(165, 26, 1.0), (290, 18, 0.75), (470, 12, 0.5), (820, 8, 0.25), (1350, 5, 0.12)],
             lp=2600, hp=60, room=0.18)
# Lubed linears on a POM plate, gasket mount: smooth, mid, no ping, a soft attack.
CREAMY = dict(imp=(500, 6000), imp_decay=1.6, imp_amp=0.45, attack=0.9, ms=140,
              modes=[(380, 14, 0.7), (690, 11, 0.65), (1150, 8, 0.4), (1900, 5, 0.18)],
              lp=4200, hp=90, room=0.12)
# Thin ABS on an aluminium plate, hollow case, unlubed: bright, sharp, a little spring and rattle.
CLACK = dict(imp=(1500, 12000), imp_decay=1.0, imp_amp=1.0, attack=0.15, ms=110,
             modes=[(1750, 8, 0.6), (2900, 6, 0.55), (4300, 4, 0.35), (950, 9, 0.35), (6200, 3, 0.15)],
             lp=13000, hp=220, room=0.08, spring=(6800, 22, 0.05), rattle=0.25)
# Click-jacket switches in a plain plastic board: a crisp snap, then a mid bottom-out.
CLICKY = dict(imp=(800, 9000), imp_decay=1.2, imp_amp=0.7, attack=0.2, ms=130,
              modes=[(900, 9, 0.6), (1700, 7, 0.5), (2800, 5, 0.3)],
              lp=9000, hp=120, room=0.1)
CLICK_JACKET = dict(lo=2500, hi=10000, decay=0.6, amp=1.0, f=4100)


def thock(rng: np.random.Generator) -> Events:
    return board(rng, THOCK)


def creamy(rng: np.random.Generator) -> Events:
    return board(rng, CREAMY)


def clack(rng: np.random.Generator) -> Events:
    return board(rng, CLACK)


def clicky(rng: np.random.Generator) -> Events:
    return board(rng, CLICKY, click=CLICK_JACKET)


# ---- Typewriter --------------------------------------------------------------------------------

def _clunk(rng: np.random.Generator, f: float, decay: float, ms: float, a: float) -> np.ndarray:
    return shape(mix(mode(f * _j(rng, 0.05), decay, ms, a), noise_burst(rng, ms, decay / 3, 80, 900) * a * 0.4), lp=1500)


def _typebar(rng: np.random.Generator) -> np.ndarray:
    """A typebar striking the platen: a hard metal hit that rings, the segment's low clunk, and
    the escapement ticking the carriage one space on."""
    hit = noise_burst(rng, 220, 2.0 * _j(rng, 0.2), 800, 9000)
    ring = mix(*[mode(f * _j(rng, 0.02), d * _j(rng, 0.15), 220, a, phase=float(rng.uniform(0, 6.28)))
                 for f, d, a in [(1250, 45, 0.5), (2870, 35, 0.35), (4730, 25, 0.25), (6900, 18, 0.15)]])
    clunk = delay(_clunk(rng, 190, 30, 200, 0.6), 6 * _j(rng, 0.2))
    escape = delay(noise_burst(rng, 40, 1.0, 2000, 8000) * 0.3, rng.uniform(35, 45))
    return fade_tail(room(mix(hit, ring, clunk, escape), 0.15, rng), 20)


def _bell(rng: np.random.Generator) -> np.ndarray:
    """The margin bell, struck once: a clear C7 with its inharmonic partials."""
    f = 2093.0
    return mix(*[mode(f * r, d, 300, a, phase=float(rng.uniform(0, 6.28)))
                 for r, d, a in [(1.0, 160, 1.0), (2.76, 80, 0.35), (5.4, 45, 0.18)]])


def _carriage_return(rng: np.random.Generator) -> np.ndarray:
    """Lever thrown: the bell rings, the ratchet clatters along, the carriage slams home."""
    ticks = [delay(noise_burst(rng, 25, 0.8, 1500, 7000) * 0.35 * _j(rng, 0.3), 10 + k * 18 * _j(rng, 0.1)) for k in range(14)]
    bell = delay(_bell(rng) * 1.6, 30)
    slam = delay(_clunk(rng, 150, 35, 80, 0.9), 310)
    return fade_tail(mix(*ticks, bell, slam), 15)


def typewriter(rng: np.random.Generator) -> Events:
    def escapement(amp: float = 1.0) -> np.ndarray:
        return fade_tail(mix(_clunk(rng, 210, 22, 120, 0.7), noise_burst(rng, 120, 1.0, 2000, 8000) * 0.35) * amp, 12)

    return {
        "letter": [_typebar(rng) for _ in range(6)],
        # The space bar moves the carriage without a typebar: a softer clunk and the escapement.
        "space": [escapement() for _ in range(3)],
        "enter": [_carriage_return(rng) for _ in range(2)],
        "backspace": [fade_tail(mix(_clunk(rng, 170, 25, 120, 0.8), delay(noise_burst(rng, 40, 1.0, 1500, 6000) * 0.3, 12)), 12) for _ in range(3)],
        # Shift lifts the whole basket: a heavy, low clunk.
        "modifier": [fade_tail(_clunk(rng, 140, 40, 160, 1.0), 15) for _ in range(3)],
        "release": [fade_tail(mix(noise_burst(rng, 60, 0.8, 1500, 7000) * 0.5, mode(2600 * _j(rng, 0.05), 6, 60, 0.3)), 8) for _ in range(4)],
        "swipe": [fade_tail(mix(*[delay(escapement(0.6), 25 * k) for k in range(3)]), 12) for _ in range(2)],
        "swipe_delete": [fade_tail(mix(*[delay(_clunk(rng, 220 - 20 * k, 20, 80, 0.6), 22 * k) for k in range(4)]), 12) for _ in range(2)],
    }


# ---- Pencil ------------------------------------------------------------------------------------

def _scratch(rng: np.random.Generator, ms: float, lo: float, hi: float, grain_ms: float = 2.0) -> np.ndarray:
    """Graphite dragging over paper fibres: band-limited noise, roughened in tiny grains, swelling
    and fading like a stroke."""
    n = len(t(ms))
    x = noise_burst(rng, ms, ms * 10, lo, hi)  # long decay = steady
    grains = np.repeat(rng.uniform(0.4, 1.0, n // max(1, int(SR * grain_ms / 1000)) + 1), int(SR * grain_ms / 1000))[:n]
    env = np.sin(np.linspace(0, np.pi, n)) ** 0.7
    return (x * grains * env).astype(np.float32)


def pencil(rng: np.random.Generator) -> Events:
    def tap() -> np.ndarray:
        return mode(2500 * _j(rng, 0.1), 3, 30, 0.4)

    def mark(ms: float) -> np.ndarray:
        return fade_tail(mix(tap(), _scratch(rng, ms * _j(rng, 0.15), 1500, 7000)), 10)

    return {
        "letter": [mark(70) for _ in range(5)],
        "space": [mark(120) for _ in range(3)],
        "enter": [fade_tail(mix(mark(90), delay(mark(110), 120)), 10) for _ in range(2)],
        # The eraser end: lower and rougher.
        "backspace": [fade_tail(_scratch(rng, 120, 600, 3000, 4.0), 10) for _ in range(3)],
        "modifier": [fade_tail(tap(), 5) for _ in range(3)],
        "swipe": [mark(150) for _ in range(2)],
        "swipe_delete": [fade_tail(_scratch(rng, 180, 600, 3000, 4.0), 10) for _ in range(2)],
    }
