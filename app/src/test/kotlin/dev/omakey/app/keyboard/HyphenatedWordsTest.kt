package dev.omakey.app.keyboard

import dev.omakey.app.keyboard.testing.KeyboardHarness
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Words with a hyphen inside ("кто-то"), typed with it, without it and wrongly (email, 2026-12-30). */
class HyphenatedWordsTest {
    private val open = mutableListOf<KeyboardHarness>()
    private fun russian(text: String = "", autocorrect: Boolean = true) =
        KeyboardHarness(text, autocorrect, KeyboardHarness.russian) { this.autocorrect.setAutoCapitalizeEnabled(false) }.also { open += it }
    @After fun closeAll() = open.forEach { it.close() }

    private fun typed(text: String, expected: String) = with(russian()) {
        type(text)
        assertEquals(expected, this.text)
    }

    @Test fun `typed right, they stay`() {
        for (word in listOf("кто-то", "как-то", "всё-таки", "все-таки", "по-моему", "когда-нибудь", "кое-что", "рио-де-жанейро")) {
            typed("$word ", "$word ")
            typed("$word, ", "$word, ")
        }
    }

    @Test fun `a forgotten hyphen is put in`() {
        typed("ктото ", "кто-то ")
        typed("всетаки ", "все-таки ")
        typed("когданибудь ", "когда-нибудь ")
        typed("помоему ", "по-моему ")
    }

    @Test fun `a slip on either side of the hyphen is fixed`() {
        typed("когда-нибуть ", "когда-нибудь ")
        typed("кое-чтт ", "кое-что ")
    }

    @Test fun `a hyphen that does not belong is taken out`() {
        typed("по-этому ", "поэтому ")
        typed("что-бы ", "чтобы ")
        typed("как-будто ", "как будто ")
    }

    @Test fun `words anyone may join are left alone`() {
        typed("кто-мама ", "кто-мама ")
        typed("кафе-бар ", "кафе-бар ")
    }

    @Test fun `the rest is offered from the hyphen on, and a tap types it once`() = with(russian()) {
        type("я кто-")
        assertTrue("$suggestions", "кто-то" in suggestions && "кто-нибудь" in suggestions)
        type("н")
        assertEquals("кто-нибудь", suggestions.first())
        pick("кто-нибудь")
        assertEquals("я кто-нибудь ", text)
        undo()
        assertEquals("я ", text)
    }

    @Test fun `what follows is guessed from the whole word`() = with(russian()) {
        type("кто-то ")
        assertTrue("${vm.uiState.value.nextWords} $suggestions", "сказал" in vm.uiState.value.nextWords + suggestions)
    }

    @Test fun `backspace takes a fix back`() = with(russian()) {
        type("ктото ")
        backspace()
        assertEquals("ктото", text)
        type(" ")
        assertEquals("ктото ", text)
    }

    @Test fun `backspace takes back a fix after the hyphen`() = with(russian()) {
        type("когда-нибуть ")
        backspace()
        assertEquals("когда-нибуть", text)
    }

    @Test fun `deleted back to the hyphen, the word goes on`() = with(russian()) {
        type("кто-то ")
        backspace(3)
        assertEquals("кто-", text)
        type("нибуть ")
        assertEquals("кто-нибудь ", text)
    }

    @Test fun `undo and redo give back the text exactly`() = with(russian()) {
        type("это кто-то был ")
        undo()
        assertEquals("это кто-то ", text)
        undo()
        assertEquals("это ", text)
        act { vm.redo() }
        assertEquals("это кто-то ", text)
    }

    @Test fun `a hyphen with no letter after it ends the word`() {
        typed("кто- то ", "кто- то ")
        typed("кто-5 ", "кто-5 ")
        typed("кто-, ", "кто-, ")
        with(russian()) { type("это кто- "); undo(); undo(); assertEquals("это ", text) }
    }

    @Test fun `two hyphens still make a dash`() = with(KeyboardHarness("", true, KeyboardHarness.russian) {
        autocorrect.setAutoCapitalizeEnabled(false)
        autocorrect.setSmartDashes(true)
    }.also { open += it }) {
        type("кто--то ")
        assertEquals("кто—то ", text)
    }

    @Test fun `capitals follow the typing`() {
        with(russian()) { act { vm.onKeyTap(dev.omakey.core.layout.SpecialKeyCode.SHIFT) }; type("ктото "); assertEquals("Кто-то ", text) }
    }

    @Test fun `the cursor in it finds the whole word`() = with(russian("это когда-нибуть было")) {
        moveCursor(13)
        assertTrue("$suggestions", suggestions.isNotEmpty())
        moveCursor(6)
        type("")
        openField("это кто-то был")
        moveCursor(9)
        assertFalse("$suggestions", "то" in suggestions)
    }

    @Test fun `typed with a space, the joined word is offered`() = with(russian()) {
        type("я когда нибудь ")
        assertEquals("я когда нибудь ", text)
        val offer = vm.uiState.value.wordFix
        assertEquals("когда нибудь" to "когда-нибудь", offer?.let { it.typed to it.fix })
        act { vm.acceptWordFix() }
        assertEquals("я когда-нибудь ", text)
        undo()
        assertEquals("я когда нибудь ", text)
    }

    @Test fun `words that stand together anyway are not joined`() = with(russian()) {
        type("по моему ")
        assertNull(vm.uiState.value.wordFix)
    }

    @Test fun `a compound of the user's own is learned whole`() = with(russian()) {
        repeat(4) { type("кафе-барр ") }
        assertTrue(autocorrectIndex.isKnown("кафе-барр") || text.contains("кафе-бар "))
    }

    @Test fun `English is as it was`() = with(KeyboardHarness().also { open += it }) {
        type("a well-knwon fact ")
        assertEquals("A well-known fact ", text)
        assertFalse(autocorrectIndex.hasHyphenatedWords)
    }

    @Test fun `a word corrected earlier comes back as typed, hyphen or not`() {
        for ((typed, fixed) in listOf("ктото" to "кто-то", "когда-нибуть" to "когда-нибудь", "по-этому" to "поэтому")) with(russian()) {
            type("я $typed был ")
            swipeLeft()
            assertEquals("я $fixed |", withCursor)
            swipeUp()
            assertEquals("я $typed |", withCursor)
            assertEquals(emptyList<String>(), banners)
        }
    }

    // --- teaching a word with a hyphen (email, 2027-01-01) ---

    /** A language whose pack has no hyphenated words, as every pack was before 1.3.0. */
    private fun english(text: String = "") =
        KeyboardHarness(text) { autocorrect.setAutoCapitalizeEnabled(false) }.also { open += it }
    private fun KeyboardHarness.learned() = kotlinx.coroutines.runBlocking { wordDao.all() }.filter { it.explicit }.map { it.word }

    @Test fun `swipe up learns the whole word, in any language`() {
        for (keyboard in listOf(english(), russian())) with(keyboard) {
            val word = if (autocorrectIndex.hasHyphenatedWords) "кафе-мурр" else "taco-thukpa"
            type(word)
            swipeUp()
            assertEquals(listOf("$word learned"), banners)
            assertEquals(listOf(word), learned())
            swipeUp()
            assertEquals(listOf("$word learned", "$word unlearned"), banners)
            assertEquals(emptyList<String>(), learned())
        }
    }

    @Test fun `also after its space, and with the cursor in it`() {
        for (place in listOf(null, 2, 7)) with(english()) {
            type("taco-thukpa ")
            if (place != null) moveCursor(place)
            // The first may only put back what autocorrect changed.
            swipeUp()
            if (banners.isEmpty()) swipeUp()
            assertEquals("$place", listOf("taco-thukpa learned"), banners)
            assertEquals("taco-thukpa ", text)
        }
    }

    @Test fun `a common or rare last part is neither kept nor removed in its place`() {
        for (word in listOf("taco-the", "taco-nibble")) with(english()) {
            type(word)
            swipeUp()
            assertEquals(listOf("$word learned"), banners)
            assertTrue(blockedWords.settings.value.removedOf("en_US").isEmpty())
        }
    }

    @Test fun `once learned it stays, and is suggested after the hyphen`() = with(english()) {
        type("zorb-teh")
        swipeUp()
        type(" ")
        assertEquals("zorb-teh ", text)
        openField("")
        type("zorb-teh ")
        assertEquals("zorb-teh ", text)
        type("zorb-")
        assertTrue("$suggestions", "zorb-teh" in suggestions)
        pick("zorb-teh")
        assertEquals("zorb-teh zorb-teh ", text)
    }

    @Test fun `other words with that start are fixed as before`() = with(english()) {
        type("well-thukpa")
        swipeUp()
        type(" a well-knwon fact ")
        assertEquals("well-thukpa a well-known fact ", text)
    }

    @Test fun `numbers and contractions are not pulled in`() {
        for ((typed, word) in listOf("5-zorbik" to "zorbik", "zorb--zorbik" to "zorbik")) with(english()) {
            type(typed)
            swipeUp()
            assertEquals(listOf("$word learned"), banners)
        }
        with(english("we're-zorbik")) {
            swipeUp()
            assertEquals(listOf("zorbik learned"), banners)
        }
    }
}
