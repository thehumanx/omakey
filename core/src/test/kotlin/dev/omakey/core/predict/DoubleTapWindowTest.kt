package dev.omakey.core.predict

import org.junit.Assert.assertEquals
import org.junit.Test

class DoubleTapWindowTest {
    @Test
    fun `the window defaults to half a second, so nobody's typing changes on update`() {
        assertEquals(500, AutocorrectSettings().doubleTapSpaceWindowMs)
    }

    @Test
    fun `a stored window outside the slider's range is pulled back into it`() {
        assertEquals(300, AutocorrectSettings.clampDoubleTapWindow(100))
        assertEquals(500, AutocorrectSettings.clampDoubleTapWindow(500))
        assertEquals(2000, AutocorrectSettings.clampDoubleTapWindow(5000))
    }
}
