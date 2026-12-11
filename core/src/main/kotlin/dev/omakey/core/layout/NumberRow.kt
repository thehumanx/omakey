package dev.omakey.core.layout

/**
 * The optional number row ([LayoutSettings.numberRow]): one more row on top of the key grid, so the
 * keyboard grows by a row rather than every key shrinking (row height is the height setting divided
 * by the letter layout's own row count, which this doesn't change).
 *
 * - A letter layer gets 1–0 in the language's digits, each holding its shifted symbol on a
 *   long-press (1 → !, 2 → @ … 0 → ), the US keyboard's shift layer, which is also what the corner
 *   hint shows).
 * - The first symbols page already starts with the digits, so it gets [Layouts.SymbolsExtraRow]
 *   instead — the symbols the bar's Numbers page showed there, which the row hides. The second
 *   page has no digits, so it gets the digits. Either way letters and symbols stay the same height.
 * - Number pads are left alone: they are a number row already.
 *
 * A row that would repeat a key the layout already has is not added, since taps are identified by
 * code ([KeyboardLayout.validate]); a language pack layout that brings its own digits stays as is.
 */
object NumberRow {

    /** The US shift layer over 1–0, in key order. */
    val SHIFTED_SYMBOLS = listOf("!", "@", "#", "$", "%", "^", "&", "*", "(", ")")

    /** Western 1–0 with their long-press symbols; [withDigits] makes them the language's own. */
    val Digits = KeyRow(
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0").mapIndexed { i, digit ->
            KeyDefinition(label = digit, code = digit.first().code, popupChars = listOf(SHIFTED_SYMBOLS[i]))
        },
    )

    /** The row [layout] gets, or null for none. */
    fun rowFor(layout: KeyboardLayout, digits: String): KeyRow? = when (layout.id) {
        in NumberPads.IDS -> null
        Layouts.Symbols1.id -> Layouts.SymbolsExtraRow
        else -> Digits.withDigits(digits)
    }?.takeIf { row -> row.keys.none { layout.keyForCode(it.code) != null } }

    /** [layout] with the row on top when [enabled]; the same instance otherwise. */
    fun apply(layout: KeyboardLayout, enabled: Boolean, digits: String): KeyboardLayout {
        if (!enabled) return layout
        val row = rowFor(layout, digits) ?: return layout
        return layout.copy(
            rows = listOf(row) + layout.rows,
            homeRow = if (layout.homeRow >= 0) layout.homeRow + 1 else layout.homeRow,
        )
    }
}
