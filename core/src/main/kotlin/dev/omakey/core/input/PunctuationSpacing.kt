package dev.omakey.core.input

import dev.omakey.core.input.BoundarySpaces.Pending

/**
 * The spaces around punctuation. Two things put a space before the cursor that the next keystroke
 * may take back: "Space after punctuation" (`AutocorrectSettings.autoSpaceAfterPunctuation`, after
 * one of [SPACED]), and the end of a word (the spacebar, or a picked suggestion).
 *
 * One rule, [takesSpace], decides both, so a mark or a closer behaves the same after either:
 *  - **Punctuation** goes before the space ("?!", "...", "test ," → "test, ").
 *  - **A closing bracket or quote** does too ("word.)", "\"Hello.\""), except after a space the
 *    user typed: that one was meant. Except ")", which never has one before it, and ends a
 *    message as a smile in Russian ("Спасибо! )" → "Спасибо!) "; email, 2027-01-01).
 *  - **A digit, when the mark sits between digits** ("3.14", "1,000", "10:30") goes straight after
 *    the mark, so numbers aren't broken apart.
 *
 * Anything else (a letter, an opening quote, a symbol) keeps the space. A space typed next is
 * swallowed by the caller, so someone who types their own never gets two.
 *
 * Pure rules over the text, so the keyboard's view model only has to apply them.
 */
object PunctuationSpacing {
    /** Marks that get a space after them. */
    val SPACED: Set<Char> = setOf('.', ',', '!', '?', ';', ':', '…')

    /** Unambiguous closers. A straight double quote is one only while a quote is open
     * ([quoteOpen]). The straight single quote is left out: it is an apostrophe too ("'90s"). */
    private val CLOSERS: Set<Char> = setOf(')', ']', '}', '”', '’', '»', '›')

    private const val OPENERS = "([{"

    /** Marks that sit inside numbers: 3.14, 1,000, 10:30. */
    private val NUMERIC: Set<Char> = setOf('.', ',', ':')

    /** In French these take a space before them ("Quoi ?"), so a word's space stays put. */
    private val FRENCH_SPACED_BEFORE: Set<Char> = setOf('!', '?', ':', ';')

    /** How much text before the cursor [takesSpace] needs for [next]: a quote looks back along its
     * line for the one that opened it; everything else needs the last three characters. */
    fun contextFor(next: String): Int = if (next == "\"") QUOTE_CONTEXT_CHARS else 3

    private const val QUOTE_CONTEXT_CHARS = 500

    /** Whether typing [text] adds a space after it, given [textAfter] — what follows the cursor.
     * Only at the end of a line: typed into the middle of text, the space is the user's business. */
    fun addsSpace(text: String, textAfter: String): Boolean =
        text.length == 1 && text[0] in SPACED && (textAfter.isEmpty() || textAfter[0] == '\n')

    /** Whether [textBefore] ends with a mark or closer and its space, where one this added sits. */
    fun endsWithMarkSpace(textBefore: String): Boolean {
        if (textBefore.length < 2 || !textBefore.endsWith(' ')) return false
        val mark = textBefore[textBefore.length - 2]
        return mark in SPACED || mark in CLOSERS || mark == '"'
    }

    /**
     * Whether [next], about to be typed after the [pending] space that ends [textBefore], goes
     * before that space instead of after it.
     *
     * A word's space has to follow a letter or digit, so a second space is left alone. [language]
     * is the ISO 639 code: French keeps a word's space before ! ? : ; (it is the right one there).
     */
    fun takesSpace(next: String, textBefore: String, pending: Pending, language: String): Boolean {
        val char = next.singleOrNull() ?: return false
        if (textBefore.length < 2 || !textBefore.endsWith(' ')) return false
        val closes = char in CLOSERS || (char == '"' && quoteOpen(textBefore))
        val beforeSpace = textBefore[textBefore.length - 2]
        return when (pending) {
            Pending.NONE -> false
            Pending.AFTER_MARK -> endsWithMarkSpace(textBefore) &&
                (char in SPACED || closes || (char.isDigit() && inNumber(textBefore)))
            Pending.TYPED_WORD, Pending.PICKED_WORD -> beforeSpace.isLetterOrDigit() &&
                if (char in SPACED) language != "fr" || char !in FRENCH_SPACED_BEFORE else closes && (pending == Pending.PICKED_WORD || char == ')')
            Pending.TYPED_OTHER -> char == ')' && !beforeSpace.isWhitespace() && beforeSpace !in OPENERS
        }
    }

    /** Whether the space [next] took goes back after it: always, except inside a number. */
    fun respacesAfter(next: String): Boolean = next.singleOrNull()?.isDigit() != true

    /** [textBefore] ends "<digit><mark> ", with a mark numbers use. */
    private fun inNumber(textBefore: String): Boolean =
        textBefore.length >= 3 && textBefore[textBefore.length - 2] in NUMERIC && textBefore[textBefore.length - 3].isDigit()

    /** Whether the last line of [text] has a double quote still open. A straight one opens only
     * where [SmartPunctuation] would open it, so an inch mark (5") is never taken for one. */
    internal fun quoteOpen(text: String): Boolean {
        var open = false
        val line = text.substringAfterLast('\n')
        line.forEachIndexed { i, c ->
            when (c) {
                '“' -> open = true
                '”' -> open = false
                '"' -> open = !open && SmartPunctuation.opensQuote(line.getOrNull(i - 1))
            }
        }
        return open
    }
}
