package dev.omakey.core.input

/**
 * Typing-order bookkeeping: the word currently being typed, and the two words finished before it.
 *
 * Extracted from `KeyboardViewModel` for one specific reason. Three of these fields have to move
 * together on every word boundary — `lastCommitted` lowercased, `lastCommittedCased` as typed, and
 * `previousToLastCommitted` taking the old value of the first — and that three-line dance was
 * written out by hand at eight separate call sites. `lastCommittedCased`'s own doc comment used to
 * end with "Mirrored at every assignment site", which is a defect being documented rather than
 * designed: the field exists *because* one of those sites had already got it wrong, passing an
 * already-lowercased word where the original casing was needed, so case restoration had nothing to
 * restore from. Eight hand-maintained copies of a three-field invariant produce that bug again
 * eventually. Here the invariant can only be changed through [commitWord], which cannot forget
 * part of itself.
 *
 * Pure Kotlin with no Android dependency, so it is directly unit-testable — the same reasoning that
 * moved [UndoHistory] here, and for the same reason: `KeyboardViewModel` needs a `Context` for
 * every one of its preference dependencies and cannot be constructed in a plain JVM test, so
 * anything that stays inside it is effectively untested.
 *
 * Not thread-safe, and doesn't need to be: every caller is on the IME's main thread.
 */
class WordTracker {
    /** How finished words are lowercased for [lastCommitted]: the language's own rules (Turkish i/ı). */
    var casing: dev.omakey.core.locale.Casing = dev.omakey.core.locale.Casing.ROOT


    private val buffer = StringBuilder()

    /**
     * The word most recently finished, **lowercased**. Lowercase because this is what bigram
     * lookups key on; use [lastCommittedCased] anywhere the user's own capitalisation matters.
     */
    var lastCommitted: String? = null
        private set

    /**
     * [lastCommitted] exactly as the user typed it, mixed case preserved.
     *
     * Both exist because the two consumers genuinely want different things: prediction wants a
     * normalised key, while offering "Hello" as the fix for "Hwllo" needs to know the original was
     * capitalised. Neither can be derived from the other.
     */
    var lastCommittedCased: String? = null
        private set

    /**
     * Whatever [lastCommitted] was immediately before it — the left-hand bigram context for the
     * word just finished, used to rank alternatives by what fits the surrounding sentence.
     */
    var previousToLastCommitted: String? = null
        private set

    /**
     * The literal text that ended [lastCommitted]: a space, a newline, or a punctuation character.
     *
     * Retroactive corrections need to know exactly how many characters sit between the target word
     * and the cursor, and what to put back after it. Assuming a space here silently corrupts
     * "word.<fix>" into "word.<fix> " and "word\n<fix>" into "word\n<fix> ".
     */
    var boundarySeparator: String = " "

    /** The start of the word in progress when an apostrophe splits it ("we" for "we'l"), else null.
     * The letters after the apostrophe are no word to complete or correct on their own: "you've"
     * became "you'be" and "we'll" "we'lloyd" (2026-12-30). */
    val beforeApostrophe: String? get() = lastCommittedCased?.takeIf { apostropheOpen }

    /** Whether the cursor (or the word in progress) comes straight after a word and its apostrophe.
     * Not after a quote mark: "said 'hello" has a space before it. */
    var apostropheOpen = false

    // --- the word in progress --------------------------------------------------------------

    val bufferedWord: String get() = buffer.toString()
    val bufferLength: Int get() = buffer.length
    val isBufferEmpty: Boolean get() = buffer.isEmpty()
    val isBufferNotEmpty: Boolean get() = buffer.isNotEmpty()

    /** Where the finger landed for each letter of [buffer], or NaN when nobody knows (an accent from
     * a popup, a picked word, a letter typed before the word was resumed). Kept here, next to the
     * letters, so the two can't drift apart. */
    private val tapX = ArrayList<Float>()
    private val tapY = ArrayList<Float>()

    /** The taps of the word being typed, letter for letter, or null when none is known. */
    fun taps(): dev.omakey.core.predict.spatial.TouchTrace.Taps? {
        matchTapsToBuffer()
        if (tapX.all { it.isNaN() }) return null
        return dev.omakey.core.predict.spatial.TouchTrace.Taps(tapX.toFloatArray(), tapY.toFloatArray())
    }

    /** Where the letter typed last was tapped, in the units of `KeyboardGeometry`. */
    fun tapped(x: Float, y: Float) {
        matchTapsToBuffer()
        if (tapX.isEmpty()) return
        tapX[tapX.lastIndex] = x
        tapY[tapY.lastIndex] = y
    }

    private fun matchTapsToBuffer() {
        while (tapX.size > buffer.length) { tapX.removeAt(tapX.lastIndex); tapY.removeAt(tapY.lastIndex) }
        while (tapX.size < buffer.length) { tapX += Float.NaN; tapY += Float.NaN }
    }

    private fun forgetTaps() {
        tapX.clear()
        tapY.clear()
    }

    fun appendToBuffer(char: Char) {
        matchTapsToBuffer()
        buffer.append(char)
    }

    /** For keys that type more than one character, e.g. a Devanagari conjunct. */
    fun appendToBuffer(text: CharSequence) {
        matchTapsToBuffer()
        buffer.append(text)
    }

    fun clearBuffer() {
        forgetTaps()
        buffer.setLength(0)
    }

    /** Clear and refill in one step — the shape every correction path wants, since replacing the
     * buffered word with a corrected one is a single logical edit. */
    fun replaceBuffer(text: String) {
        forgetTaps()
        buffer.setLength(0)
        buffer.append(text)
    }

    /** Drops the last character of the word in progress. No-op on an empty buffer, so callers
     * don't each have to guard against the `StringBuilder` index exception. */
    fun deleteLastBufferedChar() {
        if (buffer.isNotEmpty()) buffer.setLength(buffer.length - 1)
        matchTapsToBuffer()
    }

    // --- word boundaries -------------------------------------------------------------------

    /**
     * Records [word] as finished, shifting the previous one back into [previousToLastCommitted].
     *
     * Returns the word that was in [lastCommitted] beforehand. That return value is not a
     * convenience: deferred learning needs the left context of the word being staged, read *before*
     * the shift, and having it come back from this call is what stops a caller from reading the
     * field in the wrong order.
     */
    fun commitWord(word: String): String? {
        val previous = lastCommitted
        apostropheOpen = false
        previousToLastCommitted = previous
        lastCommitted = casing.lower(word)
        lastCommittedCased = word
        return previous
    }

    /**
     * Commits whatever is in the buffer and clears it, or does nothing if the buffer is empty.
     *
     * Returns the committed word, or null if there was nothing to commit — so callers can branch on
     * "was there a word here" without separately testing the buffer and risking the two checks
     * drifting apart.
     */
    fun commitBufferedWord(): CommittedWord? {
        if (buffer.isEmpty()) return null
        val word = buffer.toString()
        val start = beforeApostrophe
        val previous = if (start != null) {
            // "don" + "'" + "t": one word. As "t" on its own it was followed by "u, and, t, cells",
            // and "it's" by "t, aureus" (2026-12-30).
            retargetLastCommitted("$start'$word")
            apostropheOpen = false
            previousToLastCommitted
        } else {
            commitWord(word)
        }
        clearBuffer()
        return CommittedWord(word, previous)
    }

    /**
     * Replaces the identity of the word already recorded as last-committed, leaving
     * [previousToLastCommitted] alone.
     *
     * Distinct from [commitWord] and not interchangeable with it. This is for a correction
     * rewriting a word that was *already* finished, and for re-anchoring onto a word the cursor
     * happens to be sitting after: no new word boundary was crossed, so shifting history would
     * push a real previous word out of view and leave bigram ranking with the wrong context.
     */
    fun retargetLastCommitted(word: String) {
        lastCommitted = casing.lower(word)
        lastCommittedCased = word
    }

    /** The last two finished words as read from the text, after an edit that wasn't typing. The word
     * in progress is left alone. */
    fun restoreContext(last: String?, beforeLast: String?) {
        lastCommitted = last?.let(casing::lower)
        lastCommittedCased = last
        previousToLastCommitted = beforeLast?.let(casing::lower)
    }

    /** The word before the last finished one was changed to [word]: it is context for what follows. */
    fun retargetPreviousToLast(word: String) {
        previousToLastCommitted = casing.lower(word)
    }

    /**
     * Makes [word], already finished, the word in progress again: its space was backspaced away
     * or the cursor was put right after it, and typing continues it. It stops being the last
     * finished word; the one before takes its place as context (what came before that is not
     * known any more).
     */
    fun resumeWord(word: String) {
        if (lastCommitted == casing.lower(word)) {
            lastCommitted = previousToLastCommitted
            lastCommittedCased = previousToLastCommitted
            previousToLastCommitted = null
        }
        replaceBuffer(word)
    }

    /** Forgets everything, for a new field or any edit that lands the cursor somewhere the
     * typing-order bookkeeping can no longer describe. [boundarySeparator] returns to a space
     * rather than persisting, since there is no longer a boundary it refers to. */
    fun clear() {
        lastCommitted = null
        lastCommittedCased = null
        previousToLastCommitted = null
        apostropheOpen = false
        boundarySeparator = " "
        clearBuffer()
    }

    companion object {
        /** Straight, and the curly one that smart punctuation or a paste puts in. */
        const val APOSTROPHES = "'\u2019"

        /** The words of [text], one per run of [isWordChar] or digits, with an apostrophe between
         * two letters kept inside the word, and a hyphen inside an [isHyphenatedWord]. Runs without a
         * letter are left out. */
        fun wordsOf(text: String, isWordChar: (Char) -> Boolean, isHyphenatedWord: (String) -> Boolean = { false }): List<String> {
            val words = ArrayList<String>()
            val word = StringBuilder()
            var i = -1
            while (++i <= text.length) {
                val c = text.getOrNull(i)
                if (word.isEmpty() && c != null && isWordChar(c)) {
                    val end = HyphenatedWords.endOf(text, i, isWordChar, isHyphenatedWord)
                    if (text.substring(i, end).contains(HyphenatedWords.HYPHEN)) {
                        words += text.substring(i, end)
                        i = end - 1
                        continue
                    }
                }
                val inside = c != null && (isWordChar(c) || c.isDigit() ||
                    (c in APOSTROPHES && word.isNotEmpty() && text.getOrNull(i + 1)?.let(isWordChar) == true))
                if (inside) {
                    word.append(if (c!! in APOSTROPHES) '\'' else c)
                } else {
                    if (word.any(isWordChar)) words += word.toString()
                    word.setLength(0)
                }
            }
            return words
        }
    }

    /** @property previousWord what preceded [word], captured before the shift. */
    data class CommittedWord(val word: String, val previousWord: String?)
}
