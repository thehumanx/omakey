package dev.omakey.core.gesture

import android.content.Context
import android.content.SharedPreferences
import dev.omakey.core.prefs.PreferenceStore
import kotlinx.coroutines.flow.StateFlow

data class GestureSettings(
    /** Multiplier applied to the base swipe-distance thresholds. Below 1.0 = shorter swipes
     * register (more sensitive, easier to trigger by accident); above 1.0 = longer swipes
     * required (less sensitive, fewer accidental triggers). */
    val swipeSensitivity: Float = DEFAULT_SENSITIVITY,
    val showKeyPopup: Boolean = true,
    /** On for fresh installs since the design pass (Fleksy's core gesture, and most users come
     * from Fleksy); InstallDefaults keeps updating installs on "off". It can compete with a
     * word-cycling swipe started slightly diagonally, which is why it stays a setting. */
    val swipeRightForSpace: Boolean = true,
    /** Off by default: a swipe left takes the last word together with any space after it, so
     * "hello my name is " and "hello my name is" both become "hello my name ". On: a space after
     * the word is a swipe of its own, the word the next one (the behaviour before 5.3). */
    val swipeLeftSpaceIsOwnStep: Boolean = false,
    /** Off by default: a quick swipe on the spacebar switches language (right = next, left =
     * previous) with two or more languages, and the suggestion bar's language button goes away.
     * See [SpacebarLanguageSwipe] and `SuggestionBarButtons`. */
    val swipeSpacebarForLanguage: Boolean = false,
    /** On by default: holding Enter opens the emoji panel (see `EnterLongPress`). Off, a held
     * Enter is a plain Enter. */
    val holdEnterForEmoji: Boolean = true,
    /** How long a key is held before it counts as held: accents and symbols, caps lock on Shift,
     * the spacebar trackpad, Backspace starting to repeat, and a swipe left held to keep deleting.
     * Longer helps anyone whose taps linger (tremor, a slow thumb); shorter suits fast hands. */
    val longPressDelayMs: Int = DEFAULT_LONG_PRESS_MS,
    /** Time between deletes while Backspace is held, after [longPressDelayMs]. Lower is faster. */
    val backspaceRepeatMs: Int = DEFAULT_BACKSPACE_REPEAT_MS,
    /** Off by default: sliding left from a held Backspace highlights whole words. On, it highlights
     * letter by letter; either way lifting deletes what's highlighted. */
    val backspaceSlideLetters: Boolean = false,
    /** Two thumbs up from the bottom corners: what opens ([TwoThumbSwipe.Action] id). */
    val twoThumbAction: String = TwoThumbSwipe.Action.QUICK_SETTINGS.id,
    /** How far both thumbs travel, as a share of the keyboard's height. */
    val twoThumbDistance: Float = TwoThumbSwipe.DEFAULT_DISTANCE,
    /** Two thumbs down from the top corners on the letters hide the keyboard. */
    val twoThumbDownHides: Boolean = false,
    /** Off by default: left and right swipes count at a slant too (GestureThresholds.relaxedHorizontal),
     * for a thumb that swipes at an angle (Reddit request, 2026-12-21). */
    val relaxedSwipeAngle: Boolean = false,
) {
    companion object {
        const val DEFAULT_SENSITIVITY = 1.0f
        const val MIN_SENSITIVITY = 0.5f
        const val MAX_SENSITIVITY = 1.8f

        const val DEFAULT_LONG_PRESS_MS = 400
        const val MIN_LONG_PRESS_MS = 200
        const val MAX_LONG_PRESS_MS = 900

        const val DEFAULT_BACKSPACE_REPEAT_MS = 60
        const val MIN_BACKSPACE_REPEAT_MS = 25
        const val MAX_BACKSPACE_REPEAT_MS = 150
    }
}

/** Persists gesture tuning + the key-popup toggle. Same SharedPreferences + cross-instance-sync
 * pattern as the other *Preferences classes (see ThemeRepository for why the change listener is
 * necessary, not optional). */
class GesturePreferences(context: Context) {
    private val store = PreferenceStore(context, PREFS_NAME, ::load)
    val settings: StateFlow<GestureSettings> = store.settings

    fun setSwipeSensitivity(value: Float) {
        update {
            it.copy(swipeSensitivity = value.coerceIn(GestureSettings.MIN_SENSITIVITY, GestureSettings.MAX_SENSITIVITY))
        }
    }

    fun setShowKeyPopup(show: Boolean) = update { it.copy(showKeyPopup = show) }

    fun setSwipeRightForSpace(enabled: Boolean) = update { it.copy(swipeRightForSpace = enabled) }

    fun setSwipeLeftSpaceIsOwnStep(enabled: Boolean) = update { it.copy(swipeLeftSpaceIsOwnStep = enabled) }

    fun setSwipeSpacebarForLanguage(enabled: Boolean) = update { it.copy(swipeSpacebarForLanguage = enabled) }

    fun setHoldEnterForEmoji(enabled: Boolean) = update { it.copy(holdEnterForEmoji = enabled) }

    fun setTwoThumbAction(id: String) = update { it.copy(twoThumbAction = TwoThumbSwipe.Action.of(id).id) }

    fun setTwoThumbDistance(value: Float) = update {
        it.copy(twoThumbDistance = value.coerceIn(TwoThumbSwipe.MIN_DISTANCE, TwoThumbSwipe.MAX_DISTANCE))
    }

    fun setTwoThumbDownHides(enabled: Boolean) = update { it.copy(twoThumbDownHides = enabled) }

    fun setRelaxedSwipeAngle(enabled: Boolean) = update { it.copy(relaxedSwipeAngle = enabled) }

    fun setLongPressDelayMs(value: Int) = update {
        it.copy(longPressDelayMs = value.coerceIn(GestureSettings.MIN_LONG_PRESS_MS, GestureSettings.MAX_LONG_PRESS_MS))
    }

    fun setBackspaceRepeatMs(value: Int) = update {
        it.copy(backspaceRepeatMs = value.coerceIn(GestureSettings.MIN_BACKSPACE_REPEAT_MS, GestureSettings.MAX_BACKSPACE_REPEAT_MS))
    }

    fun setBackspaceSlideLetters(letters: Boolean) = update { it.copy(backspaceSlideLetters = letters) }

    private fun update(transform: (GestureSettings) -> GestureSettings) {
        val next = transform(store.settings.value)
        store.edit {
            putFloat(KEY_SENSITIVITY, next.swipeSensitivity)
            putBoolean(KEY_SHOW_POPUP, next.showKeyPopup)
            putBoolean(KEY_SWIPE_RIGHT_FOR_SPACE, next.swipeRightForSpace)
            putBoolean(KEY_SWIPE_LEFT_SPACE_OWN_STEP, next.swipeLeftSpaceIsOwnStep)
            putBoolean(KEY_SWIPE_SPACEBAR_LANGUAGE, next.swipeSpacebarForLanguage)
            putBoolean(KEY_HOLD_ENTER_FOR_EMOJI, next.holdEnterForEmoji)
            putInt(KEY_LONG_PRESS_MS, next.longPressDelayMs)
            putInt(KEY_BACKSPACE_REPEAT_MS, next.backspaceRepeatMs)
            putBoolean(KEY_BACKSPACE_SLIDE_LETTERS, next.backspaceSlideLetters)
            putString(KEY_TWO_THUMB_ACTION, next.twoThumbAction)
            putFloat(KEY_TWO_THUMB_DISTANCE, next.twoThumbDistance)
            putBoolean(KEY_TWO_THUMB_DOWN_HIDES, next.twoThumbDownHides)
            putBoolean(KEY_RELAXED_SWIPE_ANGLE, next.relaxedSwipeAngle)
        }
    }

    fun close() = store.close()

    private fun load(prefs: SharedPreferences) = GestureSettings(
        swipeSensitivity = prefs.getFloat(KEY_SENSITIVITY, GestureSettings.DEFAULT_SENSITIVITY),
        showKeyPopup = prefs.getBoolean(KEY_SHOW_POPUP, true),
        swipeRightForSpace = prefs.getBoolean(KEY_SWIPE_RIGHT_FOR_SPACE, true),
        swipeLeftSpaceIsOwnStep = prefs.getBoolean(KEY_SWIPE_LEFT_SPACE_OWN_STEP, false),
        swipeSpacebarForLanguage = prefs.getBoolean(KEY_SWIPE_SPACEBAR_LANGUAGE, false),
        holdEnterForEmoji = prefs.getBoolean(KEY_HOLD_ENTER_FOR_EMOJI, true),
        longPressDelayMs = prefs.getInt(KEY_LONG_PRESS_MS, GestureSettings.DEFAULT_LONG_PRESS_MS)
            .coerceIn(GestureSettings.MIN_LONG_PRESS_MS, GestureSettings.MAX_LONG_PRESS_MS),
        backspaceRepeatMs = prefs.getInt(KEY_BACKSPACE_REPEAT_MS, GestureSettings.DEFAULT_BACKSPACE_REPEAT_MS)
            .coerceIn(GestureSettings.MIN_BACKSPACE_REPEAT_MS, GestureSettings.MAX_BACKSPACE_REPEAT_MS),
        backspaceSlideLetters = prefs.getBoolean(KEY_BACKSPACE_SLIDE_LETTERS, false),
        twoThumbAction = TwoThumbSwipe.Action.of(prefs.getString(KEY_TWO_THUMB_ACTION, null)).id,
        twoThumbDistance = prefs.getFloat(KEY_TWO_THUMB_DISTANCE, TwoThumbSwipe.DEFAULT_DISTANCE)
            .coerceIn(TwoThumbSwipe.MIN_DISTANCE, TwoThumbSwipe.MAX_DISTANCE),
        twoThumbDownHides = prefs.getBoolean(KEY_TWO_THUMB_DOWN_HIDES, false),
        relaxedSwipeAngle = prefs.getBoolean(KEY_RELAXED_SWIPE_ANGLE, false),
    )

    internal companion object {
        const val PREFS_NAME = "omakey_gesture_prefs"
        const val KEY_SENSITIVITY = "swipe_sensitivity"
        const val KEY_SHOW_POPUP = "show_key_popup"
        const val KEY_LONG_PRESS_MS = "long_press_ms"
        const val KEY_BACKSPACE_REPEAT_MS = "backspace_repeat_ms"
        const val KEY_BACKSPACE_SLIDE_LETTERS = "backspace_slide_letters"
        const val KEY_SWIPE_RIGHT_FOR_SPACE = "swipe_right_for_space"
        const val KEY_SWIPE_LEFT_SPACE_OWN_STEP = "swipe_left_space_is_own_step"
        const val KEY_SWIPE_SPACEBAR_LANGUAGE = "swipe_spacebar_for_language"
        const val KEY_HOLD_ENTER_FOR_EMOJI = "hold_enter_for_emoji"
        const val KEY_TWO_THUMB_ACTION = "two_thumb_action"
        const val KEY_TWO_THUMB_DISTANCE = "two_thumb_distance"
        const val KEY_TWO_THUMB_DOWN_HIDES = "two_thumb_down_hides"
        const val KEY_RELAXED_SWIPE_ANGLE = "relaxed_swipe_angle"
    }
}
