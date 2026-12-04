package dev.omakey.core.theme.crafted

import dev.omakey.core.theme.ColorSpec
import dev.omakey.core.theme.KeyShape
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/*
 * Crafted themes: 18 designed themes built around a painting, a gradient or a textured colour.
 * Their palettes are generated ahead of time by scripts/build_themes.py (CraftedThemeData.kt) and
 * tuned by hand in themes/tuning.json — the phone does no colour maths for them. A phone stores
 * only the theme's id; resolveTheme swaps in the palette below for the system's light or dark.
 * See docs/superpowers/specs/2026-12-04-crafted-themes-design.md.
 */

enum class ThemeGroup { OMANOTE, GRADIENTS, FUN }

/** How a key face is drawn. FROSTED: a translucent tint over the backdrop. SOLID: today's flat
 * key. KEYCAP: an opaque key with a soft bottom edge. OUTLINE: a stroke in [CraftedPalette.border]
 * and no fill. */
enum class KeyLook { FROSTED, SOLID, KEYCAP, OUTLINE }

enum class Texture { PAPER, GRAIN }

/** What is drawn behind the keys. Never measured: it fills whatever box the keyboard already is. */
sealed interface Backdrop {
    /** A painting: `assets/themes/<assetId>_<tall|wide|thumb>.webp`. */
    data class Scene(val assetId: String) : Backdrop

    data class Gradient(val spec: GradientSpec) : Backdrop

    /** The palette's base colour, with an optional texture over it. */
    data class Solid(val texture: Texture?) : Backdrop
}

/** A gradient: linear ([angle] in CSS degrees, [stops]) or a mesh ([base] plus soft [blobs]).
 * The builder samples it with the same maths ([colorAt]) the keyboard draws it with. */
data class GradientSpec(
    val angle: Float = 180f,
    val stops: List<Pair<Long, Float>> = emptyList(),
    val base: Long? = null,
    /** x, y as fractions of the box; r as a fraction of its longer side. */
    val blobs: List<Blob> = emptyList(),
) {
    data class Blob(val x: Float, val y: Float, val r: Float, val color: Long)

    val isMesh: Boolean get() = base != null

    /** The colour at ([fx], [fy]) of a [w]×[h] box. */
    fun colorAt(fx: Float, fy: Float, w: Float, h: Float): ColorSpec {
        if (!isMesh) {
            val t = Math.toRadians(angle.toDouble())
            val len = abs(w * sin(t)) + abs(h * cos(t))
            val dx = sin(t)
            val dy = -cos(t)
            val p = (((fx * w - w / 2) * dx + (fy * h - h / 2) * dy) / len + 0.5).toFloat().coerceIn(0f, 1f)
            val i = stops.indexOfLast { it.second <= p }.coerceAtLeast(0)
            val a = stops[i]
            val b = stops.getOrElse(i + 1) { a }
            val span = (b.second - a.second).takeIf { it > 0 } ?: 1f
            return mixColor(ColorSpec(a.first), ColorSpec(b.first), ((p - a.second) / span).toDouble().coerceIn(0.0, 1.0))
        }
        var c = ColorSpec(base!!)
        val d = max(w, h)
        for (blob in blobs) {
            val a = (1f - hypot((fx - blob.x) * w, (fy - blob.y) * h) / (blob.r * d)).coerceIn(0f, 1f)
            if (a > 0f) c = mixColor(c, ColorSpec(blob.color), a.toDouble())
        }
        return c
    }

    private fun mixColor(a: ColorSpec, b: ColorSpec, t: Double) = dev.omakey.core.theme.ThemeDerivation.mix(a, b, t)
}

/** One mode's colours. Only [key], [keySpecial], [stripe] and [strip] may be translucent; every
 * other slot is opaque (CraftedThemesTest). [floating] is what popups, dialogs and chips sit on. */
data class CraftedPalette(
    val base: ColorSpec,
    val key: ColorSpec,
    val keySpecial: ColorSpec,
    val keyPressed: ColorSpec,
    val label: ColorSpec,
    val accent: ColorSpec,
    val onAccent: ColorSpec,
    val floating: ColorSpec,
    val stripe: ColorSpec,
    val border: ColorSpec,
    val strip: ColorSpec,
)

/** What resolution hands the renderer besides colours: never stored. */
data class CraftedLook(
    val backdrop: Backdrop,
    val keyLook: KeyLook,
    /** "typewriter" or "mono" for the themes that bring their own letters; null follows the Font setting. */
    val fontId: String?,
    /** Drawn while a painting loads, or if it can't, and under textures. */
    val base: ColorSpec,
)

data class CraftedTheme(
    val id: String,
    val name: String,
    val group: ThemeGroup,
    val lightBackdrop: Backdrop,
    val darkBackdrop: Backdrop,
    val look: KeyLook,
    val shape: KeyShape,
    val fontId: String?,
    val light: CraftedPalette,
    val dark: CraftedPalette,
) {
    fun backdrop(dark: Boolean): Backdrop = if (dark) darkBackdrop else lightBackdrop

    fun palette(dark: Boolean): CraftedPalette = if (dark) this.dark else light
}
