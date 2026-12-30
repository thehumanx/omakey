package dev.omakey.app.keyboard

import dev.omakey.app.keyboard.testing.KeyboardHarness
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The next word is guessed from what this person types, not only from the bundled model ("the
 * prediction should be based on what the user has typed no?", developer, 2026-12-30). */
class OwnWordPairsTest {
    private val board = KeyboardHarness()
    @After fun close() = board.close()

    private val learned get() = board.wordDao.pairs.values.map { it.previous to it.word }

    private fun say(text: String, inputType: Int = android.text.InputType.TYPE_CLASS_TEXT) {
        board.openField("", inputType)
        board.type(text)
    }

    private fun guessesAfter(text: String): List<String> {
        say(text)
        return board.vm.uiState.value.nextWords.ifEmpty { board.suggestions }
    }

    @Test fun `what the user types next becomes the guess`() {
        assertFalse("banana" in guessesAfter("we love "))
        repeat(4) { say("we love banana bread today ") }
        val guesses = guessesAfter("we love ")
        assertTrue("$guesses", "banana" in guesses.take(3))
    }

    @Test fun `not across a full stop, and not the word before a mark`() {
        repeat(2) { say("we love. banana bread, today ") }
        assertFalse("$learned", ("love" to "banana") in learned)
        assertFalse("$learned", ("bread" to "today") in learned)
        assertTrue("$learned", ("banana" to "bread") in learned)
    }

    @Test fun `nothing from a password field`() {
        say("we love banana bread today ", android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD)
        assertEquals(emptyList<Any>(), learned)
    }

    @Test fun `a word taken back is not learned`() {
        board.type("we love banana ")
        board.backspace(8)
        board.type("bread today now ")
        assertFalse("$learned", learned.any { it.second == "banana" })
    }

    @Test fun `a typo is not a habit`() {
        board.autocorrectPreferences.setAutocorrectEnabled(false)
        repeat(3) { say("we love bananq bread today ") }
        assertFalse("$learned", learned.any { "bananq" in listOf(it.first, it.second) })
    }

    @Test fun `a picked next word counts as typed`() {
        board.type("we love ")
        board.pickNext("it")
        board.type("so much ")
        assertTrue("$learned", ("love" to "it") in learned)
        assertTrue("$learned", ("we" to "love") in learned)
    }

    @Test fun `a word with an apostrophe is learned whole`() {
        say("i don't care about it ")
        assertTrue("$learned", ("don't" to "care") in learned)
        assertFalse("$learned", learned.any { it.first == "t" || it.second == "t" || it.second == "don" })
    }

    @Test fun `explicit words are never guessed, even from the user's own typing`() {
        repeat(6) { say("we love porn sites today ") }
        val guesses = guessesAfter("we love ")
        assertFalse("$guesses", "porn" in guesses)
    }
}
