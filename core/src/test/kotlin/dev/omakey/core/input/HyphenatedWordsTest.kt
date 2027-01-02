package dev.omakey.core.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HyphenatedWordsTest {
    private val known = setOf("кто-то", "рио-де-жанейро")
    private val letter = { c: Char -> c.isLetter() }

    private fun around(marked: String): String? {
        val cursor = marked.indexOf('|')
        val text = marked.removeRange(cursor, cursor + 1)
        return HyphenatedWords.around(text, cursor, letter, known::contains)?.let(text::substring)
    }

    @Test fun `the word around the cursor crosses a hyphen only in a known word`() {
        for (at in listOf("|кто-то", "к|то-то", "кто|-то", "кто-|то", "кто-то|")) assertEquals(at, "кто-то", around("был $at здесь"))
        assertEquals("рио-де-жанейро", around("в рио-д|е-жанейро"))
        assertEquals("то", around("вот-т|о"))
        assertEquals("кто-то", around("был-кто-т|о"))
    }

    @Test fun `a hyphen on its own is no word`() {
        assertNull(around("- |"))
        assertNull(around("кто -|"))
        assertEquals("кто", around("кто|- "))
        assertEquals("кто", around("-|кто"))
    }

    @Test fun `what stands before a hyphen, widest first`() {
        assertEquals(listOf("рио-де", "де"), HyphenatedWords.headsBefore("в рио-де-", letter))
        assertEquals(listOf("кто"), HyphenatedWords.headsBefore("кто-", letter))
        for (none in listOf("кто", "кто -", "кто--", "-", "", "24часа-")) assertEquals(none, emptyList<String>(), HyphenatedWords.headsBefore(none, letter))
    }

    @Test fun `letters joined by single hyphens`() {
        assertTrue(HyphenatedWords.isHyphenated("кто-то", letter))
        for (not in listOf("кто", "кто-", "-то", "кто--то", "кто-5")) assertFalse(not, HyphenatedWords.isHyphenated(not, letter))
    }

    @Test fun `words of a text keep a known one whole`() {
        fun words(text: String) = WordTracker.wordsOf(text, letter, known::contains)
        assertEquals(listOf("это", "кто-то", "был"), words("это кто-то, был-"))
        assertEquals(listOf("кафе", "бар"), words("кафе-бар"))
        assertEquals(listOf("don't", "кто-то"), words("don't кто-то"))
        assertEquals(listOf("кто", "то"), WordTracker.wordsOf("кто-то", letter))
    }

    @Test fun `the whole of a word being taught, known or not`() {
        fun whole(word: String, before: String, after: String = "") =
            HyphenatedWords.wholeOf(word, before, after, Char::isLetter) { it == "l" }
        assertEquals("что-то", whole("то", "я что-то"))
        assertEquals("что-то", whole("то", "я что-то, "))
        assertEquals("кто-нибудь", whole("кто", "кт", "о-нибудь был"))
        assertEquals("рио-де-жанейро", whole("де", "рио-д", "е-жанейро"))
        assertEquals("arc-en-ciel", whole("ciel", "l'arc-en-ciel"))
        for ((word, before) in listOf("то" to "что то", "zorb" to "5-zorb", "b" to "a--b", "foo" to "we're-foo",
            // What was read back is not what was typed.
            "то" to "что-т", "кто" to "что-то")) assertEquals(before, null, whole(word, before))
    }
}
