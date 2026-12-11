package dev.omakey.core.stats

import org.junit.Assert.assertEquals
import org.junit.Test

class TypingStatsTest {
    @Test
    fun `a suggestion saves the letters it typed beyond what was typed`() {
        assertEquals(5, TypingStats.keystrokesSaved("key", "keyboard"))
        assertEquals(8, TypingStats.keystrokesSaved("", "keyboard"))
        assertEquals(0, TypingStats.keystrokesSaved("keyboards", "keyboard"))
    }

    @Test
    fun `adding a batch adds every counter and keeps the rest`() {
        val s = TypingStats(words = 10, corrections = 2, suggestionsUsed = 1, keystrokesSaved = 4, sinceMs = 7) +
            TypingStats.Delta(words = 3, corrections = 1, suggestionsUsed = 2, keystrokesSaved = 6)
        assertEquals(TypingStats(words = 13, corrections = 3, suggestionsUsed = 3, keystrokesSaved = 10, sinceMs = 7), s)
    }
}
