"""The 18 crafted themes: what each is made of. Colours come out of build_themes.py.

Gradients are ported from the theme-lab spike's LabGradients (2026-12-03). The fun themes' base
colours come from its LabPresets. Every colour is (light, dark) ARGB.
"""
from __future__ import annotations

from dataclasses import dataclass, field

# Key looks and corner shapes. These are the Kotlin enum names, emitted verbatim.
FROSTED, SOLID, KEYCAP, OUTLINE = "FROSTED", "SOLID", "KEYCAP", "OUTLINE"
ROUNDED, SQUARE, PILL = "ROUNDED", "SQUARE", "PILL"


@dataclass(frozen=True)
class Scene:
    scene_id: str
    # Where the keyboard window sits on the portrait master, as the fraction of the image height
    # at the window's *bottom* edge. 1.0 = the bottom of the painting.
    tall_bottom: float = 1.0
    # The same for the landscape (wide) window.
    wide_bottom: float = 0.95


@dataclass(frozen=True)
class Blob:
    x: float
    y: float
    r: float
    color: int


@dataclass(frozen=True)
class GradientSpec:
    """Linear (angle in CSS degrees + stops) or mesh (base + blobs). Mirrors core GradientSpec."""
    angle: float = 180.0
    stops: tuple[tuple[int, float], ...] = ()
    base: int | None = None
    blobs: tuple[Blob, ...] = ()


@dataclass(frozen=True)
class Gradient:
    light: GradientSpec
    dark: GradientSpec


@dataclass(frozen=True)
class Solid:
    light: int
    dark: int
    texture: str | None = None  # "PAPER" | "GRAIN" | None


@dataclass(frozen=True)
class ThemeRecipe:
    id: str
    name: str
    group: str  # "OMANOTE" | "GRADIENTS" | "FUN"
    backdrop: Scene | Gradient | Solid
    look: str = FROSTED
    shape: str = ROUNDED
    font: str | None = None
    # How much of the key colour covers the backdrop on FROSTED keys (0..1). The readability gate
    # may raise it; it never lowers it.
    fill: float = 0.4
    # Hand-set slots, (light, dark): the recipe's intent, which tuning.json can still override.
    fixed: dict[str, tuple[int, int]] = field(default_factory=dict)


def _lin(angle: float, *stops: tuple[int, float]) -> GradientSpec:
    return GradientSpec(angle=angle, stops=tuple(stops))


def _mesh(base: int, *blobs: Blob) -> GradientSpec:
    return GradientSpec(base=base, blobs=tuple(blobs))


B = Blob

THEMES: list[ThemeRecipe] = [
    # omanote: the six paintings.
    ThemeRecipe("omanote_morning", "Calm morning", "OMANOTE", Scene("morning", tall_bottom=0.96), fill=0.45),
    ThemeRecipe("omanote_afternoon", "Blue afternoon", "OMANOTE", Scene("afternoon", tall_bottom=0.97), fill=0.4),
    ThemeRecipe("omanote_aurora", "Aurora", "OMANOTE", Scene("aurora", tall_bottom=0.80, wide_bottom=0.72), fill=0.35),
    ThemeRecipe("omanote_meadow", "Evergreen meadow", "OMANOTE", Scene("meadow", tall_bottom=1.0), fill=0.4),
    ThemeRecipe("omanote_evening", "Iridescent evening", "OMANOTE", Scene("evening", tall_bottom=1.0), fill=0.35),
    ThemeRecipe("omanote_night", "Silent night", "OMANOTE", Scene("night", tall_bottom=1.0), fill=0.3),
    # Gradients.
    ThemeRecipe("gradient_dawn", "Dawn", "GRADIENTS", Gradient(
        _lin(160, (0xFFFDE2E4, 0), (0xFFFBE7C6, .5), (0xFFCDE7F0, 1)),
        _lin(160, (0xFF2B1D3A, 0), (0xFF4A2C4F, .55), (0xFF1F2A44, 1))), shape=PILL, fill=0.45),
    ThemeRecipe("gradient_ocean", "Ocean", "GRADIENTS", Gradient(
        _lin(180, (0xFFE3F4FA, 0), (0xFFA9D6E5, 1)),
        _lin(180, (0xFF03243D, 0), (0xFF0B4A75, 1)))),
    ThemeRecipe("gradient_lilac", "Lilac mist", "GRADIENTS", Gradient(
        _mesh(0xFFF1ECFF, B(.1, .1, .7, 0xFFD9CCFF), B(.9, .3, .6, 0xFFFFD6EF), B(.5, 1.1, .7, 0xFFCFE6FF)),
        _mesh(0xFF17132B, B(.1, .1, .7, 0xFF3B2A6B), B(.9, .3, .6, 0xFF5A2A5E), B(.5, 1.1, .7, 0xFF1F3A6B))), shape=PILL),
    ThemeRecipe("gradient_mint", "Mint", "GRADIENTS", Gradient(
        _lin(170, (0xFFEEFAF4, 0), (0xFFC4EADB, 1)),
        _lin(170, (0xFF0D211D, 0), (0xFF16443A, 1)))),
    ThemeRecipe("gradient_sunset", "Sunset", "GRADIENTS", Gradient(
        _lin(165, (0xFFFFE0C2, 0), (0xFFFFB3A7, .55), (0xFFD6B1E6, 1)),
        _lin(165, (0xFF3A1C2E, 0), (0xFF6B2D3B, .55), (0xFF2A1F4A, 1)))),
    ThemeRecipe("gradient_ember", "Ember", "GRADIENTS", Gradient(
        _mesh(0xFFFFF4EC, B(.5, 1.2, .8, 0xFFFFC9A3)),
        _mesh(0xFF120B09, B(.5, 1.25, .85, 0xFF7A2E12))), fill=0.3),
    ThemeRecipe("gradient_opal", "Opal", "GRADIENTS", Gradient(
        _mesh(0xFFF7F5FF, B(0, 0, .6, 0xFFFFD9F2), B(1, 0, .6, 0xFFC9F2FF), B(.6, 1, .7, 0xFFFFF4C2)),
        _mesh(0xFF121420, B(0, 0, .6, 0xFF4A2449), B(1, 0, .6, 0xFF1D4656), B(.6, 1, .7, 0xFF4B4426))), fill=0.35),
    ThemeRecipe("gradient_forest", "Forest", "GRADIENTS", Gradient(
        _lin(180, (0xFFEEF3EA, 0), (0xFFBCD3B4, 1)),
        _lin(180, (0xFF0C1712, 0), (0xFF1D3A2B, 1)))),
    # Fun.
    ThemeRecipe("fun_paper", "Paper", "FUN", Solid(0xFFF4EFE4, 0xFF1D1B17, texture="PAPER"), look=OUTLINE,
                fixed={"label": (0xFF2B2620, 0xFFE8E1D2), "accent": (0xFF8E5B2A, 0xFFD8A56A)}),  # sepia ink
    # Light: cream keycaps with typewriter ink on a warmer body (dark keys with cream letters left
    # the letters unreadable on the bare body in Grid mode / with key backgrounds off).
    ThemeRecipe("fun_typewriter", "Typewriter", "FUN", Solid(0xFFE3DCCB, 0xFF141311, texture="PAPER"), look=KEYCAP,
                shape=PILL, font="typewriter",
                fixed={"key": (0xFFFBF7EE, 0xFF2A2825), "label": (0xFF2A2825, 0xFFE9E0CC),
                       "accent": (0xFFA3302A, 0xFFE07A6C)}),  # ribbon red
    ThemeRecipe("fun_terminal", "Terminal", "FUN", Solid(0xFFEEF5EE, 0xFF050805, texture="GRAIN"), look=OUTLINE,
                shape=SQUARE, font="mono",
                fixed={"label": (0xFF1B5E20, 0xFF39FF88), "accent": (0xFF1B5E20, 0xFF39FF88)}),
    ThemeRecipe("fun_graphite", "Graphite", "FUN", Solid(0xFFC9CCD1, 0xFF16171A), look=KEYCAP,
                fixed={"key": (0xFFF4F5F7, 0xFF2A2C31), "accent": (0xFF3A3D44, 0xFF8A90A0)}),
]
