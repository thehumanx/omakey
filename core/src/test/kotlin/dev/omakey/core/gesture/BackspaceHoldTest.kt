package dev.omakey.core.gesture

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackspaceHoldTest {
    private fun slides(dx: Float, dy: Float = 0f, repeating: Boolean = false) =
        BackspaceHold.slides(dx, dy, repeating, slopPx = 10f, repeatingSlidePx = 60f)

    @Test fun `a held key slides left past the slop, and only left`() {
        assertTrue(slides(-11f))
        assertFalse(slides(-9f))
        assertFalse(slides(40f))
        assertFalse(slides(-20f, dy = 30f))
    }

    @Test fun `a drift while deletes repeat isn't a slide, a clear slide still is`() {
        assertFalse(slides(-30f, repeating = true))
        assertTrue(slides(-61f, repeating = true))
    }

    @Test fun `a slow tap still deletes one letter`() {
        assertTrue(BackspaceHold.liftDeletesOne(held = true, repeating = false, cancelled = false))
        assertFalse(BackspaceHold.liftDeletesOne(held = true, repeating = true, cancelled = false))
        assertFalse(BackspaceHold.liftDeletesOne(held = true, repeating = false, cancelled = true))
        assertFalse(BackspaceHold.liftDeletesOne(held = false, repeating = false, cancelled = false))
    }
}
