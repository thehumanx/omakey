package dev.omakey.core.clipboard

import org.junit.Assert.assertEquals
import org.junit.Test

class ClipSearchTest {
    private val clips = listOf("Meet at 12 Baker Street", "OTP 448213", "baker's dozen")

    @Test fun `a blank query keeps everything`() = assertEquals(clips, ClipSearch.filter(clips, "  ") { it })

    @Test fun `matches anywhere, any case, in order`() =
        assertEquals(listOf("Meet at 12 Baker Street", "baker's dozen"), ClipSearch.filter(clips, " BAKER") { it })

    @Test fun `a code is found by its middle`() = assertEquals(listOf("OTP 448213"), ClipSearch.filter(clips, "821") { it })

    @Test fun `a preview is one line`() = assertEquals("a b c", ClipSearch.preview("a\n b\tc ", ""))

    @Test fun `a match far in starts the preview just before it`() =
        assertEquals("…, at 12 Baker Street", ClipSearch.preview("Meet me at the cafe we love, at 12 Baker Street", "baker"))

    @Test fun `a match near the start keeps the start`() =
        assertEquals("Meet at 12 Baker", ClipSearch.preview("Meet at 12 Baker", "at"))
}

