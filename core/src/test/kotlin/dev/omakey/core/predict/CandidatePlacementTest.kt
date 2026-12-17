package dev.omakey.core.predict

import dev.omakey.core.layout.NumberPads
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
}
