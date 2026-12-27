package dev.omakey.core.gesture

import kotlin.math.abs

/**
 * What a held Backspace does: hold it, slide left to highlight text, lift to delete it.
 *
 * The slide only counts once the key has been held (the same hold time as the spacebar trackpad).
 * It used to start with any leftward movement, so a quick swipe left that happened to begin on
 * Backspace while typing fast took several words (developer, 2026-12-27); that is now the ordinary
 * swipe left, one word.
 *
 * Holding still deletes repeatedly, but not until [REPEAT_PAUSE_MS] after the hold: started at once,
 * it ate letters before the finger could slide.
 */
object BackspaceHold {
    /** From the hold to the first repeated delete: time to start sliding. */
    const val REPEAT_PAUSE_MS = 300L

    /**
     * Whether a finger [dx], [dy] from where it was at the hold is sliding to highlight. Once
     * deletes repeat ([repeating]) it takes [repeatingSlidePx] rather than [slopPx], so a thumb that
     * drifts while holding keeps deleting.
     */
    fun slides(dx: Float, dy: Float, repeating: Boolean, slopPx: Float, repeatingSlidePx: Float): Boolean =
        dx < -(if (repeating) repeatingSlidePx else slopPx) && abs(dx) > abs(dy)

    /** Whether lifting deletes one letter: held, but neither slid nor long enough to repeat. It was
     * a slow tap, and does what a tap does. */
    fun liftDeletesOne(held: Boolean, repeating: Boolean, cancelled: Boolean): Boolean = held && !repeating && !cancelled
}
