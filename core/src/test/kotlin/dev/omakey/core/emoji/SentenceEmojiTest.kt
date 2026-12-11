package dev.omakey.core.emoji

import org.junit.Assert.assertEquals
import org.junit.Test

class SentenceEmojiTest {
    private val table = mapOf("birthday" to listOf("🎂", "🎉"), "happy" to listOf("😊"), "pizza" to listOf("🍕"))
    private fun suggest(text: String) = SentenceEmoji.suggest(text, Char::isLetter) { table[it].orEmpty() }

    @Test
    fun `the sentence's words give emoji, nearest first`() =
        assertEquals(listOf("🎂", "🎉", "😊"), suggest("Happy birthday to you "))

    @Test
    fun `an earlier sentence doesn't count`() =
        assertEquals(emptyList<String>(), suggest("Pizza tonight. See you "))

    @Test
    fun `only the last few words are read`() =
        assertEquals(emptyList<String>(), suggest("pizza one two three four five six "))
}
