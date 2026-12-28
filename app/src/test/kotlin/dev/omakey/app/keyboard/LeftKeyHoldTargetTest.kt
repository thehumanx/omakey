package dev.omakey.app.keyboard

import dev.omakey.app.keyboard.testing.KeyboardHarness
import dev.omakey.core.layout.SpecialKeyCode
import dev.omakey.core.layout.SymbolsSlot
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Holding the key left of the spacebar, through the real layouts the keyboard shows. */
class LeftKeyHoldTargetTest {
    private val open = mutableListOf<KeyboardHarness>()
    private fun keyboard() = KeyboardHarness().also { open += it }
    @After fun closeAll() = open.forEach { it.close() }

    @Test fun `without a voice keyboard, holding emoji opens Settings, as on the symbols page`() = with(keyboard()) {
        assertEquals(SpecialKeyCode.SETTINGS, vm.leftKeyHoldTarget(SpecialKeyCode.EXTENSIONS))
    }

    @Test fun `on the symbols page itself the key keeps its own hold`() = with(keyboard()) {
        layoutPreferences.setSymbolsSlot(SymbolsSlot.EMOJI)
        tap(SpecialKeyCode.SYMBOLS)
        assertNull(vm.leftKeyHoldTarget(SpecialKeyCode.EXTENSIONS))
    }

    @Test fun `the emoji search box keeps a plain press`() = with(keyboard()) {
        vm.openEmojiSearch()
        assertNull(vm.leftKeyHoldTarget(SpecialKeyCode.EXTENSIONS))
    }
}
