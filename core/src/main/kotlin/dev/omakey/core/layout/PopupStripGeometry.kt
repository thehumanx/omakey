package dev.omakey.core.layout

import kotlin.math.floor

/**
 * Where the long-press popup's option cells sit: one row of [count] equal cells starting at
 * [startPx]. Option 0 is the held key's own letter.
 *
 * Shared by the overlay that draws the cells and the gesture loop that picks one, so the option a
 * finger is over is the option drawn under it. Before, selection went by drag *distance* from the
 * held key while the cells were drawn centred somewhere else entirely — so sliding onto the "ё" you
 * could see selected whatever happened to be that many key-widths away, and a user reported they
 * "can't tap or select" it at all.
 *
 * [reversed]: option 0 is the rightmost cell and the rest run leftwards (a key on the right half).
 */
class PopupStripGeometry(val startPx: Float, val cellPx: Float, val count: Int, val reversed: Boolean = false) {
    val endPx: Float get() = startPx + cellPx * count

    /** The option under [x]; a finger beyond either end picks the option at that end. */
    fun indexAt(x: Float): Int {
        val slot = floor((x - startPx) / cellPx).toInt().coerceIn(0, count - 1)
        return if (reversed) count - 1 - slot else slot
    }

    /** The left edge of option [index]'s cell. */
    fun cellStartPx(index: Int): Float = startPx + cellPx * (if (reversed) count - 1 - index else index)

    /** Whether [x] is half a cell or more past the last option, where sliding reveals more. */
    fun isPastFarEnd(x: Float): Boolean = if (reversed) x < startPx - cellPx / 2 else x > endPx + cellPx / 2

    companion object {
        /** [count] cells in a strip [widthPx] wide with [paddingPx] each side, each between
         * [minCellPx] and [maxCellPx] wide. Pass at most [maxCells] cells: past that they would not
         * fit even at the minimum width. */
        fun of(widthPx: Float, paddingPx: Float, count: Int, minCellPx: Float, maxCellPx: Float): PopupStripGeometry {
            val available = (widthPx - 2 * paddingPx).coerceAtLeast(0f)
            val n = count.coerceAtLeast(1)
            val cell = (available / n).coerceIn(minCellPx, maxCellPx)
            return PopupStripGeometry(paddingPx + (available - cell * n) / 2f, cell, n)
        }

        /**
         * [count] cells with option 0 over the held key at [anchorX], the rest running toward the
         * middle of the keyboard: rightwards from a key on the left half, leftwards from one on the
         * right, so sliding further reveals more at both edges. Kept inside [paddingPx] each side.
         * Before, the strip was centred on the keyboard, far from the letter held, and the letter
         * itself had no cell to go back to (issue #33).
         */
        fun anchored(widthPx: Float, paddingPx: Float, count: Int, minCellPx: Float, maxCellPx: Float, anchorX: Float): PopupStripGeometry {
            val available = (widthPx - 2 * paddingPx).coerceAtLeast(0f)
            val n = count.coerceAtLeast(1)
            val cell = (available / n).coerceIn(minCellPx, maxCellPx)
            val reversed = anchorX > widthPx / 2
            val ideal = if (reversed) anchorX + cell / 2 - cell * n else anchorX - cell / 2
            val start = ideal.coerceAtMost(widthPx - paddingPx - cell * n).coerceAtLeast(paddingPx)
            return PopupStripGeometry(start, cell, n, reversed)
        }

        fun maxCells(widthPx: Float, paddingPx: Float, minCellPx: Float): Int =
            floor((widthPx - 2 * paddingPx).coerceAtLeast(0f) / minCellPx).toInt().coerceAtLeast(1)
    }
}
