package dev.omakey.core.layout

import dev.omakey.core.locale.KeyboardLocale
import dev.omakey.core.locale.LanguageProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LetterDisplayTest {
    private fun shown(settings: LayoutSettings, switchTargets: Int = 1) = LetterDisplay.apply(
        KeyboardLocale.Default.letterLayout, settings, switchTargets, "EN - QWERTY", LanguageProfile.WESTERN_DIGITS,
    )

    @Test
    fun `the spacebar label follows the setting`() {
        val omakey = shown(LayoutSettings(spacebarLabel = SpacebarLabel.OMAKEY))
        assertTrue(omakey.rows.flatMap { it.keys }.any { it.label == "omakey" })
    }

    @Test
    fun `the keys beside the spacebar are the chosen ones`() {
        val layout = shown(LayoutSettings(spacebarSideKey = "!", emojiSlotKey = "?"))
        val bottom = layout.rows.last().keys.map { it.label }
        assertTrue(bottom.toString(), "!" in bottom && "?" in bottom)
    }

    @Test
    fun `defaults match the bundled layout apart from the label`() {
        assertEquals(
            KeyboardLocale.Default.letterLayout.rows.size,
            shown(LayoutSettings()).rows.size,
        )
    }
}
