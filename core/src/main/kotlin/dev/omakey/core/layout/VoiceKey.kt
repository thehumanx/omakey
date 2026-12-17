package dev.omakey.core.layout

/**
 * The stored choice that puts the microphone in a configurable key slot: left of the spacebar
 * ([LayoutSettings.emojiSlotKey]) or right of it ([LayoutSettings.spacebarSideKey]). A word, never a
 * single character, so it can't collide with a typed choice. Shown only when there is a voice
 * keyboard to hand over to; without one the slot keeps its default key.
 */
const val VOICE_KEY = "voice"

/** [key] turned into the microphone, at the same width: a control, not a character. */
internal fun micKey(key: KeyDefinition): KeyDefinition = key.copy(
    label = "🎤",
    code = SpecialKeyCode.VOICE,
    text = null,
    keyType = KeyType.SPECIAL,
    popupChars = emptyList(),
)

/**
 * The symbols pages with the Settings key turned into a microphone, where Fleksy has it, when the
 * phone has a voice typing keyboard to hand over to ([available]). Unchanged otherwise, so there is
 * never a microphone that does nothing. Settings stays a long-press on the emoji key away, and in
 * Quick access.
 */
fun KeyboardLayout.withVoiceKey(available: Boolean): KeyboardLayout {
    if (!available || keyForCode(SpecialKeyCode.SETTINGS) == null) return this
    return copy(
        rows = rows.map { row ->
            row.copy(
                keys = row.keys.map { key ->
                    if (key.code == SpecialKeyCode.SETTINGS) micKey(key) else key
                },
            )
        },
    )
}
