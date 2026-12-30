package dev.omakey.core.input

import dev.omakey.core.input.SmartPunctuation.Rewrite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SmartPunctuationTest {
    private fun rewrite(typed: String, before: String, curlyQuotes: Boolean = true, dashes: Boolean = true) =
        SmartPunctuation.rewrite(typed, before, curlyQuotes, dashes)

    @Test
    fun `each switch works without the other`() {
        assertNull(rewrite("\"", "", curlyQuotes = false))
        assertEquals(Rewrite.ReplaceBefore("-", "—"), rewrite("-", "wait-", curlyQuotes = false))
        assertEquals(Rewrite.ReplaceBefore("-", "→"), rewrite(">", "a -", curlyQuotes = false))
        assertEquals(Rewrite.Type("“"), rewrite("\"", "", dashes = false))
        assertNull(rewrite("-", "wait-", dashes = false))
        assertNull(rewrite(">", "a -", dashes = false))
    }

    @Test
    fun `a double quote opens after a space or at the start and closes after a word`() {
        assertEquals(Rewrite.Type("“"), rewrite("\"", ""))
        assertEquals(Rewrite.Type("“"), rewrite("\"", "said "))
        assertEquals(Rewrite.Type("“"), rewrite("\"", "("))
        assertEquals(Rewrite.Type("”"), rewrite("\"", "hello"))
        assertEquals(Rewrite.Type("”"), rewrite("\"", "stop."))
    }

    @Test
    fun `two hyphens make an em dash, one stays a hyphen`() {
        assertEquals(Rewrite.ReplaceBefore("-", "—"), rewrite("-", "wait-"))
        assertNull(rewrite("-", "well"))
    }

    @Test
    fun `arrows join up as they are typed`() {
        assertEquals(Rewrite.ReplaceBefore("-", "→"), rewrite(">", "a -"))
        // "-->": the two hyphens are an em dash by the time ">" comes.
        assertEquals(Rewrite.ReplaceBefore("—", "→"), rewrite(">", "a —"))
        assertEquals(Rewrite.ReplaceBefore("<", "←"), rewrite("-", "b <"))
        assertEquals(Rewrite.ReplaceBefore("=", "⇒"), rewrite(">", "x ="))
    }

    @Test
    fun `less-than-or-equal and a lone greater-than stay as typed`() {
        assertNull(rewrite("=", "a <"))
        assertNull(rewrite(">", "a "))
    }

    @Test
    fun `apostrophes and everything else are left alone`() {
        assertNull(rewrite("'", "don"))
        assertNull(rewrite("a", ""))
    }
}
