package dev.omakey.core.layout

/**
 * Holding the key left of the spacebar does what the symbols page has in that place, as holding a
 * letter gives the symbol in its place (developer, 2026-12-28).
 */
object LeftKeyHold {
    /**
     * The code to act on when [heldCode] is held on [letters], or null when the key keeps its own
     * hold: it isn't the left key (a microphone right of the spacebar has the same code as one on
     * the left), or [symbols] has the same key there, where the globe still opens the language list.
     */
    fun target(letters: KeyboardLayout, symbols: KeyboardLayout, heldCode: Int): Int? {
        if (heldCode !in LEFT_KEYS || leftOfSpace(letters) != heldCode) return null
        return leftOfSpace(symbols)?.takeIf { it != heldCode }
    }

    private fun leftOfSpace(layout: KeyboardLayout): Int? = layout.rows.firstNotNullOfOrNull { row ->
        val space = row.keys.indexOfFirst { it.code == SpecialKeyCode.SPACE }
        row.keys.getOrNull(space - 1)?.code
    }

    /** Everything the left key can be. With none, ?123 is what sits there, and it isn't one. */
    private val LEFT_KEYS = setOf(
        SpecialKeyCode.EXTENSIONS, SpecialKeyCode.LANGUAGE, SpecialKeyCode.VOICE, SpecialKeyCode.EMOJI_SLOT_CHARACTER,
    )
}
