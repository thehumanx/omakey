package dev.omakey.core.input

import java.util.Locale

/**
 * Shift with text selected changes the selection's case instead of arming the next letter, the
 * way Gboard, Samsung and HeliBoard do: lowercase → Title Case → UPPERCASE → lowercase.
 *
 * Text that is none of the three (mixed, "iPhone and macOS") goes to Title Case first, the next
 * step a person is most likely after. A selection with no cased letters has nothing to cycle.
 */
object SelectionCase {

    /** What one Shift press turns [text] into, or null when it has no letters with case. */
    fun next(text: String, locale: Locale): String? {
        if (text.none { Character.isUpperCase(it) || Character.isLowerCase(it) }) return null
        val upper = text.uppercase(locale)
        val title = titleCase(text, locale)
        return when (text) {
            upper -> text.lowercase(locale)
            title -> upper
            else -> title
        }
    }

    /** First letter of each word upper, the rest lower. A word starts after anything that isn't a
     * letter, a digit or an apostrophe, so "don't" stays one word and "l'homme" too. */
    fun titleCase(text: String, locale: Locale): String {
        val lower = text.lowercase(locale)
        val out = StringBuilder(lower.length)
        var atWordStart = true
        var i = 0
        while (i < lower.length) {
            val cp = lower.codePointAt(i)
            val chars = String(Character.toChars(cp))
            if (Character.isLetter(cp)) {
                out.append(if (atWordStart) chars.uppercase(locale) else chars)
                atWordStart = false
            } else {
                out.append(chars)
                atWordStart = !(Character.isDigit(cp) || cp == '\''.code || cp == '’'.code)
            }
            i += Character.charCount(cp)
        }
        return out.toString()
    }
}
