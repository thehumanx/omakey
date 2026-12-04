package dev.omakey.app.keyboard

import dev.omakey.app.keyboard.ui.LoadGate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A painting that fails to decode (low memory, a corrupt asset) must not be re-read on every
 * keystroke: KeyboardRoot recomposes on each one, and each composition asks for the image. */
class BackdropLoadGateTest {
    @Test fun `one load at a time per image`() {
        val gate = LoadGate()
        assertTrue(gate.tryStart("a"))
        assertFalse(gate.tryStart("a"))
        assertTrue(gate.tryStart("b"))
    }

    @Test fun `a failed image is not retried until the gate is reset`() {
        val gate = LoadGate()
        assertTrue(gate.tryStart("a"))
        gate.finish("a", succeeded = false)
        assertFalse(gate.tryStart("a"))
        gate.reset()
        assertTrue(gate.tryStart("a"))
    }

    @Test fun `a loaded image can be loaded again after eviction`() {
        val gate = LoadGate()
        assertTrue(gate.tryStart("a"))
        gate.finish("a", succeeded = true)
        assertTrue(gate.tryStart("a"))
    }
}
