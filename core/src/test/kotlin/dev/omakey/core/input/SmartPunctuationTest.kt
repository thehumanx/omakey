package dev.omakey.core.input

import dev.omakey.core.input.SmartPunctuation.Rewrite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SmartPunctuationTest {
    @Test
    fun `a double quote opens after a space or at the start and closes after a word`() {
        assertEquals(Rewrite.Type("“"), SmartPunctuation.rewrite("\"", ""))
        assertEquals(Rewrite.Type("“"), SmartPunctuation.rewrite("\"", "said "))
        assertEquals(Rewrite.Type("“"), SmartPunctuation.rewrite("\"", "("))
        assertEquals(Rewrite.Type("”"), SmartPunctuation.rewrite("\"", "hello"))
        assertEquals(Rewrite.Type("”"), SmartPunctuation.rewrite("\"", "stop."))
    }

    @Test
    fun `two hyphens make an em dash, one stays a hyphen`() {
        assertEquals(Rewrite.ReplaceBefore("-", "—"), SmartPunctuation.rewrite("-", "wait-"))
        assertNull(SmartPunctuation.rewrite("-", "well"))
    }

    @Test
    fun `arrows join up as they are typed`() {
        assertEquals(Rewrite.ReplaceBefore("-", "→"), SmartPunctuation.rewrite(">", "a -"))
        // "-->": the two hyphens are an em dash by the time ">" comes.
        assertEquals(Rewrite.ReplaceBefore("—", "→"), SmartPunctuation.rewrite(">", "a —"))
        assertEquals(Rewrite.ReplaceBefore("<", "←"), SmartPunctuation.rewrite("-", "b <"))
        assertEquals(Rewrite.ReplaceBefore("=", "⇒"), SmartPunctuation.rewrite(">", "x ="))
    }

    @Test
    fun `less-than-or-equal and a lone greater-than stay as typed`() {
        assertNull(SmartPunctuation.rewrite("=", "a <"))
        assertNull(SmartPunctuation.rewrite(">", "a "))
    }

    @Test
    fun `apostrophes and everything else are left alone`() {
        assertNull(SmartPunctuation.rewrite("'", "don"))
        assertNull(SmartPunctuation.rewrite("a", ""))
    }
}
