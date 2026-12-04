"""Builds omakey's crafted themes: pre-cut painting assets, textures, and every theme's palette.

    uv run --with pillow python scripts/build_themes.py

Outputs:
  app/src/main/assets/themes/        <id>_<light|dark>_<tall|wide|thumb>.webp, tex_paper.webp, tex_grain.webp
  core/.../theme/crafted/CraftedThemeData.kt     generated palettes (do not hand-edit)
  docs/superpowers/mocks/crafted-themes.json     the same palettes, for the HTML mock

Hand adjustments go in themes/tuning.json, which this script reads and never writes. Like the
language-model builders, it refuses to write anything when a theme fails the readability gate,
and prints which theme, mode and slot failed with the measured ratio.
"""
from __future__ import annotations

import json
import math
import random
import sys
from pathlib import Path

from PIL import Image, ImageFilter

sys.path.insert(0, str(Path(__file__).parent))
from themes.palette import (  # noqa: E402,F401  (re-exported for the tests)
    SLOTS, GateError, apply_tuning, build_palettes, check, composite, contrast, rgb,
)
from themes.recipes import THEMES, Gradient, GradientSpec, Scene, Solid  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "themes" / "src" / "scenes"
ASSETS = ROOT / "app" / "src" / "main" / "assets" / "themes"

# The keyboard window each crop stands for: suggestion strip + key grid, portrait and landscape.
TALL = (1080, 900)
WIDE = (1080, 420)
THUMB = (320, 267)
# The key grid is everything below the 44dp strip: the bottom 82% of the window.
KEY_AREA_TOP = 0.18
GRID = (10, 8)
WEBP_QUALITY = 82

Rgb = tuple[int, int, int]


# ---------------------------------------------------------------------------------------------
# Scenes


def _window(master: Image.Image, size: tuple[int, int], bottom: float) -> Image.Image:
    """The part of a portrait [master] a keyboard of [size] shows, its bottom edge at [bottom]."""
    w, h = master.size
    win_h = round(w * size[1] / size[0])
    y1 = min(h, round(h * bottom))
    y0 = max(0, y1 - win_h)
    return master.crop((0, y0, w, y0 + win_h)).resize(size, Image.LANCZOS)


def _key_samples(window: Image.Image) -> list[Rgb]:
    """Average colour of each cell of a 10×8 grid over the key area, row by row."""
    w, h = window.size
    keys = window.crop((0, round(h * KEY_AREA_TOP), w, h)).convert("RGB")
    small = keys.resize(GRID, Image.BOX)
    return [small.getpixel((x, y)) for y in range(GRID[1]) for x in range(GRID[0])]


def _expose(window: Image.Image, dark: bool) -> Image.Image:
    """The window, darkened (dark mode) or lightened (light mode) just enough that the mode's
    label colour reaches 5:1 on every part of the key area and strip. Most paintings need none.
    Baked into the asset so the phone does no work for it."""
    label = (245, 245, 245) if dark else (30, 30, 34)
    target = Image.new("RGB", window.size, (0, 0, 0) if dark else (255, 255, 255))
    t = 0.0
    out = window
    while t < 0.6:
        samples = _key_samples(out) + _strip_samples(out)
        if min(contrast(label, s) for s in samples) >= 5.0:
            return out
        t += 0.02
        out = Image.blend(window, target, t)
    return out


def _strip_samples(window: Image.Image) -> list[Rgb]:
    """Average colour of 10 cells across the suggestion strip (the window's top 18%)."""
    w, h = window.size
    strip = window.crop((0, 0, w, round(h * KEY_AREA_TOP))).convert("RGB").resize((GRID[0], 1), Image.BOX)
    return [strip.getpixel((x, 0)) for x in range(GRID[0])]


# ---------------------------------------------------------------------------------------------
# Gradients: the same maths as core GradientSpec.colorAt and ThemeBackdrop's drawGradient.


def _argb_rgb(c: int) -> Rgb:
    return (c >> 16) & 0xFF, (c >> 8) & 0xFF, c & 0xFF


def _mix(a: Rgb, b: Rgb, t: float) -> Rgb:
    return tuple(round(x + (y - x) * t) for x, y in zip(a, b))  # type: ignore[return-value]


def gradient_at(g: GradientSpec, fx: float, fy: float, w: float, h: float) -> Rgb:
    if g.base is None:
        t = math.radians(g.angle)
        length = abs(w * math.sin(t)) + abs(h * math.cos(t))
        dx, dy = math.sin(t), -math.cos(t)
        px, py = fx * w - w / 2, fy * h - h / 2
        p = min(1.0, max(0.0, (px * dx + py * dy) / length + 0.5))
        stops = g.stops
        i = max(0, max((k for k, s in enumerate(stops) if s[1] <= p), default=0))
        a, b = stops[i], stops[min(i + 1, len(stops) - 1)]
        span = (b[1] - a[1]) or 1.0
        return _mix(_argb_rgb(a[0]), _argb_rgb(b[0]), min(1.0, max(0.0, (p - a[1]) / span)))
    c = _argb_rgb(g.base)
    d = max(w, h)
    for blob in g.blobs:
        dist = math.hypot((fx - blob.x) * w, (fy - blob.y) * h) / (blob.r * d)
        alpha = min(1.0, max(0.0, 1.0 - dist))
        if alpha > 0:
            c = _mix(c, _argb_rgb(blob.color), alpha)
    return c


def _gradient_samples(g: GradientSpec, size: tuple[int, int], strip: bool = False) -> list[Rgb]:
    w, h = size
    top, span, rows = (0.0, KEY_AREA_TOP, 1) if strip else (KEY_AREA_TOP, 1 - KEY_AREA_TOP, GRID[1])
    out = []
    for gy in range(rows):
        for gx in range(GRID[0]):
            acc = [0, 0, 0]
            for sy in range(3):
                for sx in range(3):
                    fx = (gx + (sx + 0.5) / 3) / GRID[0]
                    fy = top + span * (gy + (sy + 0.5) / 3) / rows
                    for k, v in enumerate(gradient_at(g, fx, fy, w, h)):
                        acc[k] += v
            out.append(tuple(round(v / 9) for v in acc))
    return out  # type: ignore[return-value]


# ---------------------------------------------------------------------------------------------
# Textures: grey tiles centred on mid-grey, drawn with an overlay blend at low strength.


def _tileable_noise(seed: int, blur: float, size: int = 256) -> Image.Image:
    rnd = random.Random(seed)
    tile = Image.new("L", (size, size))
    tile.putdata([rnd.randrange(256) for _ in range(size * size)])
    # Blur a 3×3 repeat and keep the middle, so the edges wrap.
    big = Image.new("L", (size * 3, size * 3))
    for i in range(3):
        for j in range(3):
            big.paste(tile, (i * size, j * size))
    return big.filter(ImageFilter.GaussianBlur(blur)).crop((size, size, size * 2, size * 2))


def _stretch(im: Image.Image, spread: float) -> Image.Image:
    px = list(im.tobytes())
    mean = sum(px) / len(px)
    sd = (sum((p - mean) ** 2 for p in px) / len(px)) ** 0.5 or 1
    return Image.frombytes(
        "L", im.size, bytes(max(0, min(255, round(128 + (p - mean) / sd * spread))) for p in px)
    )


def _textures(out: Path) -> None:
    fibres = _stretch(_tileable_noise(7, 1.1), 22)
    clouds = _stretch(_tileable_noise(11, 7.0), 26)
    paper = Image.blend(fibres, clouds, 0.5)
    paper.convert("RGB").save(out / "tex_paper.webp", quality=90)
    grain = _stretch(_tileable_noise(23, 0.6), 30)
    grain.convert("RGB").save(out / "tex_grain.webp", quality=90)


# ---------------------------------------------------------------------------------------------


def build_assets(src: Path, out: Path) -> dict[str, list[Rgb]]:
    """Writes every image asset into [out]; returns the under-key samples per `<id>_<mode>_<crop>`."""
    out.mkdir(parents=True, exist_ok=True)
    samples: dict[str, list[Rgb]] = {}
    for t in THEMES:
        b = t.backdrop
        for mode in ("light", "dark"):
            if isinstance(b, Scene):
                with Image.open(src / f"scene_{b.scene_id}_{mode}_tall.webp") as raw:
                    master = raw.convert("RGB")
                tall = _expose(_window(master, TALL, b.tall_bottom), mode == "dark")
                wide = _expose(_window(master, WIDE, b.wide_bottom), mode == "dark")
                tall.save(out / f"{t.id}_{mode}_tall.webp", quality=WEBP_QUALITY, method=6)
                wide.save(out / f"{t.id}_{mode}_wide.webp", quality=WEBP_QUALITY, method=6)
                tall.resize(THUMB, Image.LANCZOS).save(out / f"{t.id}_{mode}_thumb.webp", quality=WEBP_QUALITY, method=6)
                for crop, win in (("tall", tall), ("wide", wide)):
                    samples[f"{t.id}_{mode}_{crop}"] = _key_samples(win)
                    samples[f"{t.id}_{mode}_{crop}_strip"] = _strip_samples(win)
            elif isinstance(b, Gradient):
                spec = b.dark if mode == "dark" else b.light
                for crop, size in (("tall", TALL), ("wide", WIDE)):
                    samples[f"{t.id}_{mode}_{crop}"] = _gradient_samples(spec, size)
                    samples[f"{t.id}_{mode}_{crop}_strip"] = _gradient_samples(spec, size, strip=True)
            else:
                assert isinstance(b, Solid)
                c = _argb_rgb(b.dark if mode == "dark" else b.light)
                for crop in ("tall", "wide"):
                    samples[f"{t.id}_{mode}_{crop}"] = [c] * 80
                    samples[f"{t.id}_{mode}_{crop}_strip"] = [c] * 10
    _textures(out)
    return samples


# ---------------------------------------------------------------------------------------------
# Emitters

KOTLIN = ROOT / "core" / "src" / "main" / "kotlin" / "dev" / "omakey" / "core" / "theme" / "crafted" / "CraftedThemeData.kt"
MOCK_JSON = ROOT / "docs" / "superpowers" / "mocks" / "crafted-themes.json"
TUNING = ROOT / "themes" / "tuning.json"


def _k(c: int) -> str:
    return f"0x{c:08X}L"


def _f(v: float) -> str:
    return f"{v:g}f"


def _kotlin_gradient(g: GradientSpec) -> str:
    if g.base is None:
        stops = ", ".join(f"{_k(c)} to {_f(p)}" for c, p in g.stops)
        return f"GradientSpec(angle = {_f(g.angle)}, stops = listOf({stops}))"
    blobs = ", ".join(f"GradientSpec.Blob({_f(b.x)}, {_f(b.y)}, {_f(b.r)}, {_k(b.color)})" for b in g.blobs)
    return f"GradientSpec(base = {_k(g.base)}, blobs = listOf({blobs}))"


def _kotlin_backdrop(t, mode: str) -> str:
    b = t.backdrop
    if isinstance(b, Scene):
        return f'Backdrop.Scene("{t.id}_{mode}")'
    if isinstance(b, Gradient):
        return f"Backdrop.Gradient({_kotlin_gradient(b.dark if mode == 'dark' else b.light)})"
    return f"Backdrop.Solid({'Texture.' + b.texture if b.texture else 'null'})"


def emit_kotlin(palettes: dict) -> str:
    lines = [
        "// GENERATED by scripts/build_themes.py — edit themes/tuning.json or scripts/themes/recipes.py, not this file.",
        "package dev.omakey.core.theme.crafted",
        "",
        "import dev.omakey.core.theme.ColorSpec",
        "import dev.omakey.core.theme.KeyShape",
        "",
        "private fun p(vararg c: Long) = CraftedPalette(",
        "    base = ColorSpec(c[0]), key = ColorSpec(c[1]), keySpecial = ColorSpec(c[2]), keyPressed = ColorSpec(c[3]),",
        "    label = ColorSpec(c[4]), accent = ColorSpec(c[5]), onAccent = ColorSpec(c[6]), floating = ColorSpec(c[7]),",
        "    stripe = ColorSpec(c[8]), border = ColorSpec(c[9]), strip = ColorSpec(c[10]),",
        ")",
        "",
        "internal object CraftedThemeData {",
        "    val all: List<CraftedTheme> = listOf(",
    ]
    for t in THEMES:
        pal = palettes[t.id]
        font = f'"{t.font}"' if t.font else "null"
        lines += [
            "        CraftedTheme(",
            f'            id = "{t.id}",',
            f'            name = "{t.name}",',
            f"            group = ThemeGroup.{t.group},",
            f"            lightBackdrop = {_kotlin_backdrop(t, 'light')},",
            f"            darkBackdrop = {_kotlin_backdrop(t, 'dark')},",
            f"            look = KeyLook.{t.look},",
            f"            shape = KeyShape.{t.shape},",
            f"            fontId = {font},",
        ]
        for mode in ("light", "dark"):
            vals = ", ".join(_k(pal[mode][s]) for s in SLOTS)
            lines.append(f"            {mode} = p({vals}),")
        lines.append("        ),")
    lines += ["    )", "}", ""]
    return "\n".join(lines)


def _hex(c: int) -> str:
    return f"#{c:08X}"


def _json_gradient(g: GradientSpec) -> dict:
    if g.base is None:
        return {"angle": g.angle, "stops": [[_hex(c), p] for c, p in g.stops]}
    return {"base": _hex(g.base), "blobs": [[b.x, b.y, b.r, _hex(b.color)] for b in g.blobs]}


def emit_json(palettes: dict, samples: dict) -> str:
    themes = []
    for t in THEMES:
        b = t.backdrop
        if isinstance(b, Scene):
            backdrop = {"kind": "scene"}
        elif isinstance(b, Gradient):
            backdrop = {"kind": "gradient", "light": _json_gradient(b.light), "dark": _json_gradient(b.dark)}
        else:
            backdrop = {"kind": "solid", "texture": b.texture}
        entry = {"id": t.id, "name": t.name, "group": t.group, "look": t.look, "shape": t.shape,
                 "font": t.font, "backdrop": backdrop}
        for mode in ("light", "dark"):
            p = palettes[t.id][mode]
            keys = samples[f"{t.id}_{mode}_tall"]
            entry[mode] = {s: _hex(p[s]) for s in SLOTS}
            entry[mode]["_ratios"] = {
                "label/key": round(min(contrast(p["label"], composite(s, p["key"])) for s in keys), 2),
                "label/bare": round(min(contrast(p["label"], s) for s in keys), 2),
                "label/floating": round(contrast(p["label"], p["floating"]), 2),
                "label/pressed": round(contrast(p["label"], p["keyPressed"]), 2),
                "onAccent/accent": round(contrast(p["onAccent"], p["accent"]), 2),
                "accent/key": round(min(contrast(p["accent"], composite(s, p["key"])) for s in keys), 2),
            }
        themes.append(entry)
    return json.dumps({"themes": themes}, indent=1) + "\n"


def main() -> int:
    samples = build_assets(SRC, ASSETS)
    total = sum(f.stat().st_size for f in ASSETS.glob("*.webp"))
    print(f"assets: {len(list(ASSETS.glob('*.webp')))} files, {total / 1024:.0f} KB")
    tuning = json.loads(TUNING.read_text()) if TUNING.exists() else {}
    try:
        palettes = build_palettes(samples, tuning)
    except GateError as e:
        print(e, file=sys.stderr)
        print("nothing written: fix themes/tuning.json or the recipe", file=sys.stderr)
        return 1
    KOTLIN.parent.mkdir(parents=True, exist_ok=True)
    KOTLIN.write_text(emit_kotlin(palettes))
    MOCK_JSON.parent.mkdir(parents=True, exist_ok=True)
    MOCK_JSON.write_text(emit_json(palettes, samples))
    print(f"palettes: {len(palettes)} themes → {KOTLIN.relative_to(ROOT)}, {MOCK_JSON.relative_to(ROOT)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
