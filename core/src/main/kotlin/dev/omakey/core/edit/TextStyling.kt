package dev.omakey.core.edit

/**
 * Bold, italic and strikethrough for selected text. A keyboard can only type plain text, so a
 * style is written one of two ways:
 *
 *  - **The app's own markup**, where the app turns it into real formatting: WhatsApp's `*bold*`,
 *    Discord's `**bold**`. Searchable, read properly by screen readers, and what the people there
 *    expect. Chosen by the app's package ([markupFor]).
 *  - **Unicode look-alike letters** everywhere else (𝗯𝗼𝗹𝗱, 𝘪𝘵𝘢𝘭𝘪𝘤, s̶t̶r̶u̶c̶k̶), which show in any
 *    app. Bold and italic exist only for A–Z, a–z (and digits, for bold): "ą" or "ß" stays plain.
 *    Strikethrough is a combining mark, so it works on every letter.
 *
 * Each style is a toggle: [apply] takes it off when the whole selection already has it, so a
 * second tap undoes the first.
 */
object TextStyling {
    enum class Style { BOLD, ITALIC, STRIKETHROUGH }

    /** One app's markers, written around each line. */
    data class Markup(val bold: String, val italic: String, val strikethrough: String) {
        fun marker(style: Style): String = when (style) {
            Style.BOLD -> bold
            Style.ITALIC -> italic
            Style.STRIKETHROUGH -> strikethrough
        }
    }

    private val WHATSAPP = Markup(bold = "*", italic = "_", strikethrough = "~")
    private val MARKDOWN = Markup(bold = "**", italic = "*", strikethrough = "~~")
    private val TELEGRAM = Markup(bold = "**", italic = "__", strikethrough = "~~")

    private val MARKUP_APPS: Map<String, Markup> = mapOf(
        "com.whatsapp" to WHATSAPP,
        "com.whatsapp.w4b" to WHATSAPP,
        "com.Slack" to WHATSAPP,
        "org.telegram.messenger" to TELEGRAM,
        "org.telegram.messenger.web" to TELEGRAM,
        "org.thunderdog.challegram" to TELEGRAM,
        "com.discord" to MARKDOWN,
        "im.vector.app" to MARKDOWN,
    )

    /** The markup [packageName] turns into formatting, or null to use Unicode letters. */
    fun markupFor(packageName: String?): Markup? = packageName?.let(MARKUP_APPS::get)

    /** [selected] with [style] switched on, or off when all of it already has it. */
    fun apply(selected: String, style: Style, markup: Markup?): String =
        if (markup != null) {
            val marker = markup.marker(style)
            // Discord's italic "*" is half of its bold "**": "**hi**" is bold, not italic.
            val longer = Style.entries.map(markup::marker).filter { it.length > marker.length && it.startsWith(marker) }
            toggleMarkup(selected, marker, longer)
        } else {
            toggleUnicode(selected, style)
        }

    // --- markup --------------------------------------------------------------------------------

    /** Line by line, around the text only: apps don't read a marker followed by a space as one. */
    private fun toggleMarkup(selected: String, marker: String, longer: List<String>): String {
        val lines = selected.split('\n')
        val wrapped = lines.filter { it.isNotBlank() }
        val on = wrapped.isNotEmpty() && wrapped.all { line ->
            val core = line.trim()
            core.length > 2 * marker.length && core.startsWith(marker) && core.endsWith(marker) &&
                longer.none { other -> wrappedOnlyIn(core, other, marker) }
        }
        return lines.joinToString("\n") { line ->
            if (line.isBlank()) return@joinToString line
            val lead = line.takeWhile { it.isWhitespace() }
            val trail = line.takeLastWhile { it.isWhitespace() }
            val core = line.trim()
            val styled = if (on) core.substring(marker.length, core.length - marker.length) else marker + core + marker
            lead + styled + trail
        }
    }

    /** [core] is wrapped in [other] and not also in [marker] inside or outside it ("***hi***"). */
    private fun wrappedOnlyIn(core: String, other: String, marker: String): Boolean {
        if (!core.startsWith(other) || !core.endsWith(other)) return false
        val both = other + marker
        return !(core.startsWith(both) && core.endsWith(marker + other)) &&
            !(core.startsWith(marker + other) && core.endsWith(other + marker))
    }

    // --- Unicode -------------------------------------------------------------------------------

    private const val STRIKE = '̶'

    private fun toggleUnicode(selected: String, style: Style): String {
        if (style == Style.STRIKETHROUGH) return toggleStrike(selected)
        val glyphs = decode(selected)
        val eligible = glyphs.filter { it.canTake(style) }
        if (eligible.isEmpty()) return selected
        val on = eligible.all { if (style == Style.BOLD) it.bold else it.italic }
        return buildString {
            glyphs.forEach { glyph ->
                val next = when {
                    !glyph.canTake(style) -> glyph
                    style == Style.BOLD -> glyph.copy(bold = !on)
                    else -> glyph.copy(italic = !on)
                }
                append(next.encode())
            }
        }
    }

    private fun toggleStrike(selected: String): String {
        val marks = selected.indices.filter { strikeable(selected, it) }
        if (marks.isEmpty()) return selected
        val on = marks.all { i -> nextAfterCodePoint(selected, i).let { it < selected.length && selected[it] == STRIKE } }
        if (on) return selected.filterNot { it == STRIKE }
        return buildString {
            var i = 0
            while (i < selected.length) {
                val end = nextAfterCodePoint(selected, i)
                append(selected, i, end)
                if (strikeable(selected, i)) append(STRIKE)
                i = end
            }
        }
    }

    /** A code point that starts a visible character (not a space, a mark or the low surrogate). */
    private fun strikeable(text: String, i: Int): Boolean {
        val c = text[i]
        if (c.isLowSurrogate() || c.isWhitespace() || c == STRIKE) return false
        val type = Character.getType(text.codePointAt(i))
        return type != Character.NON_SPACING_MARK.toInt() && type != Character.ENCLOSING_MARK.toInt()
    }

    /** Past the code point at [i] and any combining marks after it. */
    private fun nextAfterCodePoint(text: String, i: Int): Int {
        var end = i + Character.charCount(text.codePointAt(i))
        while (end < text.length && text[end] != STRIKE &&
            Character.getType(text.codePointAt(end)) == Character.NON_SPACING_MARK.toInt()
        ) end += Character.charCount(text.codePointAt(end))
        return end
    }

    /** A character with what it says in plain ASCII, if it's a letter or digit this can style. */
    private data class Glyph(val raw: String, val base: Char?, val bold: Boolean, val italic: Boolean) {
        fun canTake(style: Style): Boolean = base != null && (style == Style.BOLD || base.isLetter())

        fun encode(): String {
            val b = base ?: return raw
            if (!bold && !italic) return b.toString()
            if (b.isDigit()) return if (bold) codePoint(SANS_BOLD_DIGIT + (b - '0')) else b.toString()
            val offset = if (b.isUpperCase()) b - 'A' else 26 + (b - 'a')
            val start = when {
                bold && italic -> SANS_BOLD_ITALIC
                bold -> SANS_BOLD
                else -> SANS_ITALIC
            }
            return codePoint(start + offset)
        }
    }

    private const val SANS_BOLD = 0x1D5D4
    private const val SANS_ITALIC = 0x1D608
    private const val SANS_BOLD_ITALIC = 0x1D63C
    private const val SANS_BOLD_DIGIT = 0x1D7EC
    private fun codePoint(cp: Int) = String(Character.toChars(cp))

    private fun decode(text: String): List<Glyph> {
        val out = ArrayList<Glyph>(text.length)
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val raw = codePoint(cp)
            out += when {
                cp in 'A'.code..'Z'.code || cp in 'a'.code..'z'.code || cp in '0'.code..'9'.code ->
                    Glyph(raw, cp.toChar(), bold = false, italic = false)
                cp in SANS_BOLD until SANS_BOLD + 52 -> Glyph(raw, letter(cp - SANS_BOLD), bold = true, italic = false)
                cp in SANS_ITALIC until SANS_ITALIC + 52 -> Glyph(raw, letter(cp - SANS_ITALIC), bold = false, italic = true)
                cp in SANS_BOLD_ITALIC until SANS_BOLD_ITALIC + 52 -> Glyph(raw, letter(cp - SANS_BOLD_ITALIC), bold = true, italic = true)
                cp in SANS_BOLD_DIGIT until SANS_BOLD_DIGIT + 10 -> Glyph(raw, '0' + (cp - SANS_BOLD_DIGIT), bold = true, italic = false)
                else -> Glyph(raw, null, bold = false, italic = false)
            }
            i += Character.charCount(cp)
        }
        return out
    }

    private fun letter(offset: Int): Char = if (offset < 26) 'A' + offset else 'a' + (offset - 26)
}
