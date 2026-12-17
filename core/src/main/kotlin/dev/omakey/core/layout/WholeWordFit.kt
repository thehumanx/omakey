package dev.omakey.core.layout

/**
 * How many items fit whole in a bar, in order, never cutting one with "…": a cut hides the
 * letters that tell look-alikes apart ("Okay", "Okays"), so an item that doesn't fit is left out
 * and so is everything after it, keeping the order the engine ranked them in.
 */
object WholeWordFit {
    /** How many of [widths], taken from the start, fit in [room] with [gap] between neighbours. */
    fun count(widths: List<Float>, room: Float, gap: Float): Int {
        var used = 0f
        widths.forEachIndexed { index, width ->
            val need = width + if (index > 0) gap else 0f
            if (used + need > room) return index
            used += need
        }
        return widths.size
    }

    /**
     * [text] made to fit, when even a slot of its own is too narrow (a long word at a large text
     * size): letters are dropped from the middle, never the ends, so the endings that tell
     * look-alikes apart ("unfortunately" / "unfortunate") stay. Quotes around [text] stay too.
     * [fits] says whether a candidate string fits; the shortest result is one letter each side.
     */
    fun cutMiddle(text: String, fits: (String) -> Boolean): String {
        if (fits(text)) return text
        val quoted = text.length > 2 && text.first() == '“' && text.last() == '”'
        val core = if (quoted) text.substring(1, text.length - 1) else text
        for (drop in 1 until core.length - 1) {
            val keep = core.length - drop
            val head = (keep + 1) / 2
            val cut = core.take(head) + "…" + core.takeLast(keep - head)
            val shown = if (quoted) "“$cut”" else cut
            if (fits(shown) || keep <= 2) return shown
        }
        return text
    }
}
