package dev.omakey.core.gesture

/**
 * Two thumbs swiping together, one from each far corner of the keys.
 *
 *  - **Up**, from the bottom row's two outer keys (?123 and Enter on most layouts, whatever sits
 *    there on compact): opens the chosen [Action], Quick settings by default.
 *  - **Down**, from the top row's two outer keys: back to the letters from the symbols. On the
 *    letters it hides the keyboard, but only with [Settings.downHides] on (off by default: it is a
 *    one-off gesture). On a panel (Quick settings, emoji, clipboard) two thumbs anywhere swiping
 *    down close it.
 *
 * Anchored on the outer keys, never letters in the middle, so fast typing is never held back: a
 * second finger landing anywhere else still types at once (KeyGrid's rollover). Both thumbs have
 * to travel [Settings.distance] of the keyboard's height, half by default, which a stray
 * two-thumb tap never does.
 */
object TwoThumbSwipe {
    enum class Action(val id: String, val label: String) {
        QUICK_SETTINGS("quick_settings", "Quick settings"),
        EMOJI("emoji", "Emoji"),
        SYMBOLS("symbols", "Symbols"),
        CLIPBOARD("clipboard", "Clipboard"),
        VOICE("voice", "Voice typing"),
        SETTINGS("settings", "Settings"),
        /** Up undoes; two thumbs down from the top corners redo, on the letters (developer's
         * request, 2026-12-21). Off the letters, down still goes back to them. */
        UNDO_REDO("undo_redo", "Undo and redo"),
        OFF("off", "Off"),
        ;

        companion object {
            fun of(id: String?): Action = entries.firstOrNull { it.id == id } ?: QUICK_SETTINGS
        }
    }

    /** Where the two thumbs started: which way they have to go. */
    enum class Start { BOTTOM_CORNERS, TOP_CORNERS }

    const val DEFAULT_DISTANCE = 0.5f
    const val MIN_DISTANCE = 0.5f
    const val MAX_DISTANCE = 0.9f

    /**
     * Which pair [first] and [second] (key codes, in the order the thumbs landed) form: the outer
     * keys of [bottomRow] or, when [topAllowed], of [topRow]; null for anything else. The same key
     * twice is never a pair.
     */
    fun start(first: Int, second: Int, topRow: List<Int>, bottomRow: List<Int>, topAllowed: Boolean): Start? {
        fun corners(row: List<Int>): Set<Int>? {
            if (row.size < 2) return null
            return setOf(row.first(), row.last()).takeIf { it.size == 2 }
        }
        if (first == second) return null
        val pair = setOf(first, second)
        if (corners(bottomRow) == pair) return Start.BOTTOM_CORNERS
        if (topAllowed && corners(topRow) == pair) return Start.TOP_CORNERS
        return null
    }

    /** Whether both thumbs have gone far enough: [travelledA] and [travelledB] in pixels, upward
     * positive for [Start.BOTTOM_CORNERS] and downward positive for [Start.TOP_CORNERS]. */
    fun reached(travelledA: Float, travelledB: Float, heightPx: Float, distance: Float): Boolean {
        val needed = heightPx * distance.coerceIn(MIN_DISTANCE, MAX_DISTANCE)
        return travelledA >= needed && travelledB >= needed
    }
}
