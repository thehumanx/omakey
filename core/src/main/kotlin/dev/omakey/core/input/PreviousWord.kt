package dev.omakey.core.input

/**
 * The word before the one just finished, read from the text: "very noce day. " with "day" just
 * finished is "noce". For offering a fix once the next word shows it was a typo
 * (`AutocorrectIndex.recheck`).
 *
 * Read from the text rather than from what was typed, so an offer is only ever made for words that
 * really stand next to each other there, and [through] is exactly what a fix has to replace.
 */
object PreviousWord {
    /**
     * @property before the word before [word], when only a space is between them, and
     *   [beforeThat] the one before it: null past a sentence end, a comma or the start.
     * @property through the text from [word] up to the cursor.
     */
    data class Found(val word: String, val before: String?, val beforeThat: String?, val through: String)

    /** Null unless [textBefore] ends with a word, one space, [justFinished] and what ended it. */
    fun find(textBefore: String, justFinished: String, isWordChar: (Char) -> Boolean): Found? {
        if (justFinished.isEmpty()) return null
        val ending = textBefore.takeLastWhile { it in ENDINGS }
        if (ending.isEmpty() || ending.length > MAX_ENDING) return null
        val upToNext = textBefore.dropLast(ending.length)
        if (!upToNext.endsWith(" $justFinished")) return null
        val upToWord = upToNext.dropLast(justFinished.length + 1)
        val word = upToWord.takeLastWhile(isWordChar)
        // Part of something longer ("24hrs", "my-noce", an address), or cut off by the read.
        val glued = upToWord.getOrNull(upToWord.length - word.length - 1)
        if (word.isEmpty() || (glued != null && !glued.isWhitespace() && glued !in OPENERS)) return null
        val before = wordOneSpaceBack(upToWord.dropLast(word.length), isWordChar)
        val beforeThat = before?.let { wordOneSpaceBack(upToWord.dropLast(word.length + 1 + it.length), isWordChar) }
        return Found(word, before, beforeThat, "$word $justFinished$ending")
    }

    private fun wordOneSpaceBack(text: String, isWordChar: (Char) -> Boolean): String? {
        if (!text.endsWith(' ')) return null
        return text.dropLast(1).takeLastWhile(isWordChar).ifEmpty { null }
    }

    /** What may end the word just finished. Not a line break: that is often a message sent. */
    private const val ENDINGS = " .,!?;:…)\"”।"
    private const val OPENERS = "(\"“‘¿¡"
    private const val MAX_ENDING = 3

    /** How much text to read for [find]: four words and what is between them. */
    const val READ_LENGTH = 100
}
