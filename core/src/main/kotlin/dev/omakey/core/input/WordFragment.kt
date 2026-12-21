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

    /**
     * The word a swipe-up save or unsave is about: [typed] (the word being tracked) unless it is
     * only part of the word around the cursor, [atCursor].
     *
     * Fixing one letter inside a word ("oczekujacych": delete the "a", type "ą") tracks only "ą",
     * and saving that learned "ą" (issue #33). The whole word is taken only when the text agrees
     * with [typed] (its part before the cursor ends with it): text read back from the app can lag
     * behind typing, and must never shorten what was typed. With nothing typed, the whole word
     * around the cursor, not just its part before it.
     */
    fun wordInFocus(typed: String, atCursor: TextEditor.WordAtCursor?): String {
        if (atCursor == null) return typed
        if (typed.isEmpty()) return atCursor.word
        val beforePart = atCursor.word.substring(0, atCursor.charsBeforeCursor)
        val longer = atCursor.charsAfterCursor > 0 || atCursor.charsBeforeCursor > typed.length
        return if (longer && beforePart.endsWith(typed)) atCursor.word else typed
    }

    /**
     * Whether [word], a finished word the cursor sits right after (its space backspaced away, or
     * the cursor put there), is still exactly what [before] (the text before the cursor) ends
     * with, as a whole word. Typing then adds to it: "pack", space, backspace, "age" is
     * "package", not a new word "age" with "age"'s suggestions (developer report, 2026-12-20).
     * Read just before typing, so a stale reading from earlier can't resume a word that has
     * since been ended.
     */
    fun canResume(before: String, word: String, isWordChar: (Char) -> Boolean): Boolean {
        if (word.isEmpty() || !before.endsWith(word)) return false
        val glued = before.getOrNull(before.length - word.length - 1) ?: return true
        return !glued.isDigit() && !isWordChar(glued)
    }

    /**
     * Whether the cursor, with [before] and [after] the text either side of it, sits inside a
     * word or right against one. A next-word guess (or anything else that types a new word
     * without a space) must not be typed there: it would be glued into the word —
     * "plo|tholws" + swipe down became "plothetholws" (developer report, 2026-12-20).
     */
    fun touchesWord(before: String, after: String, isWordChar: (Char) -> Boolean): Boolean {
        fun wordy(c: Char?) = c != null && (isWordChar(c) || c.isDigit())
        return wordy(before.lastOrNull()) || wordy(after.firstOrNull())
    }
}
