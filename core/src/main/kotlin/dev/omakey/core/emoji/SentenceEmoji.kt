package dev.omakey.core.emoji

/**
 * Emoji suggested from the sentence, not only the last word (research 3.11). After a space, the
 * chips offer emoji for the words of the sentence so far, the nearest word first: "happy birthday
 * to you " offers 🎂 though "you" has none.
 *
 * Built on the same word → emoji table the per-word chips use, so it needs no data of its own and
 * works in every language whose pack has that table. A trained sentence model (Gboard's) would
 * catch more, but needs data omakey doesn't ship; this is the offline subset that is sure.
 */
object SentenceEmoji {
    /** How many words back the sentence is read: far enough for "happy birthday to you". */
    const val WORDS_BACK = 6
    const val MAX = 3

    private val SENTENCE_END = charArrayOf('.', '!', '?', '\n')

    /** Emoji for the sentence before the cursor ([textBefore]), nearest word first, distinct. */
    fun suggest(textBefore: String, isWordChar: (Char) -> Boolean, emojiFor: (String) -> List<String>): List<String> {
        val sentence = textBefore.substring(textBefore.lastIndexOfAny(SENTENCE_END) + 1)
        val words = sentence.split { !isWordChar(it) }.filter { it.isNotEmpty() }.takeLast(WORDS_BACK)
        return words.asReversed().flatMap { emojiFor(it.lowercase()) }.distinct().take(MAX)
    }

    private fun String.split(isSeparator: (Char) -> Boolean): List<String> {
        val out = mutableListOf<String>()
        val current = StringBuilder()
        for (c in this) {
            if (isSeparator(c)) { out += current.toString(); current.clear() } else current.append(c)
        }
        out += current.toString()
        return out
    }
}
