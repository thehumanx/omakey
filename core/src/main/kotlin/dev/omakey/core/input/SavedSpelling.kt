package dev.omakey.core.input

import dev.omakey.core.locale.LanguageProfile

/**
 * What a swipe-up save stores: the word exactly as the user wrote it ("iPhone" stays "iPhone",
 * "Bibek" stays "Bibek"), with one exception — a dictionary word whose only capital is the one the
 * keyboard added by itself at the start of a sentence. Saving "Hello" there must not give "hello" a
 * capital forever.
 *
 * A word the keyboard doesn't know keeps its capital even there. Those are mostly names, and the
 * start of a sentence is exactly where a name is typed and saved most ("Bibek is here." → swipe
 * up): dropping the capital saved "bibek", which the developer reported as the bug it is. The
 * earlier rule dropped it for every word and accepted that cost; an unknown word typed in lower
 * case mid-sentence still saves lower case, so nothing is capitalised that the user didn't see.
 *
 * Judged by position, not by tracking Shift per keystroke (swipe typing and corrections make that
 * unreliable): the capital is dropped only when it is the word's only one, auto-capitalise is on,
 * the word sits where auto-capitalise would have put a capital, and the word is [known]. Inner
 * capitals ("iPhone", "McDonald") are always the user's.
 */
object SavedSpelling {

    fun of(
        word: String,
        textBeforeCursor: String,
        profile: LanguageProfile,
        mode: AutoCapitalization.FieldMode,
        autoCapitalizeEnabled: Boolean,
        /** Whether [word] is already a dictionary or learned word; see the class doc. */
        known: Boolean = true,
    ): String {
        if (!known) return word
        if (!autoCapitalizeEnabled || word.isEmpty() || !word.first().isUpperCase()) return word
        if (word.drop(1).any { it.isUpperCase() }) return word
        val at = textBeforeCursor.lastIndexOf(word)
        if (at < 0) return word
        if (!AutoCapitalization.shouldCapitalize(textBeforeCursor.substring(0, at), profile, mode)) return word
        return word.replaceFirstChar { profile.casing.lowerChar(it) }
    }
}
