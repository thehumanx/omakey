package dev.omakey.core.theme.crafted

import dev.omakey.core.theme.OmakeyTheme

object CraftedThemes {
    /** Shelf order: omanote, then gradients, then fun. */
    val all: List<CraftedTheme> get() = CraftedThemeData.all

    private val byIdMap by lazy { all.associateBy { it.id } }

    private val prefixes = listOf("omanote_", "gradient_", "fun_")

    fun byId(id: String): CraftedTheme? = byIdMap[id]

    /** Whether [id] belongs to the crafted family, known to this build or not: a later build's
     * theme stored on the phone still resolves (to Dark) instead of being drawn as stored. */
    fun isCrafted(id: String): Boolean = prefixes.any { id.startsWith(it) }
}

/** The colours the keyboard draws this theme with, in light or [dark].
 *
 * The keyboard background and the strip are clear: the backdrop ([OmakeyTheme.crafted]) is what
 * shows there, and their RGB is the backdrop's average, which every label was checked against.
 * Anything that floats over other content uses [OmakeyTheme.floatSurface] instead, which is solid. */
fun CraftedTheme.toOmakeyTheme(dark: Boolean): OmakeyTheme {
    val p = palette(dark)
    return OmakeyTheme(
        id = id,
        name = name,
        isDark = dark,
        keyboardBackground = p.strip,
        keyBackground = p.key,
        keyBackgroundPressed = p.keyPressed,
        keyTextColor = p.label,
        keySpecialBackground = p.keySpecial,
        suggestionBarBackground = p.strip,
        keyShape = shape,
        spacebarAccentColor = p.key,
        middleRowStripeColor = p.stripe,
        gridBorderColor = p.border,
        keyTextOnAccentColor = p.onAccent,
        accentColor = p.accent,
        floatingSurface = p.floating,
        crafted = CraftedLook(backdrop(dark), look, fontId, p.base),
    )
}

/** What the phone stores when this theme is picked. A build that knows the id replaces it at
 * resolution; an older build that doesn't draws it as it is, so it is the dark palette with its
 * clear surfaces made solid — a plain, readable dark keyboard in the theme's colours. */
fun CraftedTheme.storedFallback(): OmakeyTheme =
    toOmakeyTheme(dark = true).copy(
        keyboardBackground = dark.base,
        suggestionBarBackground = dark.base,
        keyBackground = dark.floating,
        keySpecialBackground = dark.floating,
        spacebarAccentColor = dark.floating,
        crafted = null,
    )
