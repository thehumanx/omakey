package dev.omakey.core.about

/** One `### Added` / `### Changed` / `### Fixed` block: its bullets, each joined onto one line
 * (markdown `**bold**` kept for the screen to render). */
data class Section(val title: String, val items: List<String>)

/** One `## [x.y.z] — date` entry; [version] is null for `## [Unreleased]`. */
data class Release(val version: String?, val date: String?, val summary: String?, val sections: List<Section>) {

    /**
     * What the Google Play build shows: no line that sends people to GitHub, the APK or
     * sideloading (Play doesn't allow pointing users to an app download outside it). Sections left
     * empty are dropped.
     */
    fun forStore(): Release = copy(
        summary = summary?.takeUnless(::offStore),
        sections = sections.map { s -> s.copy(items = s.items.filterNot(::offStore)) }.filter { it.items.isNotEmpty() },
    )

    /** The bold leads of the first two bullets ("New themes, Key sounds land on the touch"), for
     * the "What's new" row; the summary's first sentence when there are none. */
    fun headline(): String? {
        val leads = sections.flatMap { it.items }.mapNotNull { BOLD.find(it)?.groupValues?.get(1)?.trimEnd('.', ':', ' ') }
        if (leads.isNotEmpty()) return leads.take(2).joinToString(", ")
        return summary?.substringBefore(". ")?.trimEnd('.')
    }

    private companion object {
        val BOLD = Regex("""^\*\*(.+?)\*\*""")
        val OFF_STORE = Regex("""github|\bapk\b|sideload""", RegexOption.IGNORE_CASE)
        fun offStore(text: String) = OFF_STORE.containsMatchIn(text)
    }
}

/** Reads CHANGELOG.md (bundled into the app at build time) for Settings → About → What's new. */
object Changelog {
    private val HEADING = Regex("""^## \[([^\]]+)](?:\s*[—–-]\s*(\S+))?""")

    fun parse(markdown: String): List<Release> {
        val releases = mutableListOf<Release>()
        var version: String? = null
        var date: String? = null
        var started = false
        val summary = StringBuilder()
        val sections = mutableListOf<Section>()
        var sectionTitle: String? = null
        val items = mutableListOf<String>()
        var item: StringBuilder? = null

        fun endItem() { item?.let { items += it.toString().trim() }; item = null }
        fun endSection() {
            endItem()
            sectionTitle?.let { if (items.isNotEmpty()) sections += Section(it, items.toList()) }
            items.clear()
            sectionTitle = null
        }
        fun endRelease() {
            endSection()
            if (started) releases += Release(version, date, summary.toString().trim().ifEmpty { null }, sections.toList())
            summary.clear()
            sections.clear()
        }

        for (raw in markdown.lines()) {
            val line = raw.trimEnd()
            val heading = HEADING.find(line)
            when {
                heading != null -> {
                    endRelease()
                    started = true
                    val name = heading.groupValues[1]
                    version = name.takeUnless { it.equals("Unreleased", ignoreCase = true) }
                    date = heading.groupValues[2].ifEmpty { null }
                }
                !started -> Unit
                line.startsWith("### ") -> { endSection(); sectionTitle = line.removePrefix("### ").trim() }
                line.startsWith("- ") && sectionTitle != null -> { endItem(); item = StringBuilder(line.removePrefix("- ").trim()) }
                line.startsWith("  ") && item != null -> item!!.append(' ').append(line.trim())
                line.isBlank() -> endItem()
                sectionTitle == null -> summary.append(if (summary.isEmpty()) "" else " ").append(line.trim())
                else -> Unit
            }
        }
        endRelease()
        return releases
    }
}
