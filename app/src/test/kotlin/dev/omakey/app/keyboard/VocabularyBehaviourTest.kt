package dev.omakey.app.keyboard

import dev.omakey.app.keyboard.testing.KeyboardHarness
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins what swipe up does to the user's words today (2026-12-22): learn, unlearn, take a
 * dictionary word out, put it back, keep a common word. The text, the banner, and where the word
 * ended up: the autocorrect index, the stored dictionary, the removed list.
 */
class VocabularyBehaviourTest {
    private val open = mutableListOf<KeyboardHarness>()
    private fun keyboard(autocorrect: Boolean = true) = KeyboardHarness(autocorrect = autocorrect).also { open += it }
    @After fun closeAll() = open.forEach { it.close() }

    private fun KeyboardHarness.stored(word: String) = runBlocking { wordDao.findExact("en_US", word) }
    private fun KeyboardHarness.removed() = blockedWords.settings.value.removedOf("en_US")

    @Test fun `swipe up learns an unknown word, and again unlearns it`() = with(keyboard()) {
        type("bibek")
        swipeUp()
        assertEquals("Bibek|", withCursor)
        assertEquals(listOf("Bibek learned"), banners)
        assertTrue(autocorrectIndex.isUserAdded("bibek"))
        assertNotNull(stored("bibek"))

        swipeUp()
        assertEquals(listOf("Bibek learned", "Bibek unlearned"), banners)
        assertFalse(autocorrectIndex.isUserAdded("bibek"))
        assertNull(stored("bibek"))
    }

    @Test fun `a learned word is kept, not corrected, the next time`() = with(keyboard()) {
        type("bibek ")
        swipeUp()
        type("bibek ")
        assertEquals("Bibek Bibek |", withCursor)
    }

    @Test fun `swipe up takes a dictionary word out, and again puts it back`() = with(keyboard(autocorrect = false)) {
        type("amd")
        swipeUp()
        assertEquals(listOf("Amd removed from the dictionary"), banners)
        assertEquals(setOf("amd"), removed())
        swipeUp()
        assertEquals(listOf("Amd removed from the dictionary", "Amd is back in the dictionary"), banners)
        assertEquals(emptySet<String>(), removed())
    }

    @Test fun `a removed word is corrected like a typo`() = with(keyboard()) {
        type("amd")
        swipeUp()
        backspace(3)
        type("amd ")
        assertEquals("And |", withCursor)
    }

    @Test fun `one of the most common words is kept`() = with(keyboard()) {
        type("the")
        swipeUp()
        assertEquals(listOf("The is a common word, kept"), banners)
        assertEquals(emptySet<String>(), removed())
    }

    @Test fun `a dictionary word with capitals of its own is saved as written`() = with(keyboard()) {
        type("hello iPhone")
        swipeUp()
        assertEquals(listOf("iPhone learned"), banners)
        assertEquals("iPhone", engine.spellingOf("iphone"))
    }

    @Test fun `a slip that is a rare word is fixed, and putting it back keeps it`() = with(keyboard()) {
        type("i am gere ")
        assertEquals("I am here |", withCursor)
        backspace()
        type(" now i am gere ")
        assertTrue(withCursor, withCursor.endsWith("i am gere |", ignoreCase = true))
    }

    @Test fun `swipe up on a rare word just put back saves it, never removes it`() = with(keyboard()) {
        type("i am gere ")
        swipeUp() // puts it back
        assertEquals("I am gere |", withCursor)
        assertEquals(emptyList<String>(), banners)
        swipeUp() // saves it
        assertEquals(listOf("gere learned"), banners)
        assertTrue(removed().isEmpty())
        assertNotNull(stored("gere"))
    }
}
