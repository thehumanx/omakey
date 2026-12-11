package dev.omakey.core.emoji

import java.util.concurrent.ConcurrentHashMap

/**
 * Whether this phone's font can draw an emoji (research 5.7). Emoji data runs ahead of phones: an
 * emoji from a Unicode version newer than the system font shows as an empty box, or as its parts
 * side by side for a sequence. The panel, search and suggestions leave out what can't be drawn,
 * so the data can follow Unicode without older phones filling with boxes.
 *
 * `Paint.hasGlyph` (API 23) answers for a whole sequence, falling back the way text drawing does.
 * Cached, since the panel asks for every emoji in a category at once.
 */
object EmojiSupport {
    private val cache = ConcurrentHashMap<String, Boolean>()
    private val paint by lazy { android.graphics.Paint() }

    /** Swappable for JVM tests, where there is no font. */
    @Volatile var check: (String) -> Boolean = { emoji -> synchronized(paint) { paint.hasGlyph(emoji) } }

    fun canDraw(emoji: String): Boolean = cache.getOrPut(emoji) { runCatching { check(emoji) }.getOrDefault(true) }

    fun drawable(emoji: List<String>): List<String> = emoji.filter(::canDraw)
}
