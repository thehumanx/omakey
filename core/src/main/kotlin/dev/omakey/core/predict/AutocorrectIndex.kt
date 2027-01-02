package dev.omakey.core.predict

import dev.omakey.core.locale.LanguageProfile
import dev.omakey.core.locale.toLookupForm
import dev.omakey.core.predict.lm.LanguageModel
import dev.omakey.core.predict.spatial.ChannelModel
import dev.omakey.core.predict.spatial.KeyboardGeometry
import dev.omakey.core.predict.spatial.TouchTrace
import kotlin.math.abs

/**
 * Typo correction, checked on every word-boundary keystroke (space/punctuation/enter).
 *
 * Candidates are ranked by a **single noisy-channel score**, the model mainstream keyboards use:
 *
 * ```
 * score(candidate) = -channelCost(typed | candidate) + λ · logP(candidate | context)
 * ```
 *
 * The first term (see [ChannelModel]) prices *how the letters differ*, aware of where the keys sit,
 * so a slip onto a neighbouring key is cheap and a jump across the keyboard is not. The second
 * prices *how likely the word is here*, using the same trigram backoff the prediction engine uses,
 * so context participates in correction rather than being applied as an afterthought.
 *
 * This replaced a lexicographic `(edit distance, then raw frequency)` comparison, under which a
 * distance-1 match to a marginal word always beat a distance-2 match to an overwhelmingly likely
 * one, and under which every substitution cost the same regardless of which keys were involved.
 * That ordering was the main reason the engine, when it acted at all, changed a misspelling into
 * the *wrong* word more often than the right one.
 *
 * Holds no dictionary of its own: the word set and its probabilities come straight from the
 * memory-mapped [LanguageModel]. Membership is a binary search over the blob, "words near this one"
 * is a contiguous id range, and probability is a `getShort`.
 */
class AutocorrectIndex(
    /** Tuned costs and the default (QWERTY, no equivalent letters) keyboard; [load] derives the
     * per-language [channel] from it. */
    private val baseChannel: ChannelModel = ChannelModel(),
    /** Rank in the frequency ordering a word must reach to be a correction target. Constructor
     * parameters so the tuning sweep can search over them; see the companion for the defaults and
     * why these are ranks rather than percentiles. */
    private val correctionRank: Int = CORRECTION_RANK,
    private val strictRank: Int = STRICT_RANK,
    private val maxEdits: Int = MAX_EDITS,
    private val maxBrowsableEdits: Int = MAX_BROWSABLE_EDITS,
    private val thirdEditMinLength: Int = THIRD_EDIT_MIN_LENGTH,
    private val browsableScoreMargin: Float = BROWSABLE_SCORE_MARGIN,
    /** log10 of how much likelier a contraction must be than a real bare word for [correct] to
     * apply it silently. See [contractionOnSpace]. */
    private val contractionRatio: Float = CONTRACTION_RATIO,
    /** The score the best candidate must reach for [correct] to apply it silently; see
     * [CONFIDENCE_THRESHOLD]. */
    confidenceThreshold: Float = CONFIDENCE_THRESHOLD,
    /** How far the best candidate must lead the next one for [correct] to apply it; see
     * [AMBIGUITY_MARGIN]. */
    ambiguityMargin: Float = AMBIGUITY_MARGIN,
    /** A best candidate scoring at least this needs only [strongMargin] over the next; see
     * [STRONG_SCORE]. */
    strongScore: Float = STRONG_SCORE,
    strongMargin: Float = STRONG_MARGIN,
) {
    /** When [correct] changes a word unasked, and how far from the letters typed it looks. */
    internal data class Gates(
        /** See [CONFIDENCE_THRESHOLD]. */
        val confidence: Float,
        /** See [AMBIGUITY_MARGIN]. */
        val margin: Float,
        /** See [STRONG_SCORE]. */
        val strongScore: Float,
        val strongMargin: Float,
        /** Words at least this long may be three, and four, edits away. */
        val thirdEditFrom: Int = Int.MAX_VALUE,
        val fourthEditFrom: Int = Int.MAX_VALUE,
        /** Share of [LanguageProfile.rareWordLead] a rare dictionary word must lose by. */
        val rareLeadShare: Float = 1f,
    ) {
        /** How far the best candidate, scoring [score], must lead the next. */
        fun leadFor(score: Float) = if (score >= strongScore) strongMargin else margin

        fun editBound(length: Int, usual: Int) = when {
            length >= fourthEditFrom -> 4
            length >= thirdEditFrom -> 3
            else -> usual
        }
    }

    private val usualGates = Gates(confidenceThreshold, ambiguityMargin, strongScore, strongMargin)

    /** Whether "Stronger autocorrect" is on ([STRONGER]); read on each use, like [removedWords]. */
    @Volatile var stronger: () -> Boolean = { false }

    private val gates: Gates get() = if (stronger()) STRONGER else usualGates

    @Volatile private var model: LanguageModel? = null
    @Volatile private var personal: PersonalLanguageModel = PersonalLanguageModel()
    @Volatile private var profile: LanguageProfile = LanguageProfile.English
    @Volatile private var correctionFloor: Float = Float.NEGATIVE_INFINITY
    @Volatile private var commonFloor: Float = Float.POSITIVE_INFINITY

    /**
     * Dictionary words the user removed (lookup forms), read on each use so a change in Settings
     * applies at once. Removed, a word is not known — so typing it is corrected like a typo — and
     * is never a correction. See [BlockedWords].
     */
    @Volatile var removedWords: () -> Set<String> = { emptySet() }
    @Volatile private var strictFloor: Float = Float.NEGATIVE_INFINITY
    @Volatile private var strongerRareFloor: Float = Float.NEGATIVE_INFINITY

    /** Which letter each digit is the long-press of on the keyboard in use; see [DigitSlips]. Set
     * by the keyboard when the layout changes. */
    @Volatile var digitLetters: Map<Char, Char> = DigitSlips.QWERTY

    /**
     * The letters a word can start with, and which of them sit next to each other on the keyboard —
     * what [forEachCandidate]'s first-letter routes iterate over.
     *
     * Built at [load] from the model's own alphabet, keeping only characters the language counts as
     * word characters, so English gets exactly `a`–`z` (its alphabet also holds the apostrophe) in
     * the same order the old hardcoded 26-letter table used, and another language gets its own.
     * Adjacency comes from the channel's [KeyboardGeometry] rather than being written out by hand,
     * so it stays true to whichever layout that geometry was derived from.
     */
    private class FirstLetters(
        val letters: CharArray,
        /** Single-character prefixes, held rather than built per lookup — [forEachCandidate] runs
         * on the typing hot path and asks for several of these per keystroke. */
        val prefixes: Array<String>,
        /** For each letter, the indices of letters whose keys physically touch it, ascending. */
        val neighbours: Array<IntArray>,
        /** For each letter, the indices of its equivalent letters (u → ú, ü), from the language's
         * [LanguageProfile.equivalentLetters]. Needed as first-letter routes of their own: an
         * accented letter is a long-press option, not a key, so it neighbours nothing — and without
         * this "ultimos" could never reach "últimos". Empty for English. */
        val equivalents: Array<IntArray> = Array(letters.size) { IntArray(0) },
        /** How a typed capital finds its letter (Turkish "I" is ı's). */
        val casing: dev.omakey.core.locale.Casing = dev.omakey.core.locale.Casing.ROOT,
    ) {
        fun indexOf(character: Char): Int = letters.binarySearch(casing.lowerChar(character)).let { if (it >= 0) it else -1 }

        companion object {
            val EMPTY = FirstLetters(CharArray(0), emptyArray(), emptyArray())
        }
    }

    @Volatile private var firstLetters: FirstLetters = FirstLetters.EMPTY

    /** [baseChannel] for the loaded language's keyboard and equivalent letters. */
    @Volatile private var channel: ChannelModel = baseChannel

    /** Reused across the thousands of distance computations one correction performs, instead of
     * allocating a matrix per candidate. Thread-local because corrections run on whatever
     * `Dispatchers.Default` thread the refresh coroutine landed on. */
    private val editScratch = ThreadLocal.withInitial { Array(MAX_LENGTH + 2) { IntArray(MAX_LENGTH + 2) } }
    private val costScratch = ThreadLocal.withInitial { Array(MAX_LENGTH + 2) { FloatArray(MAX_LENGTH + 2) } }

    /** The word being corrected, as a `CharArray`, for the two DP loops. Indexing a `String` there
     * costs a compact-strings encoding check per cell, and on HotSpot the JIT can only drop that
     * check while no non-Latin-1 string has ever been read — one "⇧" or "😊" key label anywhere in
     * the process and `correct()` got 25% slower (measured, AGENTS.md §66 Phase 2). Every
     * Devanagari or accented word is such a string, so the check has to go rather than be avoided. */
    private val charScratch = ThreadLocal.withInitial { CharArray(MAX_LENGTH + 2) }

    /** The candidate word, decoded once per DP rather than read cell by cell through
     * [LanguageModel.charAt] — see [LanguageModel.copyWord]. */
    private val candidateScratch = ThreadLocal.withInitial { CharArray(MAX_LENGTH + 2) }

    /** [text]'s characters in the thread's scratch buffer; valid up to `text.length`. */
    private fun charsOf(text: String): CharArray {
        val chars = charScratch.get()!!
        text.toCharArray(chars, 0, 0, minOf(text.length, chars.size))
        return chars
    }

    /** Left context for scoring, as word ids. Two words, because the language model's trigram tier
     * is where most of its discriminating power is. */
    data class Context(val previousId: Int = LanguageModel.NO_WORD, val beforePreviousId: Int = LanguageModel.NO_WORD) {
        companion object { val NONE = Context() }
    }

    /** Context for the word after [clitic]: the clitic is its previous word, and what came
     * before the clitic moves back one place. */
    private fun cliticContext(clitic: String, context: Context): Context {
        val languageModel = model ?: return context
        return Context(previousId = languageModel.indexOf(clitic.toLookupForm(profile.casing)), beforePreviousId = context.previousId)
    }

    fun contextOf(previousWord: String?, beforePreviousWord: String?): Context {
        val languageModel = model ?: return Context.NONE
        // "кафе-бар", a compound the model doesn't have: what follows it follows "бар".
        if (previousWord != null && HYPHEN in previousWord && !isKnown(previousWord)) {
            return contextOf(previousWord.substringAfterLast(HYPHEN), null)
        }
        // "l'homme" as the previous word is two tokens to the model: "homme", preceded by "l'".
        profile.splitClitic(previousWord.orEmpty())?.let { (clitic, rest) -> return contextOf(rest, clitic) }
        return Context(
            previousId = previousWord?.toLookupForm(profile.casing)?.let { languageModel.indexOf(it) } ?: LanguageModel.NO_WORD,
            beforePreviousId = beforePreviousWord?.toLookupForm(profile.casing)?.let { languageModel.indexOf(it) } ?: LanguageModel.NO_WORD,
        )
    }

    fun load(
        languageModel: LanguageModel,
        personalModel: PersonalLanguageModel,
        languageProfile: LanguageProfile = LanguageProfile.English,
        geometry: KeyboardGeometry = baseChannel.geometry,
    ) {
        // Withdrawn first and published last: every public entry point returns early while
        // [model] is null, so a correction running on another thread during a language switch
        // sees either the old language or the new one, never the new model with the old tables.
        // Also fixes the first load, which used to publish the model before the floors below were
        // computed and so briefly let any candidate through.
        model = null
        profile = languageProfile
        personal = personalModel
        val plainLanguage = languageProfile.equivalentLetters.isEmpty() &&
            languageProfile.confusableLetters.isEmpty() && languageProfile.omittableLetters.isEmpty()
        channel = if (plainLanguage && geometry === baseChannel.geometry) {
            baseChannel
        } else {
            baseChannel.forLanguage(
                geometry,
                languageProfile.equivalentLetters,
                languageProfile.confusableLetters,
                languageProfile.omittableLetters.joinToString(""),
                languageProfile.confusableCost,
            )
        }
        val letters = CharArray(languageModel.alphabetSize) { languageModel.alphabetChar(it) }
            .filter { it.isLetter() && languageProfile.isWordChar(it) }
            .toCharArray()
        firstLetters = FirstLetters(
            casing = languageProfile.casing,
            letters = letters,
            prefixes = Array(letters.size) { letters[it].toString() },
            neighbours = Array(letters.size) { index ->
                letters.indices.filter { it != index && channel.geometry.areAdjacent(letters[index], letters[it]) }.toIntArray()
            },
            equivalents = Array(letters.size) { index ->
                val group = languageProfile.equivalentLetters.firstOrNull { letters[index] in it }.orEmpty()
                letters.indices.filter { it != index && letters[it] in group }.toIntArray()
            },
        )

        // Only correct *into* reasonably common words — otherwise a typed non-word that happens to
        // sit close to an obscure entry gets "corrected" into something the user has never heard
        // of, which is worse than not correcting at all. Two tiers: a looser floor for
        // close/high-confidence matches (distance 1, word splits) and a stricter one for the
        // inherently less certain distance-2 fallback.
        //
        // Expressed as an absolute rank rather than a percentile of the vocabulary, deliberately.
        // A percentile silently loosens as the vocabulary grows — a move from a 60k to a 150k word
        // model would take "top 20%" from the 12,000th most common word to the 30,000th, admitting
        // a long tail of rare words as correction targets without anyone changing a threshold.
        val sorted = FloatArray(languageModel.vocabularySize) { languageModel.unigramLogProbability(it) }
        sorted.sort() // ascending, so rank N from the top is at size - 1 - N
        fun floorAtRank(rank: Int): Float =
            sorted.getOrElse(sorted.size - 1 - rank) { sorted.firstOrNull() ?: Float.NEGATIVE_INFINITY }
        correctionFloor = floorAtRank(correctionRank)
        strictFloor = floorAtRank(strictRank)
        commonFloor = floorAtRank(COMMON_RANK)
        strongerRareFloor = floorAtRank(STRONGER_RARE_RANK)
        hasHyphenatedWords = (0 until languageModel.alphabetSize).any { languageModel.alphabetChar(it) == HYPHEN }
        model = languageModel
    }

    /** Marks a word as known (e.g. explicitly saved via swipe-up) so it's never "corrected" away
     * in the future, even if it's a name/slang/word absent from the bundled vocabulary. */
    fun learn(word: String) {
        profile.splitClitic(word)?.let { return learn(it.second) }
        val lower = word.toLookupForm(profile.casing)
        // A rare dictionary word can be corrected ([correctRareWord]), so teaching it means something.
        if (lower.isEmpty() || (isKnown(lower) && !isRare(lower))) return
        personal.record(lower, explicit = true)
    }

    /** Reverses [learn] — removes [word] so it goes back to being correctable, e.g. swiping up a
     * second time on an already-learned word. Only ever touches words the user added: a bundled
     * vocabulary word can never be unlearned this way, so "unlearn" can't silently turn autocorrect
     * against an ordinary word like "cat". */
    fun unlearn(word: String) {
        profile.splitClitic(word)?.let { return unlearn(it.second) }
        val lower = word.toLookupForm(profile.casing)
        if (!isUserAdded(lower)) return
        personal.forget(lower)
    }

    /**
     * Whether [word] (or either word of a split) is on the language's never-produce list: a
     * vulgar form one letter from a clean word. Never offered or applied; and typed, it counts as
     * not a word for correction, so accent-free "sikildim" still becomes "sıkıldım". Undoing that
     * correction keeps what was typed, as for any word.
     */
    fun neverProduces(word: String): Boolean {
        val guarded = profile.neverProduce
        if (guarded.isEmpty()) return false
        val lower = word.toLookupForm(profile.casing)
        return lower in guarded || (' ' in lower && lower.split(' ').any { it in guarded })
    }

    /** The middle of [key] on the letter layout in use, in the units taps are given in. */
    fun keyCenter(key: Char): Pair<Float, Float>? = channel.geometry.centerOf(key)

    /** The words never offered unasked in the language in use; set with the language. */
    @Volatile
    var explicitWords: ExplicitWords = ExplicitWords.of("en_US")

    /** Whether [word] may be offered for, or replace, [typed]: not a guarded word, nor an explicit
     * one unless that is what was typed or the user's own. */
    private fun mayOffer(word: String, typed: String): Boolean {
        if (neverProduces(word)) return false
        val lower = word.toLookupForm(profile.casing)
        if (!explicitWords.isNeverGuessed(lower)) return true
        val typedLower = typed.toLookupForm(profile.casing)
        if (lower == typedLower || personal.isTrusted(lower)) return true
        if (explicitWords.isHidden(lower)) return false
        // Swearing: finished or fixed for someone typing it, never instead of a real word.
        return lower.startsWith(typedLower) || explicitWords.isNeverGuessed(typedLower) || !isKnown(typedLower)
    }

    /** [isKnown], except a never-produce word, which correction treats as a typo. */
    /** Known, and not guarded — unless the user made it theirs: someone who means a guarded word
     * would otherwise have it corrected away every time they type it (review, 2026-12-21). */
    private fun isKnownForCorrection(lower: String): Boolean =
        personal.isTrusted(lower) || (isKnown(lower) && !neverProduces(lower))

    /** Whether [word] is a real/known word — bundled vocabulary or the user's own. */
    fun isKnown(word: String): Boolean {
        profile.splitClitic(word)?.let { return isKnown(it.second) }
        val lower = word.toLookupForm(profile.casing)
        if (lower in removedWords()) return false
        // isTrusted, not contains: a word picked up from casual typing must not gain immunity from
        // correction just by having been typed once. See PersonalLanguageModel's class doc.
        if (personal.isTrusted(lower)) return true
        val languageModel = model ?: return false
        return languageModel.indexOf(lower) != LanguageModel.NO_WORD
    }

    /** Whether [word] is one of the language's [COMMON_RANK] most common words: too central to
     * take out of the dictionary with a swipe that may have been a slip. */
    fun isCommon(word: String): Boolean {
        val languageModel = model ?: return false
        val id = languageModel.indexOf((profile.splitClitic(word)?.second ?: word).toLookupForm(profile.casing))
        return id != LanguageModel.NO_WORD && languageModel.unigramLogProbability(id) >= commonFloor
    }

    /**
     * Whether [word] is known only because the user taught it — saved with a swipe up, or typed
     * often enough to be learned — rather than from the bundled vocabulary. Exactly what decides
     * whether a swipe up can [unlearn] it.
     *
     * Real bug, reported by a user ("sometimes swiping up works and sometimes it doesn't"): this
     * used to mean *explicitly saved* only. A word learned by typing it three times was trusted by
     * autocorrect and listed under Settings → Learned words, yet swiping up on it did nothing at
     * all — neither learned (it was already known) nor unlearned (it wasn't "saved").
     */
    fun isUserAdded(word: String): Boolean {
        val lower = (profile.splitClitic(word)?.second ?: word).toLookupForm(profile.casing)
        if (personal.isExplicit(lower)) return true
        if (!personal.isTrusted(lower)) return false
        val languageModel = model ?: return false
        return languageModel.indexOf(lower) == LanguageModel.NO_WORD
    }

    /**
     * Curated apostrophe-insertion fixes ("im" -> "I'm", "weve" -> "we've").
     *
     * The bundled vocabulary contains apostrophe forms as first-class words, so general edit
     * distance can reach "don't" from "dont" on its own. This map survives for the cases distance
     * alone gets wrong: the apostrophe-less spelling is usually *also* a real word ("were"/"we're",
     * "well"/"we'll", "its"/"it's", "id"/"I'd"), so [correct] will not touch it, and several are
     * genuinely ambiguous — offering the expansion for the user to accept is right, silently
     * applying it is not.
     *
     * Tries an exact match first, then a fuzzy one-edit match against keys of at least
     * [MIN_FUZZY_CONTRACTION_LENGTH] characters — so "shoudve" still resolves to "should've". Short
     * keys ("im", "id", "ive") are exact-only: fuzzy-matching a 2-3 letter string collides with
     * unrelated short words far too readily.
     */
    fun contractionFor(typed: String): String? {
        val lower = typed.toLookupForm(profile.casing)
        profile.contractions[lower]?.let { return it }
        var best: String? = null
        var bestDistance = 2
        for ((key, expansion) in profile.contractions) {
            if (key.length < MIN_FUZZY_CONTRACTION_LENGTH) continue
            val distance = editDistance(lower, key, 1) ?: continue
            if (distance < bestDistance) {
                bestDistance = distance
                best = expansion
            }
        }
        return best
    }

    /**
     * Every plausible alternative for [word] worth offering on the suggestion strip — deliberately
     * broader than [correct]: applies whether or not [word] is itself valid, because "valid
     * dictionary word" and "what the user actually meant" are different questions. Typing "well"
     * perfectly correctly doesn't mean "we'll" wasn't the intent; only the user can tell, so both
     * get offered rather than the keyboard silently deciding (which is exactly why this is a
     * browsable list, not an auto-apply).
     *
     * Ordered by the same noisy-channel score [correct] uses, so the strip agrees with the
     * auto-apply decision instead of ranking by a different rule. The curated contraction leads
     * when there is one; a word split is offered alongside single-word candidates.
     * Deduplicated case-insensitively, capped at [limit].
     */
    fun alternatives(
        word: String,
        limit: Int,
        context: Context = Context.NONE,
        taps: TouchTrace.Taps? = null,
    ): List<String> {
        // One spare per guarded word dropped would be exact; a few spare is enough in practice.
        return alternativesOf(word, limit + NEVER_PRODUCE_SPARE, context, taps).filter { mayOffer(it, word) }.take(limit)
    }

    private fun alternativesOf(
        word: String,
        limit: Int,
        context: Context,
        taps: TouchTrace.Taps?,
    ): List<String> {
        val languageModel = model ?: return emptyList()
        profile.splitClitic(word)?.let { (clitic, rest) ->
            // Taps are dropped: they index the whole typed word, not the part after the clitic.
            return alternativesOf(rest, limit, cliticContext(clitic, context), null).map { clitic + it }
        }
        val lower = word.toLookupForm(profile.casing)
        if (limit <= 0 || lower.isEmpty()) return emptyList()
        digitSlipForms(lower).takeIf { it.isNotEmpty() }?.let { forms ->
            // The readings that are words first ("h3llo" → "hello"), then the keyboard reading's
            // own fixes.
            val readings = LinkedHashSet<String>()
            forms.filterTo(readings, ::isKnown)
            readings += alternativesOf(forms.first(), limit, context, null)
            return readings.take(limit)
        }
        if (!profile.isWordOrHyphenated(lower)) return emptyList()

        val results = LinkedHashSet<String>()
        // Checked before the length gate below — several contraction keys ("im", "id") are shorter
        // than MIN_LENGTH and would otherwise never reach contractionFor() at all.
        contractionFor(lower)?.let { results += it }
        if (!isKnown(lower)) profile.respellings[lower]?.let { results += it }
        if (lower.length < MIN_LENGTH) {
            // Too short to correct on its own, but not to offer: an accent put back ("ze" → "że",
            // #29), and, for letters that aren't a word ("wt"), one-letter fixes ("we", "wet").
            // Only offered (in the strip and to swipe through); [correct] never applies them. A
            // short word that is a word keeps its next-word guesses.
            for (candidate in accentForms(lower, context, taps) + shortTypoFixes(lower, context, taps)) {
                if (results.size >= limit) break
                if (results.none { profile.casing.sameWord(it, candidate.text) }) results += candidate.text
            }
            return results.take(limit).toList()
        }
        if (lower.length > MAX_LENGTH) return results.take(limit).toList()

        val scored = ArrayList<Scored>(SCORED_CAPACITY)
        val editBound = if (lower.length >= thirdEditMinLength) maxBrowsableEdits else minOf(maxEdits, maxBrowsableEdits)
        collectCandidates(lower, correctionFloor, context, editBound, taps, scored)
        if (!isKnownForCorrection(lower) && HYPHEN !in lower) {
            correctSplitCandidate(lower, context, allowSlip = scored.isEmpty())?.let { scored += it }
        }
        scored.sortByDescending { it.score }
        // Only candidates in the same league as the best one. Without this, a strip with one good
        // reading filled its other slots with whatever common word happened to be reachable —
        // "bibek" offered "bike", "video" and "nine", three guesses with nothing in common.
        val cutoff = (scored.firstOrNull()?.score ?: 0f) - browsableScoreMargin
        for (candidate in scored) {
            if (results.size >= limit) break
            if (candidate.score < cutoff) break
            if (results.none { profile.casing.sameWord(it, candidate.text) }) results += candidate.text
        }
        return results.take(limit).toList()
    }

    /**
     * The strip for a word still being typed: [completions] (words starting with [typed], best
     * first, from the prediction engine), the typed word itself, and corrections of it — ranked
     * together on the correction scale, `-cost + λ·logP(word | context)`.
     *
     * They used to be two lists with corrections always first, so a correctly typed "teach" showed
     * reach, each, tech, tracy, yeah, track and never "teach" or "teacher" (report, 2026-12-04):
     * the typed word was skipped as "distance 0", and completions had no score at all. Now:
     *  - the typed word, when it is a word, costs nothing — it is exactly what was typed;
     *  - a completion costs [COMPLETION_BASE_COST] plus [COMPLETION_COST_PER_LETTER] for each
     *    letter not typed yet: a guess about letters to come, cheaper than an edit to letters
     *    that were typed;
     *  - a correction costs what [alternatives] charges.
     * Corrections must be within [browsableScoreMargin] of the best candidate, so lookalikes no
     * longer fill the strip when the word was typed right. Completions stay regardless: they agree
     * with every letter typed.
     *
     * Words this can't score on the model (an elided "l'h…", a digit slip, a two-word split, a
     * contraction) keep the order [alternatives] gave them, placed by the reading before them.
     */
    /** [words], best first; [corrections] is what [alternatives] gave for the typed word, which
     * the caller needs too (it decides whether the strip fixes or completes) — computed once. */
    data class InProgress(val words: List<String>, val corrections: List<String>)

    fun rankInProgress(
        typed: String,
        completions: List<String>,
        limit: Int,
        context: Context = Context.NONE,
        taps: TouchTrace.Taps? = null,
    ): InProgress {
        val corrections = alternatives(typed, limit, context, taps)
        val ranked = rank(typed, corrections, completions.filter { mayOffer(it, typed) }, limit, context, taps)
        return InProgress(ranked.filter { mayOffer(it, typed) }, corrections)
    }

    private fun rank(
        typed: String,
        corrections: List<String>,
        completions: List<String>,
        limit: Int,
        context: Context,
        taps: TouchTrace.Taps?,
    ): List<String> {
        val languageModel = model
        val lower = typed.toLookupForm(profile.casing)
        if (languageModel == null || profile.splitClitic(typed) != null || digitSlipForms(lower).isNotEmpty()) {
            return (corrections + completions.filterNot { c -> corrections.any { profile.casing.sameWord(it, c) } }).take(limit)
        }
        fun language(id: Int) = channel.languageModelWeight *
            personal.adjustById(id, languageModel.logProbability(id, context.previousId, context.beforePreviousId))

        val scores = LinkedHashMap<String, Float>()
        val fromCorrection = HashSet<String>()
        fun offer(word: String, score: Float, isCorrection: Boolean) {
            val key = profile.casing.lower(word)
            if ((scores[key] ?: Float.NEGATIVE_INFINITY) < score) scores[key] = score
            if (isCorrection) fromCorrection += key else fromCorrection -= key
        }
        val typedId = languageModel.indexOf(lower)
        if (typedId != LanguageModel.NO_WORD && !languageModel.isFragment(typedId) && lower !in removedWords()) {
            offer(lower, language(typedId), isCorrection = false)
        }
        for ((rank, word) in completions.withIndex()) {
            val id = languageModel.indexOf(word.toLookupForm(profile.casing))
            if (id == LanguageModel.NO_WORD) {
                // Not in the bundled vocabulary: a word the user taught the keyboard, which the
                // engine already puts first on purpose. Kept there, in its order.
                offer(word, Float.MAX_VALUE / 2 - rank, isCorrection = false)
                continue
            }
            val untyped = (word.length - lower.length).coerceAtLeast(0)
            val cost = if (untyped == 0) 0f else COMPLETION_BASE_COST + COMPLETION_COST_PER_LETTER * untyped
            offer(word, -cost + language(id), isCorrection = false)
        }
        var previous = Float.POSITIVE_INFINITY
        for (word in corrections) {
            val id = if (' ' in word) LanguageModel.NO_WORD else languageModel.indexOf(word.toLookupForm(profile.casing))
            val score = if (id == LanguageModel.NO_WORD || word == contractionFor(lower)) {
                // Unscorable here: keep it where alternatives() put it, just after what preceded it.
                if (previous.isInfinite()) Float.MAX_VALUE else previous - 0.001f
            } else {
                -channelCost(languageModel, lower, id, taps) + language(id)
            }
            if (profile.casing.lower(word) !in scores || profile.casing.lower(word) in fromCorrection) offer(word, score, isCorrection = true)
            previous = score
        }
        val ranked = scores.entries.sortedByDescending { it.value }
        val best = ranked.firstOrNull()?.value ?: return emptyList()
        val original = (corrections + completions).associateBy { profile.casing.lower(it) }
        return ranked
            .filter { (word, score) -> word !in fromCorrection || score >= best - browsableScoreMargin }
            .map { (word, _) -> original[word] ?: word }
            .take(limit)
    }

    /**
     * A corrected (lowercase) word if [typed] is confidently a typo of a much more likely word, or
     * null to leave it alone — already known, too short, contains non-letters, or nothing scores
     * well enough.
     *
     * Can also return two words separated by a single space (e.g. `"this is"`) when [typed] looks
     * like two real words typed without the space — see [correctSplitCandidate]. Callers committing
     * the result must handle the two-word shape rather than assuming one token.
     *
     * Ranking decides *which* candidate; two gates decide *whether* to act at all, because a word
     * missing from the vocabulary is far more often a name, a brand or slang than a typo nobody
     * caught ("bibek", "omw", "refinancing"). Before them the best-scoring candidate was applied
     * whatever it was, and 82% of such words were rewritten ("bibek" → "bike", "rohan" → "than",
     * "refinancing" → "financing"): the reports of autocorrect "changing words to different
     * words". The gates are the keep-it-as-typed reading competing on the same scale:
     *  - [Gates.confidence]: the best candidate must explain the letters well enough for how
     *    rare it is. A one-key slip into almost any word passes; two dropped letters only into a
     *    very common word.
     *  - [Gates.margin]: it must clearly beat the next reading. Two near-equal guesses mean the
     *    keyboard does not know, and the strip — which still offers both — is the place to ask.
     */
    fun correct(typed: String, context: Context = Context.NONE, taps: TouchTrace.Taps? = null): String? {
        model ?: return null
        profile.splitClitic(typed)?.let { (clitic, rest) ->
            return correct(rest, cliticContext(clitic, context), null)?.let { clitic + it }
        }
        val lower = typed.toLookupForm(profile.casing)
        if (lower in profile.keepAsTyped) return null
        digitSlipForms(lower).takeIf { it.isNotEmpty() }?.let { return correctDigitSlip(it, context) }
        // Before the length gate: "im" and "id" are shorter than MIN_LENGTH. A two-letter word in
        // capitals ("IM", "ID") is an abbreviation, not a shouted "I'm".
        if (!isAbbreviation(typed)) contractionOnSpace(lower)?.let { return it }
        // Also before it: a lone letter that is no word, off the key of one that is ("o" → "i").
        // Lowercase only — "O" typed with shift is meant ("type O"). User report, 2026-12-17.
        if (typed == lower && !personal.isTrusted(lower)) profile.strayLetters[lower]?.let { return it }
        if (lower.length == SHORT_FIX_LENGTH && !isAbbreviation(typed)) {
            return correctShortNonWord(lower, context, taps) ?: correctShortRareWord(typed, lower, context, taps)
        }
        // A short word's accented forms are offered in the strip ([alternatives]), never applied:
        // measured 2026-12-17, applying them to short non-words gained little (Portuguese "ja" →
        // "já") and made 0.2–0.5 % more mistyped words into wrong ones (Spanish, French).
        if (lower.length < MIN_LENGTH || lower.length > MAX_LENGTH) return null
        if (HYPHEN in lower) return correctHyphenated(typed, lower, context, taps)
        if (!profile.isWord(lower)) return null
        // Never "correct" an already-real word, unless it is so rare that a slip is likelier.
        if (isKnownForCorrection(lower)) return correctRareWord(typed, lower, context, taps)
        // Another variety's spelling ("color" in English (UK)): the same word, so certain.
        profile.respellings[lower]?.let { return it }

        val scored = rankedCorrections(lower, context, taps)
        if (scored.isEmpty()) return null
        val best = scored[0]
        if (dropsOneLetterWord(lower, best.text)) return null
        if (best.score < gates.confidence) return null
        val runnerUp = scored.getOrNull(1)
        val margin = gates.leadFor(best.score)
        if (runnerUp != null && best.score - runnerUp.score < margin && !isAccentRestoration(lower, best.text) &&
            !isHyphenRestoration(lower, best.text)
        ) {
            return null
        }
        return best.text
    }

    /** Whether [candidate] is [typed] with only its hyphen put back ("ктото" → "кто-то"), and perhaps
     * accents. Every letter typed is there, so like [isAccentRestoration] it is a spelling, not a
     * guess between words: "всетаки" is not in doubt because "всё-таки" and "все-таки" both fit. */
    private fun isHyphenRestoration(typed: String, candidate: String): Boolean {
        if (HYPHEN !in candidate) return false
        val joined = candidate.filter { it != HYPHEN }
        return joined == typed || isAccentRestoration(typed, joined)
    }

    /**
     * [correct] for a word typed with a hyphen. One that is a word stays, however rare: nobody types
     * a hyphen by a slip. So does one made of words ("кафе-бар", "мама-то"), since anyone may join two,
     * unless the language lists it as a misspelling ("по-этому"). Otherwise the whole is fixed when
     * that gives another hyphenated word ("кто-нибуть"), and failing that each part on its own, as
     * words on either side of a hyphen always were.
     */
    private fun correctHyphenated(typed: String, lower: String, context: Context, taps: TouchTrace.Taps?): String? {
        if (!profile.isWordOrHyphenated(lower) || isKnownForCorrection(lower)) return null
        profile.respellings[lower]?.let { return it }
        // Only an accent missing ("la-bas", "peut-etre") is settled before the parts are asked:
        // "la" and "bas" are words too.
        val scored = rankedCorrections(lower, context, taps).filter { HYPHEN in it.text }
        val best = scored.firstOrNull()
        if (best != null && isAccentRestoration(lower, best.text)) return best.text
        val parts = typed.split(HYPHEN)
        if (parts.all(::isKnown)) return null
        if (best != null && best.score >= gates.confidence) {
            val margin = gates.leadFor(best.score)
            if (scored.size < 2 || best.score - scored[1].score >= margin) return best.text
        }
        val fixed = parts.map { part -> correct(part)?.takeIf { ' ' !in it && HYPHEN !in it } ?: part }
        return fixed.joinToString(HYPHEN.toString()).takeIf { fixed != parts }
    }

    /** Whether words of the language start with [head] and a hyphen ("кто" → "кто-то"), also when
     * [head] lacks an accent ("la" → "là-bas"). Where the model has no such words, only the user's
     * own count. */
    fun startsHyphenated(head: String): Boolean {
        val languageModel = model ?: return false
        if (head.isEmpty()) return false
        val lower = (profile.splitClitic(head)?.second ?: head).toLookupForm(profile.casing)
        if (personal.matching(lower + HYPHEN, limit = 1).isNotEmpty()) return true
        if (!hasHyphenatedWords) return false
        fun starts(text: String) = !languageModel.prefixRange(text + HYPHEN).isEmpty() ||
            profile.respellings.keys.any { it.startsWith(text + HYPHEN) }
        if (starts(lower)) return true
        for (i in lower.indices) {
            val group = profile.equivalentLetters.firstOrNull { lower[i] in it } ?: continue
            if (group.any { it != lower[i] && starts(lower.replaceRange(i, i + 1, it.toString())) }) return true
        }
        return false
    }

    /** Whether the language in use has words with a hyphen inside. */
    @Volatile
    var hasHyphenatedWords: Boolean = false
        private set

    /**
     * The hyphenated word meant by [first] and [second] typed with a space between ("когда нибудь"),
     * or null. Only when the two stand together far less often than the word does: "peut être" and
     * "по моему" are also right as they are. For offering, never for changing unasked.
     */
    fun hyphenatedFrom(first: String, second: String): String? {
        val languageModel = model ?: return null
        if (!hasHyphenatedWords) return null
        val (a, b) = first.toLookupForm(profile.casing) to second.toLookupForm(profile.casing)
        val whole = languageModel.indexOf("$a$HYPHEN$b")
        if (whole == LanguageModel.NO_WORD || !mayOffer(languageModel.wordAt(whole), a)) return null
        val (firstId, secondId) = languageModel.indexOf(a) to languageModel.indexOf(b)
        if (firstId == LanguageModel.NO_WORD || secondId == LanguageModel.NO_WORD) return languageModel.wordAt(whole)
        val apart = languageModel.unigramLogProbability(firstId) + languageModel.logProbability(secondId, firstId, LanguageModel.NO_WORD)
        return languageModel.wordAt(whole).takeIf { languageModel.unigramLogProbability(whole) - apart >= HYPHENATED_LEAD }
    }

    /** "icalled" → "called" may have lost an "I", so it is only offered. A doubled letter
     * ("aabout") is just a doubled letter. */
    private fun dropsOneLetterWord(typed: String, fix: String): Boolean {
        if (typed.length != fix.length + 1) return false
        val dropped = when {
            typed.endsWith(fix) -> typed.first().takeIf { it != typed[1] }
            typed.startsWith(fix) -> typed.last().takeIf { it != typed[typed.length - 2] }
            else -> null
        }
        return dropped != null && dropped.toString() in profile.oneLetterWords
    }

    /** Whether [lower] is a dictionary word past the [STRICT_RANK] most common. */
    private fun isRare(lower: String): Boolean {
        val languageModel = model ?: return false
        val id = languageModel.indexOf(lower)
        return id != LanguageModel.NO_WORD && languageModel.unigramLogProbability(id) < (if (stronger()) strongerRareFloor else strictFloor)
    }

    /**
     * The fix for a dictionary word that is rare ([STRICT_RANK]) and here far less likely than a
     * slip off a common one: "gere" → "here", "thar" → "that". Null for any other word.
     *
     * The word as typed competes on the same scale (no letters changed, so only its language
     * score), and must lose by [LanguageProfile.rareWordLead] on top of the ordinary gates. Never a word the user
     * taught, or put back after a correction; nor one typed with capitals past the first letter
     * ("GPU"), which is meant.
     */
    private fun correctRareWord(typed: String, lower: String, context: Context, taps: TouchTrace.Taps?): String? {
        val languageModel = model ?: return null
        if (personal.isTrusted(lower) || typed.drop(1).any { it.isUpperCase() }) return null
        if (!isRare(lower)) return null
        val id = languageModel.indexOf(lower)
        val scored = rankedCorrections(lower, context, taps)
        val best = scored.firstOrNull() ?: return null
        if (' ' in best.text || best.score < gates.confidence) return null
        val asTyped = channel.languageModelWeight *
            personal.adjustById(id, languageModel.logProbability(id, context.previousId, context.beforePreviousId))
        if (best.score - asTyped < profile.rareWordLead * gates.rareLeadShare) return null
        val runnerUp = scored.getOrNull(1)
        if (runnerUp != null && best.score - runnerUp.score < gates.margin) return null
        return best.text
    }

    /** What [recheck] weighed: [lead] is how far [word] beats the next best reading, or the word as
     * typed when that is a dictionary word ([typedIsWord]). [score] is without the word after. */
    internal data class Recheck(val word: String, val lead: Float, val score: Float, val typedIsWord: Boolean)

    /**
     * A second look at [typed], a finished word left as it was, now that the word after it, [next],
     * is known: "food" is a word, but "a food idea" is far more likely "a good idea". Offered in the bar,
     * never applied, so it may question common words too, which [correct] must not. [context] is what
     * came before [typed]. Null when nothing is likelier by enough ([RECHECK_WORD_LEAD]), and for a
     * word the user taught.
     */
    fun recheck(typed: String, context: Context, next: String): String? {
        val found = recheckScored(typed, context, next) ?: return null
        val sure = if (found.typedIsWord) {
            found.lead >= RECHECK_WORD_LEAD
        } else {
            found.lead >= RECHECK_UNKNOWN_LEAD && found.score >= RECHECK_UNKNOWN_SCORE
        }
        return found.word.takeIf { sure }
    }

    internal fun recheckScored(typed: String, context: Context, next: String): Recheck? {
        val languageModel = model ?: return null
        if (profile.splitClitic(typed) != null || profile.splitClitic(next) != null) return null
        val lower = typed.toLookupForm(profile.casing)
        val nextId = languageModel.indexOf(next.toLookupForm(profile.casing))
        if (nextId == LanguageModel.NO_WORD || languageModel.isFragment(nextId)) return null
        if (lower.length < SHORT_FIX_LENGTH || lower.length > MAX_LENGTH || !profile.isWord(lower)) return null
        if (lower in profile.keepAsTyped || personal.isTrusted(lower) || typed.drop(1).any { it.isUpperCase() }) return null
        // The word after, given each reading: what the first look, at the space, could not know.
        fun after(id: Int) = channel.languageModelWeight * languageModel.logProbability(nextId, id, context.previousId)
        val scored = ArrayList<Scored>(SCORED_CAPACITY)
        collectCandidates(lower, correctionFloor, context, if (lower.length < MIN_LENGTH) 1 else maxEdits, null, scored)
        val ranked = scored.filter { it.text != lower && mayOffer(it.text, lower) }
            .map { it to it.score + after(languageModel.indexOf(it.text)) }
            .sortedByDescending { it.second }
        val (best, bestTotal) = ranked.firstOrNull() ?: return null
        val typedId = languageModel.indexOf(lower)
        val typedIsWord = isKnownForCorrection(lower) && typedId != LanguageModel.NO_WORD
        val typedTotal = if (typedIsWord) {
            channel.languageModelWeight * personal.adjustById(
                typedId, languageModel.logProbability(typedId, context.previousId, context.beforePreviousId),
            ) + after(typedId)
        } else {
            Float.NEGATIVE_INFINITY
        }
        val rival = maxOf(typedTotal, ranked.getOrNull(1)?.second ?: Float.NEGATIVE_INFINITY)
        return Recheck(best.text, bestTotal - rival, best.score, typedIsWord)
    }

    /**
     * A two-letter word the dictionary doesn't know ("js", "jt"), fixed when one one-letter fix
     * clearly beats the rest, on the same gates as a longer word: "js" → "is", "jt" → "it". A
     * two-letter word that *is* a word ("ot", "um") is left alone; its fixes are only offered.
     */
    private fun correctShortNonWord(lower: String, context: Context, taps: TouchTrace.Taps?): String? {
        if (!profile.isWord(lower) || isKnownForCorrection(lower)) return null
        val scored = (shortWordScores(lower, context, taps) ?: return null).second.filter { mayOffer(it.text, lower) }
        val best = scored.firstOrNull() ?: return null
        if (best.score < gates.confidence) return null
        val runnerUp = scored.getOrNull(1)
        if (runnerUp != null && best.score - runnerUp.score < gates.margin) return null
        return best.text
    }

    /**
     * The two-letter version of [correctRareWord]: "yu" and "te" are in the vocabulary as rare
     * tokens, so "yu are" was left alone. Lowercase only, as "Yu" and "Te" are names.
     */
    private fun correctShortRareWord(typed: String, lower: String, context: Context, taps: TouchTrace.Taps?): String? {
        if (typed != lower || !isRare(lower) || !isKnownForCorrection(lower) || personal.isTrusted(lower) || lower in profile.keepAsTyped) return null
        val (typedScore, all) = shortWordScores(lower, context, taps) ?: return null
        val scored = all.filter { mayOffer(it.text, lower) }
        val best = scored.firstOrNull() ?: return null
        if (best.score < gates.confidence || best.score - typedScore < profile.rareWordLead * gates.rareLeadShare) return null
        val runnerUp = scored.getOrNull(1)
        if (runnerUp != null && best.score - runnerUp.score < gates.margin) return null
        return best.text
    }

    /** Whether vocabulary word [id] is [typed] with accents put back and nothing else changed. */
    private fun differsOnlyByAccents(languageModel: LanguageModel, typed: String, id: Int): Boolean {
        if (languageModel.wordLength(id) != typed.length || typed.length > MAX_LENGTH) return false
        val candidate = candidateScratch.get()!!
        languageModel.copyWord(id, candidate)
        for (i in typed.indices) {
            val a = typed[i]
            val b = candidate[i]
            if (a != b && !channel.areEquivalent(a, b)) return false
        }
        return true
    }

    /** Words that are [lower] with accents put back and nothing else changed, best first: the
     * only alternatives a word under [MIN_LENGTH] gets, and only in the strip. Empty for a language
     * without equivalent letters (English). */
    /**
     * One-letter fixes for a word under [MIN_LENGTH] ("wt" → "we", "it"), offered only: [correct]
     * never applies them. A fix must score above the letters as typed, scored the way the strip
     * scores them (cost 0 plus the language score): "wt" is in the vocabulary as a rare token and
     * was shut out as "a word", so deleting back to it left nothing to swipe to, and the swipe
     * typed a next-word guess instead (developer report, 2026-12-17). "to", far likelier than
     * "go" or "do", gets none. Within [browsableScoreMargin] of the best.
     */
    private fun shortTypoFixes(lower: String, context: Context, taps: TouchTrace.Taps?): List<Scored> {
        val (typedScore, scored) = shortWordScores(lower, context, taps) ?: return emptyList()
        val cutoff = (scored.firstOrNull()?.score ?: 0f) - browsableScoreMargin
        return scored.takeWhile { it.score >= cutoff && it.score > typedScore }
    }

    /** [lower]'s own language score (-∞ when it isn't a word) and its one-edit fixes, best first;
     * null without a model, or for a word the user taught. A dictionary word merely typed often is
     * not one: "yo" for "to" a few times over, and it lost the fixes it was in need of. */
    internal fun shortWordScores(lower: String, context: Context, taps: TouchTrace.Taps?): Pair<Float, List<Scored>>? {
        val languageModel = model ?: return null
        val typedId = languageModel.indexOf(lower)
        if (personal.isExplicit(lower) || (typedId == LanguageModel.NO_WORD && personal.isTrusted(lower))) return null
        val typedScore = if (typedId == LanguageModel.NO_WORD || languageModel.isFragment(typedId) || lower in removedWords()) {
            Float.NEGATIVE_INFINITY
        } else {
            channel.languageModelWeight *
                personal.adjustById(typedId, languageModel.logProbability(typedId, context.previousId, context.beforePreviousId))
        }
        val scored = ArrayList<Scored>(SCORED_CAPACITY)
        collectCandidates(lower, correctionFloor, context, 1, taps, scored)
        scored.sortByDescending { it.score }
        return typedScore to scored
    }

    private fun accentForms(lower: String, context: Context, taps: TouchTrace.Taps?): List<Scored> {
        val scored = ArrayList<Scored>(SCORED_CAPACITY)
        collectCandidates(lower, correctionFloor, context, 0, taps, scored)
        scored.sortByDescending { it.score }
        return scored
    }

    /** [lower]'s readings with its stray inner digits as letters ([DigitSlips]), keyboard reading
     * first; empty when it has none, or is itself a word the user taught, which is never
     * second-guessed. Look-alikes ("0" for "o") are Latin letters, so only for Latin languages. */
    private fun digitSlipForms(lower: String): List<String> {
        if (lower.none { it.isDigit() } || isKnown(lower)) return emptyList()
        val lookAlikes = if (profile.script == dev.omakey.core.locale.Script.LATIN) DigitSlips.LOOK_ALIKES else emptyMap()
        return DigitSlips.letterForms(lower, digitLetters, profile::isWordChar, lookAlikes)
    }

    /**
     * The correction for a word with a stray digit, given its letter readings [forms]: the first
     * reading that is a word, else the ordinary correction of the keyboard reading, held to the
     * same confidence gates. Taps are dropped: they describe the digit's key, not the letter's.
     *
     * The second step needs a longer word ([DIGIT_SLIP_FIX_MIN_LENGTH]): reading a digit as a
     * letter is already one guess, and a short word left unknown after it ("h8ers" → "hiers") is
     * more likely slang than a second typo, which would turn it into something unrelated.
     */
    private fun correctDigitSlip(forms: List<String>, context: Context): String? {
        forms.firstOrNull { isKnown(it) && mayOffer(it, "") }?.let { return it }
        val form = forms.first()
        if (form.length < DIGIT_SLIP_FIX_MIN_LENGTH) return null
        return correct(form, context, null)?.takeIf { ' ' !in it }
    }

    /**
     * Whether [candidate] is [typed] with accents put back and nothing else changed ("etudie" →
     * "étudie"). Exempt from the ambiguity margin: the typed letters already are that word, so
     * acting on it is not a guess between two different words, only a choice of spelling — and
     * leaving the bare form is certainly wrong. Measured 2026-11-23: with the margin applied to
     * these too, French accent restoration fell from 87.6 % to 79.2 % fixed, Spanish from 91.8 %
     * to 88.1 %, mostly on "étudie"/"étudié"-style pairs the language model ranks well.
     */
    private fun isAccentRestoration(typed: String, candidate: String): Boolean {
        if (typed.length != candidate.length) return false
        var restored = false
        for (i in typed.indices) {
            val a = typed[i]
            val b = candidate[i]
            if (a == b) continue
            if (!channel.areEquivalent(a, b)) return false
            restored = true
        }
        return restored
    }

    /**
     * The contraction [correct] applies silently, or null to leave the word to the ordinary path.
     *
     * Two cases, both from the same evidence the rest of correction uses:
     *  - the typed word is not a word at all ("dont", "im", "youre") — the contraction is the only
     *    sensible reading, and the general edit-distance search used to pick something worse
     *    ("dont" → "font", "ive" → "ice");
     *  - the typed word *is* a word, but the model rates the contraction at least
     *    10^[contractionRatio] times more likely ("cant" next to "can't"). A real word the
     *    contraction doesn't dominate ("well", "its", "were") is left alone; it is still offered
     *    in the strip by [alternatives].
     *
     * Exact table keys only. [contractionFor]'s one-edit fuzzy match is right for the strip and
     * wrong here: "wheras" is one edit from "wheres", and silently turned into "where's" instead
     * of "whereas" (caught by the English golden file). A misspelt contraction ("shoudve") still
     * reaches the apostrophe form through the ordinary search, which has it in the vocabulary.
     *
     * Returned exactly as the table writes it ("I'm"), so `matchCase` keeps its capital.
     */
    private fun isAbbreviation(typed: String): Boolean =
        typed.length <= 2 && typed.count { it.isLetter() } > 1 && typed.none { it.isLowerCase() }

    private fun contractionOnSpace(lower: String): String? {
        val languageModel = model ?: return null
        val contraction = profile.contractions[lower] ?: return null
        if (!isKnown(lower)) return contraction
        // A word the user taught the keyboard is theirs; never overrule it.
        if (isUserAdded(lower)) return null
        val bareId = languageModel.indexOf(lower)
        val contractionId = languageModel.indexOf(contraction.toLookupForm(profile.casing))
        if (bareId == LanguageModel.NO_WORD || contractionId == LanguageModel.NO_WORD) return null
        val ratio = languageModel.unigramLogProbability(contractionId) - languageModel.unigramLogProbability(bareId)
        return contraction.takeIf { ratio >= contractionRatio }
    }

    /** Real-vocabulary neighbours of [word] exactly one edit away — the candidate set a
     * context-aware caller ranks to catch "real-word errors": a typo that is itself a valid word
     * (so [correct] won't touch it) but isn't what the surrounding context suggests was meant.
     * Deliberately does *not* filter by frequency — ranking is the caller's job. */
    fun realWordNeighbors(word: String): Set<String> {
        val languageModel = model ?: return emptySet()
        profile.splitClitic(word)?.let { (clitic, rest) -> return realWordNeighbors(rest).mapTo(LinkedHashSet()) { clitic + it } }
        val lower = word.toLookupForm(profile.casing)
        if (lower.length < MIN_LENGTH || lower.length > MAX_LENGTH) return emptySet()
        if (!profile.isWordOrHyphenated(lower)) return emptySet()
        val neighbours = mutableSetOf<String>()
        forEachCandidate(languageModel, lower) { id, _ ->
            if (languageModel.isFragment(id)) return@forEachCandidate
            val distance = editDistance(languageModel, lower, id, 1)
            if (distance != null && distance > 0) neighbours += languageModel.wordAt(id)
        }
        return neighbours
    }

    internal class Scored(val text: String, val score: Float) {
        override fun toString(): String = "$text(${"%.2f".format(score)})"
    }

    /** Every candidate [correct] weighs for [lower] (lowercase, already known not to be a word),
     * best first, before its gates. Internal so tests can see why a word was or wasn't changed. */
    internal fun rankedCorrections(lower: String, context: Context = Context.NONE, taps: TouchTrace.Taps? = null): List<Scored> {
        val scored = ArrayList<Scored>(SCORED_CAPACITY)
        collectCandidates(lower, correctionFloor, context, gates.editBound(lower.length, maxEdits), taps, scored)
        // Never two words out of one typed with a hyphen: "кафе-бар" is not "кафе бар".
        if (HYPHEN !in lower) correctSplitCandidate(lower, context, allowSlip = scored.isEmpty())?.let { scored += it }
        scored.sortByDescending { it.score }
        scored.removeAll { !mayOffer(it.text, lower) }
        return scored
    }

    /**
     * Scores every vocabulary word within [MAX_EDITS] edits of [typed] that clears [floor],
     * appending them to [into].
     *
     * The integer edit distance is used only to bound the candidate set — it decides *whether* a
     * word is considered, never which one wins. That ranking is the combined channel + language
     * score, which is why a two-edit correction into a very likely word can now beat a one-edit
     * correction into an unlikely one.
     */
    private fun collectCandidates(
        typed: String,
        floor: Float,
        context: Context,
        editBound: Int,
        taps: TouchTrace.Taps?,
        into: MutableList<Scored>,
    ) {
        val languageModel = model ?: return
        // A candidate reached by assuming the *first* letter was itself mistyped has already spent
        // evidence before any of the rest of the word is examined, so it is held to the same
        // stricter bar the distance-2 fallback uses. Same tiering idea, same reason: a less
        // certain route into the vocabulary needs a more certain destination.
        val offFirstLetterFloor = maxOf(floor, strictFloor)
        val typedId = languageModel.indexOf(typed)
        val removed = removedWords()
        forEachCandidate(languageModel, typed) { id, offFirstLetter ->
            if (id == typedId) return@forEachCandidate
            if (languageModel.isFragment(id)) return@forEachCandidate
            // The typed word with only accents put back is always in reach, however many: Polish
            // "zolw" is three edits from "żółw", over any bound, and was corrected to "dole"
            // instead (issue #29). Counted as edits only alongside a real typo, so a slip plus a
            // missing accent is still held to [editBound] (freeing those too measured 0.2–0.5 %
            // more wrong corrections of mistyped words). The channel prices each accent either way.
            //
            // Nor is it held to the frequency floor: that cut is a rank (the 25,000 most common
            // words), and a language with many forms per word has most of them below it. Polish
            // "oczekujących" is in the pack, yet "oczekujacych" got no fix and an empty strip
            // (issue #33). The letters as typed are a non-word and only accents change, so a rare
            // target is still the word meant.
            val accentsOnly = differsOnlyByAccents(languageModel, typed, id)
            if (!accentsOnly) {
                val prior = languageModel.unigramLogProbability(id)
                if (prior < (if (offFirstLetter) offFirstLetterFloor else floor)) return@forEachCandidate
                editDistance(languageModel, typed, id, editBound) ?: return@forEachCandidate
            }
            if (removed.isNotEmpty() && languageModel.wordAt(id) in removed) return@forEachCandidate
            val cost = channelCost(languageModel, typed, id, taps)
            val languageScore = personal.adjustById(
                id,
                languageModel.logProbability(id, context.previousId, context.beforePreviousId),
            )
            into += Scored(
                languageModel.wordAt(id),
                -cost + channel.languageModelWeight * languageScore,
            )
        }
    }

    /**
     * Checks whether [lower] is two real words typed without a space — common for fast typists
     * whose thumb missed the spacebar — optionally with one stray extra character where the space
     * should have been ("thisbis" = "this" + stray 'b' + "is").
     *
     * Scored on the same scale as a single-word candidate: the channel pays for the missing space
     * (and for the stray character, when there was one), and the language term is the probability
     * of the **whole two-word sequence**, `log P(left) + log P(right | left)`.
     *
     * That comparability is the entire point. An earlier version scored a split by its *weaker
     * half's* frequency and compared that against a single word's frequency, which is not a
     * like-for-like comparison: a split gets to explain the same letters using two words, and
     * because short common words are individually very probable, almost any long word could be
     * beaten by some pair of short ones. Real damage, caught by the evaluation harness — "seperate"
     * was being "corrected" to "see rate" and "wierd" to "ie rd".
     */
    private fun correctSplitCandidate(lower: String, context: Context, allowSlip: Boolean): Scored? {
        val languageModel = model ?: return null
        var best: String? = null
        var bestScore = Float.NEGATIVE_INFINITY
        fun consider(split: Scored?) { if (split != null && split.score > bestScore) { bestScore = split.score; best = split.text } }
        // "ihave", "havea": a word of one letter, only in the letters exactly as typed. Without it
        // "ihave" became "Have", losing a word (typing report, 2026-12-30).
        if (lower.length >= MIN_SPLIT_LENGTH - 1) {
            for (at in intArrayOf(1, lower.length - 1)) {
                consider(scoreSplit(languageModel, lower.substring(0, at), lower.substring(at), MISSING_SPACE_COST, context))
            }
        }
        // "ibam": the thumb landed on a key above the spacebar. One slip, not a stray letter and a
        // missing space, which priced it out of ever being applied.
        for (at in 1 until lower.length - 1) {
            if (lower[at] !in profile.keysAboveSpace) continue
            consider(scoreSplit(languageModel, lower.substring(0, at), lower.substring(at + 1), MISSING_SPACE_COST + SPACE_SLIP, context))
        }
        if (lower.length < MIN_SPLIT_LENGTH) return best?.let { Scored(it, bestScore) }
        // The string as typed, and every single-character-deleted variant of it (a stray
        // character where the space should have been).
        val plain = ArrayList<Pair<String, Float>>()
        plain += lower to 0f
        for (removed in lower.indices) plain += lower.removeRange(removed, removed + 1) to channel.insertion()
        for ((candidate, slipCost) in plain) scoreSplits(languageModel, candidate, slipCost, context)?.let { if (it.score > bestScore) { bestScore = it.score; best = it.text } }
        best?.let { return Scored(it, bestScore) }
        // A last resort, when nothing else fits ([allowSlip]: no single word, no plain split):
        // one key slipped onto its neighbour as well ("plotholws" = "plot" + "holes", "w" for
        // "e"; developer report, 2026-12-20), with both words at least [MIN_SLIP_SPLIT_WORD_LENGTH]
        // long. Unrestricted, it padded real lists with junk pairs ("am bible", "jeff et",
        // "inter raining" beside "interacting"). Priced as both mistakes, so offered, rarely applied.
        if (!allowSlip) return null
        val alphabet = firstLetters
        for (at in lower.indices) {
            val letter = alphabet.letters.indexOf(lower[at])
            if (letter < 0) continue
            for (neighbour in alphabet.neighbours[letter]) {
                val intended = alphabet.letters[neighbour]
                val candidate = lower.substring(0, at) + intended + lower.substring(at + 1)
                scoreSplits(languageModel, candidate, channel.substitution(lower[at], intended), context, MIN_SLIP_SPLIT_WORD_LENGTH)
                    ?.let { if (it.score > bestScore) { bestScore = it.score; best = it.text } }
            }
        }
        return best?.let { Scored(it, bestScore) }
    }

    /** The best way to read [candidate] as two words with the space missing, its channel cost
     * [slipCost] plus the missing space; see [correctSplitCandidate]. */
    private fun scoreSplit(languageModel: LanguageModel, left: String, right: String, cost: Float, context: Context): Scored? {
        fun fits(word: String, id: Int) = id != LanguageModel.NO_WORD &&
            (word.length >= MIN_SPLIT_WORD_LENGTH || word in profile.oneLetterWords) &&
            languageModel.unigramLogProbability(id) >= strictFloor
        if (left.length < MIN_SPLIT_WORD_LENGTH && right.length < MIN_SPLIT_WORD_LENGTH) return null
        val leftId = languageModel.indexOf(left)
        val rightId = languageModel.indexOf(right)
        if (!fits(left, leftId) || !fits(right, rightId)) return null
        val language = languageModel.logProbability(leftId, context.previousId, context.beforePreviousId) +
            languageModel.logProbability(rightId, leftId, context.previousId)
        return Scored("$left $right", -cost + channel.languageModelWeight * language)
    }

    private fun scoreSplits(
        languageModel: LanguageModel,
        candidate: String,
        slipCost: Float,
        context: Context,
        minWordLength: Int = MIN_SPLIT_WORD_LENGTH,
    ): Scored? {
        if (candidate.length < minWordLength * 2) return null
        // Missing space is always a deletion, plus whatever slip the variant assumes.
        val channelCost = MISSING_SPACE_COST + slipCost
        var best: Scored? = null
        for (split in minWordLength..(candidate.length - minWordLength)) {
            val leftId = languageModel.indexOf(candidate.substring(0, split))
            if (leftId == LanguageModel.NO_WORD) continue
            if (languageModel.unigramLogProbability(leftId) < strictFloor) continue
            val rightId = languageModel.indexOf(candidate.substring(split))
            if (rightId == LanguageModel.NO_WORD) continue
            if (languageModel.unigramLogProbability(rightId) < strictFloor) continue
            // The right half is scored *in context of the left*, so a pair that genuinely
            // occurs together ("this is") is rewarded over one that merely consists of two
            // common words ("see rate").
            val languageScore =
                languageModel.logProbability(leftId, context.previousId, context.beforePreviousId) +
                    languageModel.logProbability(rightId, leftId, context.previousId)
            val score = -channelCost + channel.languageModelWeight * languageScore
            if (best == null || score > best.score) best = Scored("${candidate.substring(0, split)} ${candidate.substring(split)}", score)
        }
        return best
    }

    /**
     * Every vocabulary word worth scoring as a correction of [typed], with a flag for whether it
     * was reached by assuming [typed]'s **first** letter is itself wrong (the caller holds those to
     * a stricter frequency bar — see [collectCandidates]).
     *
     * This used to be a single contiguous id range: the words sharing [typed]'s exact first letter,
     * the classic spelling-correction prune. It is fast and mostly right — the first character of a
     * word really is the one least often mistyped — but "mostly" hid a whole class of typos the
     * engine simply could not see. "qccount" cannot reach "account", "wpple" cannot reach "apple",
     * "hte" cannot reach "the": the intended word is one obvious slip away, but it lives in a range
     * that was never scanned, so no amount of better ranking could ever surface it.
     *
     * The fix is *not* to drop the prune. That was measured (see AGENTS.md §6) and made accuracy
     * worse while costing 14× the latency, because scanning all 26 ranges under a flat edit bound
     * mostly admits unrelated words that happen to fall within two edits. The prune was doing real
     * work; it was just drawn in the wrong place — on letter *identity* rather than on how
     * plausible the slip is.
     *
     * So the first letter is now treated like every other letter, with the search bounded the same
     * way the rest of the word already is — by the channel model. Four routes, all of them a
     * single-character error at position 0:
     *
     *  - **As typed.** The overwhelmingly likely case, and the only tier held to the ordinary floor.
     *  - **Substitution**, restricted to keys physically adjacent to the one typed
     *    ([KeyboardGeometry.areAdjacent]) — the thumb landed one key off. `q` sits directly above
     *    `a`, which is the entire "qccount" story. A jump across the keyboard is not a slip, and
     *    admitting those is exactly what made removing the prune wholesale perform badly.
     *  - **Insertion / transposition**, both of which leave the intended word starting with
     *    `typed[1]` ("xaccount", "hte") — one extra range, not a guess about which.
     *  - **Deletion**, where the first letter never got typed at all ("ccount" → "account"). The
     *    intended word is [typed] with one letter put back in front, which is 26 binary searches
     *    rather than 26 more ranges to scan — so it costs essentially nothing and needs no
     *    adjacency restriction, there being no typed key to be near.
     *
     * That is ~8 ranges instead of 1 or 26, and the extra ones are pre-filtered by a float compare
     * before any distance matrix is built.
     */
    private inline fun forEachCandidate(
        languageModel: LanguageModel,
        typed: String,
        action: (id: Int, offFirstLetter: Boolean) -> Unit,
    ) {
        if (typed.isEmpty()) return

        for (id in languageModel.prefixRange(typed.substring(0, 1))) action(id, false)

        val alphabet = firstLetters
        val typedFirst = alphabet.indexOf(typed[0])
        val alternates = alternateFirstLetters(typed, alphabet)
        // A first letter that is only missing its accent ("z" for "ż") was typed right, so it is
        // held to the ordinary floor, not the stricter one for a first letter that was mistyped.
        val equivalentFirst = if (typedFirst >= 0) alphabet.equivalents[typedFirst] else IntArray(0)
        for (letter in alternates.indices) {
            if (alternates[letter]) {
                val offFirstLetter = letter !in equivalentFirst
                for (id in languageModel.prefixRange(alphabet.prefixes[letter])) action(id, offFirstLetter)
            }
        }

        // Deletion at position 0. Skips letters whose whole range was just scanned, so the same id
        // is never handed to `action` twice.
        if (typed.length in (MIN_LENGTH - 1) until MAX_LENGTH) {
            if (typedFirst >= 0) alternates[typedFirst] = true
            val prepended = StringBuilder(typed.length + 1).append(' ').append(typed)
            for (letter in alternates.indices) {
                if (alternates[letter]) continue
                prepended.setCharAt(0, alphabet.letters[letter])
                val id = languageModel.indexOf(prepended)
                if (id != LanguageModel.NO_WORD) action(id, true)
            }
        }
    }

    /** First letters, other than [typed]'s own, that a correction of [typed] may start with, as a
     * flag per letter of [alphabet] — see [forEachCandidate] for what each one represents. Iterated
     * in alphabet order, which for English is the a–z order the previous bitmask produced. */
    private fun alternateFirstLetters(typed: String, alphabet: FirstLetters): BooleanArray {
        val alternates = BooleanArray(alphabet.letters.size)
        val first = alphabet.indexOf(typed[0])
        if (first >= 0) {
            for (neighbour in alphabet.neighbours[first]) alternates[neighbour] = true
            for (equivalent in alphabet.equivalents[first]) alternates[equivalent] = true
        }
        if (typed.length > 1) {
            val second = alphabet.indexOf(typed[1])
            if (second >= 0) alternates[second] = true
        }
        // The typed letter's own range is always scanned separately, and a letter counts itself as
        // adjacent to nothing, but clear it explicitly: typed[1] == typed[0] ("aardvark") would
        // otherwise put it back.
        if (first >= 0) alternates[first] = false
        return alternates
    }

    // --- distance and cost ----------------------------------------------------------------------

    /** Plain Damerau-Levenshtein against the vocabulary word [id], used only to bound the candidate
     * set. Reads characters straight out of the mapped blob so scanning thousands of candidates
     * allocates nothing. Null once the true distance is known to exceed [maxDistance]. */
    private fun editDistance(languageModel: LanguageModel, a: String, id: Int, maxDistance: Int): Int? {
        val length = languageModel.wordLength(id)
        if (abs(a.length - length) > maxDistance) return null
        if (a.length > MAX_LENGTH || length > MAX_LENGTH) return null
        return editDistance(languageModel, a, null, id, length, maxDistance)
    }

    private fun editDistance(a: String, b: String, maxDistance: Int): Int? {
        if (abs(a.length - b.length) > maxDistance) return null
        if (a.length > MAX_LENGTH || b.length > MAX_LENGTH) return null
        return editDistance(null, a, b, -1, b.length, maxDistance)
    }

    // [languageModel] is passed down from the caller that produced [id] rather than re-read from
    // the field: a language switch between the two reads would look [id] up in a different model.
    private fun editDistance(languageModel: LanguageModel?, text: String, b: String?, id: Int, bLength: Int, maxDistance: Int): Int? {
        val d = editScratch.get()!!
        val a = charsOf(text)
        val aLength = text.length
        val candidate = candidateScratch.get()!!
        if (b == null) languageModel!!.copyWord(id, candidate) else b.toCharArray(candidate, 0, 0, minOf(b.length, candidate.size))
        for (i in 0..aLength) d[i][0] = i
        for (j in 0..bLength) d[0][j] = j
        for (i in 1..aLength) {
            var rowBest = Int.MAX_VALUE
            val aChar = a[i - 1]
            for (j in 1..bLength) {
                val bChar = candidate[j - 1]
                val cost = if (aChar == bChar) 0 else 1
                var value = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + cost)
                if (i > 1 && j > 1) {
                    val bPrevious = candidate[j - 2]
                    if (aChar == bPrevious && a[i - 2] == bChar) value = minOf(value, d[i - 2][j - 2] + cost)
                }
                d[i][j] = value
                if (value < rowBest) rowBest = value
            }
            // A whole row above the bound means no completion can come back under it.
            if (rowBest > maxDistance) return null
        }
        val result = d[aLength][bLength]
        return if (result <= maxDistance) result else null
    }

    /** `-log P(typed | candidate)` under [ChannelModel] — the same Damerau recurrence, but with
     * real per-edit costs instead of 1 apiece, so which keys were involved actually matters. */
    private fun channelCost(languageModel: LanguageModel, typedText: String, id: Int, taps: TouchTrace.Taps?): Float {
        val length = languageModel.wordLength(id)
        val d = costScratch.get()!!
        val typed = charsOf(typedText)
        val typedLength = typedText.length
        val intended = candidateScratch.get()!!
        languageModel.copyWord(id, intended)
        val channel = channel
        val insertion = channel.insertion()
        for (i in 0..typedLength) d[i][0] = i * insertion
        d[0][0] = 0f
        for (j in 1..length) d[0][j] = d[0][j - 1] + channel.deletion(intended[j - 1])
        for (i in 1..typedLength) {
            val typedChar = typed[i - 1]
            for (j in 1..length) {
                val intendedChar = intended[j - 1]
                val substitution = channel.substitutionAt(typedChar, intendedChar, taps, i - 1)
                var value = minOf(
                    d[i - 1][j] + insertion,
                    d[i][j - 1] + channel.deletion(intendedChar),
                    d[i - 1][j - 1] + substitution,
                )
                if (i > 1 && j > 1) {
                    val intendedPrevious = intended[j - 2]
                    if (typedChar == intendedPrevious && typed[i - 2] == intendedChar) {
                        value = minOf(value, d[i - 2][j - 2] + channel.transposition())
                    }
                }
                d[i][j] = value
            }
        }
        return d[typedLength][length]
    }

    private companion object {
        const val MIN_LENGTH = 3

        private const val HYPHEN = dev.omakey.core.input.HyphenatedWords.HYPHEN

        /** How much likelier the hyphenated word must be than its parts apart, in log units (about
         * 20 times), for [hyphenatedFrom]. */
        const val HYPHENATED_LEAD = 3f

        /** Unknown words this long are fixed on their own gates ([correctShortNonWord]). */
        const val SHORT_FIX_LENGTH = 2

        /** See [correctDigitSlip]. */
        const val DIGIT_SLIP_FIX_MIN_LENGTH = 7
        const val MAX_LENGTH = 24
        /** Extra alternatives asked for when some may be never-produce words and get dropped. */
        const val NEVER_PRODUCE_SPARE = 3
        const val MIN_SPLIT_WORD_LENGTH = 2

        /** A space left out. Dearer than a missing letter ([ChannelModel.DELETION_COST]): two short
         * words explain almost any letters. */
        const val MISSING_SPACE_COST = 3f

        /** A letter typed for the space, on top of the missing space: a little rarer than leaving
         * the space out. */
        const val SPACE_SLIP = 0.5f
        const val MIN_SPLIT_LENGTH = MIN_SPLIT_WORD_LENGTH * 2
        /** Each word of a split that also assumes a slipped key; see correctSplitCandidate. */
        const val MIN_SLIP_SPLIT_WORD_LENGTH = 4

        /**
         * Structural bound on the candidate set for the **silent auto-apply** path. Ranking within
         * it is the combined score's job.
         *
         * Two, not three, and measured rather than assumed: allowing a third edit finds 1.6 points
         * more correct answers but produces 9.9 points more *wrong* ones, because the candidate
         * pool at distance 3 is mostly unrelated words that happen to be reachable. For a change
         * applied without asking, that trade is clearly bad.
         */
        const val MAX_EDITS = 2

        /**
         * The same bound for the **suggestion strip**, which is deliberately looser.
         *
         * The strip is browsable — the user reads it and picks — so an extra speculative candidate
         * costs a glance, while a missing one costs a manual retype. The measurement that rules
         * distance 3 out for auto-apply simultaneously argues *for* it here: strip recall rises
         * from 48.6% to 55.4%. Same evidence, opposite conclusion, because the two paths have
         * genuinely different costs of being wrong.
         */
        const val MAX_BROWSABLE_EDITS = 3

        /**
         * A third edit only for words at least this long. On a short word three edits reach almost
         * anything ("bibek" → "video", "nine"), and those guesses crowd the right answer out of a
         * three-slot strip. Measured on the 4,000-pair spelling corpus with the score margin below
         * (2026-10-22): strip recall@3 47.45% → 47.63%, wrong words shown per typo 2.04 → 1.74,
         * words offered for unknown names 2.82 → 2.06. Recall went *up*: the third edit only ever
         * paid for itself on long words.
         */
        const val THIRD_EDIT_MIN_LENGTH = 8

        /** How far below the best candidate's score a strip candidate may fall and still be shown.
         * 4 trims noise for almost no recall (−0.4 pt); 3 and 2 cost 1–3 pt and were rejected. */
        const val BROWSABLE_SCORE_MARGIN = 4f

        /** What a completion pays for being a guess about letters not typed yet: a little up front,
         * a little per letter — well under one edit (DELETION_COST, 3), since every typed letter
         * agrees with it. See [rankInProgress]. */
        const val COMPLETION_BASE_COST = 0.5f
        const val COMPLETION_COST_PER_LETTER = 0.15f

        /** Typical number of candidates that clear the floor and the edit bound — sizing the list
         * up front avoids regrowth on the typing hot path. */
        const val SCORED_CAPACITY = 32

        /** Correction targets must be at least this common — a rank in the frequency ordering, so
         * the bar doesn't move when the vocabulary size changes. */
        const val CORRECTION_RANK = 25_000

        /** See [isCommon]. */
        const val COMMON_RANK = 1_000
        const val STRICT_RANK = 8_000

        /**
         * Minimum score (`-channelCost + λ·lnP`) for a silent correction: the keep-as-typed
         * reading, a word the model has never seen, priced at λ·lnP ≈ −8 (lnP ≈ −23).
         *
         * Swept with [AMBIGUITY_MARGIN] on 2026-11-23, reading "fixed / wrong" on the spelling
         * corpus and on simulated touch typing (key identity only, as the keyboard runs), and the
         * share of unknown correctly-typed words changed (`unknown-words.txt` + Enron words
         * outside the vocabulary):
         * ```
         *                      spelling        touch 0.35      unknown changed
         * no gates             31.8 / 37.6     66.1 / 13.1     81.6 %
         * margin 1 only        26.9 / 18.6     59.8 /  6.8     39.7 %
         * −8.5, margin 1       17.0 /  9.5     59.8 /  2.9     17.3 %
         * −8,   margin 1       13.9 /  8.0     59.6 /  2.5     12.8 %   ← chosen
         * −8,   margin 1.25    13.1 /  6.1     57.1 /  1.9      9.5 %
         * −7.5, margin 1       9.7 /  6.9      59.0 /  2.3     10.1 %
         * ```
         * Touch typing, what a phone keyboard mostly sees, keeps 90% of its fixes and loses 80%
         * of its wrong changes. The spelling corpus loses more fixes because its errors are
         * several letters deep ("definately"), the case where a guess is most often wrong — the
         * strip still offers them. Thresholds from −11 to −6.5 and a per-letter allowance were
         * also tried; this pair is where both corpora's `fixed − 1.5 × wrong` peak together.
         */
        const val CONFIDENCE_THRESHOLD = -8f

        /** How far the best candidate's score must lead the runner-up's; see [CONFIDENCE_THRESHOLD]
         * for the sweep. On its own it halves wrong corrections on both corpora. */
        const val AMBIGUITY_MARGIN = 1f

        /**
         * A best candidate scoring at least [STRONG_SCORE] needs only [STRONG_MARGIN] over the
         * next: one neighbouring-key slip into a common word ("noce" → "nice", 0.70 ahead of
         * "once"; Reddit, 2026-12-30). Weaker guesses still need [AMBIGUITY_MARGIN].
         *
         * Swept 2026-12-30 on tap noise 0.30 over the sentence corpora, in context, with
         * [LanguageProfile.rareWordLead]. English, fixed / wrong / correct words changed, in %:
         * ```
         * before                       75.95 / 0.89 / 0.190
         * −5, 0.65                     77.44 / 1.13 / 0.190   ← chosen
         * −5, 0.5                      77.85 / 1.27 / 0.190
         * −5.5, 0.5                    78.51 / 1.45 / 0.190
         * rare words, lead 1.5 only    78.35 / 0.91 / 0.190   ← chosen
         * ```
         * In the ten other languages −5, 0.65 fixes 0.5–1.5 points more and makes 0.1–0.24 more wrong.
         */
        const val STRONG_SCORE = -5f
        const val STRONG_MARGIN = 0.65f

        /**
         * "Stronger autocorrect" (off by default; asked for by email, 2027-01-01, for typing fast
         * without looking). Swept 2027-01-01 on sentences typed with Gaussian taps, positions
         * used. Fixed / wrong in % of mistyped words, at light (0.30) and fast (0.42) noise, and
         * correct words changed:
         * ```
         *            usual                                 stronger
         * English    83.2 / 1.0   62.5 / 2.8   0.125      87.6 / 1.5   79.3 / 3.1   0.200
         * Russian    79.0 / 0.7   57.9 / 2.2   0.042      86.3 / 1.8   75.0 / 3.2   0.075
         * German     77.4 / 1.7   60.2 / 3.7   0.117      84.3 / 1.5   76.5 / 3.2   0.167
         * ```
         * Most of it is reach: a fast word has three or four neighbouring slips, and the taps price
         * each one as likely. Unknown names are rewritten more often: 14.3 → 19.3 %.
         * Lowering [CONFIDENCE_THRESHOLD] instead fixes nothing more and doubles the wrong ones, so
         * it stays; margins of 0.5 / 0.3 add a point of fixes for a point and a half of wrong ones.
         */
        val STRONGER = Gates(
            CONFIDENCE_THRESHOLD, margin = 0.65f, strongScore = STRONG_SCORE, strongMargin = 0.4f,
            thirdEditFrom = 4, fourthEditFrom = 7, rareLeadShare = 0.6f,
        )

        /** [STRICT_RANK] for [correctRareWord], in [STRONGER]. */
        const val STRONGER_RARE_RANK = 4_000

        /**
         * When [recheck] offers a fix: how far it must beat a dictionary word as typed
         * ([RECHECK_WORD_LEAD]), or, for an unknown word, the next reading ([RECHECK_UNKNOWN_LEAD])
         * while scoring [RECHECK_UNKNOWN_SCORE] by itself.
         *
         * Measured 2026-12-30 on words [correct] left alone, tap noise 0.30. Right and wrong offers
         * as % of all typos, and offers per 1,000 correctly typed words:
         * ```
         *            dictionary words      unknown words
         * English    6.0 / 0.05 / 0.8      2.4 / 0.4 / 0.4
         * Spanish    5.4 / 0.00 / 0.8      3.7 / 0.4 / 0.0
         * German     2.9 / 0.03 / 0.9      3.3 / 0.3 / 0.0
         * Turkish    3.2 / 0.03 / 1.5      1.9 / 0.1 / 0.2
         * ```
         * Dictionary words at a lead of 1: English 7.3 right, but twice the needless offers.
         */
        const val RECHECK_WORD_LEAD = 1.5f
        const val RECHECK_UNKNOWN_LEAD = 0.75f
        const val RECHECK_UNKNOWN_SCORE = -7f

        /** Fuzzy contraction matching only applies to keys at least this long — a 2-3 letter key
         * fuzzy-matched against arbitrary text collides with unrelated short words too readily. */
        const val MIN_FUZZY_CONTRACTION_LENGTH = 5

        /**
         * 1000×. Measured on the bundled English model (2026-11-18), log10 ratio of contraction to
         * bare word: hes 5.8, shes 5.6, wheres 4.8, wont 4.5, cant 4.3, whens 3.9, whats 3.5,
         * whys 3.3, hows 3.0 — all words almost nobody types meaning the bare form. Below: lets
         * 2.4, ill 2.3, shed 1.8, id 0.8, hell 0.4, its 0.2, were −1.7, well −1.7 — real words
         * typed on purpose ("it lets you", "I feel ill"). 3.0 is the gap between the two groups;
         * everything below stays offered in the strip.
         */
        const val CONTRACTION_RATIO = 3.0f
    }
}
