package dev.omakey.core.theme

/**
 * Light and dark, as its own choice (2026-12-04): which version of the theme is drawn. PHONE
 * follows the phone's dark mode, which is what Auto, Wallpaper and the crafted themes always did.
 * Themes you make yourself have one set of colours and ignore it.
 */
enum class ThemeMode {
    PHONE, LIGHT, DARK;

    /** The Light / dark quick tile: Phone → Light → Dark → Phone. */
    fun next(): ThemeMode = entries[(ordinal + 1) % entries.size]

    fun isDark(systemDark: Boolean): Boolean = when (this) {
        PHONE -> systemDark
        LIGHT -> false
        DARK -> true
    }

    companion object {
        /** The stored mode, or — before it existed — what the stored theme meant: the old Light
         * and Dark presets become Plain + Light / Dark, so nobody's keyboard changes on update. */
        fun loadFrom(storedName: String?, storedThemeId: String): ThemeMode =
            storedName?.let { name -> entries.firstOrNull { it.name == name } }
                ?: when (storedThemeId) {
                    Presets.Light.id -> LIGHT
                    Presets.Dark.id -> DARK
                    else -> PHONE
                }
    }
}

/** The old fixed Light and Dark presets are Plain now, with [ThemeMode] choosing the version. */
fun plainFor(theme: OmakeyTheme): OmakeyTheme =
    if (theme.id == Presets.Light.id || theme.id == Presets.Dark.id) Presets.Auto else theme

/** Plain and Wallpaper (and the retired Light / Dark ids): not something the user "picked". */
fun isBuiltInTheme(id: String): Boolean = Presets.all.any { it.id == id } || id == Presets.Light.id || id == Presets.Dark.id

/** What the Theme tile and its banner call a theme. */
fun themeDisplayName(theme: OmakeyTheme): String = when (theme.id) {
    Presets.Auto.id, Presets.Light.id, Presets.Dark.id -> "Plain"
    Presets.Accent.id -> "Wallpaper"
    else -> theme.name
}

/** The theme the Theme tile comes back to: the one last picked, or — before that was stored —
 * the current theme if it is one the user picked. */
fun pickedFrom(storedPicked: OmakeyTheme?, current: OmakeyTheme): OmakeyTheme? =
    storedPicked ?: current.takeUnless { isBuiltInTheme(it.id) }

/**
 * The theme after [currentId] for the quick-settings Theme tile: Plain, then Wallpaper where it is
 * offered ([plainAndWallpaper], in that order), then the theme the user [picked] (a crafted theme
 * or one of their own), then Plain again.
 *
 * It used to cycle the presets and every custom theme, and dropped a crafted theme as soon as it
 * was tapped, with no way back to it from the tile (developer report, 2026-12-04). The retired
 * Light and Dark ids count as Plain; an unknown id starts again at Plain.
 */
fun nextTheme(currentId: String, plainAndWallpaper: List<OmakeyTheme>, picked: OmakeyTheme?): OmakeyTheme {
    val cycle = plainAndWallpaper + listOfNotNull(picked)
    val id = if (currentId == Presets.Light.id || currentId == Presets.Dark.id) Presets.Auto.id else currentId
    val index = cycle.indexOfFirst { it.id == id }
    return if (index < 0) cycle.first() else cycle[(index + 1) % cycle.size]
}
