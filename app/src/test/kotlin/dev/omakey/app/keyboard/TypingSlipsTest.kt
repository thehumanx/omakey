package dev.omakey.app.keyboard

import dev.omakey.app.keyboard.testing.KeyboardHarness
import dev.omakey.app.settings.slipsAsText
import dev.omakey.core.stats.TypingSlip
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/** The private list of words the keyboard got wrong (mock: typing-slips-mock.html). */
class TypingSlipsTest {
    private val board = KeyboardHarness().also { it.typingSlips.setEnabled(true) }
    @After fun close() = board.close()

    private val slips get() = board.typingSlips.slips.value.ranked.map { "${it.from}>${it.to} ${it.kind} ${it.count}" }

    @Test fun `off until turned on`() {
        board.typingSlips.setEnabled(false)
        board.type("i saw myslef ")
        board.backspace()
        assertEquals(emptyList<String>(), slips)
    }

    @Test fun `a fix taken back with Backspace or a swipe is noted, and counted`() {
        board.type("i saw myslef ")
        board.backspace()
        assertEquals(listOf("myslef>myself undone 1"), slips)
        board.openField("")
        board.type("myslef ")
        repeat(6) { if (!board.text.startsWith("Myslef")) board.swipeUp() }
        assertEquals("Myslef |", board.withCursor)
        assertEquals(listOf("myslef>myself undone 2"), slips)
    }

    @Test fun `a word deleted and typed again is noted`() {
        board.type("send the contact ")
        board.swipeLeft()
        board.type("content now ")
        assertEquals(listOf("contact>content retyped 1"), slips)
    }

    @Test fun `also letter by letter, and when it becomes two words`() {
        board.autocorrectPreferences.setAutocorrectEnabled(false)
        board.type("today ibam ")
        board.backspace(5)
        board.type("i am ")
        assertEquals(listOf("ibam>I am retyped 1"), slips)
    }

    @Test fun `changing one's mind is not a slip`() {
        board.type("send the contact ")
        board.swipeLeft()
        board.type("list now ")
        board.openField("")
        board.type("send the cont")
        board.backspace(4)
        board.type("list ")
        board.openField("")
        board.type("send the contact ")
        board.swipeLeft()
        board.type("contact ")
        assertEquals(emptyList<String>(), slips)
    }

    @Test fun `nothing in a password field`() {
        board.openField("", android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD)
        board.type("send the contact ")
        board.backspace(8)
        board.type("content ")
        assertEquals(emptyList<String>(), slips)
    }

    @Test fun `removed, cleared and shared`() {
        board.typingSlips.note("dai", "day", TypingSlip.UNDONE, "en_US")
        board.typingSlips.note("momo", "mom", TypingSlip.UNDONE, "en_US")
        board.typingSlips.note("dai", "day", TypingSlip.UNDONE, "en_US")
        assertEquals("omakey typing slips\ndai → day, 2 times, undone (en_US)\nmomo → mom, once, undone (en_US)", slipsAsText(board.typingSlips.slips.value.ranked))
        board.typingSlips.remove(board.typingSlips.slips.value.ranked.first())
        assertEquals(listOf("momo>mom undone 1"), slips)
        board.typingSlips.clear()
        assertEquals(emptyList<String>(), slips)
        assertEquals(true, board.typingSlips.slips.value.enabled)
    }
}
