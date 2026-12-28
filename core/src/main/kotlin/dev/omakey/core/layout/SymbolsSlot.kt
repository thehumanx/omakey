package dev.omakey.core.layout

/**
 * The key left of the spacebar on the symbols pages; the user picks one. Holding the key in that
 * place on the letters does the same ([LeftKeyHold]). Stored by name, so these can't be renamed.
 */
enum class SymbolsSlot {
    VOICE, EMOJI, LANGUAGE, SETTINGS;

    /** What the key really is: Settings when the choice has nothing to do on this phone (no voice
     * keyboard, or a single language), so there is never a key that does nothing. */
    fun shown(switchTargets: Int, voiceAvailable: Boolean): SymbolsSlot = when (this) {
        VOICE -> if (voiceAvailable) this else SETTINGS
        LANGUAGE -> if (switchTargets >= 2) this else SETTINGS
        EMOJI, SETTINGS -> this
    }

    companion object {
        fun fromStored(value: String?): SymbolsSlot = entries.firstOrNull { it.name == value } ?: VOICE
    }
}

/** A symbols page with its Settings key replaced, in place and at the same width, by the user's
 * [slot]. The bundled pages carry the Settings key; any layout without one is unchanged. */
fun KeyboardLayout.withSymbolsSlot(slot: SymbolsSlot, switchTargets: Int, voiceAvailable: Boolean): KeyboardLayout {
    if (keyForCode(SpecialKeyCode.SETTINGS) == null) return this
    val replace: (KeyDefinition) -> KeyDefinition = when (slot.shown(switchTargets, voiceAvailable)) {
        SymbolsSlot.SETTINGS -> return this
        SymbolsSlot.VOICE -> ::micKey
        SymbolsSlot.EMOJI -> { key -> key.copy(label = "😊", code = SpecialKeyCode.EXTENSIONS) }
        SymbolsSlot.LANGUAGE -> { key -> key.copy(label = "🌐", code = SpecialKeyCode.LANGUAGE) }
    }
    return copy(
        rows = rows.map { row ->
            row.copy(keys = row.keys.map { if (it.code == SpecialKeyCode.SETTINGS) replace(it) else it })
        },
    )
}
