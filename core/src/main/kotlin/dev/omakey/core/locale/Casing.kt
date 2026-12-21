package dev.omakey.core.locale

/**
 * How a language turns letters into capitals and back. Every language but the Turkic ones uses
 * [ROOT], which is exactly what Kotlin's own `lowercaseChar`/`uppercaseChar` do. Turkish has two
 * i's: i ↔ İ and ı ↔ I. Under root rules Shift + i typed "I", and "İstanbul" lowercased to
 * "i̇stanbul" (i plus a combining dot), which no dictionary holds.
 *
 * Always per character: `String.uppercase()` can change the length ("ß" → "SS"), and a key tap
 * must type one letter.
 */
enum class Casing {
    ROOT,
    TURKIC;

    fun lowerChar(c: Char): Char = when {
        this == TURKIC && c == 'I' -> 'ı'
        this == TURKIC && c == 'İ' -> 'i'
        else -> c.lowercaseChar()
    }

    fun upperChar(c: Char): Char = when {
        this == TURKIC && c == 'i' -> 'İ'
        this == TURKIC && c == 'ı' -> 'I'
        else -> c.uppercaseChar()
    }

    fun lower(s: CharSequence): String = buildString(s.length) { s.forEach { append(lowerChar(it)) } }

    fun upper(s: CharSequence): String = buildString(s.length) { s.forEach { append(upperChar(it)) } }

    /**
     * Whether [a] and [b] are the same word but for capitals. Under [ROOT] this is
     * `equals(ignoreCase = true)`, which for Turkish is wrong both ways: it takes "kirmizi" for
     * "kırmızı" (Java folds ı to i) and the bar dropped the restored word as the typed one.
     */
    fun sameWord(a: String, b: String): Boolean = when (this) {
        ROOT -> a.equals(b, ignoreCase = true)
        TURKIC -> a.length == b.length && lower(a) == lower(b)
    }

    /** What a key types with Shift or caps lock on. */
    fun upperKeystroke(s: String): String = upper(s)

    companion object {
        /** The casing of the language a locale id ("tr_TR") names. */
        fun forLocale(localeId: String): Casing = when (localeId.substringBefore('_').lowercase()) {
            "tr", "az" -> TURKIC
            else -> ROOT
        }
    }
}
