package dev.omakey.app.keyboard

import dev.omakey.app.keyboard.testing.KeyboardHarness
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The "Update available" chip: where it shows, what takes it away, and what it reports. When it is
 * due is `StoreUpdateNoticeTest`. */
class StoreUpdateChipTest {
    private val board = KeyboardHarness()
    private val gone = mutableListOf<Pair<Long, Boolean>>()
    @After fun close() = board.close()

    private val shown get() = board.vm.uiState.value.storeUpdateOffered
    private fun offer() = board.vm.offerStoreUpdate { visibleMs, tapped -> gone += visibleMs to tapped }

    @Test fun `typing takes it away and says how long it was up`() {
        offer()
        assertTrue(shown)
        board.pause(5_000)
        assertTrue(shown)
        board.type("hi ")
        assertFalse(shown)
        assertEquals(1, gone.size)
        assertTrue(gone.single().first >= 5_000)
        assertFalse(gone.single().second)
        assertEquals("Hi |", board.withCursor)
    }

    @Test fun `a tap is reported once`() {
        offer()
        board.vm.dismissStoreUpdate(tapped = true)
        board.vm.dismissStoreUpdate()
        assertFalse(shown)
        assertEquals(listOf(true), gone.map { it.second })
    }

    @Test fun `gone in the next field`() {
        offer()
        board.openField("hello")
        assertFalse(shown)
    }

    @Test fun `never in a password field, and not counted as shown there`() {
        board.openField("", android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD)
        offer()
        assertFalse(shown)
        assertTrue(gone.isEmpty())
    }

    @Test fun `not over the lock screen, a copied clip or another bar page`() {
        board.vm.setDeviceLocked(true)
        offer(); assertFalse(shown)
        board.vm.setDeviceLocked(false)
        board.openBarPage(TopStripTab.TOOLS)
        offer(); assertFalse(shown)
        board.openBarPage(TopStripTab.SUGGESTIONS)
        board.vm.offerRecentClip("copied", board.nowMs)
        offer(); assertFalse(shown)
        assertTrue(gone.isEmpty())
    }
}
