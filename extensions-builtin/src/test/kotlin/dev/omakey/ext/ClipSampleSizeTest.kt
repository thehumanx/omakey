package dev.omakey.ext

import org.junit.Assert.assertEquals
import org.junit.Test

class ClipSampleSizeTest {
    @Test fun screenshotInSmallCellIsDownsampled() {
        // 1080×2400 screenshot in a ~300×220 px grid cell: 1080/4=270 < 300, so 2 is the most.
        assertEquals(2, clipSampleSize(1080, 2400, 300, 220))
    }

    @Test fun stillCoversBothSides() {
        val s = clipSampleSize(4000, 3000, 500, 200)
        assert(4000 / s >= 500 && 3000 / s >= 200)
        assertEquals(8, s)
    }

    @Test fun smallImageIsNotSampled() {
        assertEquals(1, clipSampleSize(200, 100, 300, 220))
    }

    @Test fun unboundedTargetDecodesFull() {
        assertEquals(1, clipSampleSize(4000, 3000, 0, 0))
    }

    @Test fun oneBoundedSideLimitsByThatSide() {
        assertEquals(4, clipSampleSize(4000, 3000, 0, 700))
    }
}
