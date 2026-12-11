package dev.omakey.core.db

/**
 * Where a learned word came from ([WordEntity.source]), so Settings → Learned words can show them
 * apart. Ordered by how deliberately the user taught it: a word that is both typed and saved is
 * saved, and one added in Settings stays added however it is typed afterwards ([merged]).
 */
object WordSource {
    /** Picked up from ordinary typing. Trusted only after enough uses. */
    const val TYPED = 0

    /** Saved while typing with the swipe-up gesture. */
    const val SAVED = 1

    /** Typed into Settings → Learned words → Add. */
    const val ADDED = 2

    /** The source a word keeps when two are combined: the more deliberate one. Unknown values
     * (a newer build's) are clamped rather than trusted. */
    fun merged(a: Int, b: Int): Int = maxOf(a, b).coerceIn(TYPED, ADDED)

    /** For rows with no source of their own (a backup from before v8): what [explicit] implies. */
    fun fromExplicit(explicit: Boolean): Int = if (explicit) SAVED else TYPED
}
