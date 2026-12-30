package dev.omakey.core.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PreviousWordTest {
    private fun find(text: String, next: String) = PreviousWord.find(text, next) { it.isLetter() || it == '\'' }

    @Test
    fun `finds the word before and what came before it`() {
        assertEquals(PreviousWord.Found("noce", "very", "a", "noce day "), find("have a very noce day ", "day"))
        assertEquals(PreviousWord.Found("noce", null, null, "noce day. "), find("noce day. ", "day"))
        assertEquals(PreviousWord.Found("Noce", null, null, "Noce day "), find("Hi. (Noce day ", "day"))
        assertEquals(PreviousWord.Found("fan", null, null, "fan you "), find("ok, fan you ", "you"))
    }

    @Test
    fun `only two words with one space between them`() {
        assertNull(find("noce, day ", "day"))
        assertNull(find("noce  day ", "day"))
        assertNull(find("noce\nday ", "day"))
        assertNull(find("day ", "day"))
        assertNull(find("", "day"))
    }

    @Test
    fun `not when the text is not what was typed, or the word is not finished`() {
        assertNull(find("noce today ", "day"))
        assertNull(find("noce day", "day"))
        assertNull(find("noce day\n", "day"))
        assertNull(find("noce day@", "day"))
    }

    @Test
    fun `never part of something longer`() {
        for (text in listOf("24noce day ", "my-noce day ", "@noce day ", "a.noce day ")) assertNull(text, find(text, "day"))
    }
}
