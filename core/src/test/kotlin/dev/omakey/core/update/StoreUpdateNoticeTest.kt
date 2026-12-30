package dev.omakey.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StoreUpdateNoticeTest {
    private val day = 86_400_000L
    private val start = 1_000 * day
    private fun check(state: StoreUpdateState, version: Int, at: Long, stale: Int? = null, installed: Int = 96) =
        StoreUpdateNotice.afterCheck(state, installed, StoreUpdateInfo(version, stale), at)
    private fun offered(state: StoreUpdateState, at: Long, installed: Int = 96) = StoreUpdateNotice.shouldOffer(state, installed, at)

    @Test
    fun `waits a week, counted here or by Play`() {
        val found = check(StoreUpdateState(), 97, start)
        assertFalse(offered(found, start + 6 * day))
        assertTrue(offered(found, start + 7 * day))
        assertTrue(offered(check(StoreUpdateState(), 97, start, stale = 8), start))
    }

    @Test
    fun `frequent releases don't restart the week`() {
        val later = check(check(StoreUpdateState(), 97, start), 98, start + 5 * day)
        assertTrue(offered(later, start + 7 * day))
    }

    @Test
    fun `nothing once updated, before the next check too`() {
        val found = check(StoreUpdateState(), 97, start, stale = 30)
        assertFalse(offered(found, start, installed = 97))
        assertFalse(StoreUpdateNotice.isWaiting(check(found, 0, start + day, installed = 97), 97))
        // The week starts again for the version now installed.
        assertFalse(offered(check(found, 98, start + day, installed = 97), start + 2 * day, installed = 97))
    }

    @Test
    fun `seen once is enough for a version, and for a week`() {
        val seen = StoreUpdateNotice.afterShown(check(StoreUpdateState(), 97, start, stale = 8), 3_000, tapped = false, start)
        assertFalse(offered(seen, start + 30 * day))
        val next = check(seen, 98, start + 2 * day)
        assertFalse(offered(next, start + 6 * day))
        assertTrue(offered(next, start + 7 * day))
        // Checking the same version again doesn't bring it back.
        assertFalse(offered(check(seen, 97, start + 30 * day), start + 30 * day))
    }

    @Test
    fun `a glimpse doesn't count as seen, three do`() {
        var state = check(StoreUpdateState(), 97, start, stale = 8)
        repeat(2) {
            state = StoreUpdateNotice.afterShown(state, 400, tapped = false, start)
            assertTrue(offered(state, start))
        }
        assertFalse(offered(StoreUpdateNotice.afterShown(state, 400, tapped = false, start), start))
    }

    @Test
    fun `a tap counts however quick`() {
        val state = check(StoreUpdateState(), 97, start, stale = 8)
        assertFalse(offered(StoreUpdateNotice.afterShown(state, 100, tapped = true, start), start))
    }

    @Test
    fun `checks once a day, and a failed check changes nothing else`() {
        val found = check(StoreUpdateState(), 97, start)
        assertFalse(StoreUpdateNotice.checkDue(found, start + day - 1))
        assertTrue(StoreUpdateNotice.checkDue(found, start + day))
        assertTrue(StoreUpdateNotice.checkDue(found, start - day)) // the clock was set back
        assertEquals(found.copy(lastCheckMs = start + day), StoreUpdateNotice.afterCheck(found, 96, null, start + day))
    }
}
