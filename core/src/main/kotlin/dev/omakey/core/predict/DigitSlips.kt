package dev.omakey.core.predict

import dev.omakey.core.layout.KeyboardLayout
import dev.omakey.core.layout.KeyType

/**
 * A digit typed inside a word by accident: "autocorr3ction".
 *
 * The digits on a letter keyboard live on the letter keys' long-press (3 on e, 0 on p), and a
 * long-press is what a slightly slow tap turns into. So a digit with letters on both sides is far
 * more often the letter whose key carries it than a real digit. The other common reading is the
 * letter the digit looks like ("c0ffee", "p30ple"). [letterForms] lists both readings, and
 * [AutocorrectIndex] takes the first that is a word.
 *
 * Only digits *inside* a word. A word that starts or ends with digits is almost always meant
 * ("mp3", "covid19", "2nd", "4k", "user123"), and the user's words are left alone there, as they
 * always were.
 */
object DigitSlips {

    /** QWERTY's long-press digits, for when no layout has been given yet. */
    val QWERTY: Map<Char, Char> = mapOf(
        '1' to 'q', '2' to 'w', '3' to 'e', '4' to 'r', '5' to 't',
        '6' to 'y', '7' to 'u', '8' to 'i', '9' to 'o', '0' to 'p',
    )

    /** At most this many digits in one word: more is a code or an ID, not a slip. */
    const val MAX_DIGITS = 2

    /** At least this many letters around the digits. Shorter ("h2o", "b2b", "l8r") are usually
     * meant, and too short to tell anyway. */
    const val MIN_LETTERS = 3

    /** Latin letters a digit is typed in place of because it looks like them. */
    val LOOK_ALIKES: Map<Char, List<Char>> = mapOf(
        '0' to listOf('o'), '1' to listOf('i', 'l'), '3' to listOf('e'), '4' to listOf('a'),
        '5' to listOf('s'), '7' to listOf('t'),
    )

    /** Which letter each digit is the long-press of on [layout]: the digit a letter key shows in
     * its corner (its [dev.omakey.core.layout.KeyDefinition.secondarySymbol]), lowercased. */
    fun digitLettersOf(layout: KeyboardLayout): Map<Char, Char> {
        val map = LinkedHashMap<Char, Char>()
        for (row in layout.rows) for (key in row.keys) {
            if (key.keyType != KeyType.CHARACTER) continue
            val letter = key.committedText.singleOrNull()?.takeIf { it.isLetter() } ?: continue
            val digit = key.secondarySymbol?.singleOrNull()?.takeIf { it.isDigit() } ?: continue
            map.putIfAbsent(digit, letter.lowercaseChar())
        }
        return map
    }

    /**
     * The readings of [token] with its inner digits turned back into letters, the keyboard reading
     * (every digit as the letter whose key carries it) first, then every mix with [lookAlikes].
     * Empty when it isn't a digit slip: no digit, a digit at either end, too many digits, too few
     * letters, or anything that is neither a letter nor a digit.
     */
    fun letterForms(
        token: String,
        digitLetters: Map<Char, Char>,
        isWordChar: (Char) -> Boolean,
        lookAlikes: Map<Char, List<Char>> = emptyMap(),
    ): List<String> {
        if (!isSlip(token, isWordChar)) return emptyList()
        var forms = listOf("")
        for (c in token) {
            val options = if (c.isDigit()) listOfNotNull(digitLetters[c]) + lookAlikes[c].orEmpty() else listOf(c)
            forms = forms.flatMap { prefix -> options.distinct().map { prefix + it } }
        }
        return forms.distinct()
    }

    /** The keyboard reading alone ([letterForms]'s first), or null. */
    fun letterForm(token: String, digitLetters: Map<Char, Char>, isWordChar: (Char) -> Boolean): String? {
        if (!isSlip(token, isWordChar)) return null
        return buildString(token.length) {
            for (c in token) append(if (c.isDigit()) digitLetters[c] ?: return null else c)
        }
    }

    private fun isSlip(token: String, isWordChar: (Char) -> Boolean): Boolean {
        if (token.isEmpty() || !isWordChar(token.first()) || !isWordChar(token.last())) return false
        var digits = 0
        var letters = 0
        for (c in token) {
            when {
                c.isDigit() -> digits++
                isWordChar(c) -> letters++
                else -> return false
            }
        }
        return digits in 1..MAX_DIGITS && letters >= MIN_LETTERS
    }
}
