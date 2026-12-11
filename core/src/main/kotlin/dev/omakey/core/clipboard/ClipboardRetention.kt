package dev.omakey.core.clipboard

/**
 * How long an unpinned clip stays in clipboard history. Pinned clips stay until unpinned, whatever
 * this says, and the 50-clip cap ([ClipboardHistoryStore.KEEP]) still applies on top.
 *
 * [NEVER] is the default because it is what every install did before this setting existed: an
 * update that quietly deleted people's clips would be a surprise, and InstallDefaults can't pin a
 * per-era default without re-pinning older eras' values too. Gboard deletes after an hour.
 */
enum class ClipboardRetention(val id: String, val maxAgeMs: Long?) {
    HOUR("hour", 60L * 60 * 1000),
    DAY("day", 24L * 60 * 60 * 1000),
    WEEK("week", 7L * 24 * 60 * 60 * 1000),
    NEVER("never", null);

    /** Clips copied before this moment are due to go, or null when nothing expires. */
    fun cutoff(now: Long): Long? = maxAgeMs?.let { now - it }

    companion object {
        val DEFAULT = NEVER

        fun fromId(id: String?): ClipboardRetention = entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}
