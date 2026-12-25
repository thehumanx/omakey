package dev.omakey.app.keyboard

import dev.omakey.core.layout.KeyboardPlacement
import dev.omakey.core.theme.ColorSpec
import dev.omakey.core.theme.Presets
import dev.omakey.core.theme.crafted.CraftedThemes
import dev.omakey.core.theme.crafted.toOmakeyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The system navigation bar continues the keyboard: its colour, and buttons that show on it. */
class NavBarStyleTest {

    @Test fun `a light keyboard gets its own colour and dark buttons`() {
        val style = navBarStyle(Presets.Light, KeyboardPlacement.DOCKED)
        assertEquals(NavBarStyle(Presets.Light.keyboardBackground, darkButtons = true), style)
    }

    @Test fun `a dark keyboard gets its own colour and light buttons`() {
        val style = navBarStyle(Presets.Dark, KeyboardPlacement.DOCKED)
        assertEquals(NavBarStyle(Presets.Dark.keyboardBackground, darkButtons = false), style)
    }

    @Test fun `every crafted theme uses its solid base, not its clear background`() {
        for (crafted in CraftedThemes.all) for (dark in listOf(false, true)) {
            val style = navBarStyle(crafted.toOmakeyTheme(dark), KeyboardPlacement.DOCKED)
            assertEquals("${crafted.id} dark=$dark", NavBarStyle(crafted.palette(dark).base, darkButtons = !dark), style)
        }
    }

    @Test fun `the buttons follow the background, whatever the theme calls itself`() {
        val theme = Presets.Dark.copy(keyboardBackground = ColorSpec(0xFFFFFFFF))
        assertEquals(true, navBarStyle(theme, KeyboardPlacement.DOCKED)?.darkButtons)
    }

    @Test fun `a see-through background still gives a solid bar`() {
        val theme = Presets.Light.copy(keyboardBackground = ColorSpec(0x00E6E8EF))
        assertEquals(ColorSpec(0xFFE6E8EF), navBarStyle(theme, KeyboardPlacement.DOCKED)?.color)
    }

    @Test fun `one-handed matches docked, floating is left to the system`() {
        val docked = navBarStyle(Presets.Light, KeyboardPlacement.DOCKED)
        assertEquals(docked, navBarStyle(Presets.Light, KeyboardPlacement.ONE_HANDED_LEFT))
        assertEquals(docked, navBarStyle(Presets.Light, KeyboardPlacement.ONE_HANDED_RIGHT))
        assertNull(navBarStyle(Presets.Light, KeyboardPlacement.FLOATING))
    }
}
