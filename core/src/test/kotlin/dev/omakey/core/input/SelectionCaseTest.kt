package dev.omakey.core.input

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SelectionCaseTest {
    private val en = Locale.US

    @Test
    fun `shift cycles lowercase to title to upper and back`() {
        assertEquals("Hello World", SelectionCase.next("hello world", en))
        assertEquals("HELLO WORLD", SelectionCase.next("Hello World", en))
        assertEquals("hello world", SelectionCase.next("HELLO WORLD", en))
    }

    @Test
    fun `mixed case goes to title case first`() {
        assertEquals("Iphone And Macos", SelectionCase.next("iPhone and macOS", en))
    }

    @Test
    fun `apostrophes and digits don't start a new word`() {
        assertEquals("Don't Stop 2nd Time", SelectionCase.titleCase("don't stop 2nd time", en))
        assertEquals("L'homme", SelectionCase.titleCase("l'homme", Locale.FRENCH))
    }

    @Test
    fun `a single letter goes between lower and upper`() {
        assertEquals("A", SelectionCase.next("a", en))
        assertEquals("a", SelectionCase.next("A", en))
    }

    @Test
    fun `cyrillic and turkish follow their own rules`() {
        assertEquals("Привет Мир", SelectionCase.next("привет мир", Locale.forLanguageTag("ru")))
        assertEquals("İSTANBUL", SelectionCase.next("İstanbul", Locale.forLanguageTag("tr")))
    }

    @Test
    fun `nothing with case has nothing to cycle`() {
        assertNull(SelectionCase.next("123 !?", en))
        assertNull(SelectionCase.next("नमस्ते", en))
    }
}
