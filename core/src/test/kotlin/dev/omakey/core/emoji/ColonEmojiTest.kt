package dev.omakey.core.emoji

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ColonEmojiTest {
    @Test
    fun `a colon that starts a word opens a search`() {
        assertTrue(ColonEmoji.opensAt(""))
        assertTrue(ColonEmoji.opensAt("hello "))
        assertTrue(ColonEmoji.opensAt("line\n"))
        assertTrue(ColonEmoji.opensAt("so ("))
    }

    @Test
    fun `a colon after a word or a digit does not`() {
        assertFalse(ColonEmoji.opensAt("Note"))
        assertFalse(ColonEmoji.opensAt("10"))
        assertFalse(ColonEmoji.opensAt("http"))
    }

    @Test
    fun `the word after an opening colon is the query`() {
        assertEquals("smil", ColonEmoji.query("hello :smil", "smil"))
        assertEquals("cat", ColonEmoji.query(":Cat", "Cat"))
    }

    @Test
    fun `nothing for one letter, a colon after a word, or no colon`() {
        assertNull(ColonEmoji.query("hello :D", "D"))
        assertNull(ColonEmoji.query("Note:smil", "smil"))
        assertNull(ColonEmoji.query("hello smil", "smil"))
        assertNull(ColonEmoji.query("at 10:30", "30"))
    }
}
