package dev.omakey.core.layout

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceSlotsTest {
    private fun shown(settings: LayoutSettings, voice: Boolean) =
        LetterDisplay.apply(Layouts.QwertyEnUS, settings, switchTargets = 1, languageLabel = "EN", digits = "0123456789", voiceAvailable = voice)

    private fun bottomCodes(layout: KeyboardLayout) = layout.rows.last().keys.map { it.code }

    @Test
    fun `left of the spacebar becomes the microphone`() {
        val codes = bottomCodes(shown(LayoutSettings(emojiSlotKey = VOICE_KEY), voice = true))
        org.junit.Assert.assertTrue(SpecialKeyCode.VOICE in codes)
        org.junit.Assert.assertFalse(SpecialKeyCode.EXTENSIONS in codes)
    }

    @Test
    fun `right of the spacebar becomes the microphone`() {
        val bottom = shown(LayoutSettings(spacebarSideKey = VOICE_KEY), voice = true).rows.last().keys
        val space = bottom.indexOfFirst { it.code == SpecialKeyCode.SPACE }
        assertEquals(SpecialKeyCode.VOICE, bottom[space + 1].code)
        assertEquals(KeyType.SPECIAL, bottom[space + 1].keyType)
    }

    @Test
    fun `one microphone at most`() {
        val codes = bottomCodes(shown(LayoutSettings(emojiSlotKey = VOICE_KEY, spacebarSideKey = VOICE_KEY), voice = true))
        assertEquals(1, codes.count { it == SpecialKeyCode.VOICE })
    }

    @Test
    fun `no voice keyboard, the slots keep their keys`() {
        val codes = bottomCodes(shown(LayoutSettings(emojiSlotKey = VOICE_KEY, spacebarSideKey = VOICE_KEY), voice = false))
        org.junit.Assert.assertFalse(SpecialKeyCode.VOICE in codes)
        org.junit.Assert.assertTrue(SpecialKeyCode.EXTENSIONS in codes)
    }

    @Test
    fun `the choice survives storage`() {
        assertEquals(VOICE_KEY, sanitizeEmojiSlotKey(VOICE_KEY))
        assertEquals(VOICE_KEY, sanitizeSpacebarSideKey(VOICE_KEY))
    }
}
