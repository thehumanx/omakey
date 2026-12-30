package dev.omakey.core.predict

import dev.omakey.core.input.AutoCapitalization
import dev.omakey.core.locale.LanguageProfile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Decides *what* the suggestion strip should contain. Deliberately does not know what a strip is.
 *
 * Split out of `KeyboardViewModel`, which mixed three separate concerns in one function: choosing
 * which of the three suggestion situations applies, computing the candidates for it, and writing
 * the result into UI state. Only the middle one is interesting, and it was the one that could not
 * be tested — the view model needs a `Context` for every preference dependency, while this needs
 * an [AutocorrectIndex] and a [PredictionEngine], both of which a plain JVM test can build.
 *
 * The view model keeps the parts that genuinely belong to it: cancelling the previous keystroke's
 * in-flight query, deciding which situation applies, tracking the active correction, and applying
 * the result.
 *
 * ## The three situations
 *
 * They are mutually exclusive and ordered, which is why they are three functions rather than one
 * with flags — the caller has already decided which one it is in, and passing the wrong context is
 * the mistake worth making impossible.
 */
class SuggestionComposer(
    private val autocorrectIndex: AutocorrectIndex,
    private val predictionEngine: PredictionEngine,
    /** How many words to offer. Settable: candidates on the keys cycle through more of them than
     * fit in the bar ([CandidatePlacement]). */
    var limit: Int = DEFAULT_LIMIT,
    /** The active language, read per call — for words it always capitalises ("i'm" → "I'm"),
     * which the model stores lowercase like every other word. */
    private val profile: () -> LanguageProfile = { LanguageProfile.English },
    /** The spelling the user saved for a word ("iPhone"), or null; see [WordCasing]. */
    private val spellingOf: (String) -> String? = { null },
    /** Words the user said never to suggest, in the active language (see [BlockedWords]). */
    private val isBlocked: (String) -> Boolean = { false },
    /** Where the expensive edit-distance scans run. A parameter so tests can run them on their
     * own scheduler; the keyboard always uses the default. */
    private val background: CoroutineDispatcher = Dispatchers.Default,
) {

    /** [words] as the strip should show them: saved spellings and always-capitalised words cased,
     * duplicates that casing creates ("i" and "I") dropped. Not skipped for languages without
     * always-capitalised words: a Russian user's "Москва" needs it too. */
    private fun cased(words: List<String>): List<String> {
        val language = profile()
        // The user's "Never suggest" list, and the language's never-produce words (vulgar forms
        // one letter from a clean one): neither is ever offered.
        val allowed = words.filterNot { isBlocked(it) || autocorrectIndex.neverProduces(it) }
        if (language.alwaysCapitalized.isEmpty() && allowed.none { spellingOf(it) != null }) return allowed
        return allowed.map { WordCasing.forSuggestion(it, language, spellingOf) }.distinctBy { language.casing.lower(it) }
    }

    /**
     * @property words what to show, best first.
     * @property fromCorrection whether `words[0]` fixes an existing word rather than predicting a
     *   new one. The strip quotes corrections; more importantly, accepting one *replaces* text
     *   while accepting a prediction *appends* it, so getting this wrong edits the wrong thing.
     */
    data class Suggestions(val words: List<String>, val fromCorrection: Boolean) {
        val isEmpty: Boolean get() = words.isEmpty()

        companion object {
            val None = Suggestions(emptyList(), fromCorrection = false)
        }
    }

    /**
     * A word is being typed right now: corrections and completions for [prefix], merged.
     *
     * Alternatives come first and predictions fill the rest, minus anything the alternatives
     * already offered — case-insensitively, since the two sources disagree about capitalisation and
     * the same word appearing twice in a six-slot strip is a wasted slot.
     *
     * The Damerau-Levenshtein scan runs on [Dispatchers.Default] because it is the expensive part
     * of a keystroke. That decision lives here, with the work, rather than at the call site.
     */
    suspend fun forWordInProgress(
        prefix: String,
        previousWord: String?,
        beforePreviousWord: String?,
        /** Where each letter of [prefix] was tapped, when known. */
        taps: dev.omakey.core.predict.spatial.TouchTrace.Taps? = null,
    ): Suggestions {
        val context = autocorrectIndex.contextOf(previousWord, beforePreviousWord)
        val predicted = predictionEngine.suggestNext(
            beforePreviousWord = beforePreviousWord,
            previousWord = previousWord,
            currentPrefix = prefix,
            limit = limit,
        )
        // One ranking for completions, the typed word and corrections (see rankInProgress).
        val (ranked, alternatives) = withContext(background) { autocorrectIndex.rankInProgress(prefix, predicted, limit, context, taps) }
        val contraction = autocorrectIndex.contractionFor(prefix)
        // Every word follows the typed capitals ("Teach" → "Teacher", "TEACH" → "TEACHER"); only
        // corrections did before, so completions came out lowercase under Shift or caps lock.
        val merged = cased(
            ranked.map { w -> if (w == contraction || ' ' in w) w else WordCasing.forTyped(prefix, w, profile(), spellingOf) },
        ).take(limit)
        // Nothing starts with what was typed and it isn't a word: probably a name or a word the
        // keyboard doesn't know ("bibek"). Keep it in the strip, last, so it can be picked and the
        // guesses don't look like the only options. Not while a prefix still completes to
        // something — "hel" would waste a slot on every keystroke.
        val keepTyped = predicted.isEmpty() && alternatives.isNotEmpty() && !autocorrectIndex.isKnown(prefix)
        val words = if (keepTyped) withTyped(merged, prefix) else merged
        return Suggestions(words, fromCorrection = alternatives.isNotEmpty())
    }

    /**
     * A word was just finished and could still be corrected in place.
     *
     * [beforePreviousWord] is the word before [word], and that is the whole subtlety: the word under
     * correction must not appear in its own context, or scoring is biased toward candidates that
     * plausibly follow themselves. Only one word of left context is available in this direction,
     * because nothing earlier is tracked.
     *
     * Returns [Suggestions.None] when there is nothing worth offering, which the caller should read
     * as "fall through to plain prediction" rather than "show an empty strip".
     */
    suspend fun forFinishedWord(word: String, beforePreviousWord: String?): Suggestions {
        val context = autocorrectIndex.contextOf(beforePreviousWord, null)
        val alternatives = withContext(background) { alternatives(word, context) }
        if (alternatives.isEmpty()) return Suggestions.None
        val words = if (autocorrectIndex.isKnown(word)) alternatives else withTyped(alternatives, word)
        return Suggestions(words, fromCorrection = true)
    }

    /**
     * A word autocorrect just replaced silently: [corrected] is on screen, [typed] is what the
     * user's fingers produced. Offers [corrected] first — it is what is applied — then the other
     * readings of [typed], and [typed] itself last, so the strip shows the word that was replaced
     * and a tap gets it back.
     *
     * Alternatives are of [typed], not [corrected]: the user's input is the evidence, and a
     * neighbour of the engine's guess is a guess about a guess. This is the Fleksy behaviour of
     * swiping through readings of what was typed after the keyboard has already picked one;
     * before it, the list was [forFinishedWord] of the correction, which never contained the
     * typed word, so no swipe could undo an autocorrect.
     */
    suspend fun forAutocorrectedWord(typed: String, corrected: String, beforePreviousWord: String?): Suggestions {
        val context = autocorrectIndex.contextOf(beforePreviousWord, null)
        val others = withContext(background) { alternatives(typed, context) }
            .filterNot { profile().casing.sameWord(it, corrected) || profile().casing.sameWord(it, typed) }
        val words = listOf(corrected) + others.take((limit - 2).coerceAtLeast(0)) + typed
        return Suggestions(words.take(limit.coerceAtLeast(2)), fromCorrection = true)
    }

    /** [words] with [typed] in the last slot (once), within [limit]. */
    private fun withTyped(words: List<String>, typed: String): List<String> =
        words.filterNot { profile().casing.sameWord(it, typed) }.take((limit - 1).coerceAtLeast(1)) + typed

    /** Nothing to correct: what word tends to come next. Never a correction, so accepting one of
     * these types a fresh word instead of replacing anything. */
    suspend fun nextWord(previousWord: String?, beforePreviousWord: String?): Suggestions {
        // Asked for a few more than shown: guesses with no letter or digit are dropped. A model
        // trained on chat text predicts ".." and "..." after "okay", and as the next *word* in the
        // bar they read as cut-off words, not punctuation (developer report, 2026-12-17).
        val predicted = predictionEngine.suggestNext(
            beforePreviousWord = beforePreviousWord,
            previousWord = previousWord,
            currentPrefix = "",
            limit = limit + NON_WORD_HEADROOM,
        ).filter { guess -> guess.any { it.isLetterOrDigit() } }.take(limit)
        return Suggestions(cased(predicted), fromCorrection = false)
    }

    /**
     * [AutocorrectIndex.alternatives] for [word], with the user's capitalisation restored.
     *
     * Two results are left exactly as the index produced them: a curated contraction ("I'm") is
     * already correctly cased, and a two-word split reads fine lowercase — neither wants
     * [matchCase]'s single-word rules applied on top.
     */
    fun alternatives(word: String, context: AutocorrectIndex.Context): List<String> {
        val contraction = autocorrectIndex.contractionFor(word)
        return cased(
            autocorrectIndex.alternatives(word, limit, context).map { alt ->
                when {
                    alt == contraction -> alt
                    alt.contains(' ') -> alt
                    else -> WordCasing.forTyped(word, alt, profile(), spellingOf)
                }
            },
        )
    }

    companion object {
        const val DEFAULT_LIMIT = 6

        /** Extra next-word guesses asked for, to make up for the ones without a letter. */
        private const val NON_WORD_HEADROOM = 3
    }
}
