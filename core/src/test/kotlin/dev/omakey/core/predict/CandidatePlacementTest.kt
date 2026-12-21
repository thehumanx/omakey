package dev.omakey.core.predict

import dev.omakey.core.layout.NumberPads
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CandidatePlacementTest {
    private fun onKeys(
        settingOn: Boolean = true,
        accessibleMode: Boolean = false,
        wordInFocus: Boolean = true,
        translitComposing: Boolean = false,
        layoutId: String = "qwerty",
        emojiSearchOpen: Boolean = false,
    ) = CandidatePlacement.onKeys(settingOn, accessibleMode, wordInFocus, translitComposing, layoutId, emojiSearchOpen)

    @Test fun `a word in focus puts its candidates on the keys`() = assertTrue(onKeys())

    @Test fun `with no word in focus the keys stay clear`() = assertFalse(onKeys(wordInFocus = false))

    @Test fun `turned off keeps the bar`() = assertFalse(onKeys(settingOn = false))

    @Test fun `accessible mode keeps them tappable in the bar`() = assertFalse(onKeys(accessibleMode = true))

    @Test fun `transliteration keeps its own strip`() = assertFalse(onKeys(translitComposing = true))

    @Test fun `no number pad and no emoji search`() {
        NumberPads.IDS.forEach { assertFalse(it, onKeys(layoutId = it)) }
        assertFalse(onKeys(emojiSearchOpen = true))
    }

    @Test fun `a next word follows the candidate`() =
        assertEquals("this" to "thanks", CandidatePlacement.followingContext("this", "thanks"))

    @Test fun `a split candidate is followed after its second word`() =
        assertEquals("is" to "this", CandidatePlacement.followingContext("this is", "thanks"))

    // "you" typed: the list is [you, your, …] and "you" is already on screen. The first swipe down
    // used to land on "you" and change nothing (developer report, 2026-12-21).
    @Test
    fun `swipe down skips a choice that is already on screen`() {
        assertEquals(1, CandidatePlacement.nextDifferent(listOf("you", "your", "yours"), -1, "you"))
        assertEquals(2, CandidatePlacement.nextDifferent(listOf("you", "your", "yours"), 1, "your"))
    }

    @Test
    fun `swipe down moves to the first choice when it changes the word`() {
        assertEquals(0, CandidatePlacement.nextDifferent(listOf("happy", "hapt"), -1, "happt"))
    }

    @Test
    fun `swipe down at the end, or with nothing else to offer, changes nothing`() {
        assertNull(CandidatePlacement.nextDifferent(listOf("you", "your"), 1, "your"))
        assertNull(CandidatePlacement.nextDifferent(listOf("you"), -1, "you"))
        assertNull(CandidatePlacement.nextDifferent(emptyList(), -1, "you"))
    }

    @Test
    fun `the middle is blank only while space keeps the word as it stands`() {
        assertTrue(CandidatePlacement.blankActive(cycleIndex = -1, active = "you", onScreen = "you"))
        assertFalse(CandidatePlacement.blankActive(cycleIndex = -1, active = "happy", onScreen = "happt"))
        // Swiped back to it: it is a choice the user picked, so it shows.
        assertFalse(CandidatePlacement.blankActive(cycleIndex = 0, active = "you", onScreen = "you"))
        assertFalse(CandidatePlacement.blankActive(cycleIndex = -1, active = null, onScreen = "you"))
    }
}
