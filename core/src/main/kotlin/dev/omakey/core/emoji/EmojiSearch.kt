package dev.omakey.core.emoji

import android.content.Context
import java.util.Locale

/**
 * Finds emoji by name and keyword, offline, from Unicode CLDR's English annotations
 * (`assets/emoji_keywords.tsv`, written by `scripts/build_emoji_keywords.py`).
 *
 * Every word of the query has to match a word of the emoji's name or keywords, as the whole word
 * or its start — the user is usually mid-word, so "hap" must already find 😀. Ranking, best first:
 * the query is the emoji's whole name; then each query word scored by where it matched (a name
 * word beats a keyword, a whole word beats a prefix); ties keep Unicode's own order, which puts
 * the common faces before rarer look-alikes.
 */
class EmojiSearch internal constructor(internal val entries: List<Entry>) {

    internal class Entry(val emoji: String, val name: String, keywords: List<String>) {
        val nameWords: List<String> = words(name)
        val keywordWords: List<String> = keywords.flatMap(::words)
    }

    /** Up to [limit] emoji for [query], best first. Empty for a blank query. */
    fun search(query: String, limit: Int = DEFAULT_LIMIT): List<String> {
        val terms = words(query)
        if (terms.isEmpty()) return emptyList()
        val normalized = terms.joinToString(" ")
        return entries.asSequence()
            .mapIndexedNotNull { index, entry -> score(entry, terms, normalized)?.let { Triple(entry, it, index) } }
            .sortedWith(compareByDescending<Triple<Entry, Int, Int>> { it.second }.thenBy { it.third })
            .take(limit)
            .map { it.first.emoji }
            .toList()
    }

    private fun score(entry: Entry, terms: List<String>, normalized: String): Int? {
        var total = 0
        for (term in terms) {
            total += when {
                term in entry.nameWords -> NAME_WORD
                term in entry.keywordWords -> KEYWORD
                entry.nameWords.any { it.startsWith(term) } -> NAME_PREFIX
                entry.keywordWords.any { it.startsWith(term) } -> KEYWORD_PREFIX
                else -> return null
            }
        }
        val name = entry.nameWords.joinToString(" ")
        if (name == normalized) total += WHOLE_NAME
        return total
    }

    companion object {
        const val DEFAULT_LIMIT = 60
        private const val ASSET = "emoji_keywords.tsv"
        private const val WHOLE_NAME = 100
        private const val NAME_WORD = 8
        private const val KEYWORD = 6
        private const val NAME_PREFIX = 3
        private const val KEYWORD_PREFIX = 2

        /** Reads the bundled table. A few milliseconds of parsing — call it off the main thread. */
        fun load(context: Context): EmojiSearch =
            context.assets.open(ASSET).bufferedReader(Charsets.UTF_8).use { parse(it.readText()) }

        /**
         * The bundled English table plus a language pack's own ([localFile], research 5.3), so
         * "gato" and "cat" both find 🐱. The pack's rows come first: on a tie, the user's own
         * language wins. An unreadable pack file leaves English alone.
         */
        fun load(context: Context, localFile: String?): EmojiSearch {
            val english = load(context)
            val local = localFile?.let { runCatching { parse(java.io.File(it).readText(Charsets.UTF_8)) }.getOrNull() }
            return if (local == null) english else merged(local, english)
        }

        internal fun merged(first: EmojiSearch, second: EmojiSearch) = EmojiSearch(first.entries + second.entries)

        internal fun parse(text: String): EmojiSearch = EmojiSearch(
            text.lineSequence()
                // "# " with the space: the #️⃣ keycap's own row also starts with "#".
                .filter { it.isNotBlank() && !it.startsWith("# ") }
                .mapNotNull { line ->
                    val fields = line.split('\t')
                    if (fields.size < 2) return@mapNotNull null
                    Entry(
                        emoji = fields[0],
                        name = fields[1],
                        keywords = fields.getOrNull(2)?.split('|')?.filter { it.isNotEmpty() }.orEmpty(),
                    )
                }
                .toList(),
        )

        /** Lowercase letter/digit runs, vowel signs included: "flag: Côte d’Ivoire" → flag, côte, d, ivoire. */
        private fun words(text: String): List<String> =
            text.lowercase(Locale.ROOT).split(NON_WORD).filter { it.isNotEmpty() }

        private val NON_WORD = Regex("[^\\p{L}\\p{M}\\p{N}]+")
    }
}
