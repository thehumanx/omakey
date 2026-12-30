package dev.omakey.core.predict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonalPairsTest {
    private var now = 1_000_000L
    private val pairs = PersonalPairs { now }
    private val day = 86_400_000L

    @Test fun `once is not a habit, twice is`() {
        pairs.record("good", "vibes")
        assertNull(pairs.after("good"))
        pairs.record("good", "vibes")
        assertEquals(setOf("vibes"), pairs.after("good")!!.words)
    }

    @Test fun `the general model decides at first and habits take over`() {
        repeat(2) { pairs.record("good", "vibes") }
        val early = pairs.after("good")!!
        assertTrue(early.chance("vibes", 0.0) < early.chance("morning", 0.6))
        repeat(10) { pairs.record("good", "vibes") }
        val later = pairs.after("good")!!
        assertTrue(later.chance("vibes", 0.0) > later.chance("morning", 0.6))
    }

    @Test fun `an old habit fades`() {
        repeat(3) { pairs.record("good", "vibes") }
        now += 200 * day
        assertNull(pairs.after("good"))
    }

    @Test fun `forgetting a word forgets every pair it is in`() {
        repeat(2) { pairs.record("good", "vibes"); pairs.record("vibes", "only"); pairs.record("good", "stuff") }
        pairs.forget("vibes")
        assertEquals(1, pairs.size)
        assertEquals(setOf("stuff"), pairs.after("good")!!.words)
        assertNull(pairs.after("vibes"))
    }

    @Test fun `it stays bounded, letting the weakest go`() {
        repeat(5) { pairs.record("good", "vibes") }
        var dropped = 0
        for (i in 0..PersonalPairs.MAX_PAIRS) dropped += pairs.record("w${i / 50}", "x$i").dropped.size
        assertTrue(dropped > 0)
        assertTrue(pairs.size <= PersonalPairs.MAX_PAIRS)
        assertFalse(pairs.after("good") == null)
    }
}
