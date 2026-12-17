package dev.omakey.core.input

/**
 * "Space after punctuation" (`AutocorrectSettings.autoSpaceAfterPunctuation`): typing one of
 * [SPACED] adds a space after it, and the next keystroke may take that space back.
 *
 * The space is provisional — the way Fleksy and SwiftKey do it, not a dumb "always add one":
 *  - **Space typed next** is swallowed, so someone who already types their own space never gets
 *    two.
 *  - **More punctuation or a closing bracket/quote typed next** ("?!", "...", "word.)") goes before
 *    the space, not after it.
 *  - **A digit typed next, when the mark sits between digits** ("3.14", "1,000", "10:30") goes
 *    straight after the mark, so numbers aren't broken apart.
 *
 * Anything else (a letter, an opening quote, a symbol) keeps the space.
 *
 * Pure rules over the text, so the keyboard's view model only has to apply them.
 */
object PunctuationSpacing {
    /** Marks that get a space after them. */
    val SPACED: Set<Char> = setOf('.', ',', '!', '?', ';', ':', '…')

    /** Typed straight after a mark, these join it before the space: unambiguous closers only.
     * Straight quotes (' ") are left out — after ". " one is as likely to open a quote as to close
     * one, and gluing an opening quote to the sentence before is the worse mistake. */
    private val CLOSERS: Set<Char> = setOf(')', ']', '}', '”', '’', '»', '›')

    /** Marks that sit inside numbers: 3.14, 1,000, 10:30. */
    private val NUMERIC: Set<Char> = setOf('.', ',', ':')

    /** Whether typing [text] adds a space after it, given [textAfter] — what follows the cursor.
     * Only at the end of a line: typed into the middle of text, the space is the user's business. */
    fun addsSpace(text: String, textAfter: String): Boolean =
        text.length == 1 && text[0] in SPACED && (textAfter.isEmpty() || textAfter[0] == '\n')

    /**
     * Whether [next] — about to be typed right after a space this added — should replace that space
     * rather than follow it. [textBefore] is what precedes the cursor and ends with the mark and its
     * space; it decides the digit case, which needs to see the character before the mark.
     */
    fun replacesSpace(next: String, textBefore: String): Boolean {
        val char = next.singleOrNull() ?: return false
        if (char in SPACED || char in CLOSERS) return true
        if (!char.isDigit()) return false
        // textBefore ends "<digit><mark> ".
        if (textBefore.length < 3 || !textBefore.endsWith(' ')) return false
        val mark = textBefore[textBefore.length - 2]
        return mark in NUMERIC && textBefore[textBefore.length - 3].isDigit()
    }

    /** In French these take a space before them ("Quoi ?"), so a word's space stays put. */
    private val FRENCH_SPACED_BEFORE: Set<Char> = setOf('!', '?', ':', ';')

    /**
     * Whether [next], typed right after the space that ended a word, takes that space's place: the
     * mark goes against the word and the space after it ("test ," → "test, "), the way Fleksy and
     * Gboard do it. That space is usually the one the spacebar or autocorrect added, or a picked
     * suggestion's, not one the user meant to keep (issue #29).
     *
     * [textBefore] ends with the space; the character before it has to be a letter or digit, so a
     * space after punctuation, or a second space, is left alone. [language] is the ISO 639 code:
     * French keeps its space before ! ? : ; (the space is then the right one).
     */
    fun movesWordSpace(next: String, textBefore: String, language: String): Boolean {
        val char = next.singleOrNull() ?: return false
        if (char !in SPACED) return false
        if (language == "fr" && char in FRENCH_SPACED_BEFORE) return false
        if (textBefore.length < 2 || !textBefore.endsWith(' ')) return false
        return textBefore[textBefore.length - 2].isLetterOrDigit()
    }

    /** Whether [next] keeps the space it replaced after it: punctuation and closers end the same
     * sentence or clause the mark did ("?!", "word.)"); a digit continues a number. */
    fun respacesAfter(next: String): Boolean = next.singleOrNull()?.let { it in SPACED || it in CLOSERS } == true
}
