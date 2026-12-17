package dev.omakey.app.keyboard.ui

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import dev.omakey.app.R
import dev.omakey.core.theme.FontChoices

/** Maps a persisted font id to the actual FontFamily. Lives in the app module (not core) since it
 * needs R.font resource ids. Unknown/system-default ids resolve to null, meaning "use whatever
 * the Text composable would use by default." */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
object FontCatalog {
    // Figtree is a true variable font (wght axis), but passing FontWeight alone to Font(resId,
    // weight) only tags the FontFamily for style matching — it does NOT reliably drive the
    // font's own wght axis on every API level, which is why it kept rendering at the file's
    // default (thin) weight regardless of which FontWeight was requested. Pinning the axis
    // explicitly via variationSettings forces the actual glyph outlines to interpolate to 600.
    private val FigtreeSemiBold = FontFamily(
        Font(
            resId = R.font.figtree_variable,
            weight = FontWeight.SemiBold,
            variationSettings = FontVariation.Settings(FontVariation.weight(600)),
        ),
    )

    // Solway ships as static weight files — Medium is the weight that holds up
    // at keycap size without the slab serifs closing up.
    private val SolwayMedium = FontFamily(Font(R.font.solway_medium, FontWeight.Medium))

    // The four below are static single-weight cuts made from Google Fonts' files (OFL): one
    // weight, Latin (with Polish, German, etc.) and Cyrillic, no hinting. See
    // assets/licenses/fonts-OFL.txt. Weights chosen to read like Figtree's 600 on a key:
    // Manrope runs light, so it gets 600; the others 500.
    private val InterMedium = FontFamily(Font(R.font.inter_medium, FontWeight.Medium))
    private val ManropeSemiBold = FontFamily(Font(R.font.manrope_semibold, FontWeight.SemiBold))
    private val MontserratMedium = FontFamily(Font(R.font.montserrat_medium, FontWeight.Medium))
    private val FiraSansMedium = FontFamily(Font(R.font.firasans_medium, FontWeight.Medium))

    fun resolve(fontId: String): FontFamily? = when (FontChoices.RETIRED[fontId] ?: fontId) {
        FontChoices.FIGTREE_BOLD -> FigtreeSemiBold
        FontChoices.SOLWAY -> SolwayMedium
        FontChoices.INTER -> InterMedium
        FontChoices.MANROPE -> ManropeSemiBold
        FontChoices.MONTSERRAT -> MontserratMedium
        FontChoices.FIRA_SANS -> FiraSansMedium
        else -> null
    }

    val displayNames = mapOf(
        FontChoices.SYSTEM_DEFAULT to "System default",
        FontChoices.FIGTREE_BOLD to "Figtree",
        FontChoices.INTER to "Inter",
        FontChoices.MANROPE to "Manrope",
        FontChoices.MONTSERRAT to "Montserrat",
        FontChoices.FIRA_SANS to "Fira Sans",
        FontChoices.SOLWAY to "Solway",
    )

    /**
     * A crafted theme's own letters: "mono" (Terminal) or "typewriter". Android's own fonts, so
     * nothing new ships in the APK: Cutive Mono where the phone has it (stock Android does), the
     * system monospace where an OEM build dropped it.
     */
    fun forTheme(id: String): FontFamily = when (id) {
        "typewriter" -> android.graphics.Typeface.create("cutive-mono", android.graphics.Typeface.NORMAL)
            .takeIf { it != android.graphics.Typeface.DEFAULT }
            ?.let { FontFamily(it) } ?: FontFamily.Monospace
        else -> FontFamily.Monospace
    }
}
