package dev.omakey.core.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class WordMemoryTest {
    private val memory = WordMemory()

    private fun remember(before: String, typed: String, shown: String) =
        memory.remember(before + shown, "", typed, shown, listOf(shown, typed))

    private fun find(text: String) = memory.find(text, "")

    @Test fun `a word is found where it was finished, with everything stored`() {
        memory.remember("I saw ten ", " ", "teh", "ten", listOf("the", "ten", "teh"))
        assertEquals(WordMemory.Found("teh", "ten", listOf("the", "ten", "teh"), 1), memory.find("I saw ten ", " "))
    }

    @Test fun `it is found whichever of its choices is showing, or as typed`() {
        memory.remember("I saw the", "", "teh", "the", listOf("the", "them", "teh"))
        assertEquals(0, find("I saw the")?.index)
        assertEquals("them", find("I saw them")?.shown)
        assertEquals(1, find("I saw them")?.index)
        assertEquals(-1, find("I saw teh")?.index)
        assertNull(find("I saw then"))
    }

    @Test fun `the separator may be in the text or not typed yet`() {
        memory.remember("I saw the", ", ", "teh", "the", listOf("the", "teh"))
        assertNotNull(memory.find("I saw the, ", ", "))
        assertNotNull(memory.find("I saw the\n", "\n"))
        memory.forget("I saw the)", ")", "the")
        assertNull(find("I saw the"))
    }

    @Test fun `the text before the word and the word must both match exactly`() {
        remember("I saw ", "teh", "the")
        listOf("I see the", "So I saw the", "the", "I saw The", "I saw them", "I saw the ", "").forEach { assertNull(it, find(it)) }
    }

    @Test fun `equal words are told apart by what is before them`() {
        remember("", "teh", "the")
        remember("the cat and ", "hte", "the")
        assertEquals("teh", find("the")?.typed)
        assertEquals("hte", find("the cat and the")?.typed)
    }

    @Test fun `words with an apostrophe or a space are found whole`() {
        remember("I ", "dont", "don't")
        remember("the ", "plotholws", "plot holes")
        assertEquals("dont", find("I don't")?.typed)
        assertEquals("plotholws", find("the plot holes")?.typed)
    }

    @Test fun `only the last characters before the word count`() {
        val near = "x".repeat(WordMemory.ANCHOR_CHARS)
        remember("one $near", "teh", "the")
        assertNotNull(find("two ${near}the"))
        assertNull(find(near.drop(1) + "the"))
    }

    @Test fun `a word remembered in the same place replaces the earlier one`() {
        remember("I saw ", "teh", "the")
        remember("I saw ", "wrld", "world")
        assertNull(find("I saw the"))
        assertEquals("wrld", find("I saw world")?.typed)
    }

    @Test fun `what is showing is kept even if it was not among the choices`() {
        memory.remember("THE", "", "teh", "THE", listOf("the", "teh"))
        assertEquals(0, find("THE")?.index)
    }

    @Test fun `nothing is remembered or forgotten for a word the text does not end with`() {
        memory.remember("I saw a", "", "teh", "the", listOf("the"))
        assertNull(find("I saw a"))
        remember("I saw ", "teh", "the")
        memory.forget("I saw a", "", "the")
        assertNotNull(find("I saw the"))
    }

    @Test fun `forget drops the word in that place only`() {
        remember("", "teh", "the")
        remember("the ", "wrld", "world")
        memory.forget("the word", "", "word")
        assertNull(find("the world"))
        assertNotNull(find("the"))
    }

    @Test fun `past the limit the oldest is dropped`() {
        repeat(WordMemory.LIMIT) { remember("$it ", "teh", "the") }
        assertNotNull(find("0 the"))
        remember("0 ", "teh", "the")
        remember("new ", "teh", "the")
        assertNull(find("1 the"))
        assertNotNull(find("0 the"))
        assertNotNull(find("2 the"))
        assertNotNull(find("new the"))
    }

    @Test fun `clear forgets everything`() {
        remember("", "teh", "the")
        memory.clear()
        assertNull(find("the"))
    }
}
