package dev.omakey.core.stats

import android.content.Context
import android.content.SharedPreferences
import dev.omakey.core.prefs.PreferenceStore
import dev.omakey.core.translit.Transliterator
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Typing slips: a private list of the words the keyboard got wrong for this person, so real problems
 * can be fixed instead of guessed at (developer, 2026-12-30; mock:
 * docs/internal/mocks/typing-slips-mock.html). Off until turned on. Only the words are kept, never
 * the sentence, app or field; nothing in a password field or incognito (the keyboard's caller
 * checks); never in a backup; never sent anywhere, except by the user's own Share.
 */
@Serializable
data class TypingSlip(
    /** What was there first: the letters typed ([UNDONE]), or the word deleted ([RETYPED]). */
    val from: String,
    /** What it was changed to, by the keyboard ([UNDONE]) or by the user ([RETYPED]). */
    val to: String,
    val kind: String,
    val locale: String,
    val count: Int = 1,
    val lastMs: Long = 0,
) {
    fun sameAs(other: TypingSlip) = from == other.from && to == other.to && kind == other.kind && locale == other.locale

    companion object {
        /** Autocorrect changed it and the user changed it back. */
        const val UNDONE = "undone"
        /** The user deleted the word and typed it again, differently. */
        const val RETYPED = "retyped"
    }
}

data class TypingSlips(val enabled: Boolean = false, val list: List<TypingSlip> = emptyList()) {
    /** Most frequent first, then most recent: the order the page and Share use. */
    val ranked: List<TypingSlip> get() = list.sortedWith(compareByDescending<TypingSlip> { it.count }.thenByDescending { it.lastMs })

    /** With one more [slip]. Past [MAX], the rarest and oldest go first. */
    fun plus(slip: TypingSlip): List<TypingSlip> {
        val known = list.firstOrNull(slip::sameAs)
        val next = if (known == null) list + slip else list.map { if (it === known) it.copy(count = it.count + 1, lastMs = slip.lastMs) else it }
        return if (next.size <= MAX) next else next - next.minWith(compareBy({ it.count }, { it.lastMs }))
    }

    companion object {
        const val MAX = 200
    }
}

class TypingSlipsPreferences(context: Context, private val clock: () -> Long = System::currentTimeMillis) {
    private val store = PreferenceStore(context, PREFS_NAME, ::load)
    val slips: StateFlow<TypingSlips> = store.settings

    fun setEnabled(enabled: Boolean) = store.edit { putBoolean(KEY_ENABLED, enabled) }

    fun note(from: String, to: String, kind: String, locale: String) {
        if (!slips.value.enabled || from == to) return
        write(slips.value.plus(TypingSlip(from, to, kind, locale, lastMs = clock())))
    }

    fun remove(slip: TypingSlip) = write(slips.value.list.filterNot(slip::sameAs))
    fun clear() = store.edit { remove(KEY_LIST) }
    fun close() = store.close()

    private fun write(list: List<TypingSlip>) = store.edit { putString(KEY_LIST, json.encodeToString(list)) }

    private fun load(prefs: SharedPreferences) = TypingSlips(
        enabled = prefs.getBoolean(KEY_ENABLED, false),
        list = prefs.getString(KEY_LIST, null)?.let { runCatching { json.decodeFromString<List<TypingSlip>>(it) }.getOrNull() }.orEmpty(),
    )

    private companion object {
        const val PREFS_NAME = "omakey_typing_slips"
        const val KEY_ENABLED = "enabled"
        const val KEY_LIST = "slips"
        val json = Json { ignoreUnknownKeys = true }
    }
}

/**
 * Notices a finished word being deleted and typed again differently ("contact" → "content"), from
 * the text before the cursor alone. Told before each deletion and after each finished word.
 */
class RetypeWatch(private val isWordChar: (Char) -> Boolean) {
    private class Deleted(val word: String, val head: String, val atStart: Boolean)

    private var deleted: Deleted? = null
    /** The first word typed instead, when it may be only half of it: "I" of "I am" for "ibam". */
    private var firstOfTwo: String? = null

    fun reset() {
        deleted = null
        firstOfTwo = null
    }

    /** Text is about to be deleted; [before] is what is before the cursor, up to [WINDOW] of it. */
    fun deleting(before: String) {
        if (deleted != null) return
        val end = before.trimEnd { !inWord(it) }
        // Still being typed: changing one's mind halfway is not a slip.
        if (end.isEmpty() || end.length == before.length) return
        val word = end.takeLastWhile(::inWord)
        val head = end.dropLast(word.length)
        if (word.none(isWordChar)) return
        deleted = Deleted(word, head.takeLast(HEAD), atStart = head.length <= HEAD && before.length < WINDOW)
    }

    /** A word was finished; returns the word deleted and what replaced it, if that is what happened. */
    fun finished(before: String): Pair<String, String>? {
        val gone = deleted ?: return null
        val at = if (gone.head.isEmpty()) 0 else before.lastIndexOf(gone.head)
        if (at < 0 || (gone.atStart && gone.head.isNotEmpty() && at != 0) || (gone.head.isEmpty() && before.length >= WINDOW)) {
            reset()
            return null
        }
        val typed = before.substring(at + gone.head.length).split(' ').map { w -> w.trim { !inWord(it) } }.filter { it.isNotEmpty() }
        val first = firstOfTwo
        val found = when {
            typed.isEmpty() -> return null
            typed.size == 1 && first == null && !same(typed[0], gone.word) && gone.word.startsWith(typed[0], ignoreCase = true) -> {
                firstOfTwo = typed[0]
                return null
            }
            typed.size == 2 && first != null && distance(typed.joinToString(""), gone.word) <= 1 -> typed.joinToString(" ")
            else -> (first ?: typed.singleOrNull())?.takeIf { distance(it, gone.word) <= (gone.word.length + 1) / 2 }
        }
        reset()
        return found?.takeUnless { same(it, gone.word) }?.let { gone.word to it }
    }

    private fun inWord(c: Char) = isWordChar(c) || c == '\'' || c == '\u2019'
    private fun same(a: String, b: String) = a.equals(b, ignoreCase = true)
    private fun distance(a: String, b: String) = Transliterator.editDistance(a.lowercase(), b.lowercase())

    companion object {
        const val WINDOW = 64
        private const val HEAD = 24
    }
}
