package dev.omakey.core.predict

import android.content.Context
import android.content.SharedPreferences
import dev.omakey.core.locale.toLookupForm
import dev.omakey.core.prefs.PreferenceStore
import kotlinx.coroutines.flow.StateFlow

/**
 * Words the user asked never to be suggested (long-press a suggestion → Never suggest), per
 * language. A blocked word is left out of the suggestion bar and autocorrect never changes a word
 * into it; typing it yourself still works, and nothing about the language model changes, so
 * unblocking puts everything back.
 *
 * **Removed** words ([removedByLocale]) go further: a dictionary word the user swiped up on to take
 * out of the dictionary ("amd", which kept autocorrect from fixing it to "and"; Reddit 2026-12-20).
 * Removed, it is a typo like any other — corrected when typed, never suggested. Kept apart from
 * Never suggest on purpose: a word kept off the bar (a swear word, say) must still be typeable
 * without autocorrect changing it.
 *
 * Kept in preferences rather than the database: it is a short list, and a Room table would need a
 * schema version and a migration for no gain.
 */
data class BlockedWords(
    val byLocale: Map<String, Set<String>> = emptyMap(),
    val removedByLocale: Map<String, Set<String>> = emptyMap(),
) {

    /** Never suggested: blocked, or removed from the dictionary. */
    fun isBlocked(localeId: String, word: String): Boolean {
        val blocked = byLocale[localeId].orEmpty()
        val removed = removedByLocale[localeId].orEmpty()
        if (blocked.isEmpty() && removed.isEmpty()) return false
        val lower = word.toLookupForm(dev.omakey.core.locale.Casing.forLocale(localeId))
        return lower in blocked || lower in removed
    }

    fun isRemoved(localeId: String, word: String): Boolean {
        val removed = removedByLocale[localeId] ?: return false
        return removed.isNotEmpty() && word.toLookupForm(dev.omakey.core.locale.Casing.forLocale(localeId)) in removed
    }

    /** Words blocked with Never suggest (not the removed ones). */
    fun of(localeId: String): Set<String> = byLocale[localeId].orEmpty()

    fun removedOf(localeId: String): Set<String> = removedByLocale[localeId].orEmpty()
}

class BlockedWordsPreferences(context: Context) {
    private val store = PreferenceStore(context, PREFS_NAME, ::load)
    val settings: StateFlow<BlockedWords> = store.settings

    fun block(localeId: String, word: String) = change(localeId) { it + word.toLookupForm(dev.omakey.core.locale.Casing.forLocale(localeId)) }

    fun unblock(localeId: String, word: String) = change(localeId) { it - word.toLookupForm(dev.omakey.core.locale.Casing.forLocale(localeId)) }

    /** Takes a dictionary word out of the dictionary; see [BlockedWords]. */
    fun remove(localeId: String, word: String) = change(localeId, REMOVED_PREFIX) { it + word.toLookupForm(dev.omakey.core.locale.Casing.forLocale(localeId)) }

    /** Puts a removed word back. */
    fun restore(localeId: String, word: String) = change(localeId, REMOVED_PREFIX) { it - word.toLookupForm(dev.omakey.core.locale.Casing.forLocale(localeId)) }

    private fun change(localeId: String, prefix: String = KEY_PREFIX, transform: (Set<String>) -> Set<String>) {
        val current = if (prefix == REMOVED_PREFIX) store.settings.value.removedOf(localeId) else store.settings.value.of(localeId)
        val next = transform(current).filter { it.isNotEmpty() }.toSet()
        store.edit { if (next.isEmpty()) remove(prefix + localeId) else putStringSet(prefix + localeId, next) }
    }

    fun close() = store.close()

    private fun load(prefs: SharedPreferences): BlockedWords {
        fun withPrefix(prefix: String) = prefs.all.entries
            .filter { it.key.startsWith(prefix) }
            .associate { (key, value) ->
                key.removePrefix(prefix) to ((value as? Set<*>)?.filterIsInstance<String>()?.toSet() ?: emptySet())
            }
        return BlockedWords(withPrefix(KEY_PREFIX), withPrefix(REMOVED_PREFIX))
    }

    companion object {
        const val PREFS_NAME = "omakey_blocked_words"
        const val KEY_PREFIX = "blocked_"
        const val REMOVED_PREFIX = "removed_"
    }
}
