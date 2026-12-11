package dev.omakey.core.gesture

import dev.omakey.core.gesture.SpacebarTrackpad.Bounds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpacebarTrackpadTest {

    private val pill = Bounds(100f, 10f, 300f, 60f)

    @Test
    fun `pill is centred on the grid`() =
        assertEquals(Bounds(100f, 10f, 300f, 60f), SpacebarTrackpad.pill(400f, 200f, 50f, 10f))

    @Test
    fun `pill never exceeds a narrow grid`() {
        val narrow = SpacebarTrackpad.pill(150f, 200f, 50f, 10f)
        assertEquals(0f, narrow.left)
        assertEquals(150f, narrow.right)
    }

    @Test
    fun `a finger inside the pill is on it`() =
        assertTrue(SpacebarTrackpad.onPill(200f, 30f, pill, slop = 8f))

    @Test
    fun `slop just below the pill still counts`() {
        assertTrue(SpacebarTrackpad.onPill(200f, 67f, pill, slop = 8f))
        assertFalse(SpacebarTrackpad.onPill(200f, 69f, pill, slop = 8f))
    }

    @Test
    fun `overshooting above the pill, even above the grid, still counts`() =
        assertTrue(SpacebarTrackpad.onPill(200f, -40f, pill, slop = 8f))

    @Test
    fun `beside the pill does not count`() {
        assertFalse(SpacebarTrackpad.onPill(90f, 30f, pill, slop = 8f))
        assertFalse(SpacebarTrackpad.onPill(309f, 30f, pill, slop = 8f))
    }

    @Test
    fun `lifting on the pill selects all, even after moving the cursor`() {
        assertEquals(SpacebarTrackpad.Lift.SELECT_ALL, SpacebarTrackpad.onLift(onPill = true, cursorMoved = false, cancelled = false))
        assertEquals(SpacebarTrackpad.Lift.SELECT_ALL, SpacebarTrackpad.onLift(onPill = true, cursorMoved = true, cancelled = false))
    }

    @Test
    fun `lifting off the pill without moving types a space`() =
        assertEquals(SpacebarTrackpad.Lift.SPACE, SpacebarTrackpad.onLift(onPill = false, cursorMoved = false, cancelled = false))

    @Test
    fun `lifting off the pill after moving the cursor does nothing`() =
        assertEquals(SpacebarTrackpad.Lift.NOTHING, SpacebarTrackpad.onLift(onPill = false, cursorMoved = true, cancelled = false))

    @Test
    fun `a cancelled touch never selects all`() {
        assertEquals(SpacebarTrackpad.Lift.NOTHING, SpacebarTrackpad.onLift(onPill = true, cursorMoved = false, cancelled = true))
        assertEquals(SpacebarTrackpad.Lift.NOTHING, SpacebarTrackpad.onLift(onPill = false, cursorMoved = false, cancelled = true))
    }

    @Test
    fun `the resting spacebar position is not on the pill`() =
        assertFalse(SpacebarTrackpad.onPill(200f, 380f, pill, slop = 8f))

    // Fleksy's behaviour (developer, 2026-11-24): reaching the pill selects all at once, without
    // waiting for the lift.
    @Test
    fun `select all lasts only while the finger is on the pill`() {
        assertEquals(true, SpacebarTrackpad.onReachPill(selectedAll = false))
        assertEquals(false, SpacebarTrackpad.onReachPill(selectedAll = true))
        // Leaving undoes it, so coming back selects again.
        assertEquals(true, SpacebarTrackpad.onLeavePill(selectedAll = true))
        assertEquals(false, SpacebarTrackpad.onLeavePill(selectedAll = false))
    }

    @Test
    fun `after selecting all, lifting does nothing more`() {
        assertEquals(SpacebarTrackpad.Lift.NOTHING, SpacebarTrackpad.onLift(onPill = true, cursorMoved = false, cancelled = false, selectedAll = true))
        assertEquals(SpacebarTrackpad.Lift.NOTHING, SpacebarTrackpad.onLift(onPill = false, cursorMoved = false, cancelled = false, selectedAll = true))
    }

    @Test
    fun `select all sits centred at the top`() {
        val all = SpacebarTrackpad.selectAllPill(400f, 128f, 44f, 16f, 12f)
        assertEquals(Bounds(136f, 16f, 264f, 60f), all)
        assertEquals(true, SpacebarTrackpad.onPill(200f, 0f, all, 12f))
        // Below it, sliding up still moves by line.
        assertEquals(false, SpacebarTrackpad.onPill(200f, 120f, all, 12f))
    }

    @Test
    fun `select all fits a grid narrower than the pill`() {
        val all = SpacebarTrackpad.selectAllPill(100f, 128f, 44f, 16f, 12f)
        assertEquals(Bounds(12f, 16f, 88f, 60f), all) // 76 wide, centred in 100
    }

    @Test
    fun `the hint says how to select, then what is selected`() {
        assert(SpacebarTrackpad.hint(selecting = false, selectedAll = false).contains("Second finger"))
        assert(SpacebarTrackpad.hint(selecting = true, selectedAll = false).startsWith("Selecting"))
        assert(SpacebarTrackpad.hint(selecting = true, selectedAll = true).startsWith("Everything"))
    }

    @Test
    fun `a quick slide moves several steps at once`() {
        assertEquals(1, SpacebarTrackpad.stepMultiplier(0.2f))
        assertEquals(2, SpacebarTrackpad.stepMultiplier(SpacebarTrackpad.MEDIUM_PX_PER_MS))
        assertEquals(4, SpacebarTrackpad.stepMultiplier(5f))
    }

    @Test
    fun `steps are whole and signed`() {
        assertEquals(0, SpacebarTrackpad.stepsIn(9f, 10f))
        assertEquals(2, SpacebarTrackpad.stepsIn(25f, 10f))
        assertEquals(-1, SpacebarTrackpad.stepsIn(-15f, 10f))
        assertEquals(0, SpacebarTrackpad.stepsIn(15f, 0f))
    }
}
