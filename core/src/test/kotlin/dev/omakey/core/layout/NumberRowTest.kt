package dev.omakey.core.layout

import dev.omakey.core.locale.LanguageProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class NumberRowTest {
    private val western = LanguageProfile.WESTERN_DIGITS

    @Test
    fun `off leaves the layout as it is`() =
        assertSame(Layouts.QwertyEnUS, NumberRow.apply(Layouts.QwertyEnUS, enabled = false, digits = western))

    @Test
    fun `letters get 1 to 0 on top, and the home row moves down with them`() {
        val shown = NumberRow.apply(Layouts.QwertyEnUS, enabled = true, digits = western)
        assertEquals(Layouts.QwertyEnUS.rows.size + 1, shown.rows.size)
        assertEquals("1234567890", shown.rows.first().keys.joinToString("") { it.label })
        assertEquals(Layouts.QwertyEnUS.rows, shown.rows.drop(1))
        assertEquals(Layouts.QwertyEnUS.homeRow + 1, shown.homeRow)
        assertEquals(emptyList<String>(), shown.validate())
    }

    @Test
    fun `each digit holds its shifted symbol, which is also its corner hint`() {
        val keys = NumberRow.apply(Layouts.QwertyEnUS, enabled = true, digits = western).rows.first().keys
        assertEquals(NumberRow.SHIFTED_SYMBOLS, keys.map { it.popupChars.single() })
        assertEquals(NumberRow.SHIFTED_SYMBOLS, keys.map { it.secondarySymbol })
    }

    @Test
    fun `the row is in the language's own digits, Western one long-press away`() {
        val first = NumberRow.apply(Layouts.QwertyEnUS, enabled = true, digits = LanguageProfile.DEVANAGARI_DIGITS).rows.first().keys.first()
        assertEquals("१", first.label)
        assertEquals(listOf("1", "!"), first.popupChars)
    }

    @Test
    fun `the first symbols page, which starts with the digits, gets the extra symbols instead`() {
        for (page in listOf(Layouts.Symbols1, Layouts.ClassicSymbols1)) {
            val shown = NumberRow.apply(page, enabled = true, digits = western)
            assertEquals(Layouts.SymbolsExtraRow, shown.rows.first())
            assertEquals(page.rows.size + 1, shown.rows.size)
            assertEquals(emptyList<String>(), shown.validate())
        }
    }

    @Test
    fun `the second symbols page gets the digits, so every page is the same height`() {
        val shown = NumberRow.apply(Layouts.Symbols2, enabled = true, digits = western)
        assertEquals("1234567890", shown.rows.first().keys.joinToString("") { it.label })
        assertEquals(emptyList<String>(), shown.validate())
    }

    @Test
    fun `number pads are left alone`() {
        val pad = NumberPads.build(NumberPadKind.NUMBER, Layouts.QwertyEnUS, western)
        assertSame(pad, NumberRow.apply(pad, enabled = true, digits = western))
    }

    @Test
    fun `a layout that already has its own digits doesn't get a second set`() {
        val once = NumberRow.apply(Layouts.QwertyEnUS, enabled = true, digits = western)
        assertSame(once, NumberRow.apply(once, enabled = true, digits = western))
    }

    @Test
    fun `the layout is still named by its letters`() {
        val shown = NumberRow.apply(Layouts.QwertyEnUS, enabled = true, digits = western)
        assertEquals(shortName(Layouts.QwertyEnUS), shortName(shown))
        assertTrue(shortName(shown).startsWith("QWERTY"))
    }
}
