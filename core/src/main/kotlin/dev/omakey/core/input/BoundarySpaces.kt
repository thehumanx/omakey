package dev.omakey.core.input

/**
 * What the last word boundary left pending about its space: whether the next keystroke may move
 * or take back a space this keyboard just put in, swallow a space typed by habit, or turn a quick
 * second space into a full stop.
 *
 * All four pieces of state used to be separate fields in the keyboard's view model, set and
 * cleared at a dozen call sites, and a field switch once cleared some of them and not others (so
 * the next field's first space did nothing, or became ". "). Here the keyboard reports what
 * happened and asks what to do; [reset] is the one way to forget all of it.
 *
 * Decisions are also checked against the text before the cursor, by the caller: the host app can
 * move the cursor without telling the keyboard in time, so a flag alone is never trusted.
 *
 * @param now time in milliseconds, for the double-space window.
 */
class BoundarySpaces(private val now: () -> Long) {

    /** The space the next keystroke may take back, by where it came from. */
    enum class Pending {
        NONE,
        /** "Space after punctuation" added it, or it moved after a mark typed against its word. */
        AFTER_MARK,
        /** The user's own (the spacebar, swipe right), ending a word. */
        TYPED_WORD,
        /** The user's own, after anything else ("Thanks! ", "😂 "). */
        TYPED_OTHER,
        /** This keyboard's, finishing a picked word. */
        PICKED_WORD,
    }

    /** "Space after punctuation" just added a space; only the next keystroke may take it back. */
    private var autoSpace = false

    /** A space just ended a word (the spacebar, swipe right, a picked word); a mark typed next
     * may take its place ("test ," → "test, ", issue #29). */
    private var wordSpace = false

    /** A space was typed after something other than a word. */
    private var otherSpace = false

    /** That word space came from picking a word, not from the spacebar: a space typed next by
     * habit is that one, not a second ("your  "). Only while [wordSpace] still holds. */
    private var pickedSpace = false

    /** When the last plain space went in, for "double tap space for period"; 0 for none. */
    private var lastSpaceAtMs = 0L

    /** The spacebar put in a space. [endsWord]: right after a letter or digit, so it is a word's
     * space a mark may move. */
    fun spaceTyped(endsWord: Boolean) {
        wordSpace = endsWord
        otherSpace = !endsWord
        lastSpaceAtMs = now()
    }

    /** A space went in that only counts toward the double-space window (romanized typing's
     * commit), not as a word's space. */
    fun spaceCommitted() {
        lastSpaceAtMs = now()
    }

    /** A picked word (a tap on the bar, a swipe) was finished with its space. */
    fun pickedWordFinished() {
        wordSpace = true
        pickedSpace = true
    }

    /** "Space after punctuation" added a space after a mark. */
    fun autoSpaceAdded() {
        autoSpace = true
    }

    /** The double-space window is over: a terminator replaced the space, so a third space is just
     * a space. */
    fun doubleSpaceUsed() {
        lastSpaceAtMs = 0L
    }

    /** Something other than typing came next (backspace, Enter, a pick, moving on): the spaces
     * just added are ordinary text now. The picked-word space and the double-space window are
     * left as they are, as before this moved here; each ends by its own rule. */
    fun settle() {
        autoSpace = false
        wordSpace = false
        otherSpace = false
    }

    /** A new field, or anything else after which nothing from the last boundary applies. */
    fun reset() {
        settle()
        pickedSpace = false
        lastSpaceAtMs = 0L
    }

    /** The next keystroke is here: the space it may take back. Asked once; the answer is used up. */
    fun take(): Pending {
        val pending = when {
            autoSpace -> Pending.AFTER_MARK
            wordSpace -> if (pickedSpace) Pending.PICKED_WORD else Pending.TYPED_WORD
            otherSpace -> Pending.TYPED_OTHER
            else -> Pending.NONE
        }
        settle()
        return pending
    }

    /** The next keystroke is a space: true when "Space after punctuation" just added one already,
     * which uses up both pending spaces. False changes nothing. */
    fun takeAutoSpace(): Boolean {
        if (!autoSpace) return false
        settle()
        return true
    }

    /** A space typed now, with [textBefore] reading the one character before the cursor (only
     * when needed: it is a call to the app): true when it is the habit space after a picked word,
     * which the picked word's own space already covers. Ends the picked-word rule either way. */
    fun swallowsHabitSpace(textBefore: () -> String): Boolean {
        val swallow = pickedSpace && wordSpace && textBefore() == " "
        pickedSpace = false
        return swallow
    }

    /** A space typed now, with [textBefore] reading the one character before the cursor (only
     * when needed): true when it follows the last plain space within [windowMs] and should become
     * a full stop. */
    fun isDoubleSpace(enabled: Boolean, windowMs: () -> Int, textBefore: () -> String): Boolean {
        if (!enabled || lastSpaceAtMs == 0L) return false
        if (now() - lastSpaceAtMs > windowMs()) return false
        return textBefore() == " "
    }
}
