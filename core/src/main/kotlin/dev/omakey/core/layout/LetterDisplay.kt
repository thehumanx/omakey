package dev.omakey.core.layout

/**
 * A language's letter layout as the keyboard shows it, with every user setting that changes keys
 * applied: Fleksy long-press symbols, the user's own popup symbols, the key next to the spacebar,
 * the key left of it, the number row and the spacebar label.
 *
 * One function for the keyboard and Settings' preview. The preview used to build its own layout
 * from only the number row and the Fleksy symbols, so the key next to the spacebar, the key left
 * of it and the spacebar label never showed there (developer report, 2026-12-17).
 */
object LetterDisplay {
    /**
     * [layout] as shown. [switchTargets] is how many language-and-layout pairs the globe key
     * steps through, and [languageLabel] is what the spacebar says for this one ("EN - QWERTY").
     */
    fun apply(
        layout: KeyboardLayout,
        settings: LayoutSettings,
        switchTargets: Int,
        languageLabel: String,
        digits: String,
        /** Whether the phone has a voice keyboard: without one, no slot becomes a microphone. */
        voiceAvailable: Boolean = false,
    ): KeyboardLayout {
        // One microphone at most: with the left slot taken by it, the right keeps its own key.
        val sideKey = settings.spacebarSideKey.takeUnless { it == VOICE_KEY && settings.emojiSlotKey == VOICE_KEY }
            ?: DEFAULT_SPACEBAR_SIDE_KEY
        val shown = layout
            // Letters' long-press symbols are written against the classic page.
            .let { if (settings.fleksySymbols) it.withSymbolsPage(Layouts.ClassicSymbols1, Layouts.Symbols1) else it }
            // Last, so the user's own symbols win over everything above.
            .withPopupSymbols(settings.popupSymbols)
            .withSpacebarSideKey(sideKey, voiceAvailable)
            .withEmojiSlotKey(settings.emojiSlotKey, switchTargets, voiceAvailable)
            // After the user's popup symbols: the digits keep their own long-press.
            .let { NumberRow.apply(it, settings.numberRow, digits) }
        val label = SpacebarLabel.text(settings.spacebarLabel, switchTargets, languageLabel) ?: return shown
        return shown.withSpaceLabel(label)
    }
}
