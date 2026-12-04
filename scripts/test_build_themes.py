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
