package dev.omakey.core.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpacebarLabelTest {
    private val language = "EN - Colemak"

    @Test
    fun `language shows only when there is something to switch to, omakey otherwise`() {
        assertEquals("omakey", SpacebarLabel.text(SpacebarLabel.LANGUAGE, switchTargets = 1, languageLabel = language))
        // Two languages, or one language with two layouts on: both count.
        assertEquals(language, SpacebarLabel.text(SpacebarLabel.LANGUAGE, switchTargets = 2, languageLabel = language))
    }

    @Test
    fun `omakey shows always and blank never`() {
        for (targets in listOf(1, 3)) {
            assertEquals("omakey", SpacebarLabel.text(SpacebarLabel.OMAKEY, targets, language))
            assertNull(SpacebarLabel.text(SpacebarLabel.BLANK, targets, language))
        }
    }

    @Test
    fun `an unknown stored value falls back to the language`() {
        assertEquals(SpacebarLabel.LANGUAGE, SpacebarLabel.sanitize("rainbow"))
        assertEquals(SpacebarLabel.LANGUAGE, SpacebarLabel.sanitize(null))
        assertEquals(SpacebarLabel.OMAKEY, SpacebarLabel.sanitize(SpacebarLabel.OMAKEY))
    }

    @Test
    fun `the default keeps today's keyboards as they are`() {
        assertEquals(SpacebarLabel.LANGUAGE, LayoutSettings().spacebarLabel)
    }
}
