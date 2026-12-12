package dev.omakey.core.layout

/**
 * What the spacebar says (Settings → Buttons → Spacebar label; user request, 2026-12-12).
 *
 * [LANGUAGE] names the language and layout ("EN - Colemak") whenever the globe key has somewhere to
 * go: two languages, or one language with two or more layouts on. With nothing to switch to it
 * stays blank, as it always was, so a single-language keyboard doesn't change on update.
 * [OMAKEY] always says "omakey"; [BLANK] never says anything.
 */
object SpacebarLabel {
    const val LANGUAGE = "language"
    const val OMAKEY = "omakey"
    const val BLANK = "blank"

    val ALL = listOf(LANGUAGE, OMAKEY, BLANK)

    /** Stored values from another build fall back to [LANGUAGE]. */
    fun sanitize(stored: String?): String = stored?.takeIf { it in ALL } ?: LANGUAGE

    /** The label to put on the spacebar, or null for none. [switchTargets] is every layout of
     * every language turned on (`List<KeyboardLocale>.switchTargets()`). */
    fun text(mode: String, switchTargets: Int, languageLabel: String): String? = when (mode) {
        OMAKEY -> "omakey"
        BLANK -> null
        else -> languageLabel.takeIf { switchTargets > 1 }
    }
}
