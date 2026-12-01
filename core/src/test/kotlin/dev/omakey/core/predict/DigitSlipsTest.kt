package dev.omakey.core.predict

import dev.omakey.core.layout.Layouts
import dev.omakey.core.locale.LanguageProfile
import dev.omakey.core.predict.eval.TestLanguageModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A digit typed inside a word by long-pressing a letter key ("autocorr3ction"). */
class DigitSlipsTest {

    private val index = AutocorrectIndex().apply { load(TestLanguageModel.load(), PersonalLanguageModel()) }

    private fun form(token: String) = DigitSlips.letterForm(token, DigitSlips.QWERTY, LanguageProfile.English::isWordChar)

    @Test
    fun `the qwerty layout's long-press digits are the number row's letters`() {
        assertEquals(DigitSlips.QWERTY, DigitSlips.digitLettersOf(Layouts.QwertyEnUS))
    }

    @Test
    fun `inner digits read as the letter that carries them`() {
        assertEquals("autocorrection", form("autocorr3ction"))
        assertEquals("cpmputer", form("c0mputer"))
    }

    @Test
    fun `digits at either end, many digits or short words are meant`() {
        for (token in listOf("mp3", "covid19", "2nd", "4k", "user123", "h2o", "b2b", "l8r", "a1b2c3d4", "abc12345def")) {
            assertNull(token, form(token))
        }
    }

    @Test
    fun `a stray digit is corrected`() {
        // The digit as the letter whose key carries it (3 on e)...
        assertEquals("hello", index.correct("h3llo"))
        assertEquals("when", index.correct("wh3n"))
        assertEquals("different", index.correct("diff3rent"))
        // ...or as the letter it looks like (0 for o, 1 for i).
        assertEquals("coffee", index.correct("c0ffee"))
        assertEquals("people", index.correct("p30ple"))
        assertEquals("beautiful", index.correct("beaut1ful"))
    }

    @Test
    fun `a stray digit plus another typo is still corrected in a long word`() {
        assertEquals("computer", index.correct("c0mputrr"))
        assertEquals("information", index.correct("infornat1on"))
    }

    @Test
    fun `words with digits that are meant stay`() {
        for (token in listOf("mp3", "covid19", "2nd", "4k", "user123", "h2o", "b2b", "w3schools", "h8ers", "a1b2")) {
            assertNull(token, index.correct(token))
        }
    }

    @Test
    fun `the strip offers the letter reading`() {
        assertTrue(index.alternatives("h3llo", limit = 3).contains("hello"))
        assertTrue(index.alternatives("imp0rtant", limit = 3).contains("important"))
    }

    @Test
    fun `a digit the layout doesn't carry is not guessed at`() {
        assertNull(DigitSlips.letterForm("autocorr3ction", emptyMap(), LanguageProfile.English::isWordChar))
    }
}
