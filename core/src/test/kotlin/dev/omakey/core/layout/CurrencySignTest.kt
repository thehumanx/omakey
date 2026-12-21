package dev.omakey.core.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class CurrencySignTest {
    private fun KeyboardLayout.labels() = rows.flatMap { r -> r.keys.map { it.label } }
    private fun KeyboardLayout.everything() = rows.flatMap { r -> r.keys.flatMap { listOf(it.label) + it.popupChars } }

    @Test
    fun `the language's sign takes the dollar's place, and the dollar takes the sign's`() {
        val page = CurrencySign.localize(Layouts.Symbols2, "£")
        val before = Layouts.Symbols2.labels()
        val after = page.labels()
        assertEquals(before.indexOf("£"), after.indexOf("$"))
        if ("$" in before) assertEquals(before.indexOf("$"), after.indexOf("£"))
        val first = CurrencySign.localize(Layouts.ClassicSymbols1, "£")
        val pound = first.rows.flatMap { r -> r.keys }.first { it.label == "£" }
        assertEquals('£'.code, pound.code)
        assertEquals(Layouts.ClassicSymbols1.labels().indexOf("$"), first.labels().indexOf("£"))
    }

    @Test
    fun `long-press choices swap too`() {
        val letters = CurrencySign.localize(Layouts.QwertyEnUS, "€")
        assertTrue("€" in letters.everything())
        assertFalse("$" in letters.everything())
    }

    @Test
    fun `a sign on no page takes the dollar's spots, and the dollar takes the cent's`() {
        val first = CurrencySign.localize(Layouts.ClassicSymbols1, "₺")
        assertTrue("₺" in first.labels())
        assertFalse("$" in first.labels())
        val second = CurrencySign.localize(Layouts.Symbols2, "₺")
        assertTrue("$" in second.labels())
        assertFalse("¢" in second.labels())
        assertEquals('$'.code, second.rows.flatMap { r -> r.keys }.first { it.label == "$" }.code)
    }

    @Test
    fun `the dollar, or no sign, leaves the layout as it is`() {
        assertSame(Layouts.Symbols2, CurrencySign.localize(Layouts.Symbols2, "$"))
        assertSame(Layouts.Symbols2, CurrencySign.localize(Layouts.Symbols2, null))
    }
}
