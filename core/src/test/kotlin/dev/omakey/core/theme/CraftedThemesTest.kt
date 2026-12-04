package dev.omakey.core.theme

import dev.omakey.core.theme.crafted.Backdrop
import dev.omakey.core.theme.crafted.CraftedThemes
import dev.omakey.core.theme.crafted.ThemeGroup
import dev.omakey.core.theme.crafted.storedFallback
import dev.omakey.core.theme.crafted.toOmakeyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The shipped crafted themes, as the keyboard will use them. The builder's own gate
 * (scripts/test_build_themes.py) checks them against the paintings; this pins what the app reads. */
class CraftedThemesTest {

    private val ids = listOf(
        "omanote_morning", "omanote_afternoon", "omanote_aurora", "omanote_meadow", "omanote_evening", "omanote_night",
        "gradient_dawn", "gradient_ocean", "gradient_lilac", "gradient_mint", "gradient_sunset", "gradient_ember",
        "gradient_opal", "gradient_forest",
        "fun_paper", "fun_typewriter", "fun_terminal", "fun_graphite",
    )

    private fun opaque(c: ColorSpec) = (c.argb ushr 24) == 0xFFL

    @Test fun `there are 18 themes in spec order and three groups`() {
        assertEquals(ids, CraftedThemes.all.map { it.id })
        assertEquals(
            listOf(ThemeGroup.OMANOTE to 6, ThemeGroup.GRADIENTS to 8, ThemeGroup.FUN to 4),
            CraftedThemes.all.groupBy { it.group }.map { (g, l) -> g to l.size },
        )
    }

    @Test fun `every palette's floating, accent, label and pressed slots are opaque`() {
        for (t in CraftedThemes.all) for (p in listOf(t.light, t.dark)) {
            for (c in listOf(p.base, p.floating, p.accent, p.onAccent, p.label, p.keyPressed)) {
                assertTrue("${t.id}: ${c.argb.toString(16)}", opaque(c))
            }
        }
    }

    @Test fun `labelOn returns label unchanged on key, special, floating, strip-over-base for every theme and mode`() {
        for (t in CraftedThemes.all) for (dark in listOf(false, true)) {
            val theme = t.toOmakeyTheme(dark)
            val label = theme.keyTextColor
            val base = theme.crafted!!.base
            fun over(c: ColorSpec): ColorSpec {
                val a = (c.argb ushr 24) / 255.0
                return ThemeDerivation.mix(base, ColorSpec(c.argb or 0xFF000000L), a)
            }
            for (surface in listOf(over(theme.keyBackground), over(theme.keySpecialBackground), theme.floatSurface, over(theme.suggestionBarBackground), theme.keyBackgroundPressed)) {
                assertEquals("${t.id} dark=$dark on ${surface.argb.toString(16)}", label, theme.labelOn(surface))
            }
            assertTrue("${t.id} dark=$dark onAccent", ThemeDerivation.contrast(theme.onAccent, theme.accent) >= ThemeDerivation.MIN_TEXT_CONTRAST)
        }
    }

    @Test fun `toOmakeyTheme carries floatingSurface and a crafted look, and keyBackgroundPressed is opaque`() {
        for (t in CraftedThemes.all) for (dark in listOf(false, true)) {
            val theme = t.toOmakeyTheme(dark)
            assertEquals(t.id, theme.id)
            assertEquals(dark, theme.isDark)
            assertEquals((if (dark) t.dark else t.light).floating, theme.floatingSurface)
            assertEquals(theme.floatingSurface, theme.floatSurface)
            assertTrue(opaque(theme.keyBackgroundPressed))
            val look = assertNotNull(theme.crafted).let { theme.crafted!! }
            assertEquals(t.backdrop(dark), look.backdrop)
            assertEquals(t.look, look.keyLook)
            assertEquals(t.shape, theme.keyShape)
        }
        assertTrue(CraftedThemes.byId("omanote_aurora")!!.backdrop(true) is Backdrop.Scene)
        assertEquals("omanote_aurora_dark", (CraftedThemes.byId("omanote_aurora")!!.backdrop(true) as Backdrop.Scene).assetId)
    }

    @Test fun `a stored crafted theme round-trips through ThemeSerializer without the transient look`() {
        val stored = CraftedThemes.byId("gradient_opal")!!.storedFallback()
        val json = ThemeSerializer.toJson(stored)
        assertFalse(json, json.contains("crafted"))
        val back = ThemeSerializer.fromJson(json)
        assertEquals("gradient_opal", back.id)
        assertNull(back.crafted)
        assertEquals(stored.floatingSurface, back.floatingSurface)
        // An older build draws these colours as they are, so they must be a solid, dark keyboard.
        assertTrue(opaque(back.keyboardBackground))
        assertTrue(opaque(back.suggestionBarBackground))
        assertTrue(back.isDark)
    }

    @Test fun `older JSON without floatingSurface still decodes, floatSurface falls back to keyBackgroundPressed`() {
        val json = ThemeSerializer.toJson(Presets.Dark).replace(",\"floatingSurface\":null", "")
        val back = ThemeSerializer.fromJson(json)
        assertNull(back.floatingSurface)
        assertEquals(back.keyBackgroundPressed, back.floatSurface)
    }

    @Test fun `labels on see-through surfaces are judged over the backdrop, not the tint alone`() {
        // A frosted dark key is a pale tint at ~15 %: judged as if solid, the white label "fails"
        // and labelOn swaps in dark text — the theme-lab spike's wrong-coloured letters.
        for (t in CraftedThemes.all) for (dark in listOf(false, true)) {
            val theme = t.toOmakeyTheme(dark)
            assertEquals("${t.id} dark=$dark key", theme.keyTextColor, theme.labelOn(theme.keyBackground))
            assertEquals("${t.id} dark=$dark special", theme.keyTextColor, theme.labelOn(theme.keySpecialBackground))
            assertEquals("${t.id} dark=$dark keyboard", theme.keyTextColor, theme.labelOn(theme.keyboardBackground))
            val faded = theme.fadedLabelOn(theme.keyBackground, 0.5f)
            assertTrue("${t.id} dark=$dark faded", (faded.argb ushr 24) == 0xFFL)
        }
    }

    @Test fun `floating helpers leave every other theme exactly as it was`() {
        for (theme in Presets.all + Presets.accentFallback(false)) {
            assertEquals(theme.keyBackgroundPressed, theme.floatSurface)
            assertEquals(theme.keyboardBackground, theme.onInk)
            assertEquals(theme.keyboardBackground, theme.solidBackground)
        }
        for (t in CraftedThemes.all) for (dark in listOf(false, true)) {
            val theme = t.toOmakeyTheme(dark)
            for (c in listOf(theme.floatSurface, theme.onInk, theme.solidBackground)) assertTrue(t.id, opaque(c))
            assertTrue(t.id, ThemeDerivation.contrast(theme.onInk, theme.labelOn(theme.keyboardBackground)) >= ThemeDerivation.MIN_TEXT_CONTRAST)
        }
    }

    @Test fun `isCrafted knows the three prefixes and nothing else`() {
        assertTrue(CraftedThemes.isCrafted("omanote_whatever"))
        assertTrue(CraftedThemes.isCrafted("gradient_x"))
        assertTrue(CraftedThemes.isCrafted("fun_x"))
        assertFalse(CraftedThemes.isCrafted(Presets.Dark.id))
        assertFalse(CraftedThemes.isCrafted(CustomThemePreferences.ID_PREFIX + "1"))
    }
}
