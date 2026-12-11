package dev.omakey.core.clipboard

import org.junit.Assert.assertEquals
import org.junit.Test

class RecentClipOfferTest {

    @Test
    fun `a clip is offered for the window after it was copied, then not`() {
        assertEquals(RecentClipOffer.WINDOW_MS, RecentClipOffer.remainingMs(1_000, 1_000))
        assertEquals(RecentClipOffer.WINDOW_MS - 10_000, RecentClipOffer.remainingMs(1_000, 11_000))
        assertEquals(0L, RecentClipOffer.remainingMs(1_000, 1_000 + RecentClipOffer.WINDOW_MS))
        assertEquals(0L, RecentClipOffer.remainingMs(1_000, 10_000_000))
    }

    @Test
    fun `a copy time in the future counts as just copied`() {
        assertEquals(RecentClipOffer.WINDOW_MS, RecentClipOffer.remainingMs(5_000, 1_000))
    }

    @Test
    fun `the label is one line and cut short`() {
        assertEquals("hello world", RecentClipOffer.label("  hello\n\n  world "))
        val long = "https://example.com/a/very/long/path/that/goes/on"
        val label = RecentClipOffer.label(long)
        assertEquals(RecentClipOffer.MAX_LABEL, label.length)
        assertEquals('…', label.last())
    }
}
