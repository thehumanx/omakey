package dev.omakey.core.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LeftKeyHoldTest {
    private fun letters(slot: String, side: String = DEFAULT_SPACEBAR_SIDE_KEY) = LetterDisplay.apply(
        Layouts.QwertyEnUS, LayoutSettings(emojiSlotKey = slot, spacebarSideKey = side),
        switchTargets = 2, languageLabel = "EN", digits = "0123456789", voiceAvailable = true,
    )

    private fun held(letters: KeyboardLayout, slot: SymbolsSlot, code: Int): Int? =
        LeftKeyHold.target(letters, Layouts.Symbols1.withSymbolsSlot(slot, 2, voiceAvailable = true), code)

    @Test
    fun `holding the left key does what the symbols page has there`() {
        assertEquals(SpecialKeyCode.VOICE, held(letters(EMOJI_SLOT_DEFAULT), SymbolsSlot.VOICE, SpecialKeyCode.EXTENSIONS))
        assertEquals(SpecialKeyCode.SETTINGS, held(letters(EMOJI_SLOT_LANGUAGE), SymbolsSlot.SETTINGS, SpecialKeyCode.LANGUAGE))
        assertEquals(SpecialKeyCode.LANGUAGE, held(letters(VOICE_KEY), SymbolsSlot.LANGUAGE, SpecialKeyCode.VOICE))
        assertEquals(SpecialKeyCode.EXTENSIONS, held(letters(","), SymbolsSlot.EMOJI, SpecialKeyCode.EMOJI_SLOT_CHARACTER))
    }

    @Test
    fun `the same key in both places keeps its own hold`() {
        assertNull(held(letters(EMOJI_SLOT_LANGUAGE), SymbolsSlot.LANGUAGE, SpecialKeyCode.LANGUAGE))
        assertNull(held(letters(EMOJI_SLOT_DEFAULT), SymbolsSlot.EMOJI, SpecialKeyCode.EXTENSIONS))
    }

    @Test
    fun `with no left key, holding the symbols key is still just that`() {
        assertNull(held(letters(HIDDEN_KEY), SymbolsSlot.VOICE, SpecialKeyCode.SYMBOLS))
    }

    @Test
    fun `a microphone right of the spacebar is not the left key`() {
        assertNull(held(letters(EMOJI_SLOT_DEFAULT, side = VOICE_KEY), SymbolsSlot.EMOJI, SpecialKeyCode.VOICE))
        assertNull(held(letters(EMOJI_SLOT_DEFAULT, side = VOICE_KEY), SymbolsSlot.SETTINGS, SpecialKeyCode.VOICE))
    }

    @Test
    fun `other keys are not the left key`() {
        for (code in listOf('a'.code, SpecialKeyCode.SPACE, SpecialKeyCode.ENTER)) {
            assertNull(held(letters(EMOJI_SLOT_DEFAULT), SymbolsSlot.VOICE, code))
        }
    }
}
