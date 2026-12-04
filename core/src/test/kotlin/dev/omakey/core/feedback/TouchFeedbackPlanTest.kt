package dev.omakey.core.feedback

import dev.omakey.core.layout.SpecialKeyCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchFeedbackPlanTest {

    @Test
    fun `two pointers down produce two key-down events`() {
        val plan = TouchFeedbackPlan()
        assertEquals(FeedbackEvent.LETTER, plan.down(1, 'a'.code, isCharacter = true))
        assertEquals(FeedbackEvent.SPACE, plan.down(2, SpecialKeyCode.SPACE, isCharacter = false))
        assertEquals(FeedbackEvent.RELEASE, plan.up(1, cancelled = false, tapResolved = true))
        assertEquals(FeedbackEvent.RELEASE, plan.up(2, cancelled = false, tapResolved = true))
    }

    @Test
    fun `swipe after down plays swipe but no release`() {
        val plan = TouchFeedbackPlan()
        plan.down(1, 'a'.code, true)
        assertTrue(plan.swipeCommitted(1))
        assertFalse("a swipe is voiced once", plan.swipeCommitted(1))
        assertNull(plan.up(1, cancelled = false, tapResolved = true))
    }

    @Test
    fun `cancelled touch plays no release`() {
        val plan = TouchFeedbackPlan()
        plan.down(1, 'a'.code, true)
        assertNull(plan.up(1, cancelled = true, tapResolved = true))
    }

    @Test
    fun `a held key that became something else plays no release`() {
        val plan = TouchFeedbackPlan()
        plan.down(1, SpecialKeyCode.SPACE, false)
        plan.suppressRelease(1) // e.g. the spacebar trackpad took over
        assertNull(plan.up(1, cancelled = false, tapResolved = true))
    }

    @Test
    fun `spacer key plays nothing`() {
        val plan = TouchFeedbackPlan()
        assertNull(plan.down(1, 0, isCharacter = false))
        assertNull(plan.up(1, cancelled = false, tapResolved = true))
    }

    @Test
    fun `an up without a down plays nothing`() {
        assertNull(TouchFeedbackPlan().up(9, cancelled = false, tapResolved = true))
    }

    @Test
    fun `first finger finalized early by a second finger still releases when it lifts`() {
        val plan = TouchFeedbackPlan()
        plan.down(1, 'a'.code, true)
        plan.resolvedTap(1) // a second finger landed: the first was typed as a tap right away
        plan.down(2, 'b'.code, true)
        // Its real lift: the gesture machine is idle by now, so this isn't a KeyTap any more.
        assertEquals(FeedbackEvent.RELEASE, plan.up(1, cancelled = false, tapResolved = false))
    }

    @Test
    fun `a lift that is not a tap plays no release`() {
        val plan = TouchFeedbackPlan()
        plan.down(1, 'a'.code, true)
        assertNull(plan.up(1, cancelled = false, tapResolved = false))
    }
}
