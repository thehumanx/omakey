package dev.omakey.core.predict

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The keyboard's side of the user's own words: what swipe up and Never suggest do to a word, kept
 * consistent across the three places a word's standing lives.
 *
 * - the [AutocorrectIndex], which decides in memory, on every keystroke, what is a word;
 * - the stored dictionary behind [PredictionEngine] (the `words` table, what the user taught the
 *   keyboard), written in the background;
 * - [BlockedWords], the per-language lists of words never suggested and words taken out of the
 *   dictionary.
 *
 * Changing one without the others made a word come back, or stay trusted, until the next language
 * load. The keyboard used to write those pairs out at each call site.
 *
 * Settings → Learned words edits the stored dictionary and the lists directly and tells a running
 * keyboard to reload ([LearnedWordsSignal]); it has no index in memory to keep in step, so it does
 * not go through this.
 *
 * @param localeId the active language, read per call.
 */
class PersonalVocabulary(
    private val index: AutocorrectIndex,
    private val engine: PredictionEngine,
    private val localeId: () -> String,
    private val lists: () -> BlockedWords,
    private val block: (localeId: String, word: String) -> Unit,
    private val remove: (localeId: String, word: String) -> Unit,
    private val restore: (localeId: String, word: String) -> Unit,
    /** Where the stored dictionary is written. */
    private val scope: CoroutineScope,
) {
    init {
        // The active language's removed words, read per use: a swipe up or Settings changes them.
        index.removedWords = { lists().removedOf(localeId()) }
    }

    /** What a swipe up did to the word. */
    enum class Toggle {
        /** It was one the user had taught the keyboard: forgotten. */
        UNLEARNED,
        /** It had been taken out of the dictionary: back in. */
        RESTORED,
        /** Unknown: learned, so it is no longer corrected. */
        LEARNED,
        /** A dictionary word typed with capitals of its own ("iPhone"): that spelling is kept. */
        SAVED_SPELLING,
        /** One of the language's most common words: a swipe up on "the" is a slip, so nothing. */
        KEPT_COMMON,
        /** A dictionary word: taken out, so typing it is corrected like a typo ("amd"). */
        REMOVED,
    }

    /**
     * Swipe up on [word] ([spelling]: as it should be stored, see `SavedSpelling`). Each outcome
     * undoes the one a second swipe would reach: learned ↔ unlearned, removed ↔ restored.
     *
     * [putBack]: autocorrect had just replaced it and the user took it back. A rare dictionary word
     * can be corrected too, and a swipe up then means "keep this", never "remove it".
     */
    fun toggle(word: String, spelling: String, putBack: Boolean = false): Toggle {
        val locale = localeId()
        return when {
            index.isUserAdded(word) -> {
                forget(word)
                Toggle.UNLEARNED
            }
            lists().isRemoved(locale, word) -> {
                restore(locale, word)
                Toggle.RESTORED
            }
            putBack || !index.isKnown(word) -> {
                index.learn(word)
                scope.launch { engine.saveWord(spelling) }
                Toggle.LEARNED
            }
            spelling.any { it.isUpperCase() } -> {
                scope.launch { engine.saveWord(spelling) }
                Toggle.SAVED_SPELLING
            }
            index.isCommon(word) -> Toggle.KEPT_COMMON
            else -> {
                remove(locale, word)
                Toggle.REMOVED
            }
        }
    }

    /** Long-press → Never suggest. A word the keyboard learned from the user is forgotten too, so
     * autocorrect doesn't trust it either. Undone from Settings → Learned words. */
    fun neverSuggest(word: String) {
        block(localeId(), word)
        if (index.isUserAdded(word)) forget(word)
    }

    /** Forgets a learned word in memory and in the stored dictionary, always together. */
    private fun forget(word: String) {
        index.unlearn(word)
        scope.launch { engine.deleteWord(word) }
    }
}
