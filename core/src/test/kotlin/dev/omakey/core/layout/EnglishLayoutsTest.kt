package dev.omakey.core.layout

import dev.omakey.core.locale.KeyboardLocale
import dev.omakey.core.locale.LocaleSettings
import dev.omakey.core.predict.DigitSlips
import dev.omakey.core.predict.spatial.KeyboardGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EnglishLayoutsTest {
    private val extra = EnglishLayouts.choices - Layouts.QwertyEnUS

    private fun letters(layout: KeyboardLayout) =
        layout.rows.flatMap { it.keys }.map { it.label }.filter { it.length == 1 && it[0].isLetter() }

    @Test
    fun `every layout is valid and has all 26 letters once`() {
        for (layout in extra) {
            assertEquals(layout.id, emptyList<String>(), layout.validate())
            assertEquals(layout.id, ('a'..'z').map { it.toString() }, letters(layout).sorted())
        }
    }

    @Test
    fun `rows weigh what QWERTY's do, so no key moves on the symbols page`() {
        val qwerty = Layouts.QwertyEnUS.rows.map { row -> row.keys.sumOf { it.widthWeight.toDouble() } }
        for (layout in extra) {
            val weights = layout.rows.map { row -> row.keys.sumOf { it.widthWeight.toDouble() } }
            // The top and home rows may hold 9 or 10 keys, which spread across the width like QWERTY's 9-key home row.
            assertEquals(layout.id, qwerty.drop(2), weights.drop(2).map { Math.round(it * 1000) / 1000.0 })
            assertEquals(layout.id, Layouts.QwertyEnUS.rows[3], layout.rows[3])
        }
    }

    @Test
    fun `the top row holds the digits on long-press, in order`() {
        for (layout in extra) {
            val digits = layout.rows[0].keys.map { it.popupChars.last() }
            assertEquals(layout.id, listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0").take(digits.size), digits)
        }
    }

    @Test
    fun `vowels keep their accents and the mirrored symbol stays last`() {
        // Dvorak's e is third on the home row: the classic page's third home-row symbol is "$".
        assertEquals(listOf("è", "é", "ê", "ë", "$"), EnglishLayouts.Dvorak.keyForCode('e'.code)!!.popupChars)
        assertEquals(listOf("à", "á", "â", "ä", "1"), EnglishLayouts.Azerty.keyForCode('a'.code)!!.popupChars)
    }

    @Test
    fun `autocorrect's geometry and digit slips follow the layout`() {
        val geometry = KeyboardGeometry.from(EnglishLayouts.Colemak)
        // On Colemak "n" and "e" are neighbours; on QWERTY they're far apart.
        assertTrue(geometry.squaredDistance('n', 'e') < KeyboardGeometry.QWERTY.squaredDistance('n', 'e'))
        assertEquals('q', DigitSlips.digitLettersOf(EnglishLayouts.Qwertz)['1'])
        assertEquals('a', DigitSlips.digitLettersOf(EnglishLayouts.Azerty)['1'])
    }

    @Test
    fun `the new layouts are off until turned on, and QWERTY stays the default`() {
        val english = KeyboardLocale.EnUs
        assertEquals(Layouts.QwertyEnUS, english.letterLayout)
        val shown = english.withoutLayouts(LocaleSettings().layoutsOffFor(english))
        assertEquals(listOf(Layouts.QwertyEnUS), shown.letterLayoutChoices)
        val withDvorak = LocaleSettings(enabledExtraLayouts = mapOf("en_US" to setOf(EnglishLayouts.Dvorak.id)))
        assertEquals(listOf(Layouts.QwertyEnUS, EnglishLayouts.Dvorak), english.withoutLayouts(withDvorak.layoutsOffFor(english)).letterLayoutChoices)
    }

    @Test
    fun `layouts are named by their own name`() {
        assertEquals(
            listOf(
                "QWERTY", "QWERTZ", "AZERTY", "Dvorak", "Dvorak (letters)",
                "Colemak", "Colemak (letters)", "Colemak-DH", "Colemak-DH (letters)",
            ),
            EnglishLayouts.choices.map(::shortName),
        )
    }

    private fun labels(row: KeyRow) = row.keys.map { it.label }

    @Test
    fun `letters-only layouts drop the punctuation from the top row and keep the other rows`() {
        val pairs = mapOf(
            EnglishLayouts.DvorakLetters to (EnglishLayouts.Dvorak to "p y f g c r l"),
            EnglishLayouts.ColemakLetters to (EnglishLayouts.Colemak to "q w f p g j l u y"),
            EnglishLayouts.ColemakDhLetters to (EnglishLayouts.ColemakDh to "q w f p b j l u y"),
        )
        for ((letters, original) in pairs) {
            val (full, top) = original
            assertEquals(letters.id, top.split(' '), labels(letters.rows[0]))
            assertEquals(letters.id, full.rows.drop(1).map(::labels), letters.rows.drop(1).map(::labels))
            // The letter rows only: comma and period stay beside space on the shared bottom row.
            assertTrue(letters.id, letters.rows.take(3).flatMap { it.keys }.none { it.label == "'" || it.label == "," || it.label == "." })
        }
    }

    @Test
    fun `the apostrophe moves to long-press on the key it sat next to, before the digit`() {
        assertEquals(listOf("'", "1"), EnglishLayouts.DvorakLetters.keyForCode('p'.code)!!.popupChars)
        assertEquals(listOf("'", "9"), EnglishLayouts.ColemakLetters.keyForCode('y'.code)!!.popupChars)
        assertEquals(listOf("'", "9"), EnglishLayouts.ColemakDhLetters.keyForCode('y'.code)!!.popupChars)
    }

    @Test
    fun `the full layouts are unchanged`() {
        assertEquals(listOf("'", ",", ".", "p", "y", "f", "g", "c", "r", "l"), labels(EnglishLayouts.Dvorak.rows[0]))
        assertEquals(listOf("q", "w", "f", "p", "g", "j", "l", "u", "y", "'"), labels(EnglishLayouts.Colemak.rows[0]))
        assertEquals(listOf("9"), EnglishLayouts.Colemak.keyForCode('y'.code)!!.popupChars)
    }
}
