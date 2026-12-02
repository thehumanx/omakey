package dev.omakey.core.feedback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class TakePickerTest {

    @Test
    fun `never repeats a take`() {
        val picker = TakePicker(Random(7))
        var last = -1
        val seen = mutableSetOf<Int>()
        repeat(10_000) {
            val i = picker.next(FeedbackEvent.LETTER, 5).index
            assertNotEquals(last, i)
            assertTrue(i in 0 until 5)
            seen += i
            last = i
        }
        assertEquals("every take gets used", 5, seen.size)
    }

    @Test
    fun `events keep their own history`() {
        val picker = TakePicker(Random(1))
        val a = picker.next(FeedbackEvent.LETTER, 2).index
        picker.next(FeedbackEvent.SPACE, 2)
        assertNotEquals(a, picker.next(FeedbackEvent.LETTER, 2).index)
    }

    @Test
    fun `rate and gain stay in range`() {
        val picker = TakePicker(Random(3))
        repeat(5_000) {
            val c = picker.next(FeedbackEvent.LETTER, 4)
            assertTrue(c.rate in 0.97f..1.03f)
            assertTrue(c.gain in 0.84f..1.0f)
        }
    }

    @Test
    fun `single take always index 0`() {
        val picker = TakePicker(Random(2))
        repeat(50) { assertEquals(0, picker.next(FeedbackEvent.ENTER, 1).index) }
    }

    @Test
    fun `kalimba same key same note`() {
        val picker = TakePicker(Random(4))
        val first = picker.kalimba(column = 3, row = 1, takeCount = 10)
        repeat(20) {
            val again = picker.kalimba(3, 1, 10)
            assertEquals(first.index, again.index)
            assertEquals(1f, again.rate)
        }
        assertEquals(5, first.index)
        assertEquals(1, picker.kalimba(column = 9, row = 1, takeCount = 10).index) // wraps
    }

    @Test
    fun `a newly chosen pack plays only once loaded, never the old one`() {
        // Reported 2026-12-02: after switching, the previous sound played for a second.
        val active = ActivePack("click_deep")
        active.markLoaded("click_deep")
        assertEquals("click_deep", active.playing)
        active.request("kalimba")
        assertEquals(null, active.playing)
        active.markLoaded("bubble") // not the requested one
        assertEquals(null, active.playing)
        active.markLoaded("kalimba")
        assertEquals("kalimba", active.playing)
        active.request("click_deep") // already loaded: switches at once
        assertEquals("click_deep", active.playing)
    }

    @Test
    fun `held repeats keep a steady level so they only ever step down`() {
        val picker = TakePicker(Random(5))
        repeat(200) { assertEquals(1f, picker.next(FeedbackEvent.BACKSPACE, 3, repeat = it + 1).gain) }
    }
}
