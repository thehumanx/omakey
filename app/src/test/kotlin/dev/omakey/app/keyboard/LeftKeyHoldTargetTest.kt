package dev.omakey.app.keyboard

import dev.omakey.app.keyboard.testing.KeyboardHarness
import dev.omakey.core.layout.SpecialKeyCode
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

    @Test fun `accessible mode knows the held key and what it does, or that there is none`() = with(keyboard()) {
        assertEquals(SpecialKeyCode.EXTENSIONS to SpecialKeyCode.SETTINGS, vm.leftKeyHold())
        layoutPreferences.setEmojiSlotKey(dev.omakey.core.layout.HIDDEN_KEY)
        pause(1)
        assertNull(vm.leftKeyHold())
    }

    @Test fun `on the symbols page itself the key keeps its own hold`() = with(keyboard()) {
        type("hi")
        tap(SpecialKeyCode.SYMBOLS)
        assertEquals(dev.omakey.core.layout.Layouts.Symbols1.id, vm.uiState.value.layout.id)
        // The default slot has another key than emoji, so on the letters this would be Settings.
        assertNull(vm.leftKeyHoldTarget(SpecialKeyCode.EXTENSIONS))
    }

    @Test fun `the emoji search box keeps a plain press`() = with(keyboard()) {
        vm.openEmojiSearch()
        assertNull(vm.leftKeyHoldTarget(SpecialKeyCode.EXTENSIONS))
    }
}
