package dev.omakey.core.gesture

/**
 * Holding the spacebar turns the key grid into a blank trackpad (as Fleksy did): sideways slides
 * move the cursor, and a "Select all" pill near the top of the grid selects all the text the moment
 * the finger reaches it. This is the pill's geometry and the "is the finger on it" rule; `KeyGrid`
 * draws the pill and runs the gesture. All values are pixels in the key grid's own coordinates.
 */
object SpacebarTrackpad {

    data class Bounds(val left: Float, val top: Float, val right: Float, val bottom: Float)

    /** The pill, centred horizontally, [topMargin] below the grid's top. Never wider than the grid
     * (a floating or one-handed keyboard can be narrower than the pill's preferred width). */
    fun pill(gridWidth: Float, pillWidth: Float, pillHeight: Float, topMargin: Float): Bounds {
        val width = pillWidth.coerceAtMost(gridWidth)
        val left = (gridWidth - width) / 2f
        return Bounds(left, topMargin, left + width, topMargin + pillHeight)
    }

    /**
     * The two-axis trackpad's "Select all" pill, centred at the top. It sat in the top-left corner
     * for a while, to leave a straight slide up free for line moves; the developer asked for it back
     * in the middle (2026-12-11). Line moves still work below it: only reaching the top row selects
     * all. Never wider than the grid less [edgeMargin] each side.
     *
     * There used to be a "Select" pill top-right as a one-finger way into selecting. Two pills both
     * saying "Select" read as one thing done twice (developer, 2026-12-10), so selecting is the
     * second finger only, and the trackpad says so in words.
     */
    fun selectAllPill(gridWidth: Float, pillWidth: Float, pillHeight: Float, topMargin: Float, edgeMargin: Float): Bounds {
        val width = pillWidth.coerceAtMost((gridWidth - 2 * edgeMargin).coerceAtLeast(0f))
        val left = (gridWidth - width) / 2
        return Bounds(left, topMargin, left + width, topMargin + pillHeight)
    }

    /** The line the trackpad shows while held, so what it does is never a guess. */
    fun hint(selecting: Boolean, selectedAll: Boolean): String = when {
        selectedAll -> "Everything is selected. Lift to keep it."
        selecting -> "Selecting. Lift to keep the selection."
        else -> "Slide to move the cursor. Second finger down to select."
    }

    /**
     * How many cursor steps one crossing of the step distance is worth at [speedPxPerMs]: a slow
     * slide moves one character (or line) per step, a quick one several, so one swipe crosses a
     * long line without a long slide. iOS and Gboard both speed up the same way.
     */
    fun stepMultiplier(speedPxPerMs: Float): Int = when {
        speedPxPerMs >= FAST_PX_PER_MS -> 4
        speedPxPerMs >= MEDIUM_PX_PER_MS -> 2
        else -> 1
    }

    /** Whole steps of [stepPx] in [delta], signed (positive = right or down), toward zero. */
    fun stepsIn(delta: Float, stepPx: Float): Int = if (stepPx <= 0f) 0 else (delta / stepPx).toInt()

    /** Speeds in pixels per millisecond at which a slide moves 2 and 4 steps at a time. */
    const val MEDIUM_PX_PER_MS = 0.6f
    const val FAST_PX_PER_MS = 1.4f

    /**
     * Whether the finger counts as on the pill: within its width (plus [slop]) and no lower than
     * its bottom (plus [slop]). There is deliberately no top bound: a thumb sliding up to a small
     * target tends to overshoot, even past the grid into the suggestion bar, and that is still
     * plainly "up onto the pill". Missing it sideways or stopping short below does not count.
     */
    fun onPill(x: Float, y: Float, pill: Bounds, slop: Float): Boolean =
        x >= pill.left - slop && x <= pill.right + slop && y <= pill.bottom + slop

    enum class Lift { SELECT_ALL, SPACE, NOTHING }

    /**
     * Whether reaching the pill selects all now: yes, unless it already is (Fleksy's behaviour, no
     * waiting for the lift). Select all lasts only while the finger is on the pill: sliding off
     * undoes it ([onLeavePill]), and sliding back on selects again (developer, 2026-12-11).
     */
    fun onReachPill(selectedAll: Boolean): Boolean = !selectedAll

    /** Whether leaving the pill puts back the cursor or selection from before Select all. */
    fun onLeavePill(selectedAll: Boolean): Boolean = selectedAll

    /**
     * What lifting the finger does. A [cancelled] touch (the system took it away: the keyboard
     * hid, the notification shade was pulled) does nothing, so Select All only ever happens on a
     * real lift on the pill: the spec's one anti-goal is selecting all by accident.
     */
    fun onLift(onPill: Boolean, cursorMoved: Boolean, cancelled: Boolean, selectedAll: Boolean = false): Lift = when {
        cancelled || selectedAll -> Lift.NOTHING
        onPill -> Lift.SELECT_ALL
        !cursorMoved -> Lift.SPACE
        else -> Lift.NOTHING
    }
}
