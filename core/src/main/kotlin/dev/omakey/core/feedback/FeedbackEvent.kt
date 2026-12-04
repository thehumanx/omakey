package dev.omakey.core.feedback

import dev.omakey.core.layout.SpecialKeyCode

/**
 * Everything the keyboard can make a sound or a buzz for. Call sites say which of these happened;
 * the pack decides how it sounds and [FeedbackTuning] how it feels. [manifestKey] is the event's
 * name in `assets/sounds/manifest.json` (written by `scripts/build_sounds.py`).
 *
 * Typing events are the keystroke family: their sound and haptic come from the chosen pack.
 * The rest are the interface family (panels, pages, toggles), which is quieter and lighter
 * everywhere, so the interface never competes with typing.
 */
enum class FeedbackEvent(val manifestKey: String, val isTyping: Boolean) {
    LETTER("letter", true),
    SPACE("space", true),
    ENTER("enter", true),
    BACKSPACE("backspace", true),
    MODIFIER("modifier", true),
    RELEASE("release", true),
    SWIPE("swipe", true),
    SWIPE_DELETE("swipe_delete", true),
    CURSOR_STEP("cursor_step", false),
    VARIANT_PICK("variant_pick", false),
    PANEL_OPEN("panel_open", false),
    PANEL_CLOSE("panel_close", false),
    PAGE_SWIPE("page_swipe", false),
    TOGGLE_ON("toggle_on", false),
    TOGGLE_OFF("toggle_off", false),
    ACTION("action", false),
    ;

    companion object {
        fun fromManifestKey(key: String): FeedbackEvent? = entries.firstOrNull { it.manifestKey == key }
    }
}

object FeedbackEvents {
    /** Which keystroke a key going down is. Big keys sound bigger; the rest of the special keys
     * (shift, ?123, emoji, language…) are a lighter "modifier". */
    fun forKeyDown(code: Int, isCharacter: Boolean): FeedbackEvent = when {
        isCharacter -> FeedbackEvent.LETTER
        code == SpecialKeyCode.SPACE -> FeedbackEvent.SPACE
        code == SpecialKeyCode.ENTER -> FeedbackEvent.ENTER
        code == SpecialKeyCode.BACKSPACE -> FeedbackEvent.BACKSPACE
        // Opens the emoji/extensions panel: the same "open" its ABC button's "close" answers.
        code == SpecialKeyCode.EXTENSIONS -> FeedbackEvent.PANEL_OPEN
        else -> FeedbackEvent.MODIFIER
    }
}
