package dev.omakey.app.keyboard

import dev.omakey.app.keyboard.testing.KeyboardHarness
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** The offer to fix the word before the one just finished: when it shows, what a tap changes, and
 * that nothing changes without one. */
class WordFixBehaviourTest {
    private val open = mutableListOf<KeyboardHarness>()
    private fun keyboard() = KeyboardHarness().also { open += it }
    @After fun closeAll() = open.forEach { it.close() }

    private val KeyboardHarness.offer get() = vm.uiState.value.wordFix?.let { it.typed to it.fix }
    private fun KeyboardHarness.accept() { vm.acceptWordFix(); pause(1) }

    @Test fun `offered after the next word, and changes nothing by itself`() = with(keyboard()) {
        type("a food ")
        assertNull(offer)
        type("idea ")
        assertEquals("food" to "good", offer)
        assertEquals("A food idea |", withCursor)
    }

    @Test fun `a tap changes only that word, and undo puts it back`() = with(keyboard()) {
        type("a food idea ")
        accept()
        assertEquals("A good idea |", withCursor)
        assertNull(offer)
        undo()
        assertEquals("A food idea |", withCursor)
    }

    @Test fun `typing goes on normally after a tap`() = with(keyboard()) {
        type("a food idea ")
        accept()
        type("for me ")
        assertEquals("A good idea for me |", withCursor)
    }

    @Test fun `keeps the capital, and works before a question mark`() = with(keyboard()) {
        type("pf course?")
        assertEquals("Pf" to "Of", offer)
        accept()
        assertEquals("Of course?", text.trimEnd())
    }

    @Test fun `gone at the next letter, backspace, cursor move or field`() {
        with(keyboard()) { type("a food idea "); assertNotNull(offer); type("h"); assertNull(offer) }
        with(keyboard()) { type("a food idea "); assertNotNull(offer); backspace(); assertNull(offer) }
        with(keyboard()) { type("a food idea "); assertNotNull(offer); moveCursor(2); assertNull(offer) }
        with(keyboard()) { type("a food idea "); assertNotNull(offer); openField("hello "); assertNull(offer) }
    }

    @Test fun `a tap does nothing once the text is something else`() = with(keyboard()) {
        type("a food idea ")
        input.deleteSurroundingText(5, 0)
        accept()
        assertEquals("A food |", withCursor)
    }

    @Test fun `a word that was put back or chosen is not questioned`() {
        with(keyboard()) {
            type("i am gere ")
            assertEquals("I am here |", withCursor)
            backspace()
            type(" now ")
            assertEquals("I am gere now |", withCursor)
            assertNull(offer)
        }
        with(keyboard()) {
            type("a ")
            pick("food")
            type("idea ")
            assertEquals("A food idea |", withCursor)
            assertNull(offer)
        }
    }

    @Test fun `never in a password or web address field`() = with(keyboard()) {
        openField("", android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI)
        type("a food idea ")
        assertNull(offer)
    }

    @Test fun `a fixed unknown word leaves nothing in the learned words`() = with(keyboard()) {
        type("a fopd ")
        type("idea ")
        assertEquals("fopd" to "good", offer)
        accept()
        assertNull(runBlocking { wordDao.findExact("en_US", "fopd") })
    }
}
