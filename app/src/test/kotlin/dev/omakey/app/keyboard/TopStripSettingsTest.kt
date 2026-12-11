package dev.omakey.app.keyboard

import org.junit.Assert.assertEquals
import org.junit.Test

class TopStripSettingsTest {

    @Test
    fun `suggestions always come first, then the user's order`() =
        assertEquals(
            listOf(TopStripTab.SUGGESTIONS, TopStripTab.TOOLS, TopStripTab.SNIPPETS, TopStripTab.NUMBERS),
            TopStripSettings(order = listOf(TopStripTab.TOOLS, TopStripTab.SNIPPETS, TopStripTab.NUMBERS)).pages,
        )

    @Test
    fun `a stored order missing a page gets it at the end, and junk is ignored`() =
        assertEquals(
            listOf(TopStripTab.NUMBERS, TopStripTab.SNIPPETS, TopStripTab.TOOLS),
            TopStripSettings(order = listOf(TopStripTab.NUMBERS, TopStripTab.SUGGESTIONS, TopStripTab.NUMBERS)).movableOrder,
        )

    @Test
    fun `hidden pages are left out but keep their place`() =
        assertEquals(
            listOf(TopStripTab.SUGGESTIONS, TopStripTab.NUMBERS),
            TopStripSettings(hidden = setOf(TopStripTab.SNIPPETS, TopStripTab.TOOLS)).pages,
        )

    @Test
    fun `moving a page swaps it with its neighbour and stops at the ends`() {
        val s = TopStripSettings()
        assertEquals(listOf(TopStripTab.NUMBERS, TopStripTab.SNIPPETS, TopStripTab.TOOLS), s.moved(TopStripTab.NUMBERS, -1))
        assertEquals(listOf(TopStripTab.SNIPPETS, TopStripTab.NUMBERS, TopStripTab.TOOLS), s.moved(TopStripTab.SNIPPETS, -1))
        assertEquals(listOf(TopStripTab.SNIPPETS, TopStripTab.NUMBERS, TopStripTab.TOOLS), s.moved(TopStripTab.TOOLS, +1))
    }

    @Test
    fun `suggestions can't be moved`() =
        assertEquals(TopStripSettings().movableOrder, TopStripSettings().moved(TopStripTab.SUGGESTIONS, +1))
}

class TopStripNumberRowTest {

    @Test
    fun `the number row takes the Numbers page out of the bar`() =
        assertEquals(
            listOf(TopStripTab.SUGGESTIONS, TopStripTab.SNIPPETS, TopStripTab.TOOLS),
            TopStripSettings().pages(numberRow = true),
        )

    @Test
    fun `turning the row off brings the page back where it was`() {
        val s = TopStripSettings(order = listOf(TopStripTab.NUMBERS, TopStripTab.TOOLS, TopStripTab.SNIPPETS))
        assertEquals(listOf(TopStripTab.SUGGESTIONS, TopStripTab.TOOLS, TopStripTab.SNIPPETS), s.pages(numberRow = true))
        assertEquals(listOf(TopStripTab.SUGGESTIONS, TopStripTab.NUMBERS, TopStripTab.TOOLS, TopStripTab.SNIPPETS), s.pages(numberRow = false))
    }

    @Test
    fun `a page the user turned off stays off either way`() =
        assertEquals(
            listOf(TopStripTab.SUGGESTIONS, TopStripTab.SNIPPETS),
            TopStripSettings(hidden = setOf(TopStripTab.TOOLS, TopStripTab.NUMBERS)).pages(numberRow = false),
        )

    @Test
    fun `if Numbers was the only page, the row leaves Suggestions rather than nothing`() {
        val onlyNumbers = TopStripSettings(hidden = setOf(TopStripTab.SUGGESTIONS, TopStripTab.SNIPPETS, TopStripTab.TOOLS))
        assertEquals(listOf(TopStripTab.SUGGESTIONS), onlyNumbers.pages(numberRow = true))
        assertEquals(listOf(TopStripTab.NUMBERS), onlyNumbers.pages(numberRow = false))
    }

    @Test
    fun `the last page the bar can show can't be hidden, counting the row`() {
        val s = TopStripSettings(hidden = setOf(TopStripTab.SNIPPETS, TopStripTab.TOOLS))
        assertEquals(true, s.canHide(TopStripTab.SUGGESTIONS, numberRow = false))
        assertEquals(false, s.canHide(TopStripTab.SUGGESTIONS, numberRow = true))
    }
}
