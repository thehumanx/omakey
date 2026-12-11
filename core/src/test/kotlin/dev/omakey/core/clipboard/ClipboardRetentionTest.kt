package dev.omakey.core.clipboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClipboardRetentionTest {

    @Test
    fun `each choice cuts off clips older than its age`() {
        val now = 10_000_000_000L
        assertEquals(now - 3_600_000L, ClipboardRetention.HOUR.cutoff(now))
        assertEquals(now - 86_400_000L, ClipboardRetention.DAY.cutoff(now))
        assertEquals(now - 7 * 86_400_000L, ClipboardRetention.WEEK.cutoff(now))
    }

    @Test
    fun `never keeps everything`() {
        assertNull(ClipboardRetention.NEVER.cutoff(123L))
    }

    @Test
    fun `an unknown or missing stored value keeps the old behaviour`() {
        assertEquals(ClipboardRetention.NEVER, ClipboardRetention.fromId(null))
        assertEquals(ClipboardRetention.NEVER, ClipboardRetention.fromId("fortnight"))
        assertEquals(ClipboardRetention.DAY, ClipboardRetention.fromId("day"))
    }
}
