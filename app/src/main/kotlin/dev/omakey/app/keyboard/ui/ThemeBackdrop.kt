package dev.omakey.app.keyboard.ui

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.omakey.core.theme.OmakeyTheme
import dev.omakey.core.theme.crafted.Backdrop
import dev.omakey.core.theme.crafted.GradientSpec
import dev.omakey.core.theme.crafted.Texture
import dev.omakey.core.theme.toComposeColor
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * The keyboard's background: a crafted theme's painting, gradient or textured colour, or the plain
 * keyboard colour for every other theme (exactly what `.background(keyboardBackground)` drew).
 *
 * Draw-only (`drawWithCache`): it fills whatever box it is put on and never measures, so a painting
 * can't change the keyboard's height (BackdropGuardTest). Paintings are drawn bottom-aligned and
 * cropped to cover, the way scripts/build_themes.py cut them; until one has loaded, or if it can't
 * be, the palette's base colour shows — the key colours don't depend on the image, so nothing jumps.
 */
@Composable
fun Modifier.craftedBackdrop(theme: OmakeyTheme, shape: Shape = RectangleShape, thumbnail: Boolean = false): Modifier {
    val look = theme.crafted ?: return background(theme.keyboardBackground.toComposeColor(), shape)
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val landscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val widthPx = with(LocalDensity.current) { configuration.screenWidthDp * density }.toInt()
    val backdrop = look.backdrop
    val image = (backdrop as? Backdrop.Scene)?.let {
        if (thumbnail) BackdropImages.thumbnail(context, it.assetId) else BackdropImages.painting(context, it.assetId, landscape, widthPx)
    }
    val texture = (backdrop as? Backdrop.Solid)?.texture?.let { BackdropImages.texture(context, it) }
    val base = look.base.toComposeColor()
    // Remembered, so the keyboard recomposing on a keystroke hands Compose the same modifier and
    // its draw cache (clip path, brushes, shader) survives; it rebuilds only when an input changes.
    return then(remember(backdrop, image, texture, base, shape) { Modifier.drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val clip = Path().apply { addOutline(outline) }
        val gradient = (backdrop as? Backdrop.Gradient)?.spec?.let { gradientBrushes(it, size.width, size.height) }
        val textureBrush = texture?.let { ShaderBrush(ImageShader(it, TileMode.Repeated, TileMode.Repeated)) }
        onDrawBehind {
            clipPath(clip) {
                drawRect(base)
                if (image != null) drawCover(image)
                gradient?.forEach { (brush, solid) -> if (solid != null) drawRect(solid) else drawRect(brush!!) }
                if (textureBrush != null) drawRect(textureBrush)
            }
        }
    } })
}

/** [image] scaled to cover, bottom-aligned: the same window the builder cut. */
private fun DrawScope.drawCover(image: ImageBitmap) {
    val scale = max(size.width / image.width, size.height / image.height)
    val w = image.width * scale
    val h = image.height * scale
    drawImage(
        image = image,
        srcOffset = IntOffset.Zero,
        srcSize = IntSize(image.width, image.height),
        dstOffset = IntOffset(((size.width - w) / 2f).toInt(), (size.height - h).toInt()),
        dstSize = IntSize(w.toInt() + 1, h.toInt() + 1),
    )
}

/** Layers to draw in order: a solid colour or a brush. Mirrors GradientSpec.colorAt, which the
 * builder used to check the labels. */
private fun gradientBrushes(g: GradientSpec, w: Float, h: Float): List<Pair<Brush?, Color?>> {
    if (!g.isMesh) {
        val t = Math.toRadians(g.angle.toDouble())
        val len = (abs(w * sin(t)) + abs(h * cos(t))).toFloat()
        val dx = (sin(t) * len / 2).toFloat()
        val dy = (-cos(t) * len / 2).toFloat()
        return listOf(
            Brush.linearGradient(
                colorStops = g.stops.map { (c, p) -> p to Color(c.toInt()) }.toTypedArray(),
                start = Offset(w / 2 - dx, h / 2 - dy),
                end = Offset(w / 2 + dx, h / 2 + dy),
            ) to null,
        )
    }
    val d = max(w, h)
    return listOf<Pair<Brush?, Color?>>(null to Color(g.base!!.toInt())) + g.blobs.map { b ->
        val c = Color(b.color.toInt())
        Brush.radialGradient(listOf(c, c.copy(alpha = 0f)), center = Offset(b.x * w, b.y * h), radius = b.r * d) to null
    }
}

/** Decodes and caches theme images off the main thread. Compose state, so a painting appears as
 * soon as it's ready. */
object BackdropImages {
    private val executor = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val ready = mutableStateMapOf<String, ImageBitmap>()
    // Sized in bytes: a portrait painting is ~3.9 MB decoded, and a keyboard process shouldn't
    // hold more than a few of them (Settings' thumbnails are ~0.3 MB each).
    private val cache = object : LruCache<String, ImageBitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4

        override fun entryRemoved(evicted: Boolean, key: String, oldValue: ImageBitmap, newValue: ImageBitmap?) {
            if (evicted) main.post { ready.remove(key) }
        }
    }
    private val gate = LoadGate()
    private const val CACHE_BYTES = 16 * 1024 * 1024

    /** `<assetId>_<tall|wide>`, decoded no larger than needed for [targetWidthPx]; null until ready. */
    fun painting(context: Context, assetId: String, landscape: Boolean, targetWidthPx: Int): ImageBitmap? =
        get(context, "themes/${assetId}_${if (landscape) "wide" else "tall"}.webp") { decodeScaled(it, targetWidthPx) }

    /** A Settings tile's thumbnail. */
    fun thumbnail(context: Context, assetId: String): ImageBitmap? =
        get(context, "themes/${assetId}_thumb.webp") { decodeScaled(it, 0) }

    /** A texture tile, turned from grey into light and dark specks with alpha, so it reads on any
     * colour with plain alpha blending (no blend modes: those need Android 10). */
    fun texture(context: Context, texture: Texture): ImageBitmap? =
        get(context, "themes/tex_${texture.name.lowercase()}.webp") { bytes ->
            val grey = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@get null
            val strength = if (texture == Texture.PAPER) 0.30f else 0.22f
            val px = IntArray(grey.width * grey.height)
            grey.getPixels(px, 0, grey.width, 0, 0, grey.width, grey.height)
            for (i in px.indices) {
                val v = px[i] and 0xFF
                val a = (abs(v - 128) / 128f * strength * 255).toInt().coerceIn(0, 255)
                px[i] = (a shl 24) or (if (v >= 128) 0xFFFFFF else 0x000000)
            }
            Bitmap.createBitmap(px, grey.width, grey.height, Bitmap.Config.ARGB_8888)
        }

    private fun decodeScaled(bytes: ByteArray, targetWidthPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        if (targetWidthPx > 0) while (bounds.outWidth / (sample * 2) >= targetWidthPx) sample *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun get(context: Context, path: String, decode: (ByteArray) -> Bitmap?): ImageBitmap? {
        ready[path]?.let { return it }
        cache.get(path)?.let { return it }
        if (!gate.tryStart(path)) return null
        val app = context.applicationContext
        executor.execute {
            // A missing or corrupt asset, or one that couldn't be decoded for lack of memory, leaves
            // the base colour showing and is not asked for again until memory is trimmed
            // ([onTrimMemory]); the keyboard recomposes on every keystroke and would otherwise
            // re-read it each time.
            val image = runCatching { app.assets.open(path).use { it.readBytes() }.let(decode)?.asImageBitmap() }.getOrNull()
            main.post {
                if (image != null) {
                    cache.put(path, image)
                    ready[path] = image
                }
                gate.finish(path, succeeded = image != null)
            }
        }
        return null
    }

    /** Drops cached images and lets failed ones be tried again — called when the system asks the
     * keyboard to free memory. */
    fun onTrimMemory() {
        cache.evictAll()
        gate.reset()
    }
}

/** Which images are being loaded, and which failed and shouldn't be asked for again until
 * [reset]. Thread-safe; pure, so it is unit-tested (BackdropLoadGateTest). */
internal class LoadGate {
    private val inFlight = HashSet<String>()
    private val failed = HashSet<String>()

    @Synchronized fun tryStart(key: String): Boolean = key !in failed && inFlight.add(key)

    @Synchronized fun finish(key: String, succeeded: Boolean) {
        inFlight.remove(key)
        if (!succeeded) failed.add(key)
    }

    @Synchronized fun reset() = failed.clear()
}
