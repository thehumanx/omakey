package dev.omakey.core.layout

/**
 * English's other letter layouts (research 6.2, the most-asked-for feature on Reddit): QWERTZ,
 * AZERTY, Dvorak, Colemak and Colemak-DH, next to [Layouts.QwertyEnUS]. They are choices of the
 * English language, not languages of their own, so learned words and the model are shared; each is
 * off until the user turns it on (`KeyboardLocale.layoutsOffByDefault`), so the globe key doesn't
 * start cycling through six layouts on an update.
 *
 * Built from the letters alone, so each follows the same rules as QWERTY:
 * - the same bottom row, Shift and Backspace in the same places, and row weights that add up to
 *   QWERTY's (so no key moves when switching to the symbols page);
 * - each key's last long-press option is the symbol in the same grid position on the classic
 *   symbols page — digits along the top row — which `withSymbolsPage` then moves onto the Fleksy
 *   page like every other layout's;
 * - vowels keep QWERTY's accents.
 * Autocorrect's key geometry and digit slips are derived from the layout, so they follow too.
 */
object EnglishLayouts {

    /** The classic symbols page by row, the source of each position's long-press symbol. */
    private val POSITION_SYMBOLS = listOf(
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
        listOf("@", "#", "$", "_", "&", "-", "+", "(", ")", "/"),
        listOf("*", "\"", "'", ":", ",", ";", "!", "?"),
    )

    private val ACCENTS = mapOf(
        "a" to listOf("à", "á", "â", "ä"),
        "e" to listOf("è", "é", "ê", "ë"),
        "i" to listOf("ì", "í", "î", "ï"),
        "o" to listOf("ò", "ó", "ô", "õ", "ö"),
        "u" to listOf("ù", "ú", "û", "ü"),
    )

    /** Private-use code for Dvorak's top-row ".", which types "." like the bottom-row key but needs
     * a code of its own: taps are identified by code ([KeyboardLayout.validate]). */
    const val DVORAK_PERIOD_CODE = 0xF030

    private fun key(label: String, row: Int, index: Int, weight: Float, extra: List<String> = emptyList()): KeyDefinition {
        val symbol = POSITION_SYMBOLS[row].getOrNull(index)?.takeIf { it != label }
        // The digit/symbol stays last: it's the one a plain hold types.
        val popups = ACCENTS[label].orEmpty() + extra + listOfNotNull(symbol)
        return if (label == ".") {
            KeyDefinition(label, code = DVORAK_PERIOD_CODE, text = ".", popupChars = popups, widthWeight = weight)
        } else {
            KeyDefinition(label, code = label.first().code, popupChars = popups, widthWeight = weight)
        }
    }

    /** A letter layout from its three rows, written as space-separated keys. [extraPopups] adds
     * long-press options to a key, before its position symbol. */
    internal fun build(
        id: String,
        name: String,
        top: String,
        home: String,
        bottom: String,
        extraPopups: Map<String, List<String>> = emptyMap(),
    ): KeyboardLayout {
        val rows = listOf(top, home, bottom).map { it.split(' ') }
        val bottomLetters = rows[2]
        return KeyboardLayout(
            id = id,
            displayName = name,
            homeRow = 1,
            rows = listOf(
                KeyRow(rows[0].mapIndexed { i, l -> key(l, 0, i, 1f, extraPopups[l].orEmpty()) }),
                KeyRow(rows[1].mapIndexed { i, l -> key(l, 1, i, 1f, extraPopups[l].orEmpty()) }),
                KeyRow(
                    listOf(KeyDefinition("⇧", SpecialKeyCode.SHIFT, widthWeight = 1.5f, keyType = KeyType.SPECIAL)) +
                        // Seven key widths between Shift and Backspace, as QWERTY's z–m.
                        bottomLetters.mapIndexed { i, l -> key(l, 2, i, 7f / bottomLetters.size, extraPopups[l].orEmpty()) } +
                        KeyDefinition("⌫", SpecialKeyCode.BACKSPACE, widthWeight = 1.5f, keyType = KeyType.SPECIAL),
                ),
                Layouts.QwertyEnUS.rows[3],
            ),
        )
    }

    val Qwertz = build("qwertz_en", "QWERTZ", "q w e r t z u i o p", "a s d f g h j k l", "y x c v b n m")

    /** AZERTY for English: M joins the home row, and the apostrophe English needs takes its place. */
    val Azerty = build("azerty_en", "AZERTY", "a z e r t y u i o p", "q s d f g h j k l m", "w x c v b n '")

    /** Mobile Dvorak: the desktop top row's ' , . stay at its start. */
    val Dvorak = build("dvorak_en", "Dvorak", "' , . p y f g c r l", "a o e u i d h t n s", "q j k x b m w v z")

    /** Colemak, with the apostrophe where the desktop layout has ";". */
    val Colemak = build("colemak_en", "Colemak", "q w f p g j l u y '", "a r s t d h n e i o", "z x c v b k m")

    val ColemakDh = build("colemak_dh_en", "Colemak-DH", "q w f p b j l u y '", "a r s t g m n e i o", "z x c d v k h")

    /* Letters only, as Fleksy lays them out (user feedback, 2026-12): the punctuation leaves the
     * top row, whose keys widen to fill it. Comma and period are already beside space; the
     * apostrophe goes on long-press of the key it sat next to, and autocorrect adds most of them
     * anyway ("dont" → "don't"). Separate layouts, so the full ones stay exactly as they were. */
    val DvorakLetters = build(
        "dvorak_letters_en", "Dvorak (letters)", "p y f g c r l", "a o e u i d h t n s", "q j k x b m w v z",
        extraPopups = mapOf("p" to listOf("'")),
    )

    val ColemakLetters = build(
        "colemak_letters_en", "Colemak (letters)", "q w f p g j l u y", "a r s t d h n e i o", "z x c v b k m",
        extraPopups = mapOf("y" to listOf("'")),
    )

    val ColemakDhLetters = build(
        "colemak_dh_letters_en", "Colemak-DH (letters)", "q w f p b j l u y", "a r s t g m n e i o", "z x c d v k h",
        extraPopups = mapOf("y" to listOf("'")),
    )

    /** English's choices, QWERTY first (the default). */
    val choices: List<KeyboardLayout> get() = listOf(
        Layouts.QwertyEnUS, Qwertz, Azerty, Dvorak, DvorakLetters, Colemak, ColemakLetters, ColemakDh, ColemakDhLetters,
    )

    /** The ones a user turns on themselves. */
    val offByDefault: Set<String> get() = (choices - Layouts.QwertyEnUS).map { it.id }.toSet()
}
