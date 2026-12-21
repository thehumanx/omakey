package dev.omakey.core.layout

import org.junit.Assert.assertEquals
import org.junit.Test

class PopupStripGeometryTest {

    private fun strip(count: Int) = PopupStripGeometry.of(widthPx = 400f, paddingPx = 8f, count = count, minCellPx = 36f, maxCellPx = 56f)

    @Test
    fun `cells are centred`() {
        val g = strip(2)
        assertEquals(56f, g.cellPx)
        assertEquals(200f - 56f, g.startPx)
        assertEquals(200f + 56f, g.endPx)
    }

    @Test
    fun `the cell under the finger is the one picked`() {
        val g = strip(3) // 168 wide, 116..284
        assertEquals(0, g.indexAt(120f))
        assertEquals(1, g.indexAt(200f))
        assertEquals(2, g.indexAt(280f))
    }

    @Test
    fun `a finger beyond either end picks that end's cell`() {
        val g = strip(3)
        assertEquals(0, g.indexAt(0f))
        assertEquals(2, g.indexAt(399f))
    }

    @Test
    fun `cells shrink to fit, down to the minimum`() {
        val g = strip(10)
        assertEquals(38.4f, g.cellPx, 0.001f)
        assertEquals(8f, g.startPx, 0.001f)
        assertEquals(10, PopupStripGeometry.maxCells(400f, 8f, 36f))
    }

    // Anchored on the held key (issue #33): the plain letter's cell over the key, the options
    // running toward the middle of the keyboard.
    private fun held(count: Int, keyX: Float) =
        PopupStripGeometry.anchored(widthPx = 400f, paddingPx = 8f, count = count, minCellPx = 36f, maxCellPx = 56f, anchorX = keyX)

    @Test
    fun `on the left half the plain letter sits over the key and options run right`() {
        val g = held(2, keyX = 60f)
        assertEquals(60f - 28f, g.startPx)
        assertEquals(0, g.indexAt(60f))
        assertEquals(1, g.indexAt(60f + 56f))
        assertEquals(60f - 28f, g.cellStartPx(0))
        assertEquals(60f + 28f, g.cellStartPx(1))
    }

    @Test
    fun `on the right half the plain letter sits over the key and options run left`() {
        val g = held(2, keyX = 340f)
        assertEquals(0, g.indexAt(340f))
        assertEquals(1, g.indexAt(340f - 56f))
        assertEquals(340f - 28f, g.cellStartPx(0))
        assertEquals(340f - 84f, g.cellStartPx(1))
    }

    @Test
    fun `a strip at the edge stays inside the keyboard`() {
        val left = held(3, keyX = 10f)
        assertEquals(8f, left.startPx)
        assertEquals(0, left.indexAt(10f))
        val right = held(3, keyX = 395f)
        assertEquals(400f - 8f, right.endPx)
        assertEquals(0, right.indexAt(395f))
    }

    @Test
    fun `sliding past the far end is toward the middle on either side`() {
        val left = held(2, keyX = 60f) // 32..144
        assertEquals(true, left.isPastFarEnd(144f + 29f))
        assertEquals(false, left.isPastFarEnd(144f + 27f))
        assertEquals(false, left.isPastFarEnd(0f))
        val right = held(2, keyX = 340f) // 256..368
        assertEquals(true, right.isPastFarEnd(256f - 29f))
        assertEquals(false, right.isPastFarEnd(399f))
    }

    @Test
    fun `a centred strip keeps its order`() {
        val g = strip(3)
        assertEquals(g.startPx, g.cellStartPx(0))
        assertEquals(true, g.isPastFarEnd(g.endPx + g.cellPx))
    }
}
