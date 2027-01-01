package dev.omakey.core.input

import dev.omakey.core.input.BoundarySpaces.Pending
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PunctuationSpacingTest {
    private fun afterMark(next: String, before: String) = PunctuationSpacing.takesSpace(next, before, Pending.AFTER_MARK, "en")
    private fun afterWord(next: String, before: String, language: String) =
        PunctuationSpacing.takesSpace(next, before, Pending.TYPED_WORD, language)
    private fun afterPick(next: String, before: String) = PunctuationSpacing.takesSpace(next, before, Pending.PICKED_WORD, "en")

    @Test
    fun `a straight quote takes the space only when it closes one`() {
        assertTrue(afterMark("\"", "\"Hello. "))
        assertTrue(afterMark("\"", "“Hello. "))
        assertTrue(afterPick("\"", "She said \"hello "))
        assertFalse(afterMark("\"", "She said, "))
        assertFalse(afterMark("\"", "\"Hello.\" She said, ")) // that one is closed
        assertFalse(afterMark("\"", "“Hello.” She said, "))
        assertFalse(afterMark("\"", "\"Hello\nShe said, ")) // another line
    }

    @Test
    fun `an inch mark is not an open quote`() {
        assertFalse(afterMark("\"", "A 5\" screen, "))
        assertFalse(afterPick("\"", "a 5\" screen "))
    }

    @Test
    fun `closers take a picked word's space, not one the user typed`() {
        assertTrue(afterPick(")", "(help "))
        assertFalse(afterWord("]", "[help ", "en"))
        assertFalse(afterWord("\"", "\"help ", "en"))
    }

    @Test
    fun `a closing parenthesis, or a smile, takes a typed space too`() {
        fun afterOther(next: String, before: String) = PunctuationSpacing.takesSpace(next, before, Pending.TYPED_OTHER, "ru")
        assertTrue(afterWord(")", "привет ", "ru"))
        assertTrue(afterWord(")", "(help ", "en"))
        for (before in listOf("Спасибо! ", "да)) ", "😂 ", "ок. ")) assertTrue(before, afterOther(")", before))
        for (before in listOf("foo( ", "привет  ", "привет\n ", " ")) assertFalse(before, afterOther(")", before))
        for (next in listOf("!", ",", "]", "(", "\"")) assertFalse(next, afterOther(next, "Спасибо! "))
    }

    @Test
    fun `punctuation goes against a closer that got the space`() {
        assertTrue(afterMark(",", "\"Hello\" "))
        assertTrue(afterMark(".", "(hello) "))
    }

    @Test
    fun `sentence and clause marks get a space at the end of a line`() {
        for (mark in listOf(".", ",", "!", "?", ";", ":", "…")) {
            assertTrue(mark, PunctuationSpacing.addsSpace(mark, textAfter = ""))
            assertTrue(mark, PunctuationSpacing.addsSpace(mark, textAfter = "\nnext line"))
        }
    }

    @Test
    fun `other symbols get no space`() {
        for (symbol in listOf("@", "#", "-", "'", "\"", "(", ")", "/", "a", "1", "..")) {
            assertFalse(symbol, PunctuationSpacing.addsSpace(symbol, textAfter = ""))
        }
    }

    @Test
    fun `no space when typing into the middle of text`() {
        assertFalse(PunctuationSpacing.addsSpace(",", textAfter = " home"))
        assertFalse(PunctuationSpacing.addsSpace(".", textAfter = "com"))
    }

    @Test
    fun `more punctuation and closers go before the space`() {
        assertTrue(afterMark("!", "What? "))
        assertTrue(afterMark(".", "Wait. "))
        assertTrue(afterMark(")", "(see above. "))
        assertTrue(afterMark("”", "“Done. "))
        assertTrue(PunctuationSpacing.respacesAfter("!"))
        assertTrue(PunctuationSpacing.respacesAfter(")"))
    }

    @Test
    fun `letters, opening quotes and symbols keep the space`() {
        for (next in listOf("a", "A", "\"", "'", "(", "@", "-")) {
            assertFalse(next, afterMark(next, "Hello. "))
        }
    }

    @Test
    fun `a number keeps its decimal point, thousands comma and time colon`() {
        assertTrue(afterMark("1", "3. "))
        assertTrue(afterMark("0", "1, "))
        assertTrue(afterMark("3", "10: "))
        assertFalse(PunctuationSpacing.respacesAfter("1"))
    }

    @Test
    fun `a digit after a word's punctuation keeps the space`() {
        assertFalse(afterMark("3", "items: "))
        assertFalse(afterMark("2", "Wow! "))
        assertFalse(afterMark("2", "8! "))
    }

    @Test
    fun `a mark after a word's space takes its place`() {
        for (mark in listOf(",", ".", "!", "?", ";", ":", "…")) {
            assertTrue(mark, afterWord(mark, "this is a test ", "pl"))
        }
        assertTrue(afterWord(",", "room 12 ", "en"))
    }

    @Test
    fun `only a space right after a word moves`() {
        assertFalse(afterWord(",", "test", "en")) // no space
        assertFalse(afterWord(",", "test  ", "en")) // a second space
        assertFalse(afterWord(",", "test. ", "en")) // after punctuation
        assertFalse(afterWord(",", " ", "en"))
        assertFalse(afterWord("a", "test ", "en")) // not a mark
        assertFalse(afterWord("(", "test ", "en")) // opens, doesn't close
        assertFalse(afterWord(",,", "test ", "en"))
    }

    @Test
    fun `French keeps its space before high punctuation`() {
        for (mark in listOf("!", "?", ":", ";")) assertFalse(mark, afterWord(mark, "quoi ", "fr"))
        assertTrue(afterWord(",", "quoi ", "fr"))
        assertTrue(afterWord(".", "quoi ", "fr"))
    }
}
