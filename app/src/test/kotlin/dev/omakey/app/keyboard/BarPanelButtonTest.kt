package dev.omakey.app.keyboard

import dev.omakey.app.keyboard.testing.KeyboardHarness
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The emoji or clipboard button at the end of the suggestion bar. The bar stays on screen while
 * quick access or the language list is open, so one tap must bring its panel to the front from any
 * of them, and the next tap close it.
 */
class BarPanelButtonTest {
    private val open = mutableListOf<KeyboardHarness>()
    private fun keyboard() = KeyboardHarness().also { open += it }
    @After fun closeAll() = open.forEach { it.close() }

    private val emoji = "builtin.emoji"
    private val KeyboardHarness.emojiShowing get() = vm.uiState.value.panelShowing(emoji)

    @Test fun `opens, then closes`() = with(keyboard()) {
        vm.toggleExtension(emoji)
        assertTrue(emojiShowing)
        vm.toggleExtension(emoji)
        assertFalse(emojiShowing)
    }

    @Test fun `replaces the language list`() = with(keyboard()) {
        vm.openLanguagePicker()
        vm.toggleExtension(emoji)
        assertTrue(emojiShowing)
        assertFalse(vm.uiState.value.languagePickerOpen)
    }

    @Test fun `replaces quick access`() = with(keyboard()) {
        vm.toggleQuickAccess()
        vm.toggleExtension(emoji)
        assertTrue(emojiShowing)
        assertFalse(vm.uiState.value.quickAccessOpen)
    }

    @Test fun `a panel behind the language list is brought back, not closed`() = with(keyboard()) {
        vm.toggleExtension(emoji)
        vm.openLanguagePicker()
        assertFalse(emojiShowing)
        vm.toggleExtension(emoji)
        assertTrue(emojiShowing)
    }
}

/** ABC in the emoji panel means letters, also when the panel was opened from a symbols page. */
class EmojiPanelAbcTest {
    private val open = mutableListOf<KeyboardHarness>()
    private fun keyboard() = KeyboardHarness().also { open += it }
    @After fun closeAll() = open.forEach { it.close() }

    @Test fun `ABC goes to the letters from a symbols page`() = with(keyboard()) {
        val letters = vm.uiState.value.layout.id
        type("hi")
        tap(dev.omakey.core.layout.SpecialKeyCode.SYMBOLS)
        org.junit.Assert.assertNotEquals(letters, vm.uiState.value.layout.id)
        vm.toggleExtension("builtin.emoji")
        vm.extensionHost.close()
        assertFalse(vm.uiState.value.panelShowing("builtin.emoji"))
        org.junit.Assert.assertEquals(letters, vm.uiState.value.layout.id)
    }
}
