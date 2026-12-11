package dev.omakey.core.stats

import android.content.Context
import android.content.SharedPreferences
import dev.omakey.core.prefs.PreferenceStore
import kotlinx.coroutines.flow.StateFlow

/**
 * Typing statistics (research 11.7): counters only, never what was typed. No word, letter or app
 * is stored, so there is nothing here a backup or a stranger with the phone could read your
 * writing from. Nothing is counted while incognito (the keyboard's caller checks).
 */
data class TypingStats(
    val enabled: Boolean = true,
    val words: Long = 0,
    val corrections: Long = 0,
    val suggestionsUsed: Long = 0,
    /** Letters a tapped suggestion typed for you. */
    val keystrokesSaved: Long = 0,
    /** When counting started (or was last reset), ms since epoch; 0 until the first count. */
    val sinceMs: Long = 0,
) {
    operator fun plus(d: Delta): TypingStats = copy(
        words = words + d.words,
        corrections = corrections + d.corrections,
        suggestionsUsed = suggestionsUsed + d.suggestionsUsed,
        keystrokesSaved = keystrokesSaved + d.keystrokesSaved,
    )

    /** Counts not yet written, batched so typing doesn't write a file per word. */
    data class Delta(val words: Int = 0, val corrections: Int = 0, val suggestionsUsed: Int = 0, val keystrokesSaved: Int = 0) {
        val size: Int get() = words + corrections + suggestionsUsed
    }

    companion object {
        /** Letters a suggestion saved: what it typed beyond what was already typed of it. Never
         * negative (a suggestion shorter than the typed word saved nothing). */
        fun keystrokesSaved(typedSoFar: String, accepted: String): Int =
            (accepted.length - typedSoFar.length).coerceAtLeast(0)
    }
}

class TypingStatsPreferences(context: Context, private val clock: () -> Long = System::currentTimeMillis) {
    private val store = PreferenceStore(context, PREFS_NAME, ::load)
    val stats: StateFlow<TypingStats> = store.settings
    private var pending = TypingStats.Delta()

    fun wordTyped() = add(TypingStats.Delta(words = 1))
    fun correctionMade() = add(TypingStats.Delta(corrections = 1))
    fun suggestionUsed(keystrokesSaved: Int) = add(TypingStats.Delta(suggestionsUsed = 1, keystrokesSaved = keystrokesSaved))

    private fun add(delta: TypingStats.Delta) {
        if (!stats.value.enabled) return
        pending = TypingStats.Delta(
            pending.words + delta.words, pending.corrections + delta.corrections,
            pending.suggestionsUsed + delta.suggestionsUsed, pending.keystrokesSaved + delta.keystrokesSaved,
        )
        if (pending.size >= FLUSH_EVERY) flush()
    }

    /** Writes what has been counted. Called when a field closes, and every [FLUSH_EVERY] counts. */
    fun flush() {
        val delta = pending
        if (delta.size == 0 && delta.keystrokesSaved == 0) return
        pending = TypingStats.Delta()
        write(stats.value + delta)
    }

    fun setEnabled(enabled: Boolean) {
        pending = TypingStats.Delta()
        store.edit { putBoolean(KEY_ENABLED, enabled) }
    }

    fun reset() {
        pending = TypingStats.Delta()
        write(TypingStats(enabled = stats.value.enabled, sinceMs = clock()))
    }

    private fun write(s: TypingStats) = store.edit {
        putLong(KEY_WORDS, s.words)
        putLong(KEY_CORRECTIONS, s.corrections)
        putLong(KEY_SUGGESTIONS, s.suggestionsUsed)
        putLong(KEY_SAVED, s.keystrokesSaved)
        putLong(KEY_SINCE, if (s.sinceMs == 0L) clock() else s.sinceMs)
    }

    fun close() = store.close()

    private fun load(prefs: SharedPreferences) = TypingStats(
        enabled = prefs.getBoolean(KEY_ENABLED, true),
        words = prefs.getLong(KEY_WORDS, 0),
        corrections = prefs.getLong(KEY_CORRECTIONS, 0),
        suggestionsUsed = prefs.getLong(KEY_SUGGESTIONS, 0),
        keystrokesSaved = prefs.getLong(KEY_SAVED, 0),
        sinceMs = prefs.getLong(KEY_SINCE, 0),
    )

    private companion object {
        const val PREFS_NAME = "omakey_typing_stats"
        const val FLUSH_EVERY = 20
        const val KEY_ENABLED = "enabled"
        const val KEY_WORDS = "words"
        const val KEY_CORRECTIONS = "corrections"
        const val KEY_SUGGESTIONS = "suggestions_used"
        const val KEY_SAVED = "keystrokes_saved"
        const val KEY_SINCE = "since_ms"
    }
}
