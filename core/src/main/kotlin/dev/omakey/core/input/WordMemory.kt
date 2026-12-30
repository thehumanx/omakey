package dev.omakey.core.input

/**
 * What was typed, and the choices there were, for the words in the field that were changed, so that
 * coming back to one (by deleting what follows it) can still put the typed word back or offer the
 * same choices.
 *
 * Every call takes the text up to the cursor and the separator that follows the word in it, which
 * may not be typed yet. A word is known by the text right before it, which keeps two equal words in
 * one text apart. Read [READ_CHARS] of text for it.
 */
class WordMemory(private val limit: Int = LIMIT) {

    /** [index] is the position of [shown] in [candidates], or -1 when it is the word as [typed]. */
    data class Found(val typed: String, val shown: String, val candidates: List<String>, val index: Int)

    private class Entry(val anchor: String, val typed: String, val candidates: List<String>)

    private val entries = ArrayDeque<Entry>()

    /** Remembers the word [text] ends with, now [shown]. Replaces whatever was remembered there. */
    fun remember(text: String, separator: String, typed: String, shown: String, candidates: List<String>) {
        val anchor = anchorOf(text, separator, shown) ?: return
        forgetAt(anchor)
        val known = if (shown == typed || shown in candidates) candidates else listOf(shown) + candidates
        entries.addLast(Entry(anchor, typed, known))
        if (entries.size > limit) entries.removeFirst()
    }

    /**
     * The remembered word [text] ends with, showing what was typed or any of its choices. Matched
     * against the text rather than a word cut out of it, because what is shown isn't always one run
     * of letters: "don't", "plot holes".
     */
    fun find(text: String, separator: String): Found? = entries.asReversed().firstNotNullOfOrNull { entry ->
        (entry.candidates + entry.typed)
            .filter { anchorOf(text, separator, it) == entry.anchor }
            .maxByOrNull { it.length }
            ?.let { shown ->
                val index = if (shown == entry.typed) -1 else entry.candidates.indexOf(shown)
                Found(entry.typed, shown, entry.candidates, index)
            }
    }

    /** [word], which [text] ends with, is there on its own account: what was remembered there isn't about it. */
    fun forget(text: String, separator: String, word: String) {
        anchorOf(text, separator, word)?.let(::forgetAt)
    }

    fun clear() = entries.clear()

    private fun forgetAt(anchor: String) {
        entries.removeAll { it.anchor == anchor }
    }

    private fun anchorOf(text: String, separator: String, word: String): String? =
        text.removeSuffix(separator).takeIf { it.endsWith(word) }?.dropLast(word.length)?.takeLast(ANCHOR_CHARS)

    companion object {
        const val LIMIT = 20
        const val ANCHOR_CHARS = 32
        const val READ_CHARS = 128
    }
}
