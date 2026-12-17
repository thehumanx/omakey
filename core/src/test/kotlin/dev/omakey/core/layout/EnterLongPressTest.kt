package dev.omakey.core.layout

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EnterLongPressTest {

    @Test
    fun `letters and symbols open emoji`() {
        assertTrue(EnterLongPress.opensEmoji(enabled = true, emojiSearchOpen = false, layoutId = Layouts.QwertyEnUS.id, emojiAvailable = true))
        assertTrue(EnterLongPress.opensEmoji(enabled = true, emojiSearchOpen = false, layoutId = Layouts.Symbols1.id, emojiAvailable = true))
    }

    @Test
    fun `number pads keep enter`() {
        for (id in NumberPads.IDS) assertFalse(id, EnterLongPress.opensEmoji(true, false, id, true))
    }

    @Test
    fun `emoji search keeps enter`() =
        assertFalse(EnterLongPress.opensEmoji(enabled = true, emojiSearchOpen = true, layoutId = Layouts.QwertyEnUS.id, emojiAvailable = true))

    @Test
    fun `no emoji panel keeps enter`() =
        assertFalse(EnterLongPress.opensEmoji(enabled = true, emojiSearchOpen = false, layoutId = Layouts.QwertyEnUS.id, emojiAvailable = false))

    @Test
    fun `turned off keeps enter`() =
        assertFalse(EnterLongPress.opensEmoji(enabled = false, emojiSearchOpen = false, layoutId = Layouts.QwertyEnUS.id, emojiAvailable = true))
}
