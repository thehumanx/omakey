package dev.omakey.core.layout

/**
 * How big the letters on the keys are ([LayoutSettings.keyTextSizePercent], research 9.1): a few
 * fixed steps rather than a free slider, so every step is one that's been checked to fit. The
 * largest keeps a 24sp letter at about 31sp, which still clears the key's edges at the smallest
 * keyboard height (180dp ÷ 4 rows) with the gap KeyInsets leaves.
 */
object KeyTextSize {
    const val DEFAULT = 100
    val STEPS = listOf(85, 100, 115, 130)

    /** A stored value, or [DEFAULT] for anything that isn't a step (a newer build's, or junk). */
    fun sanitize(percent: Int): Int = percent.takeIf { it in STEPS } ?: DEFAULT

    fun scale(percent: Int): Float = sanitize(percent) / 100f
}
