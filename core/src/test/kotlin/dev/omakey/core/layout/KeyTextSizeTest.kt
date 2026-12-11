package dev.omakey.core.layout

import org.junit.Assert.assertEquals
import org.junit.Test

class KeyTextSizeTest {
    @Test
    fun `steps are kept, anything else falls back to the default`() {
        assertEquals(KeyTextSize.STEPS, KeyTextSize.STEPS.map(KeyTextSize::sanitize))
        assertEquals(KeyTextSize.DEFAULT, KeyTextSize.sanitize(400))
        assertEquals(KeyTextSize.DEFAULT, KeyTextSize.sanitize(0))
    }

    @Test
    fun `the default draws keys as they always were`() = assertEquals(1f, KeyTextSize.scale(KeyTextSize.DEFAULT))

    @Test
    fun `the largest step keeps a letter under a third of the shortest row`() {
        // 180dp keyboard ÷ 4 rows = 45dp; a 24sp letter at the largest step must stay well inside.
        val largest = 24 * KeyTextSize.scale(KeyTextSize.STEPS.max())
        assert(largest <= 45 * 0.7f) { "$largest" }
    }
}
