"""Palette derivation, tuning and the readability gate for crafted themes.

Colours are ARGB ints (0xAARRGGBB); backdrop samples are (r, g, b) tuples. Contrast is WCAG 2.x,
the same maths as core ThemeDerivation.contrast.
"""
from __future__ import annotations

import colorsys

from .recipes import FROSTED, KEYCAP, OUTLINE, ThemeRecipe

Rgb = tuple[int, int, int]

SLOTS = ("base", "key", "keySpecial", "keyPressed", "label", "accent", "onAccent",
         "floating", "stripe", "border", "strip")
OPAQUE_SLOTS = ("base", "keyPressed", "label", "accent", "onAccent", "floating")
TEXT = 4.5
UI = 3.0

WHITE: Rgb = (255, 255, 255)
BLACK: Rgb = (0, 0, 0)


class GateError(ValueError):
    pass


# ---------------------------------------------------------------------------------------------
# Colour helpers


def rgb(c: int | Rgb) -> Rgb:
    if isinstance(c, tuple):
        return c
    return (c >> 16) & 0xFF, (c >> 8) & 0xFF, c & 0xFF


def argb(c: Rgb, alpha: float = 1.0) -> int:
    a = max(0, min(255, round(alpha * 255)))
    return (a << 24) | (c[0] << 16) | (c[1] << 8) | c[2]


def alpha_of(c: int) -> float:
    return ((c >> 24) & 0xFF) / 255


def mix(a: Rgb, b: Rgb, t: float) -> Rgb:
    t = max(0.0, min(1.0, t))
    return tuple(round(x + (y - x) * t) for x, y in zip(a, b))  # type: ignore[return-value]


def composite(under: int | Rgb, over: int) -> Rgb:
    """[over] (ARGB, may be translucent) drawn on the opaque [under]."""
    return mix(rgb(under), rgb(over), alpha_of(over))


def _lin(v: int) -> float:
    s = v / 255
    return s / 12.92 if s <= 0.03928 else ((s + 0.055) / 1.055) ** 2.4


def luminance(c: int | Rgb) -> float:
    r, g, b = rgb(c)
    return 0.2126 * _lin(r) + 0.7152 * _lin(g) + 0.0722 * _lin(b)


def contrast(a: int | Rgb, b: int | Rgb) -> float:
    la, lb = luminance(a), luminance(b)
    hi, lo = max(la, lb), min(la, lb)
    return (hi + 0.05) / (lo + 0.05)


def hsl(c: Rgb) -> tuple[float, float, float]:
    h, l, s = colorsys.rgb_to_hls(*(v / 255 for v in c))
    return h, s, l


def from_hsl(h: float, s: float, l: float) -> Rgb:
    r, g, b = colorsys.hls_to_rgb(h % 1.0, max(0.0, min(1.0, l)), max(0.0, min(1.0, s)))
    return round(r * 255), round(g * 255), round(b * 255)


def average(cs: list[Rgb]) -> Rgb:
    n = max(1, len(cs))
    return tuple(round(sum(c[k] for c in cs) / n) for k in range(3))  # type: ignore[return-value]


def away_from(c: Rgb, label: Rgb, floor: float) -> Rgb:
    """[c] moved toward black or white, whichever is further from [label], until it reaches [floor]."""
    target = BLACK if luminance(label) > 0.18 else WHITE
    t = 0.0
    out = c
    while contrast(out, label) < floor and t < 1.0:
        t += 0.02
        out = mix(c, target, t)
    return out


def toward_contrast(c: Rgb, against: list[Rgb], floor: float, lighten: bool) -> Rgb:
    """[c] lightened or darkened in its own hue until it reaches [floor] against every colour."""
    h, s, l = hsl(c)
    out = c
    while min(contrast(out, a) for a in against) < floor and 0.0 < l < 1.0:
        l += 0.01 if lighten else -0.01
        out = from_hsl(h, s, l)
    return out


# ---------------------------------------------------------------------------------------------
# Derivation


def _accent_from(samples: list[Rgb], dark: bool) -> Rgb:
    """The most saturated mid-tone in the backdrop, as an accent in its own hue."""
    best, score = None, -1.0
    for c in samples:
        h, s, l = hsl(c)
        sc = s * (1 - abs(l - 0.5) * 1.6)
        if sc > score:
            best, score = c, sc
    if best is None or score < 0.08:
        return (0x8A, 0xB4, 0xF8) if dark else (0x1A, 0x73, 0xE8)
    h, s, _ = hsl(best)
    return from_hsl(h, max(0.45, min(0.80, s * 1.4)), 0.70 if dark else 0.42)


def derive_palette(recipe: ThemeRecipe, mode: str, samples: dict[str, list[Rgb]]) -> dict[str, int]:
    dark = mode == "dark"
    fixed = {k: v[1 if dark else 0] for k, v in recipe.fixed.items()}
    keys = samples[f"{recipe.id}_{mode}_tall"] + samples[f"{recipe.id}_{mode}_wide"]
    base = average(samples[f"{recipe.id}_{mode}_tall"])
    h, s, _ = hsl(base)

    label = rgb(fixed["label"]) if "label" in fixed else (
        from_hsl(h, min(s, 0.25) * 0.5, 0.96) if dark else from_hsl(h, min(0.35, s), 0.13)
    )

    # Keys.
    if recipe.look == FROSTED:
        tint = from_hsl(h, min(s, 0.30), 0.80) if dark else from_hsl(h, min(s, 0.25) * 0.6, 0.99)
        a = 0.06 + recipe.fill * 0.2 if dark else 0.30 + recipe.fill * 0.4
        # Frosting lifts a dark backdrop toward the white label, so the gate lowers it there; on a
        # light backdrop it only helps, and the gate raises it.
        step = -0.01 if dark else 0.01
        while min(contrast(label, composite(k, argb(tint, a))) for k in keys) < TEXT and 0.04 < a < 0.92:
            a += step
        key = argb(tint, a)
        key_special = argb(tint, a * 0.6)
        face = composite(base, key)
    elif recipe.look == KEYCAP:
        k = rgb(fixed["key"]) if "key" in fixed else (
            from_hsl(h, s * 0.5, hsl(base)[2] + 0.10) if dark else from_hsl(h, s * 0.3, 0.97)
        )
        key = argb(k)
        key_special = argb(mix(k, WHITE, 0.07) if luminance(k) < 0.18 else mix(k, BLACK, 0.08))
        face = k
    else:
        assert recipe.look == OUTLINE
        key = argb(base, 0.0)
        key_special = argb(base, 0.0)
        face = base

    pressed_seed = mix(base, label, 0.14) if recipe.look == OUTLINE else (
        mix(face, WHITE, 0.22) if luminance(face) < 0.18 else mix(face, BLACK, 0.10)
    )
    key_pressed = away_from(pressed_seed, label, TEXT)

    fh, fs, _ = hsl(base)
    floating_seed = (
        from_hsl(fh, min(1.0, fs * 1.1), min(0.32, hsl(mix(base, WHITE, 0.12))[2])) if dark
        else from_hsl(fh, min(1.0, fs * 1.1), max(0.93, hsl(mix(base, WHITE, 0.80))[2]))
    )
    floating = away_from(floating_seed, label, TEXT)

    faces = [composite(k, key) for k in samples[f"{recipe.id}_{mode}_tall"]]
    accent = rgb(fixed["accent"]) if "accent" in fixed else _accent_from(keys, dark)
    accent = toward_contrast(accent, faces, UI, lighten=luminance(average(faces)) < 0.18)

    ink = from_hsl(h, 0.35, 0.12)
    paper = from_hsl(h, 0.15, 0.98)
    # White text on a deeper accent over light keys, dark text on a brighter accent over dark keys:
    # either way, making the accent readable also pushes it further from the keys.
    on_accent = paper if luminance(average(faces)) > 0.18 else ink
    # Move the accent away from its own text, in its own hue, until that text reads; it only ever
    # gains contrast against the keys by going further from a label-like on-accent tone.
    ah, as_, al = hsl(accent)
    while contrast(on_accent, accent) < TEXT and 0.02 < al < 0.98:
        al += -0.01 if luminance(on_accent) > 0.18 else 0.01
        accent = from_hsl(ah, as_, al)

    border = mix(base, label, 0.42 if recipe.look == OUTLINE else 0.28)
    stripe = argb(WHITE, 0.06) if dark else argb(BLACK, 0.045)

    return {
        "base": argb(base),
        "key": key,
        "keySpecial": key_special,
        "keyPressed": argb(key_pressed),
        "label": argb(label),
        "accent": argb(accent),
        "onAccent": argb(on_accent),
        "floating": argb(floating),
        "stripe": stripe,
        "border": argb(border),
        "strip": argb(base, 0.0),
    }


# ---------------------------------------------------------------------------------------------
# Tuning and gate


def _parse(hexstr: str) -> int:
    v = hexstr.lstrip("#")
    if len(v) == 6:
        v = "FF" + v
    if len(v) != 8:
        raise GateError(f"bad colour {hexstr!r}: use #AARRGGBB or #RRGGBB")
    return int(v, 16)


def apply_tuning(palettes: dict, tuning: dict) -> dict:
    out = {tid: {m: dict(p) for m, p in modes.items()} for tid, modes in palettes.items()}
    for tid, modes in tuning.items():
        if tid.startswith("_"):
            continue  # comments
        if tid not in out:
            raise GateError(f"tuning.json: unknown theme {tid!r}")
        for mode, slots in modes.items():
            if mode not in ("light", "dark"):
                raise GateError(f"tuning.json: {tid}: unknown mode {mode!r}")
            for slot, value in slots.items():
                if slot not in SLOTS:
                    raise GateError(f"tuning.json: {tid} {mode}: unknown slot {slot!r}")
                out[tid][mode][slot] = _parse(value)
    return out


def check(palettes: dict, samples: dict[str, list[Rgb]]) -> list[str]:
    fails: list[str] = []

    def need(tid: str, mode: str, slot: str, ratio: float, floor: float, where: str) -> None:
        if ratio < floor:
            fails.append(f"{tid} {mode} {slot}: {ratio:.2f}:1 (needs {floor}) {where}")

    for tid, modes in palettes.items():
        for mode, p in modes.items():
            label = rgb(p["label"])
            backdrop = []
            for crop in ("tall", "wide"):
                backdrop += samples[f"{tid}_{mode}_{crop}"]
                strip = samples[f"{tid}_{mode}_{crop}_strip"]
                need(tid, mode, "label", min(contrast(label, composite(s, p["strip"])) for s in strip), TEXT, f"on the {crop} suggestion strip")
            need(tid, mode, "label", min(contrast(label, s) for s in backdrop), TEXT, "on the bare backdrop (Grid / no key backgrounds)")
            need(tid, mode, "key", min(contrast(label, composite(s, p["key"])) for s in backdrop), TEXT, "through the key fill")
            need(tid, mode, "keySpecial", min(contrast(label, composite(s, p["keySpecial"])) for s in backdrop), TEXT, "through the special-key fill")
            for slot in OPAQUE_SLOTS:
                if p[slot] >> 24 != 0xFF:
                    fails.append(f"{tid} {mode} {slot}: must be opaque")
            need(tid, mode, "floating", contrast(label, rgb(p["floating"])), TEXT, "label on popups")
            need(tid, mode, "keyPressed", contrast(label, rgb(p["keyPressed"])), TEXT, "label on a pressed key")
            need(tid, mode, "onAccent", contrast(rgb(p["onAccent"]), rgb(p["accent"])), TEXT, "on the accent")
            tall = samples[f"{tid}_{mode}_tall"]
            need(tid, mode, "accent", min(contrast(rgb(p["accent"]), composite(s, p["key"])) for s in tall), UI, "on the keys")
    return fails


def build_palettes(samples: dict[str, list[Rgb]], tuning: dict) -> dict:
    from .recipes import THEMES

    derived = {t.id: {m: derive_palette(t, m, samples) for m in ("light", "dark")} for t in THEMES}
    palettes = apply_tuning(derived, tuning)
    fails = check(palettes, samples)
    if fails:
        raise GateError("readability gate failed:\n  " + "\n  ".join(fails))
    return palettes
