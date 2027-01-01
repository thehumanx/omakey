package dev.omakey.core.predict

import android.content.Context
import android.content.SharedPreferences
import dev.omakey.core.prefs.PreferenceStore
import kotlinx.coroutines.flow.StateFlow

data class AutocorrectSettings(
    /** Off for fresh installs (developer's call, 2026-11-24): suggestions still offer fixes;
     * nothing is replaced unless switched on. InstallDefaults keeps updating installs on "on". */
    val autocorrectEnabled: Boolean = false,
    /** Off by default: with autocorrect on, fixes words with more slips in them, and guesses wrong a
     * little more often ([AutocorrectIndex.stronger]; user feedback, 2027-01). */
    val strongerAutocorrect: Boolean = false,
    val autoCapitalizeEnabled: Boolean = true,
    /** On for fresh installs since the design pass (InstallDefaults pins the old "off" for
     * updating installs) — tapping space twice quickly
     * (or, since swipe-right-for-space routes through the exact same commit path, swiping right
     * twice quickly when that gesture is enabled) replaces the two spaces with ". " instead.
     * See [KeyboardViewModel.onSpace]'s own doc for the actual detection logic. */
    val doubleTapSpaceForPeriod: Boolean = true,
    /** Off by default, like the toggles above: typing . , ! ? ; : adds a space after it. See
     * [dev.omakey.core.input.PunctuationSpacing] for when that space is taken back. */
    val autoSpaceAfterPunctuation: Boolean = false,
    /** On by default, as it was before it had a switch: a mark typed right after a word's space
     * goes against the word ("test ," → "test, "). Off for people who type "example !a" and mean
     * it (user feedback, 2026-12). See [dev.omakey.core.input.PunctuationSpacing.takesSpace]. */
    val punctuationAgainstWord: Boolean = true,
    /** Off by default: straight double quotes become “ ” ([dev.omakey.core.input.SmartPunctuation]).
     * Its own switch since 2026-12: some phones' fonts draw “ as wide as a Chinese character, which
     * reads as a space before the quote, and dashes and arrows shouldn't have to go with it. */
    val curlyQuotes: Boolean = false,
    /** Off by default: `--` → — and typed arrows → ([dev.omakey.core.input.SmartPunctuation]). */
    val smartDashes: Boolean = false,
    /** How soon the second space must follow the first to make ". " (user feedback, 2026-12:
     * half a second was too tight for Fleksy users). Set with a slider; always within
     * [DOUBLE_TAP_WINDOW_MIN_MS]..[DOUBLE_TAP_WINDOW_MAX_MS]. */
    val doubleTapSpaceWindowMs: Int = DOUBLE_TAP_WINDOW_DEFAULT_MS,
) {
    companion object {
        const val DOUBLE_TAP_WINDOW_MIN_MS = 300
        const val DOUBLE_TAP_WINDOW_MAX_MS = 2000
        const val DOUBLE_TAP_WINDOW_DEFAULT_MS = 500

        fun clampDoubleTapWindow(ms: Int): Int = ms.coerceIn(DOUBLE_TAP_WINDOW_MIN_MS, DOUBLE_TAP_WINDOW_MAX_MS)
    }
}

/** Persists the autocorrect on/off preference. Same SharedPreferences + cross-instance-sync
 * pattern as the other *Preferences classes — see HapticSoundPreferences for why the change
 * listener is load bearing, not decorative: the Settings Activity and the IME service each
 * construct their own instance of this class, and only the listener keeps them in sync live. */
class AutocorrectPreferences(context: Context) {
    private val store = PreferenceStore(context, PREFS_NAME, ::load)
    val settings: StateFlow<AutocorrectSettings> = store.settings

    fun setAutocorrectEnabled(enabled: Boolean) {
        store.edit { putBoolean(KEY_AUTOCORRECT_ENABLED, enabled) }
    }

    fun setStrongerAutocorrect(enabled: Boolean) {
        store.edit { putBoolean(KEY_STRONGER_AUTOCORRECT, enabled) }
    }

    fun setAutoCapitalizeEnabled(enabled: Boolean) {
        store.edit { putBoolean(KEY_AUTO_CAPITALIZE_ENABLED, enabled) }
    }

    fun setDoubleTapSpaceForPeriod(enabled: Boolean) {
        store.edit { putBoolean(KEY_DOUBLE_TAP_SPACE_FOR_PERIOD, enabled) }
    }

    fun setDoubleTapSpaceWindowMs(ms: Int) {
        store.edit { putInt(KEY_DOUBLE_TAP_SPACE_WINDOW_MS, AutocorrectSettings.clampDoubleTapWindow(ms)) }
    }

    fun setAutoSpaceAfterPunctuation(enabled: Boolean) {
        store.edit { putBoolean(KEY_AUTO_SPACE_AFTER_PUNCTUATION, enabled) }
    }

    fun setPunctuationAgainstWord(enabled: Boolean) {
        store.edit { putBoolean(KEY_PUNCTUATION_AGAINST_WORD, enabled) }
    }

    fun setCurlyQuotes(enabled: Boolean) {
        store.edit { putBoolean(KEY_CURLY_QUOTES, enabled) }
    }

    fun setSmartDashes(enabled: Boolean) {
        store.edit { putBoolean(KEY_SMART_DASHES, enabled) }
    }

    fun close() = store.close()

    private fun load(prefs: SharedPreferences) = AutocorrectSettings(
        autocorrectEnabled = prefs.getBoolean(KEY_AUTOCORRECT_ENABLED, false),
        strongerAutocorrect = prefs.getBoolean(KEY_STRONGER_AUTOCORRECT, false),
        autoCapitalizeEnabled = prefs.getBoolean(KEY_AUTO_CAPITALIZE_ENABLED, true),
        doubleTapSpaceForPeriod = prefs.getBoolean(KEY_DOUBLE_TAP_SPACE_FOR_PERIOD, true),
        autoSpaceAfterPunctuation = prefs.getBoolean(KEY_AUTO_SPACE_AFTER_PUNCTUATION, false),
        punctuationAgainstWord = prefs.getBoolean(KEY_PUNCTUATION_AGAINST_WORD, true),
        // Until each is set on its own, both follow the one switch they used to be.
        curlyQuotes = prefs.getBoolean(KEY_CURLY_QUOTES, prefs.getBoolean(KEY_SMART_PUNCTUATION, false)),
        smartDashes = prefs.getBoolean(KEY_SMART_DASHES, prefs.getBoolean(KEY_SMART_PUNCTUATION, false)),
        doubleTapSpaceWindowMs = AutocorrectSettings.clampDoubleTapWindow(
            prefs.getInt(KEY_DOUBLE_TAP_SPACE_WINDOW_MS, AutocorrectSettings.DOUBLE_TAP_WINDOW_DEFAULT_MS),
        ),
    )

    internal companion object {
        const val PREFS_NAME = "omakey_autocorrect_prefs"
        const val KEY_AUTOCORRECT_ENABLED = "autocorrect_enabled"
        const val KEY_STRONGER_AUTOCORRECT = "stronger_autocorrect"
        const val KEY_AUTO_CAPITALIZE_ENABLED = "auto_capitalize_enabled"
        const val KEY_DOUBLE_TAP_SPACE_FOR_PERIOD = "double_tap_space_for_period"
        const val KEY_DOUBLE_TAP_SPACE_WINDOW_MS = "double_tap_space_window_ms"
        const val KEY_AUTO_SPACE_AFTER_PUNCTUATION = "auto_space_after_punctuation"
        const val KEY_PUNCTUATION_AGAINST_WORD = "punctuation_against_word"
        const val KEY_CURLY_QUOTES = "curly_quotes"
        const val KEY_SMART_DASHES = "smart_dashes"
        /** The single switch before [KEY_CURLY_QUOTES] and [KEY_SMART_DASHES]; only read now. */
        const val KEY_SMART_PUNCTUATION = "smart_punctuation"
    }
}
