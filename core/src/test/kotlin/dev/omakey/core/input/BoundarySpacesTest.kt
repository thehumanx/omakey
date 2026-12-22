package dev.omakey.core.input

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BoundarySpacesTest {
    private var now = 10_000L
    private val spaces = BoundarySpaces { now }

    @Test fun `a word's space may move once, for the next keystroke only`() {
        spaces.spaceTyped(endsWord = true)
        assertTrue(spaces.takeWordSpace())
        assertFalse(spaces.takeWordSpace())
    }

    @Test fun `a space after a mark is not a word's space`() {
        spaces.spaceTyped(endsWord = false)
        assertFalse(spaces.takeWordSpace())
    }

    @Test fun `asking about an added space that isn't there leaves the word space alone`() {
        spaces.spaceTyped(endsWord = true)
        assertFalse(spaces.takeAutoSpace())
        assertTrue(spaces.takeWordSpace())
    }

    @Test fun `taking the added space uses up the word space too`() {
        spaces.spaceTyped(endsWord = true)
        spaces.autoSpaceAdded()
        assertTrue(spaces.takeAutoSpace())
        assertFalse(spaces.takeWordSpace())
        assertFalse(spaces.takeAutoSpace())
    }

    @Test fun `the habit space after a picked word is swallowed once`() {
        spaces.pickedWordFinished()
        assertTrue(spaces.swallowsHabitSpace { " " })
        assertFalse(spaces.swallowsHabitSpace { " " })
    }

    @Test fun `no habit space is swallowed when the text moved on`() {
        spaces.pickedWordFinished()
        assertFalse(spaces.swallowsHabitSpace { "x" })
    }

    @Test fun `the text isn't read when nothing was picked`() {
        spaces.spaceTyped(endsWord = true)
        assertFalse(spaces.swallowsHabitSpace { error("read the field for nothing") })
    }

    @Test fun `a second space inside the window is a double space`() {
        spaces.spaceTyped(endsWord = true)
        now += 300
        assertTrue(spaces.isDoubleSpace(enabled = true, windowMs = { 400 }, textBefore = { " " }))
    }

    @Test fun `a second space after the window is not`() {
        spaces.spaceTyped(endsWord = true)
        now += 500
        assertFalse(spaces.isDoubleSpace(enabled = true, windowMs = { 400 }, textBefore = { " " }))
    }

    @Test fun `switched off, or used up, there is no double space`() {
        spaces.spaceTyped(endsWord = true)
        assertFalse(spaces.isDoubleSpace(enabled = false, windowMs = { 400 }, textBefore = { " " }))
        spaces.doubleSpaceUsed()
        assertFalse(spaces.isDoubleSpace(enabled = true, windowMs = { 400 }, textBefore = { " " }))
    }

    @Test fun `settling keeps the picked space and the double-space window`() {
        spaces.pickedWordFinished()
        spaces.settle()
        assertFalse(spaces.takeWordSpace())
        // The picked-word rule needs the word space too, so it no longer swallows.
        assertFalse(spaces.swallowsHabitSpace { " " })
        spaces.spaceTyped(endsWord = true)
        spaces.settle()
        assertTrue(spaces.isDoubleSpace(enabled = true, windowMs = { 400 }, textBefore = { " " }))
    }

    @Test fun `reset forgets everything`() {
        spaces.pickedWordFinished()
        spaces.autoSpaceAdded()
        spaces.spaceTyped(endsWord = true)
        spaces.reset()
        assertFalse(spaces.takeAutoSpace())
        assertFalse(spaces.takeWordSpace())
        assertFalse(spaces.swallowsHabitSpace { " " })
        assertFalse(spaces.isDoubleSpace(enabled = true, windowMs = { 400 }, textBefore = { " " }))
    }
}
