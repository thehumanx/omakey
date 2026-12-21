package dev.omakey.core.gesture

import dev.omakey.core.gesture.TwoThumbSwipe.Start
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TwoThumbSwipeTest {
    private val top = listOf(81, 87, 69, 80) // Q W E … P
    private val bottom = listOf(-2, -7, 32, 46, 10) // ?123 emoji space . Enter

    @Test
    fun `the bottom row's outer keys start a swipe up, in either order`() {
        assertEquals(Start.BOTTOM_CORNERS, TwoThumbSwipe.start(-2, 10, top, bottom, topAllowed = false))
        assertEquals(Start.BOTTOM_CORNERS, TwoThumbSwipe.start(10, -2, top, bottom, topAllowed = false))
    }

    @Test
    fun `the top row's outer keys start a swipe down only when allowed`() {
        assertNull(TwoThumbSwipe.start(81, 80, top, bottom, topAllowed = false))
        assertEquals(Start.TOP_CORNERS, TwoThumbSwipe.start(80, 81, top, bottom, topAllowed = true))
    }

    @Test
    fun `any other pair is ordinary typing`() {
        assertNull(TwoThumbSwipe.start(-2, 32, top, bottom, topAllowed = true))
        assertNull(TwoThumbSwipe.start(87, 69, top, bottom, topAllowed = true))
        assertNull(TwoThumbSwipe.start(10, 10, top, bottom, topAllowed = true))
    }

    @Test
    fun `both thumbs must travel the distance`() {
        assertTrue(TwoThumbSwipe.reached(100f, 120f, heightPx = 200f, distance = 0.5f))
        assertFalse(TwoThumbSwipe.reached(100f, 90f, heightPx = 200f, distance = 0.5f))
        // Clamped: no setting makes it shorter than half the height.
        assertFalse(TwoThumbSwipe.reached(60f, 60f, heightPx = 200f, distance = 0.1f))
    }

    @Test
    fun `an unknown stored action reads as Quick settings`() {
        assertEquals(TwoThumbSwipe.Action.QUICK_SETTINGS, TwoThumbSwipe.Action.of("gone"))
        assertEquals(TwoThumbSwipe.Action.OFF, TwoThumbSwipe.Action.of("off"))
    }

    @Test
    fun `voice, settings, and undo and redo are stored and read back`() {
        assertEquals(TwoThumbSwipe.Action.VOICE, TwoThumbSwipe.Action.of("voice"))
        assertEquals(TwoThumbSwipe.Action.SETTINGS, TwoThumbSwipe.Action.of("settings"))
        assertEquals(TwoThumbSwipe.Action.UNDO_REDO, TwoThumbSwipe.Action.of("undo_redo"))
    }
}
