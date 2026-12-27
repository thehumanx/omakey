package dev.omakey.core.predict

import android.content.Context
import android.content.SharedPreferences
import dev.omakey.core.prefs.PreferenceStore
import kotlinx.coroutines.flow.StateFlow

data class PredictionSettings(
    /** Bigram/frequency-based "what word comes next" suggestions — separate from autocorrect
     * (see [AutocorrectPreferences]), which fixes the word actually being typed. On for fresh
     * installs since the design pass: an empty bar after a space made the keyboard look idle.
     * InstallDefaults keeps updating installs on what they had. */
    val nextWordPredictionEnabled: Boolean = true,
    /** After a space, offer emoji for the sentence so far ([dev.omakey.core.emoji.SentenceEmoji]).
     * On by default: it only fills chips that were empty, and uses no data of its own. */
    val sentenceEmojiEnabled: Boolean = true,
    /** ":smil" offers 😊 in the bar ([dev.omakey.core.emoji.ColonEmoji]). */
    val colonEmojiSearch: Boolean = true,
    /** The word in focus shows its candidates over the first letter row, and the bar holds the
     * next word ([CandidatePlacement]). Off by default (developer, 2026-12-27); it was on up to
     * 7.1.2, and InstallDefaults keeps it on for installs that had it. */
    val candidatesOnKeys: Boolean = false,
)

/** Persists the next-word-prediction on/off preference. Same SharedPreferences + cross-instance-
 * sync pattern as the other *Preferences classes — see HapticSoundPreferences for why the change
 * listener is load bearing, not decorative: the Settings Activity and the IME service each
 * construct their own instance of this class, and only the listener keeps them in sync live. */
class PredictionPreferences(context: Context) {
    private val store = PreferenceStore(context, PREFS_NAME, ::load)
    val settings: StateFlow<PredictionSettings> = store.settings

    fun close() = store.close()

    fun setNextWordPredictionEnabled(enabled: Boolean) {
        store.edit { putBoolean(KEY_NEXT_WORD_ENABLED, enabled) }
    }

    fun setSentenceEmojiEnabled(enabled: Boolean) {
        store.edit { putBoolean(KEY_SENTENCE_EMOJI, enabled) }
    }

    fun setColonEmojiSearch(enabled: Boolean) {
        store.edit { putBoolean(KEY_COLON_EMOJI, enabled) }
    }

    fun setCandidatesOnKeys(enabled: Boolean) {
        store.edit { putBoolean(KEY_CANDIDATES_ON_KEYS, enabled) }
    }

    private fun load(prefs: SharedPreferences) = PredictionSettings(
        nextWordPredictionEnabled = prefs.getBoolean(KEY_NEXT_WORD_ENABLED, true),
        sentenceEmojiEnabled = prefs.getBoolean(KEY_SENTENCE_EMOJI, true),
        colonEmojiSearch = prefs.getBoolean(KEY_COLON_EMOJI, true),
        candidatesOnKeys = prefs.getBoolean(KEY_CANDIDATES_ON_KEYS, false),
    )

    internal companion object {
        const val PREFS_NAME = "omakey_prediction_prefs"
        const val KEY_NEXT_WORD_ENABLED = "next_word_prediction_enabled"
        const val KEY_SENTENCE_EMOJI = "sentence_emoji_enabled"
        const val KEY_COLON_EMOJI = "colon_emoji_search"
        const val KEY_CANDIDATES_ON_KEYS = "candidates_on_keys"
    }
}
