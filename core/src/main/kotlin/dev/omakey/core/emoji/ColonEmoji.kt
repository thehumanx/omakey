package dev.omakey.core.emoji

/**
 * Slack-style emoji search while typing: ":smil" offers 😊 in the bar, found by [EmojiSearch], which
 * matches the start of any word of an emoji's name or keywords (":cat" finds 😺 and 🐈).
 *
 * A colon opens a search only where it starts a word: at the start of the text, or after a space
 * or an opening bracket. "Note:", "10:30" and "http:" never do. An opening colon gets no space
 * after it and doesn't move the space before it (PunctuationSpacing), or ":smil" could never be
 * typed: "hi :" would become "hi: ".
 */
object ColonEmoji {
    /** Letters needed after the colon before anything is offered, as in Slack: ":D" stays a face. */
    const val MIN_QUERY = 2

    /** Whether a ":" typed after [before] (the text before the cursor) opens a search. */
    fun opensAt(before: String): Boolean {
        val last = before.lastOrNull() ?: return true
        return last.isWhitespace() || last in OPENERS
    }

    /**
     * The search for [word], the word being typed, when [before] (the text before the cursor,
     * ending with that word) has an opening colon right in front of it; else null.
     */
    fun query(before: String, word: String): String? {
        if (word.length < MIN_QUERY || !word.all { it.isLetterOrDigit() }) return null
        val opener = ":$word"
        if (!before.endsWith(opener)) return null
        if (!opensAt(before.dropLast(opener.length))) return null
        return word.lowercase()
    }

    private const val OPENERS = "([{“‘"
}
