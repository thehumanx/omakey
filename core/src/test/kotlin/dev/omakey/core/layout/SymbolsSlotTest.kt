package dev.omakey.core.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class SymbolsSlotTest {
    private val pages = listOf(Layouts.Symbols1, Layouts.ClassicSymbols1, Layouts.Symbols2)

    @Test
    fun `voice needs a voice keyboard and language a second language, else it is Settings`() {
        assertEquals(SymbolsSlot.VOICE, SymbolsSlot.VOICE.shown(1, voiceAvailable = true))
        assertEquals(SymbolsSlot.SETTINGS, SymbolsSlot.VOICE.shown(1, voiceAvailable = false))
        assertEquals(SymbolsSlot.SETTINGS, SymbolsSlot.LANGUAGE.shown(1, voiceAvailable = true))
        assertEquals(SymbolsSlot.LANGUAGE, SymbolsSlot.LANGUAGE.shown(2, voiceAvailable = false))
        assertEquals(SymbolsSlot.EMOJI, SymbolsSlot.EMOJI.shown(1, voiceAvailable = false))
    }

    @Test
    fun `each choice takes the Settings key's place on every symbols page, moving nothing`() {
        val codes = mapOf(
            SymbolsSlot.VOICE to SpecialKeyCode.VOICE,
            SymbolsSlot.EMOJI to SpecialKeyCode.EXTENSIONS,
            SymbolsSlot.LANGUAGE to SpecialKeyCode.LANGUAGE,
        )
        for (page in pages) for ((slot, code) in codes) {
            val shown = page.withSymbolsSlot(slot, switchTargets = 2, voiceAvailable = true)
            assertNotNull("$slot on ${page.id}", shown.keyForCode(code))
            assertNull(shown.keyForCode(SpecialKeyCode.SETTINGS))
            assertEquals(KeyType.SPECIAL, shown.keyForCode(code)!!.keyType)
            assertEquals(page.rows.last().keys.map { it.widthWeight }, shown.rows.last().keys.map { it.widthWeight })
            assertEquals(
                page.rows.last().keys.indexOfFirst { it.code == SpecialKeyCode.SETTINGS },
                shown.rows.last().keys.indexOfFirst { it.code == code },
            )
        }
    }

    @Test
    fun `Settings and letters are left as they are`() {
        for (page in pages) {
            assertSame(page, page.withSymbolsSlot(SymbolsSlot.SETTINGS, 2, true))
            assertSame(page, page.withSymbolsSlot(SymbolsSlot.VOICE, 2, false))
        }
        assertSame(Layouts.QwertyEnUS, Layouts.QwertyEnUS.withSymbolsSlot(SymbolsSlot.EMOJI, 2, true))
    }

    @Test
    fun `nothing stored, or a choice this build doesn't know, is voice`() {
        assertEquals(SymbolsSlot.VOICE, SymbolsSlot.fromStored(null))
        assertEquals(SymbolsSlot.VOICE, SymbolsSlot.fromStored("gone"))
        assertEquals(SymbolsSlot.EMOJI, SymbolsSlot.fromStored("EMOJI"))
    }
}
