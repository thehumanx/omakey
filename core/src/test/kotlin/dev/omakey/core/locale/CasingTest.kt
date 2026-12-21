package dev.omakey.core.locale

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CasingTest {
    @Test
    fun `turkic lowercases both capital i's to their own letters`() {
        assertEquals("ılık istanbul", Casing.TURKIC.lower("ILIK İSTANBUL"))
    }

    @Test
    fun `turkic uppercases both small i's to their own letters`() {
        assertEquals("İYİ ILIK", Casing.TURKIC.upper("iyi ılık"))
        assertEquals("İ", Casing.TURKIC.upperKeystroke("i"))
    }

    @Test
    fun `casing never changes length`() {
        assertEquals("straße".length, Casing.ROOT.upper("straße").length)
        assertEquals("straße".length, Casing.TURKIC.upper("straße").length)
    }

    @Test
    fun `root is today's behaviour`() {
        assertEquals("istanbul", Casing.ROOT.lower("ISTANBUL"))
        assertEquals("ILIK", Casing.ROOT.upper("ilik"))
    }

    @Test
    fun `turkish lookup form has no dotted i left over`() {
        assertEquals("istanbul", "İstanbul".toLookupForm(Casing.TURKIC))
        assertFalse("̇" in "İstanbul".toLookupForm(Casing.TURKIC))
    }

    @Test
    fun `only turkic locales get turkic casing`() {
        assertEquals(Casing.TURKIC, Casing.forLocale("tr_TR"))
        assertEquals(Casing.ROOT, Casing.forLocale("en_US"))
        assertEquals(Casing.ROOT, Casing.forLocale("pl_PL"))
    }

    @Test
    fun `the same word, Turkish way, keeps i and dotless i apart`() {
        assertFalse(Casing.TURKIC.sameWord("kirmizi", "kırmızı"))
        assertTrue(Casing.TURKIC.sameWord("İSTANBUL", "istanbul"))
        assertTrue(Casing.TURKIC.sameWord("ILIK", "ılık"))
        assertTrue(Casing.ROOT.sameWord("The", "the"))
        assertFalse(Casing.ROOT.sameWord("the", "then"))
    }
}
