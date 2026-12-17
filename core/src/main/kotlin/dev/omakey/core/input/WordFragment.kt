package dev.omakey.core.input

/**
 * Whether the word the keyboard is tracking is only the tail of a longer run in the text: a letter
 * or digit sits right before it. Correcting or capitalising that tail edits the middle of a word.
 *
 *  - "asti", delete the "i", type "i": an app that reports the text late or restarts input drops
 *    the tracked "ast", so the new "i" was tracked alone, and space made it "astI" (developer
 *    report, 2026-12-17).
 *  - "24hrs": the digits end the tracked word, so "hrs" alone would become "his".
 *
 * [before] is the text before the cursor, at least `typed.length + 1` long when there is that much.
 */
object WordFragment {
    fun isTail(before: String, typed: String, isWordChar: (Char) -> Boolean): Boolean {
        if (typed.isEmpty() || !before.endsWith(typed) || before.length == typed.length) return false
        val glued = before[before.length - typed.length - 1]
        return glued.isDigit() || isWordChar(glued)
    }
}
