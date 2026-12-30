package dev.omakey.core.backup

/**
 * The parts of a backup the user ticks, when saving and when restoring
 * (docs/superpowers/specs/2026-12-10-backup-restore-design.md). Every piece of data belongs to
 * exactly one part, so a choice is never ambiguous. [id] is what the file stores: never rename one.
 */
enum class BackupPart(val id: String, val title: String) {
    SETTINGS("settings", "Settings"),
    THEMES("themes", "Themes"),
    WORDS("words", "Learned words"),
    SNIPPETS("snippets", "Snippets"),
    CLIPBOARD("clipboard", "Clipboard history"),
    LANGUAGES("languages", "Languages"),
    ;

    companion object {
        fun fromId(id: String): BackupPart? = entries.firstOrNull { it.id == id }
    }
}

/**
 * Which part each SharedPreferences file belongs to. A new `omakey_*` file must be added to
 * [OWNER] or [NEVER]: BackupPartTest fails otherwise, so nothing silently drops out of backups.
 */
object BackupPrefs {
    val OWNER: Map<String, BackupPart> = buildMap {
        listOf(
            "omakey_accessibility_prefs", "omakey_autocorrect_prefs", "omakey_clipboard_prefs",
            "omakey_emoji_prefs", "omakey_emoji_recents_prefs", "omakey_gesture_prefs",
            "omakey_haptic_sound_prefs", "omakey_layout_prefs", "omakey_learning_prefs",
            "omakey_prediction_prefs", "omakey_quick_access_prefs", "omakey_top_strip_tab_prefs",
            "omakey_typing_stats", "omakey_per_app_prefs",
        ).forEach { put(it, BackupPart.SETTINGS) }
        listOf("omakey_theme_prefs", "omakey_custom_theme_prefs", "omakey_font_prefs").forEach { put(it, BackupPart.THEMES) }
        put("omakey_blocked_words", BackupPart.WORDS)
        put("omakey_locale_prefs", BackupPart.LANGUAGES)
    }

    /** Never backed up: the install-era marker (it describes this install, not the user's
     * choices), the learned-words change counter, the update checker's own state, and the typing
     * slips, which are promised to stay on this phone. */
    val NEVER: Set<String> = setOf("omakey_install", "omakey_learned_words_signal", "omakey_update_prefs", "omakey_store_update", "omakey_typing_slips")

    fun filesOf(part: BackupPart): List<String> = OWNER.filterValues { it == part }.keys.toList()
}
