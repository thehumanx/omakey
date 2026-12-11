package dev.omakey.core.backup

import kotlin.math.roundToLong
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray

/** The line beside a part's tick box: what that part holds. */
data class PartSummary(val part: BackupPart, val detail: String)

/**
 * What restoring will do with the parts the user left ticked: the heads-up sheet shows this before
 * anything changes, and the restore carries out exactly this.
 */
data class RestorePlan(
    val chosen: Set<BackupPart>,
    /** Parts the file has that the user unticked: they stay as they are on this keyboard. */
    val kept: Set<BackupPart>,
    val packsToInstall: List<String>,
    /** Installed packs the file doesn't have; restoring languages is exact, so they go. */
    val packsToRemove: List<String>,
    /** Secret snippets travel by name only; the user types each one again. */
    val secretsToReenter: List<String>,
)

object RestorePlanner {

    /** Built into the APK: never copied into a backup, never removed by a restore. */
    const val BUILT_IN_LOCALE = "en_US"

    private const val BLOCKED_FILE = "omakey_blocked_words"
    private const val CUSTOM_THEMES_FILE = "omakey_custom_theme_prefs"
    private const val CUSTOM_THEMES_KEY = "custom_themes_json"

    fun summaries(contents: BackupContents, displayName: (String) -> String): List<PartSummary> {
        val d = contents.data
        return BackupPart.entries.filter { it in contents.parts }.map { part ->
            PartSummary(
                part,
                when (part) {
                    BackupPart.SETTINGS -> settingsDetail()
                    BackupPart.THEMES -> themesDetail(customThemeCount(d.preferences[part.id]?.get(CUSTOM_THEMES_FILE)?.get(CUSTOM_THEMES_KEY)?.string))
                    BackupPart.WORDS -> wordsDetail(
                        d.words.orEmpty().size,
                        d.preferences[part.id]?.get(BLOCKED_FILE)?.values.orEmpty().sumOf { it.set.orEmpty().size },
                    )
                    BackupPart.SNIPPETS -> snippetsDetail(d.snippets.orEmpty().size, d.snippets.orEmpty().count { it.secret })
                    BackupPart.CLIPBOARD -> clipboardDetail(d.clipboard.orEmpty().size, d.clipboard.orEmpty().count { it.pinned })
                    BackupPart.LANGUAGES -> languagesDetail(
                        d.packs.orEmpty().map { displayName(it.id) },
                        d.packs.orEmpty().sumOf { java.io.File(contents.folder, "packs/${it.id}.zip").length() },
                    )
                },
            )
        }
    }

    fun plan(contents: BackupContents, chosen: Set<BackupPart>, installedPacks: Set<String>): RestorePlan {
        val picked = chosen intersect contents.parts
        val filePacks = contents.data.packs.orEmpty().map { it.id }.filter { it != BUILT_IN_LOCALE }
        val languages = BackupPart.LANGUAGES in picked
        return RestorePlan(
            chosen = picked,
            kept = contents.parts - picked,
            packsToInstall = if (languages) filePacks else emptyList(),
            packsToRemove = if (languages) installedPacks.filter { it != BUILT_IN_LOCALE && it !in filePacks }.sorted() else emptyList(),
            secretsToReenter = if (BackupPart.SNIPPETS in picked) contents.data.snippets.orEmpty().filter { it.secret }.map { it.name } else emptyList(),
        )
    }

    // The same wording on the backup sheet (counted from this keyboard) and the restore sheet
    // (counted from the file).
    fun settingsDetail() = "All your settings"
    fun themesDetail(customThemes: Int) = if (customThemes > 0) "$customThemes of your own" else "Your theme and font"
    fun wordsDetail(words: Int, blocked: Int) = plural(words, "word") + if (blocked > 0) ", $blocked blocked" else ""
    fun snippetsDetail(all: Int, secret: Int) = plural(all, "snippet") + if (secret > 0) ", $secret secret to re-enter" else ""
    fun clipboardDetail(items: Int, pinned: Int) = plural(items, "item") + if (pinned > 0) ", $pinned pinned" else ""
    fun languagesDetail(names: List<String>, packBytes: Long): String {
        val list = names.ifEmpty { listOf("Your languages and layouts") }.joinToString(", ")
        return if (packBytes > 0) "$list · ${megabytes(packBytes)} MB" else list
    }

    fun customThemeCount(json: String?): Int =
        json?.let { runCatching { (Json.parseToJsonElement(it) as JsonArray).size }.getOrNull() } ?: 0

    private fun megabytes(bytes: Long) = (bytes / (1024.0 * 1024.0)).roundToLong().coerceAtLeast(1)

    private fun plural(n: Int, word: String) = if (n == 1) "1 $word" else "$n ${word}s"
}
