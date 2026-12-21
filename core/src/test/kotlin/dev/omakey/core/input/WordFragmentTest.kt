package dev.omakey.core.input

import org.junit.Assert.assertEquals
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

    private fun at(before: String, after: String) = TextEditor.WordAtCursor(before + after, before.length, after.length)

    @Test
    fun `a letter fixed inside a word saves the whole word (issue 33)`() {
        // "oczekujacych": the "a" deleted and "ą" typed with the cursor inside the word.
        assertEquals("oczekujących", WordFragment.wordInFocus("ą", at("oczekują", "cych")))
    }

    @Test
    fun `letters typed after a tapped-into word's start are the whole word`() {
        assertEquals("helping", WordFragment.wordInFocus("ing", at("helping", "")))
    }

    @Test
    fun `a cursor put inside a word with nothing typed takes the whole word`() {
        assertEquals("oczekujących", WordFragment.wordInFocus("", at("oczeku", "jących")))
    }

    @Test
    fun `the typed word wins when it is the whole word`() {
        assertEquals("Bibek", WordFragment.wordInFocus("Bibek", at("Bibek", "")))
    }

    @Test
    fun `text read back late from the app never shortens the typed word`() {
        assertEquals("Bibek", WordFragment.wordInFocus("Bibek", at("Bibe", "")))
        assertEquals("Bibek", WordFragment.wordInFocus("Bibek", null))
    }

    @Test
    fun `nothing typed and no word at the cursor is nothing`() {
        assertEquals("", WordFragment.wordInFocus("", null))
    }

    // "pack", space, backspace, "age": the letters are added to "pack", not a new word "age".
    @Test
    fun `a whole word right before the cursor can be resumed`() {
        assertTrue(WordFragment.canResume("so pack", "pack", letters))
        assertTrue(WordFragment.canResume("pack", "pack", letters))
    }

    @Test
    fun `a word not really there, or only the end of a longer run, is not resumed`() {
        assertFalse(WordFragment.canResume("so pack ", "pack", letters)) // the space is back
        assertFalse(WordFragment.canResume("so backpack", "pack", letters))
        assertFalse(WordFragment.canResume("", "pack", letters))
        assertFalse(WordFragment.canResume("so pack", "", letters))
    }

    // A next-word guess typed here would be glued into a word: "plo|tholws" became "plothetholws".
    @Test
    fun `the cursor touches a word inside it, at its end or at its start`() {
        assertTrue(WordFragment.touchesWord("plo", "tholws", letters))
        assertTrue(WordFragment.touchesWord("so plotholws", "", letters))
        assertTrue(WordFragment.touchesWord("so ", "plotholws", letters))
    }

    @Test
    fun `the cursor between words, or alone, touches none`() {
        assertFalse(WordFragment.touchesWord("so plotholws ", "", letters))
        assertFalse(WordFragment.touchesWord("so. ", " next", letters))
        assertFalse(WordFragment.touchesWord("", "", letters))
        assertFalse(WordFragment.touchesWord("hi,", "", letters))
    }
}
