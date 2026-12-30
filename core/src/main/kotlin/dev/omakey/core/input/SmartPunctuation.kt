package dev.omakey.core.input

/**
 * Smart punctuation (research 3.10), off by default, in two switches (curly quotes; dashes and
 * arrows): a straight double quote becomes “ or ”, a
 * second hyphen turns the first into an em dash (iOS's `--` → —), and arrows join up as they are
 * typed: `->` (and `-->`, which is `—>` by then) → →, `<-` → ←, `=>` → ⇒. `<=` is left alone: it
 * reads as "less than or equal" as often as an arrow.
 *
 * Single quotes are deliberately left straight. The same key types the apostrophe in "don't", and
 * the dictionary, autocorrect and learned words all spell contractions with a straight one; a
 * curly ’ inside a word would stop "dont" → "don't" matching and split learned words in two.
 * The caller only asks in fields that allow autocorrect and aren't sensitive, so URLs, emails,
 * passwords and code fields keep their straight characters.
 */
object SmartPunctuation {
    sealed interface Rewrite {
        /** Type [text] instead of what the key would. */
        data class Type(val text: String) : Rewrite
        /** Replace the hyphen just before the cursor with [text], and type nothing. */
        data class ReplaceBefore(val previous: String, val text: String) : Rewrite
    }

    const val EM_DASH = "—"
    const val RIGHT_ARROW = "→"
    const val LEFT_ARROW = "←"
    const val DOUBLE_ARROW = "⇒"

    /** What typing [typed] should do with [before] (at least the last character) before the
     * cursor, or null to type it as it is. [curlyQuotes] and [dashes] are the two switches. */
    fun rewrite(typed: String, before: String, curlyQuotes: Boolean, dashes: Boolean): Rewrite? {
        if (if (typed == "\"") !curlyQuotes else !dashes) return null
        val last = before.lastOrNull()
        return when (typed) {
            "\"" -> Rewrite.Type(if (opensQuote(last)) "“" else "”")
            "-" -> when (last) {
                '-' -> Rewrite.ReplaceBefore("-", EM_DASH)
                '<' -> Rewrite.ReplaceBefore("<", LEFT_ARROW)
                else -> null
            }
            ">" -> when (last) {
                '-' -> Rewrite.ReplaceBefore("-", RIGHT_ARROW)
                '—' -> Rewrite.ReplaceBefore(EM_DASH, RIGHT_ARROW)
                '=' -> Rewrite.ReplaceBefore("=", DOUBLE_ARROW)
                else -> null
            }
            else -> null
        }
    }

    /** A quote opens at the start, after a space, or after an opening bracket or dash. */
    internal fun opensQuote(last: Char?): Boolean =
        last == null || last.isWhitespace() || last in "([{“‘—–-/"
}
