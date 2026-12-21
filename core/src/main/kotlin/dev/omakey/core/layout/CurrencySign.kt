package dev.omakey.core.layout

/**
 * A language's own currency sign in the dollar's places (developer's request, 2026-12-21): "£" for
 * English (UK), "€" for German. The dollar moves to where the sign was, so nothing is lost; a sign
 * that is on no page (₺, ₽) leaves the dollar the cent's key on the second symbols page. Applied
 * to what is shown, never stored. Signs are single characters, so a key's code stays its letter.
 */
object CurrencySign {
    const val DOLLAR = "$"
    private const val CENT = "¢"

    fun localize(layout: KeyboardLayout, sign: String?): KeyboardLayout {
        if (sign == null || sign == DOLLAR || sign.length != 1) return layout
        val keys = layout.rows.flatMap { it.keys }
        val signShown = keys.any { k -> k.label == sign || sign in k.popupChars }
        fun swap(s: String): String = when {
            s == DOLLAR -> sign
            s == sign -> DOLLAR
            !signShown && s == CENT -> DOLLAR
            else -> s
        }
        return layout.copy(rows = layout.rows.map { row ->
            KeyRow(row.keys.map { key ->
                if (key.keyType != KeyType.CHARACTER) return@map key
                val label = swap(key.label)
                key.copy(
                    label = label,
                    code = if (label != key.label && key.text == null) label.first().code else key.code,
                    popupChars = key.popupChars.map(::swap),
                )
            })
        })
    }
}
