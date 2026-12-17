package dev.omakey.core.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class VoiceKeyTest {
    @Test
    fun `the symbols page's settings key becomes the microphone, same width`() {
        val settings = Layouts.Symbols1.keyForCode(SpecialKeyCode.SETTINGS)!!
        val shown = Layouts.Symbols1.withVoiceKey(available = true)
        assertNull(shown.keyForCode(SpecialKeyCode.SETTINGS))
        val mic = shown.keyForCode(SpecialKeyCode.VOICE)
        assertNotNull(mic)
        mic!!
        assertEquals(settings.widthWeight, mic.widthWeight)
    }

    @Test
    fun `no voice keyboard, no microphone`() {
        assertSame(Layouts.Symbols1, Layouts.Symbols1.withVoiceKey(available = false))
    }

    @Test
    fun `letters have no settings key to replace`() {
        assertSame(Layouts.QwertyEnUS, Layouts.QwertyEnUS.withVoiceKey(available = true))
    }
}

class VoiceSlotsTest {
    private fun shown(settings: LayoutSettings, voice: Boolean) =
        LetterDisplay.apply(Layouts.QwertyEnUS, settings, switchTargets = 1, languageLabel = "EN", digits = "0123456789", voiceAvailable = voice)

    private fun bottomCodes(layout: KeyboardLayout) = layout.rows.last().keys.map { it.code }

    @Test
    fun `left of the spacebar becomes the microphone, and emoji moves to the bar`() {
        val codes = bottomCodes(shown(LayoutSettings(emojiSlotKey = VOICE_KEY), voice = true))
        org.junit.Assert.assertTrue(SpecialKeyCode.VOICE in codes)
        org.junit.Assert.assertFalse(SpecialKeyCode.EXTENSIONS in codes)
        org.junit.Assert.assertTrue(emojiKeyInBar(VOICE_KEY, 1, voiceAvailable = true))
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
        org.junit.Assert.assertFalse(emojiKeyInBar(VOICE_KEY, 1, voiceAvailable = false))
    }

    @Test
    fun `the bar's microphone is the top-right corner`() {
        val trailing = SuggestionBarButtons.trailing(2, ",", false, voiceInBar = true, voiceAvailable = true)
        assertEquals(SuggestionBarButtons.Trailing.VOICE, trailing.last())
        org.junit.Assert.assertFalse(SuggestionBarButtons.Trailing.VOICE in SuggestionBarButtons.trailing(2, ",", false, voiceInBar = true, voiceAvailable = false))
    }

    @Test
    fun `the choice survives storage`() {
        assertEquals(VOICE_KEY, sanitizeEmojiSlotKey(VOICE_KEY))
        assertEquals(VOICE_KEY, sanitizeSpacebarSideKey(VOICE_KEY))
    }
}
