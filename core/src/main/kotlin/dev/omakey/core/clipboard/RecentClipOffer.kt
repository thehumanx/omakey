package dev.omakey.core.clipboard

/**
 * Something just copied is offered as a chip in the suggestion bar for a short while, so pasting
 * it into the next app is one tap (Gboard and Samsung do this). The offer exists only for a clip
 * that clipboard history would record — history on, not incognito, not marked sensitive — so it
 * can never show something history itself would refuse to keep (`shouldCaptureClip`).
 */
object RecentClipOffer {

    /** How long after the copy the chip stays. Long enough to switch apps and find the field. */
    const val WINDOW_MS = 90_000L

    /** Longest chip label, in characters, before it is cut with "…". */
    const val MAX_LABEL = 32

    /** How much longer a clip copied at [copiedAtMs] stays offered at [nowMs]; 0 once it's stale.
     * A timestamp in the future (a clock change) counts as just copied. */
    fun remainingMs(copiedAtMs: Long, nowMs: Long): Long =
        (WINDOW_MS - (nowMs - copiedAtMs).coerceAtLeast(0)).coerceAtLeast(0)

    /** The chip's text: the clip on one line, runs of whitespace as one space, cut to [MAX_LABEL]. */
    fun label(text: String): String {
        val oneLine = text.trim().replace(Regex("\\s+"), " ")
        return if (oneLine.length <= MAX_LABEL) oneLine else oneLine.take(MAX_LABEL - 1).trimEnd() + "…"
    }
}
