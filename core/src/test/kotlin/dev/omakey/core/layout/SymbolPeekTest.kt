package dev.omakey.core.layout

import org.junit.Assert.assertEquals
import org.junit.Test

class SymbolPeekTest {

    private val bottomRow = Layouts.Symbols1.rows.last().keys

    private fun key(code: Int) = bottomRow.first { it.code == code }

    @Test
    fun `a symbol types itself`() =
        assertEquals(SymbolPeek.Lift.Type("("), SymbolPeek.liftOn(Layouts.Symbols1.rows[1].keys.first { it.label == "(" }))

    @Test
    fun `the bottom row's dot types a dot`() =
        assertEquals(SymbolPeek.Lift.Type("."), SymbolPeek.liftOn(bottomRow.first { it.label == "." }))

    @Test
    fun `spacebar, enter and settings act as taps`() {
        for (code in listOf(SpecialKeyCode.SPACE, SpecialKeyCode.ENTER, SpecialKeyCode.SETTINGS)) {
            assertEquals(SymbolPeek.Lift.Tap(code), SymbolPeek.liftOn(key(code)))
        }
    }

    @Test
    fun `every special key on both pages acts, except ABC`() {
        for (page in listOf(Layouts.Symbols1, Layouts.ClassicSymbols1)) {
            page.rows.flatMap { it.keys }.filter { it.keyType != KeyType.CHARACTER }.forEach { key ->
                val expected = if (key.code == SpecialKeyCode.LETTERS) SymbolPeek.Lift.Cancel else SymbolPeek.Lift.Tap(key.code)
                assertEquals(key.label, expected, SymbolPeek.liftOn(key))
            }
        }
    }

    @Test
    fun `nothing under the finger cancels`() = assertEquals(SymbolPeek.Lift.Cancel, SymbolPeek.liftOn(null))
}
