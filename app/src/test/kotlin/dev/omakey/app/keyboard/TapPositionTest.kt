package dev.omakey.app.keyboard

import dev.omakey.app.keyboard.testing.KeyboardHarness
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** Where in the key a finger landed reaches autocorrect, and never the wrong letter of the word. */
class TapPositionTest {
    private val board = KeyboardHarness()
    @After fun close() = board.close()

    /** "wprk": p tapped by its left edge is an o; in its right half it says nothing of the kind. */
    private fun typed(dx: Float, start: String = ""): String {
        board.openField("")
        board.type("i ${start}w")
        board.tapAt('p', dx, 0f)
        board.type("rk ")
        return board.text
    }

    @Test fun `a tap at the edge is read for the key beside it`() {
        board.openField("")
        board.type("we ")
        // "cat" or "car": the last letter alone can't say; where it landed can.
        board.type("ca")
        board.tapAt('y', -0.48f, 0f)
        val towardsT = board.suggestions
        board.openField("")
        board.type("we ca")
        board.tapAt('y', 0.48f, 0f)
        assertNotEquals("the position changed nothing", towardsT, board.suggestions)
    }

    @Test fun `deleting letters deletes their positions too`() {
        val plain = typed(-0.45f)
        board.openField("")
        board.type("i w")
        // A stray letter with a wild position, taken back: it must not count for the next letter.
        board.tapAt('q', 0.5f, 0.5f)
        board.backspace()
        board.tapAt('p', -0.45f, 0f)
        board.type("rk ")
        assertEquals(plain, board.text)
    }

    @Test fun `a real word stays, wherever it was tapped`() {
        board.type("i ")
        for (c in "like") board.tapAt(c, 0.45f, 0.45f)
        board.space()
        assertEquals("I like |", board.withCursor)
    }
}
