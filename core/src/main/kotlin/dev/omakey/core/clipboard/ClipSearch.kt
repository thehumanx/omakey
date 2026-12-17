package dev.omakey.core.clipboard

/**
 * Searching clipboard history: what a query keeps, in the order it was in. A match is anywhere in
 * the text and ignores case and spacing at the ends of the query, since a clip is remembered by
 * something in its middle (an address, a code) as often as by how it starts. A blank query keeps
 * everything.
 */
object ClipSearch {
    fun <T> filter(items: List<T>, query: String, textOf: (T) -> String): List<T> {
        val needle = query.trim()
        if (needle.isEmpty()) return items
        return items.filter { textOf(it).contains(needle, ignoreCase = true) }
    }

    /** Characters of a clip kept before its match, so the match reads in context. */
    private const val PREVIEW_LEAD = 8

    /** One line of [text] that shows [query]'s match: line breaks flattened, and a long clip
     * starts shortly before the match rather than at its beginning, which may be far from it. */
    fun preview(text: String, query: String): String {
        val flat = text.replace(Regex("\\s+"), " ").trim()
        val needle = query.trim()
        val at = if (needle.isEmpty()) -1 else flat.indexOf(needle, ignoreCase = true)
        if (at <= PREVIEW_LEAD) return flat
        return "…" + flat.substring(at - PREVIEW_LEAD)
    }
}
