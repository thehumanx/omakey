package dev.omakey.core.layout

/** The button at the suggestion bar's right end, the top-right corner; the user picks one. Stored
 * by name, so these can't be renamed. */
enum class BarButton {
    LANGUAGE, EMOJI, VOICE, CLIPBOARD;

    companion object {
        /** The stored choice; before it existed there was only the "Voice button in the bar" switch. */
        fun fromStored(value: String?, legacyVoiceInBar: Boolean): BarButton =
            entries.firstOrNull { it.name == value } ?: if (legacyVoiceInBar) VOICE else LANGUAGE
    }
}

/**
 * Which buttons the suggestion bar draws around the suggestions. One rule shared by the bar itself
 * and the autofill request, which sizes password-manager chips to the room the buttons leave: if
 * the two disagree, the chips come out the wrong width.
 */
object SuggestionBarButtons {

    /**
     * The button at the right end, or null for none. Emoji and clipboard show whenever they are
     * [choice]; emoji never shows there by itself, even when its key is off the keyboard (see
     * [withEmojiSlotKey]). The microphone needs a voice keyboard to hand over to; without one the
     * language rule below applies.
     *
     * The language button needs two or more languages, and is left out when the language key is
     * on the keyboard already, or when the spacebar swipe switches language
     * ([swipeSpacebarForLanguage]): two controls for one job. That only holds while swipes work at
     * all ([gesturesActive]): accessible mode turns them off, and hiding the button there would
     * leave TalkBack users no one-tap way to change language.
     */
    fun trailing(
        languageCount: Int,
        emojiSlotKey: String,
        swipeSpacebarForLanguage: Boolean,
        gesturesActive: Boolean = true,
        choice: BarButton = BarButton.LANGUAGE,
        voiceAvailable: Boolean = false,
    ): BarButton? {
        if (choice == BarButton.EMOJI || choice == BarButton.CLIPBOARD) return choice
        if (choice == BarButton.VOICE && voiceAvailable) return choice
        val languageOnKeyboard = emojiSlotKey == EMOJI_SLOT_LANGUAGE
        val language = languageCount >= 2 && !languageOnKeyboard && !(swipeSpacebarForLanguage && gesturesActive)
        return BarButton.LANGUAGE.takeIf { language }
    }

    /** Quick access is always there; add the right-end button. */
    fun count(
        languageCount: Int,
        emojiSlotKey: String,
        swipeSpacebarForLanguage: Boolean,
        gesturesActive: Boolean = true,
        choice: BarButton = BarButton.LANGUAGE,
        voiceAvailable: Boolean = false,
    ): Int = if (trailing(languageCount, emojiSlotKey, swipeSpacebarForLanguage, gesturesActive, choice, voiceAvailable) == null) 1 else 2
}
