package dev.omakey.core.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The quick-settings Theme tile cycles Plain → Wallpaper → the theme you picked → Plain; the
 * Light / dark tile cycles Phone → Light → Dark on whichever of those is on (2026-12-04).
 */
class ThemeCycleTest {

    private val plainAndWallpaper = listOf(Presets.Auto, Presets.Accent)
    private val aurora = Presets.Dark.copy(id = "omanote_aurora", name = "Aurora")
    private val mine = Presets.Dark.copy(id = CustomThemePreferences.ID_PREFIX + "a", name = "Mine")

    @Test fun `plain, then wallpaper, then the picked theme, then plain again`() {
        assertEquals(Presets.Accent.id, nextTheme(Presets.Auto.id, plainAndWallpaper, aurora).id)
        assertEquals(aurora.id, nextTheme(Presets.Accent.id, plainAndWallpaper, aurora).id)
        assertEquals(Presets.Auto.id, nextTheme(aurora.id, plainAndWallpaper, aurora).id)
    }

    @Test fun `a custom theme is the picked theme like any other`() {
        assertEquals(mine.id, nextTheme(Presets.Accent.id, plainAndWallpaper, mine).id)
    }

    @Test fun `with nothing picked yet it is plain and wallpaper alone`() {
        assertEquals(Presets.Auto.id, nextTheme(Presets.Accent.id, plainAndWallpaper, null).id)
    }

    @Test fun `without wallpaper colours on older Android it is plain and the picked theme`() {
        assertEquals(aurora.id, nextTheme(Presets.Auto.id, listOf(Presets.Auto), aurora).id)
    }

    @Test fun `the old Light and Dark presets count as plain`() {
        assertEquals(Presets.Accent.id, nextTheme(Presets.Light.id, plainAndWallpaper, aurora).id)
        assertEquals(Presets.Accent.id, nextTheme(Presets.Dark.id, plainAndWallpaper, aurora).id)
    }

    @Test fun `an unknown current theme starts again at plain`() {
        assertEquals(Presets.Auto.id, nextTheme("gone", plainAndWallpaper, null).id)
    }

    @Test fun `light and dark cycle phone, light, dark`() {
        assertEquals(ThemeMode.LIGHT, ThemeMode.PHONE.next())
        assertEquals(ThemeMode.DARK, ThemeMode.LIGHT.next())
        assertEquals(ThemeMode.PHONE, ThemeMode.DARK.next())
        assertTrue(ThemeMode.PHONE.isDark(systemDark = true))
        assertFalse(ThemeMode.PHONE.isDark(systemDark = false))
        assertFalse(ThemeMode.LIGHT.isDark(systemDark = true))
        assertTrue(ThemeMode.DARK.isDark(systemDark = false))
    }

    @Test fun `people on the old Light, Dark and Auto keep their look`() {
        // Light → Plain + Light, Dark → Plain + Dark, Auto → Plain + Phone: nothing changes on update.
        assertEquals(ThemeMode.LIGHT, ThemeMode.loadFrom(storedName = null, storedThemeId = Presets.Light.id))
        assertEquals(ThemeMode.DARK, ThemeMode.loadFrom(null, Presets.Dark.id))
        assertEquals(ThemeMode.PHONE, ThemeMode.loadFrom(null, Presets.Auto.id))
        assertEquals(ThemeMode.PHONE, ThemeMode.loadFrom(null, "omanote_aurora"))
        assertEquals(ThemeMode.DARK, ThemeMode.loadFrom("DARK", Presets.Light.id))
        assertEquals(ThemeMode.PHONE, ThemeMode.loadFrom("NONSENSE", Presets.Auto.id))
        assertSame(Presets.Auto, plainFor(Presets.Light))
        assertSame(Presets.Auto, plainFor(Presets.Dark))
        assertSame(aurora, plainFor(aurora))
    }

    @Test fun `what counts as built in, and what the tile calls it`() {
        assertTrue(isBuiltInTheme(Presets.Auto.id))
        assertTrue(isBuiltInTheme(Presets.Accent.id))
        assertFalse(isBuiltInTheme(aurora.id))
        assertFalse(isBuiltInTheme(mine.id))
        assertEquals("Plain", themeDisplayName(Presets.Auto))
        assertEquals("Wallpaper", themeDisplayName(Presets.Accent))
        assertEquals("Aurora", themeDisplayName(aurora))
        assertNull(pickedFrom(storedPicked = null, current = Presets.Auto))
        assertEquals(aurora, pickedFrom(storedPicked = null, current = aurora))
        assertEquals(mine, pickedFrom(storedPicked = mine, current = Presets.Auto))
    }
}
