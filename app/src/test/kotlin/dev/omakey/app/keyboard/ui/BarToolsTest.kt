package dev.omakey.app.keyboard.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BarToolsTest {
    private val plain = barTools(styling = false)
    private val selected = barTools(styling = true)

    /** Everything that decides where a button is drawn: how many buttons and dividers precede it. */
    private fun place(groups: List<List<BarTool>>, tool: BarTool): Pair<Int, Int> =
        groups.flatten().indexOf(tool) to groups.indexOfFirst { tool in it }

    @Test fun `selecting text moves none of the buttons that stay`() {
        assertEquals(plain.flatten().size, selected.flatten().size)
        assertEquals(plain.size, selected.size)
        for (tool in listOf(BarTool.COPY, BarTool.CUT, BarTool.PASTE, BarTool.CLIPBOARD)) {
            assertTrue("$tool", tool in selected.flatten())
            assertEquals("$tool", place(plain, tool), place(selected, tool))
        }
    }

    @Test fun `the styles show only while text is selected`() {
        assertTrue(plain.flatten().none { it.style != null })
        assertEquals(dev.omakey.core.edit.TextStyling.Style.entries, selected.flatten().mapNotNull { it.style })
    }
}
