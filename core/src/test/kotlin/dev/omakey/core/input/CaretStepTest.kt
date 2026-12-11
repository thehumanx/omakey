package dev.omakey.core.input

import android.view.KeyEvent.KEYCODE_DPAD_DOWN
import android.view.KeyEvent.KEYCODE_DPAD_LEFT
import android.view.KeyEvent.KEYCODE_DPAD_RIGHT
import android.view.KeyEvent.KEYCODE_DPAD_UP
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CaretStepTest {
    @Test
    fun `no arrow goes out at the edges of the text, where the app would take it`() {
        assertFalse(CaretStep.allowed(KEYCODE_DPAD_LEFT, before = "", after = "hello"))
        assertFalse(CaretStep.allowed(KEYCODE_DPAD_RIGHT, before = "hello", after = ""))
        assertTrue(CaretStep.allowed(KEYCODE_DPAD_LEFT, before = "h", after = ""))
        assertTrue(CaretStep.allowed(KEYCODE_DPAD_RIGHT, before = "", after = "o"))
    }

    @Test
    fun `up and down need a line break that way, so a single-line field never gets them`() {
        assertFalse(CaretStep.allowed(KEYCODE_DPAD_UP, before = "search terms", after = ""))
        assertFalse(CaretStep.allowed(KEYCODE_DPAD_DOWN, before = "", after = "search terms"))
        assertTrue(CaretStep.allowed(KEYCODE_DPAD_UP, before = "line one\nline", after = " two"))
        assertTrue(CaretStep.allowed(KEYCODE_DPAD_DOWN, before = "line", after = " one\nline two"))
        assertFalse(CaretStep.allowed(KEYCODE_DPAD_DOWN, before = "one\ntwo", after = " end"))
    }

    @Test
    fun `a selection grown forward moves its end, grown back its start`() {
        assertEquals("ab" + "cd" to "ef", CaretStep.around("ab", "cd", "ef", headAfterAnchor = true))
        assertEquals("ab" to "cd" + "ef", CaretStep.around("ab", "cd", "ef", headAfterAnchor = false))
        // Everything up to the end selected forward: Shift+Right has nowhere to go, Shift+Left shrinks it.
        val (before, after) = CaretStep.around("", "all of it", "", headAfterAnchor = true)
        assertFalse(CaretStep.allowed(KEYCODE_DPAD_RIGHT, before, after))
        assertTrue(CaretStep.allowed(KEYCODE_DPAD_LEFT, before, after))
    }
}
