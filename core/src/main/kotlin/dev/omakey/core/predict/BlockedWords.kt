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
 * Kept in preferences rather than the database: it is a short list, and a Room table would need a
 * schema version and a migration for no gain.
 */
data class BlockedWords(val byLocale: Map<String, Set<String>> = emptyMap()) {

    fun isBlocked(localeId: String, word: String): Boolean {
        val blocked = byLocale[localeId] ?: return false
        return blocked.isNotEmpty() && word.toLookupForm(dev.omakey.core.locale.Casing.forLocale(localeId)) in blocked
    }

    fun of(localeId: String): Set<String> = byLocale[localeId].orEmpty()
}

class BlockedWordsPreferences(context: Context) {
    private val store = PreferenceStore(context, PREFS_NAME, ::load)
    val settings: StateFlow<BlockedWords> = store.settings

    fun block(localeId: String, word: String) = change(localeId) { it + word.toLookupForm(dev.omakey.core.locale.Casing.forLocale(localeId)) }

    fun unblock(localeId: String, word: String) = change(localeId) { it - word.toLookupForm(dev.omakey.core.locale.Casing.forLocale(localeId)) }

    private fun change(localeId: String, transform: (Set<String>) -> Set<String>) {
        val next = transform(store.settings.value.of(localeId)).filter { it.isNotEmpty() }.toSet()
        store.edit { if (next.isEmpty()) remove(KEY_PREFIX + localeId) else putStringSet(KEY_PREFIX + localeId, next) }
    }

    fun close() = store.close()

    private fun load(prefs: SharedPreferences) = BlockedWords(
        prefs.all.entries
            .filter { it.key.startsWith(KEY_PREFIX) }
            .associate { (key, value) ->
                key.removePrefix(KEY_PREFIX) to ((value as? Set<*>)?.filterIsInstance<String>()?.toSet() ?: emptySet())
            },
    )

    companion object {
        const val PREFS_NAME = "omakey_blocked_words"
        const val KEY_PREFIX = "blocked_"
    }
}
