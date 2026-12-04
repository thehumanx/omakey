"""Tests for build_themes.py. Run: uv run --with pillow --with pytest pytest scripts/test_build_themes.py -v"""
import sys
from pathlib import Path

import pytest
from PIL import Image

sys.path.insert(0, str(Path(__file__).parent))
from build_themes import SRC, TALL, WIDE, THUMB, build_assets  # noqa: E402
from themes.recipes import THEMES  # noqa: E402

SPEC_IDS = [
    "omanote_morning", "omanote_afternoon", "omanote_aurora", "omanote_meadow", "omanote_evening", "omanote_night",
    "gradient_dawn", "gradient_ocean", "gradient_lilac", "gradient_mint", "gradient_sunset", "gradient_ember",
    "gradient_opal", "gradient_forest",
    "fun_paper", "fun_typewriter", "fun_terminal", "fun_graphite",
]


@pytest.fixture(scope="module")
def built(tmp_path_factory):
    out = tmp_path_factory.mktemp("assets")
    return out, build_assets(SRC, out)


def test_recipes_cover_the_18_ids_in_spec_order():
    assert [t.id for t in THEMES] == SPEC_IDS


def test_every_scene_gets_tall_wide_thumb_for_both_modes(built):
    out, _ = built
    scenes = [t for t in THEMES if t.group == "OMANOTE"]
    for t in scenes:
        for mode in ("light", "dark"):
            for crop, size in (("tall", TALL), ("wide", WIDE), ("thumb", THUMB)):
                with Image.open(out / f"{t.id}_{mode}_{crop}.webp") as im:
                    assert im.size == size, (t.id, mode, crop, im.size)
    assert len(list(out.glob("omanote_*.webp"))) == 6 * 2 * 3


def test_scene_assets_fit_budget(built):
    out, _ = built
    assert sum(f.stat().st_size for f in out.glob("*.webp")) <= 1_200_000


def test_samples_are_a_10x8_grid_of_the_key_area_for_every_theme(built):
    _, samples = built
    for t in THEMES:
        for mode in ("light", "dark"):
            for crop in ("tall", "wide"):
                s = samples[f"{t.id}_{mode}_{crop}"]
                assert len(s) == 80, (t.id, mode, crop)
                assert all(len(px) == 3 and all(0 <= c <= 255 for c in px) for px in s)


def test_scene_samples_differ_between_light_and_dark(built):
    _, samples = built
    for t in THEMES:
        light = sum(map(sum, samples[f"{t.id}_light_tall"]))
        dark = sum(map(sum, samples[f"{t.id}_dark_tall"]))
        assert light > dark, t.id


def _seam_ratio(path: Path) -> float:
    im = Image.open(path).convert("L")
    w, h = im.size
    px = im.load()
    seam = sum(abs(px[w - 1, y] - px[0, y]) for y in range(h)) / h
    inner = sum(abs(px[w // 2, y] - px[w // 2 - 1, y]) for y in range(h)) / h
    return seam / max(inner, 0.5)


def test_textures_tile_seamlessly(built):
    out, _ = built
    for name in ("tex_paper.webp", "tex_grain.webp"):
        with Image.open(out / name) as im:
            assert im.size == (256, 256)
        # Across the wrap, neighbouring columns differ no more than neighbours inside do.
        assert _seam_ratio(out / name) < 1.6, name


# ---------------------------------------------------------------------------------------------
# Palettes and the readability gate

from build_themes import (  # noqa: E402
    GateError, SLOTS, apply_tuning, build_palettes, check, composite, contrast, emit_kotlin, rgb,
)

OPAQUE = ("base", "keyPressed", "label", "accent", "onAccent", "floating")


@pytest.fixture(scope="module")
def palettes(built):
    _, samples = built
    return build_palettes(samples, {}), samples


def _each(palettes):
    pals, samples = palettes
    for t in THEMES:
        for mode in ("light", "dark"):
            yield t, mode, pals[t.id][mode], samples


def test_every_palette_has_exactly_the_slots():
    assert SLOTS == ("base", "key", "keySpecial", "keyPressed", "label", "accent", "onAccent",
                     "floating", "stripe", "border", "strip")


def test_label_reaches_4_5_against_every_sample_through_the_key_fill(palettes):
    for t, mode, p, samples in _each(palettes):
        for crop in ("tall", "wide"):
            for s in samples[f"{t.id}_{mode}_{crop}"]:
                assert contrast(p["label"], composite(s, p["key"])) >= 4.5, (t.id, mode, crop)


def test_label_reaches_4_5_on_bare_backdrop_for_grid_and_no_key_backgrounds(palettes):
    for t, mode, p, samples in _each(palettes):
        for crop in ("tall", "wide"):
            for s in samples[f"{t.id}_{mode}_{crop}"] + samples[f"{t.id}_{mode}_{crop}_strip"]:
                assert contrast(p["label"], s) >= 4.5, (t.id, mode, crop)


def test_floating_and_accent_slots_are_opaque(palettes):
    for t, mode, p, _ in _each(palettes):
        for slot in OPAQUE:
            assert p[slot] >> 24 == 0xFF, (t.id, mode, slot)


def test_label_reaches_4_5_on_floating_and_pressed_and_onAccent_on_accent(palettes):
    for t, mode, p, _ in _each(palettes):
        assert contrast(p["label"], rgb(p["floating"])) >= 4.5, (t.id, mode)
        assert contrast(p["label"], rgb(p["keyPressed"])) >= 4.5, (t.id, mode)
        assert contrast(p["onAccent"], rgb(p["accent"])) >= 4.5, (t.id, mode)


def test_accent_reaches_3_on_the_keys(palettes):
    for t, mode, p, samples in _each(palettes):
        for s in samples[f"{t.id}_{mode}_tall"]:
            assert contrast(p["accent"], composite(s, p["key"])) >= 3.0, (t.id, mode)


def test_tuning_overrides_win_and_unknown_slots_fail_loudly(built):
    _, samples = built
    tuned = build_palettes(samples, {"fun_graphite": {"dark": {"floating": "#FF3A3B40"}}})
    assert tuned["fun_graphite"]["dark"]["floating"] == 0xFF3A3B40
    with pytest.raises(GateError, match="unknown slot"):
        build_palettes(samples, {"fun_graphite": {"dark": {"sparkle": "#FF000000"}}})
    with pytest.raises(GateError, match="unknown theme"):
        build_palettes(samples, {"fun_nope": {"dark": {"label": "#FF000000"}}})


def test_gate_refuses_an_unreadable_theme_and_names_it(built):
    _, samples = built
    with pytest.raises(GateError, match=r"gradient_mint light .*label"):
        build_palettes(samples, {"gradient_mint": {"light": {"label": "#FFE0F0E8"}}})


def test_kotlin_emitter_is_deterministic(palettes):
    pals, _ = palettes
    a, b = emit_kotlin(pals), emit_kotlin(pals)
    assert a == b
    assert a.startswith("// GENERATED by scripts/build_themes.py")
    for t in THEMES:
        assert f'"{t.id}"' in a


def test_no_theme_ships_the_generic_fallback_accent(palettes):
    # Grey or flat backdrops (Paper, Typewriter) used to fall back to Google blue, which reads as
    # the phone's colour, not the theme's. Each must bring its own accent.
    pals, _ = palettes
    generic = {0xFF1A73E8, 0xFF8AB4F8}
    for t in THEMES:
        for mode in ("light", "dark"):
            assert pals[t.id][mode]["accent"] not in generic, (t.id, mode)
            h, s, _ = __import__("colorsys").rgb_to_hls(*(v / 255 for v in rgb(pals[t.id][mode]["accent"])))
            assert 190 / 360 > h or h > 235 / 360 or t.group != "FUN" or t.id == "fun_graphite", (t.id, mode, "blue accent on a fun theme")
