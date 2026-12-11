package dev.omakey.app.keyboard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSentTest {
    private fun emptied(start: Int = 0, end: Int = 0, before: String = "", after: String = "", sinceOwn: Long = 5_000) =
        appEmptiedField(start, end, before, after, sinceOwn, ownDeletionWindowMs = 1_000)

    @Test
    fun `an empty box at 0 that the keyboard didn't empty is a send`() = assertTrue(emptied())

    @Test
    fun `backspacing the box empty yourself is not`() = assertFalse(emptied(sinceOwn = 200))

    @Test
    fun `text left in the box, or a cursor elsewhere, is not`() {
        assertFalse(emptied(after = "hello"))
        assertFalse(emptied(before = "5 82", start = 4, end = 4))
        assertFalse(emptied(start = 0, end = 3))
    }
}
