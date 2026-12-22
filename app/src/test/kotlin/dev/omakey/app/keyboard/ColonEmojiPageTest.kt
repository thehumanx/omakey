package dev.omakey.app.keyboard

import dev.omakey.app.keyboard.testing.KeyboardHarness
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Typing ":smil" shows its emoji on the Suggestions page of the bar, so the bar turns there from
 * whichever page was open, and turns back once the emoji search ends (developer's request,
 * 2026-12-22). Only the colon turns it: an ordinary word leaves the bar where it is (6a2cdad).
 */
class ColonEmojiPageTest {
    private val open = mutableListOf<KeyboardHarness>()
    private fun keyboard() = KeyboardHarness().also { open += it }
    @After fun closeAll() = open.forEach { it.close() }

    private fun KeyboardHarness.onSnippets() {
        openBarPage(TopStripTab.SNIPPETS)
        assertEquals(TopStripTab.SNIPPETS, barPage)
    }

    @Test fun `colon search turns the bar to Suggestions, and picking an emoji turns it back`() = with(keyboard()) {
        onSnippets()
        type("hi :smi")
        assertEquals(TopStripTab.SUGGESTIONS, barPage)
        pickEmoji("😊")
        assertEquals("Hi 😊 |", withCursor)
        assertEquals(TopStripTab.SNIPPETS, barPage)
    }

    @Test fun `the turn waits for the search, not the colon`() = with(keyboard()) {
        onSnippets()
        type("hi :s")
        assertEquals(TopStripTab.SNIPPETS, barPage)
        type("m")
        assertEquals(TopStripTab.SUGGESTIONS, barPage)
    }

    @Test fun `a space ends the search and turns the bar back`() = with(keyboard()) {
        onSnippets()
        type("hi :smi ")
        assertEquals("Hi :smi |", withCursor)
        assertEquals(TopStripTab.SNIPPETS, barPage)
    }

    @Test fun `backspacing past the search turns the bar back`() = with(keyboard()) {
        onSnippets()
        type("hi :smi")
        backspace(2)
        assertEquals("Hi :s|", withCursor)
        assertEquals(TopStripTab.SNIPPETS, barPage)
    }

    @Test fun `moving the cursor away turns the bar back`() = with(keyboard()) {
        onSnippets()
        type("hi :smi")
        moveCursor(1)
        assertEquals(TopStripTab.SNIPPETS, barPage)
    }

    @Test fun `selecting text ends the search and turns the bar back`() = with(keyboard()) {
        onSnippets()
        type("hi :smi")
        select(0, 2)
        pause(2_000)
        assertEquals(TopStripTab.SNIPPETS, barPage)
    }

    @Test fun `a new field opens on the user's page`() = with(keyboard()) {
        onSnippets()
        type("hi :smi")
        openField("abc")
        assertEquals(TopStripTab.SNIPPETS, barPage)
    }

    @Test fun `the turn is never saved as the user's page`() = with(keyboard()) {
        onSnippets()
        type("hi :smi")
        assertEquals(TopStripTab.SUGGESTIONS, barPage)
        assertEquals(TopStripTab.SNIPPETS, barPreferences.settings.value.tab)
    }

    @Test fun `a page the user picks during the search stays`() = with(keyboard()) {
        onSnippets()
        type("hi :smi")
        openBarPage(TopStripTab.TOOLS)
        type("l")
        assertEquals(TopStripTab.TOOLS, barPage)
        type(" ")
        assertEquals(TopStripTab.TOOLS, barPage)
        // The next search turns it again, from the page the user picked.
        type(":gri")
        assertEquals(TopStripTab.SUGGESTIONS, barPage)
        type(" ")
        assertEquals(TopStripTab.TOOLS, barPage)
    }

    @Test fun `already on Suggestions, nothing turns`() = with(keyboard()) {
        type("hi :smi ")
        assertEquals(TopStripTab.SUGGESTIONS, barPage)
    }

    @Test fun `an ordinary word leaves the bar where it is`() = with(keyboard()) {
        onSnippets()
        type("hello")
        assertEquals(TopStripTab.SNIPPETS, barPage)
        type(" world ")
        assertEquals(TopStripTab.SNIPPETS, barPage)
    }

    @Test fun `with colon search off, nothing turns`() = with(KeyboardHarness(configure = { prediction.setColonEmojiSearch(false) }).also { open += it }) {
        onSnippets()
        type("hi :smi")
        assertEquals(TopStripTab.SNIPPETS, barPage)
    }
}
