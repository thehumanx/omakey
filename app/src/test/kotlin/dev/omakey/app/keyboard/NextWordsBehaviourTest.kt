package dev.omakey.app.keyboard

import dev.omakey.app.keyboard.testing.KeyboardHarness
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** With word candidates on the keys, the bar guesses the next word. It must follow the word in the
 * text: "Not nerdy enough" once guessed "sex, draft, edges", what follows "rough", which was only
 * another reading of "enough" (developer report, 2026-12-30). */
class NextWordsBehaviourTest {
    private val board = KeyboardHarness()
    @After fun close() = board.close()

    private val next get() = board.vm.uiState.value.nextWords

    @Test fun `guesses follow the finished word, not another reading of it`() {
        board.type("not nerdy enough ")
        assertEquals(listOf("rough"), board.suggestions)
        assertTrue("$next", "to" in next && "for" in next)
        assertFalse("$next", "draft" in next || "edges" in next)
    }

    @Test fun `once swiped to, the other reading is the word in the text`() {
        board.type("not nerdy enough ")
        board.swipeDown()
        assertEquals("Not nerdy rough |", board.withCursor)
        assertTrue("$next", "draft" in next)
        board.swipeUp()
        assertEquals("Not nerdy enough |", board.withCursor)
        assertTrue("$next", "to" in next && "draft" !in next)
    }

    @Test fun `after an autocorrect they follow the corrected word`() {
        board.type("not nerdy enoguh ")
        assertEquals("Not nerdy enough |", board.withCursor)
        assertTrue("$next", "to" in next)
    }

    @Test fun `an emoji from the panel leaves no choices for the word before it`() {
        board.type("not nerdy enough ")
        board.vm.extensionHost.insertText("🥸")
        board.pause(1)
        assertEquals("Not nerdy enough 🥸|", board.withCursor)
        assertFalse(board.vm.uiState.value.suggestionsAreCandidates)
        assertFalse("${board.suggestions}", "rough" in board.suggestions)
    }

    @Test fun `a word with an apostrophe is one word`() {
        for ((typed, like) in listOf("i don't " to "know", "we can't " to "do", "it's " to "a", "i'm " to "not", "that's " to "the", "they're " to "not")) {
            board.openField("")
            board.type(typed)
            assertTrue("$typed ${board.suggestions} $next", like in (if (board.vm.uiState.value.suggestionsAreCandidates) next else board.suggestions))
            // Whatever a swipe offers, it is for the whole word: "it's" once became "it'a".
            board.swipeDown()
            assertFalse(board.withCursor, "'a" in board.text)
        }
    }

    @Test fun `a quote mark does not join two words`() {
        board.type("he said 'teh ")
        assertEquals("He said 'the |", board.withCursor)
        board.openField("")
        board.type("don't")
        board.backspace(2)
        board.type("'t ")
        assertEquals("Don't |", board.withCursor)
        assertTrue("$next ${board.suggestions}", "know" in board.suggestions + next)
        // Taking the apostrophe away leaves an ordinary word again.
        board.openField("")
        board.type("we'")
        board.backspace()
        board.type("nt ")
        assertEquals("Went |", board.withCursor)
    }

    @Test fun `a contraction is finished as typed`() {
        for (word in listOf("we'll", "you've", "didn't", "she'd", "john's", "y'all")) {
            board.openField("")
            board.type("so $word ")
            assertEquals("So $word |", board.withCursor)
        }
    }

    @Test fun `a real word being typed is kept when a guess is tapped`() {
        board.type("fan")
        assertEquals("Can", board.suggestions.first())
        assertFalse("$next", "you" in next && "help" in next)
        val guess = next.first()
        board.vm.onNextWordAccepted(guess)
        board.pause(1)
        assertEquals("Fan $guess |", board.withCursor)
    }

    @Test fun `a half typed word is still completed by the tap`() {
        board.type("happ")
        assertEquals("Happy", board.suggestions.first())
        val guess = next.first()
        board.vm.onNextWordAccepted(guess)
        board.pause(1)
        assertEquals("Happy $guess |", board.withCursor)
    }
}
