package dev.omakey.core.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SuggestionBarButtonsTest {

    private fun trailing(
        languages: Int,
        slot: String = EMOJI_SLOT_DEFAULT,
        swipe: Boolean = false,
        gestures: Boolean = true,
        choice: BarButton = BarButton.LANGUAGE,
        voice: Boolean = false,
    ) = SuggestionBarButtons.trailing(languages, slot, swipe, gestures, choice, voice)

    @Test
    fun `one language with the emoji key has no trailing button whatever the settings`() {
        for (slot in listOf(EMOJI_SLOT_DEFAULT, EMOJI_SLOT_LANGUAGE)) for (swipe in listOf(false, true)) {
            assertNull(trailing(1, slot, swipe))
            assertEquals(1, SuggestionBarButtons.count(1, slot, swipe))
        }
    }

    @Test
    fun `several languages show the language button`() {
        assertEquals(BarButton.LANGUAGE, trailing(2))
        assertEquals(2, SuggestionBarButtons.count(2, EMOJI_SLOT_DEFAULT, false))
    }

    @Test
    fun `swiping the spacebar for language hides the language button`() {
        assertNull(trailing(3, swipe = true))
    }

    @Test
    fun `language key on the keyboard leaves the bar empty`() {
        assertNull(trailing(2, EMOJI_SLOT_LANGUAGE))
        assertNull(trailing(2, EMOJI_SLOT_LANGUAGE, swipe = true))
    }

    @Test
    fun `an emoji key taken off the keyboard doesn't come back in the bar by itself`() {
        for (slot in listOf(HIDDEN_KEY, VOICE_KEY, ",")) {
            assertNull(trailing(1, slot, voice = true))
            assertEquals(1, SuggestionBarButtons.count(1, slot, false, voiceAvailable = true))
            assertEquals(BarButton.LANGUAGE, trailing(2, slot))
        }
    }

    @Test
    fun `without gestures the language button stays, since the swipe cannot work`() {
        // Accessible mode (TalkBack, or the Settings override) turns swipes off; hiding the button
        // there would leave no one-tap way to change language.
        assertEquals(BarButton.LANGUAGE, trailing(3, swipe = true, gestures = false))
    }

    @Test
    fun `a chosen emoji or clipboard button always shows`() {
        assertEquals(BarButton.EMOJI, trailing(1, choice = BarButton.EMOJI))
        assertEquals(BarButton.CLIPBOARD, trailing(3, EMOJI_SLOT_LANGUAGE, swipe = true, choice = BarButton.CLIPBOARD))
        assertEquals(2, SuggestionBarButtons.count(1, EMOJI_SLOT_DEFAULT, false, choice = BarButton.EMOJI))
    }

    @Test
    fun `a chosen microphone needs a voice keyboard, else the language rule applies`() {
        assertEquals(BarButton.VOICE, trailing(2, choice = BarButton.VOICE, voice = true))
        assertEquals(BarButton.LANGUAGE, trailing(2, choice = BarButton.VOICE, voice = false))
        assertNull(trailing(1, choice = BarButton.VOICE, voice = false))
    }

    @Test
    fun `the old voice switch becomes the voice choice`() {
        assertEquals(BarButton.VOICE, BarButton.fromStored(null, legacyVoiceInBar = true))
        assertEquals(BarButton.LANGUAGE, BarButton.fromStored(null, legacyVoiceInBar = false))
        assertEquals(BarButton.CLIPBOARD, BarButton.fromStored("CLIPBOARD", legacyVoiceInBar = true))
        assertEquals(BarButton.LANGUAGE, BarButton.fromStored("gone", legacyVoiceInBar = false))
    }
}
