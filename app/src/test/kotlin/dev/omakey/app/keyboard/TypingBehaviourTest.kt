package dev.omakey.app.keyboard

import dev.omakey.app.keyboard.testing.KeyboardHarness
import dev.omakey.core.layout.SpecialKeyCode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins what typing does today, end to end through [KeyboardViewModel]: the text in the field, the
 * cursor (the `|`), and where it matters the suggestions and shift. Written from the keyboard's
 * behaviour on 2026-12-22, before its typing rules move out of the view model; a refactor that
 * changes any of these changed what the user sees.
 *
 * Runs on the shipping English model, so a model or ranking change can move a suggestion here.
 * That is a deliberate change to re-pin, the way GoldenBehaviourTest is, never a reason to loosen.
 */
class TypingBehaviourTest {
    private val open = mutableListOf<KeyboardHarness>()
    private fun keyboard(autocorrect: Boolean = true, configure: KeyboardHarness.Settings.() -> Unit = {}) =
        KeyboardHarness(autocorrect = autocorrect, configure = configure).also { open += it }

    @After fun closeAll() = open.forEach { it.close() }

    // --- capitals ------------------------------------------------------------------------------

    @Test fun `an empty field starts with shift on and capitalises the first word`() = with(keyboard()) {
        assertTrue(shiftOn)
        type("hello")
        assertEquals("Hello|", withCursor)
        assertFalse(shiftOn)
    }

    @Test fun `a sentence end turns shift back on`() = with(keyboard()) {
        type("hi. ")
        assertEquals("Hi. |", withCursor)
        assertTrue(shiftOn)
    }

    @Test fun `lone i becomes I and im becomes I'm`() = with(keyboard()) {
        type("i ")
        assertEquals("I |", withCursor)
        type("im ")
        assertEquals("I I'm |", withCursor)
    }

    // --- autocorrect at the space --------------------------------------------------------------

    @Test fun `a typo is corrected at the space`() = with(keyboard()) {
        type("teh ")
        assertEquals("The |", withCursor)
        assertEquals(listOf("The", "Ten", "Try", "Feb", "Reg", "Teh"), suggestions)
    }

    @Test fun `with autocorrect off the typo stays and is offered fixes`() = with(keyboard(autocorrect = false)) {
        type("teh ")
        assertEquals("Teh |", withCursor)
        assertEquals("The", suggestions.first())
    }

    @Test fun `backspace right after a correction takes it back, and the next space keeps it`() = with(keyboard()) {
        type("teh ")
        backspace()
        assertEquals("Teh|", withCursor)
        space()
        assertEquals("Teh |", withCursor)
    }

    // --- swipes on the word in focus -----------------------------------------------------------

    @Test fun `swipe down on a word in progress puts in the first choice with a space`() = with(keyboard()) {
        type("helo")
        swipeDown()
        assertEquals("Help |", withCursor)
        swipeDown()
        assertEquals("Hell |", withCursor)
        swipeUp()
        assertEquals("Help |", withCursor)
    }

    @Test fun `swipe down on a finished word cycles its choices in place`() = with(keyboard()) {
        type("helo ")
        assertEquals("Help |", withCursor)
        swipeDown()
        assertEquals("Hell |", withCursor)
    }

    @Test fun `a finished word that splits in two cycles back to what was typed`() = with(keyboard()) {
        type("plotholws ")
        assertEquals("Plotholws |", withCursor)
        swipeDown()
        assertEquals("plot holes |", withCursor)
        swipeDown()
        assertEquals("Plotholws |", withCursor)
    }

    @Test fun `a word in progress that splits in two is finished with its space and keeps cycling`() = with(keyboard()) {
        type("plotholws")
        assertEquals(listOf("plot holes", "Plotholws"), suggestions)
        swipeDown()
        assertEquals("plot holes |", withCursor)
        // The end of the list: no wrap, the swipe changes nothing (CandidatePlacement.nextDifferent).
        swipeDown()
        assertEquals("Plotholws |", withCursor)
    }

    @Test fun `swipe up after a split goes back to what was typed`() = with(keyboard()) {
        type("plotholws")
        swipeDown()
        swipeUp()
        assertEquals("Plotholws |", withCursor)
    }

    @Test fun `a missing space found while typing cycles back too`() = with(keyboard()) {
        type("thisbis")
        swipeDown()
        assertEquals("this is |", withCursor)
        swipeDown()
        assertEquals("Thisbis |", withCursor)
    }

    @Test fun `tapping a split choice in the bar finishes it with its space`() = with(keyboard()) {
        type("plotholws")
        pick("plot holes")
        assertEquals("plot holes |", withCursor)
    }

    @Test fun `swipe down on a correct word offers the next choice, not the word again`() = with(keyboard()) {
        type("you")
        swipeDown()
        assertEquals("Your |", withCursor)
    }

    // --- picking from the bar ------------------------------------------------------------------

    @Test fun `a picked word gets its space, and a space typed by habit is swallowed`() = with(keyboard()) {
        type("yo")
        assertEquals("You", suggestions.first())
        pick("You")
        assertEquals("You |", withCursor)
        space()
        assertEquals("You |", withCursor)
    }

    // --- spaces and punctuation ----------------------------------------------------------------

    @Test fun `swipe right is a space`() = with(keyboard()) {
        type("hello")
        swipeRight()
        assertEquals("Hello |", withCursor)
    }

    @Test fun `a comma after a word's space goes against the word (issue 29)`() = with(keyboard()) {
        type("hello")
        swipeRight()
        type(",")
        assertEquals("Hello, |", withCursor)
    }

    @Test fun `two quick spaces make a full stop and turn shift on`() = with(keyboard()) {
        type("hello")
        space()
        space()
        assertEquals("Hello. |", withCursor)
        assertTrue(shiftOn)
        type("you")
        assertEquals("Hello. You|", withCursor)
    }

    @Test fun `two slow spaces stay two spaces`() = with(keyboard()) {
        type("hello")
        pause(2000)
        space()
        pause(2000)
        space()
        assertEquals("Hello  |", withCursor)
    }

    @Test fun `space after punctuation adds a space when switched on`() = with(keyboard(configure = { autocorrect.setAutoSpaceAfterPunctuation(true) })) {
        type("hi,")
        assertEquals("Hi, |", withCursor)
        type("there")
        assertEquals("Hi, there|", withCursor)
    }

    @Test fun `enter types a newline`() = with(keyboard()) {
        type("hello")
        tap(SpecialKeyCode.ENTER)
        assertEquals("Hello\n|", withCursor)
    }

    // --- deleting ------------------------------------------------------------------------------

    @Test fun `backspace deletes characters`() = with(keyboard()) {
        type("hello")
        backspace(2)
        assertEquals("Hel|", withCursor)
    }

    @Test fun `swipe left deletes the word, then the next`() = with(keyboard()) {
        type("one two")
        swipeLeft()
        assertEquals("One |", withCursor)
        swipeLeft()
        assertEquals("|", withCursor)
        assertTrue(shiftOn)
    }

    @Test fun `a finished word can be resumed after backspacing its space`() = with(keyboard()) {
        type("pack")
        space()
        backspace()
        assertEquals("Pack|", withCursor)
        type("age")
        assertEquals("Package|", withCursor)
    }

    // --- the cursor ----------------------------------------------------------------------------

    @Test fun `typing after moving the cursor into a word types there`() = with(keyboard()) {
        type("hello")
        moveCursor(2)
        assertEquals("He|llo", withCursor)
        type("x")
        assertEquals("Hex|llo", withCursor)
    }

    // --- another field ------------------------------------------------------------------------
    // The next field already ends in a space: that is when what the last field's word boundary
    // left pending would act on it (it is checked against the text before the cursor).

    @Test fun `a picked word's space doesn't swallow the first space in the next field`() = with(keyboard()) {
        type("yo")
        pick("You")
        openField("abc ")
        space()
        assertEquals("abc  |", withCursor)
    }

    @Test fun `a word's space doesn't pull a comma typed first in the next field`() = with(keyboard()) {
        type("hello")
        space()
        openField("abc ")
        type(",")
        assertEquals("abc ,|", withCursor)
    }

    @Test fun `a space just before switching doesn't make a full stop in the next field`() = with(keyboard()) {
        type("hello")
        space()
        openField("abc ")
        space()
        assertEquals("abc  |", withCursor)
    }
}
