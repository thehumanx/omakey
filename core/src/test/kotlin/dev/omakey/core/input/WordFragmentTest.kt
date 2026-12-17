package dev.omakey.core.input

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WordFragmentTest {
    private val letters: (Char) -> Boolean = { it.isLetter() || it == '\'' }

    @Test
    fun `a tracked i after other letters is the end of a word`() {
        assertTrue(WordFragment.isTail("ok asti", "i", letters))
    }

    @Test
    fun `letters after digits are a unit, not a word`() {
        assertTrue(WordFragment.isTail("24hrs", "hrs", letters))
    }

    @Test
    fun `a word after a space or at the start is whole`() {
        assertFalse(WordFragment.isTail("so i", "i", letters))
        assertFalse(WordFragment.isTail("i", "i", letters))
        assertFalse(WordFragment.isTail("(i", "i", letters))
    }

    @Test
    fun `text that doesn't end with the word says nothing`() {
        assertFalse(WordFragment.isTail("asti ", "i", letters))
    }
}
