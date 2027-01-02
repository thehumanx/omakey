package dev.omakey.core.input

/**
 * Words written with a hyphen inside ("кто-то", "peut-être"), found in text.
 *
 * A hyphen is not a word character: "Paris-Lyon" and "да-нет" are two words with a mark between
 * them, and which hyphens join is for the vocabulary to say. So every scan here takes a question,
 * [isOneWord], and only widens a word over a hyphen when the answer is yes. In a language whose
 * model has no such words (English) nothing changes.
 */
object HyphenatedWords {
    const val HYPHEN = '-'

    /** Whether [text] is two or more words of letters joined by single hyphens. */
    fun isHyphenated(text: CharSequence, isWordChar: (Char) -> Boolean): Boolean =
        text.contains(HYPHEN) && text.split(HYPHEN).all { part -> part.isNotEmpty() && part.all(isWordChar) }

    /** Where the word ending at [end] in [text] starts; [end] itself when no word ends there. */
    fun startOf(text: String, end: Int, isWordChar: (Char) -> Boolean, isOneWord: (String) -> Boolean): Int {
        val starts = starts(text, end, isWordChar)
        return starts.drop(1).lastOrNull { isOneWord(text.substring(it, end)) } ?: starts.first()
    }

    /** Where the word starting at [start] in [text] ends; [start] itself when none starts there. */
    fun endOf(text: String, start: Int, isWordChar: (Char) -> Boolean, isOneWord: (String) -> Boolean): Int {
        val ends = ends(text, start, isWordChar)
        return ends.drop(1).lastOrNull { isOneWord(text.substring(start, it)) } ?: ends.first()
    }

    /**
     * The word around [cursor] as its start and end: the widest run over hyphens that is one word,
     * else just the letters touching the cursor.
     */
    fun around(text: String, cursor: Int, isWordChar: (Char) -> Boolean, isOneWord: (String) -> Boolean): IntRange? {
        val starts = starts(text, cursor, isWordChar)
        val ends = ends(text, cursor, isWordChar)
        if (starts.first() == cursor && ends.first() == cursor) return null
        for (start in starts.asReversed()) for (end in ends.asReversed()) {
            val narrow = start == starts.first() && end == ends.first()
            if (!narrow && isOneWord(text.substring(start, end))) return start until end
        }
        return starts.first() until ends.first()
    }

    /**
     * The whole run over hyphens that [word] is a part of, for teaching the keyboard a word it does
     * not know: there the user says what one word is, not the vocabulary. [word] touches the cursor
     * at the end of [before], or ends before the marks and spaces there. Null when [word] is no part
     * of such a run, also when the text read back disagrees with it, or when the run starts in the
     * middle of something: a number, or what [startsAfterApostrophe] refuses ("we're-…").
     */
    fun wholeOf(
        word: String,
        before: String,
        after: String,
        isWordChar: (Char) -> Boolean,
        startsAfterApostrophe: (head: String) -> Boolean,
    ): String? {
        val touching = around(before + after, before.length, isWordChar) { true }
        val text = if (touching != null) before + after else before.dropLastWhile { !isWordChar(it) }
        val range = touching ?: around(text, text.length, isWordChar) { true } ?: return null
        val whole = text.substring(range)
        if (!isHyphenated(whole, isWordChar) || !"$HYPHEN$whole$HYPHEN".contains("$HYPHEN$word$HYPHEN")) return null
        val glued = text.getOrNull(range.first - 1) ?: return whole
        if (glued.isDigit()) return null
        if (glued in WordTracker.APOSTROPHES) {
            val head = text.substring(0, range.first - 1).takeLastWhile(isWordChar)
            if (head.isNotEmpty() && !startsAfterApostrophe(head)) return null
        }
        return whole
    }

    /**
     * What stands before a hyphen at the end of [before] and may start a hyphenated word ("кто" in
     * "не кто-", "рио-де" in "рио-де-"), widest first. Empty when the text doesn't end in a hyphen
     * right after a letter.
     */
    fun headsBefore(before: String, isWordChar: (Char) -> Boolean): List<String> {
        if (!before.endsWith(HYPHEN)) return emptyList()
        val end = before.length - 1
        return starts(before, end, isWordChar).filter { it < end }.asReversed()
            .filter { it == 0 || !before[it - 1].isDigit() }
            .map { before.substring(it, end) }
    }

    /** Possible starts of a word ending at [end], nearest first: one per hyphen crossed. */
    private fun starts(text: String, end: Int, isWordChar: (Char) -> Boolean): List<Int> {
        val found = ArrayList<Int>()
        var at = end
        while (true) {
            val from = at
            while (at > 0 && isWordChar(text[at - 1])) at--
            if (at == from && found.isNotEmpty()) return found
            found += at
            // With the cursor right after a hyphen ("кто-|то") the word goes on behind it.
            val crosses = at > 0 && text[at - 1] == HYPHEN && (at < end || (end < text.length && isWordChar(text[end])))
            if (!crosses) return found
            at--
        }
    }

    private fun ends(text: String, start: Int, isWordChar: (Char) -> Boolean): List<Int> {
        val found = ArrayList<Int>()
        var at = start
        while (true) {
            val from = at
            while (at < text.length && isWordChar(text[at])) at++
            if (at == from && found.isNotEmpty()) return found
            found += at
            // With the cursor right before a hyphen ("кто|-то") nothing has been crossed yet.
            val crosses = at < text.length && text[at] == HYPHEN && (at > start || (start > 0 && isWordChar(text[start - 1])))
            if (!crosses) return found
            at++
        }
    }
}
