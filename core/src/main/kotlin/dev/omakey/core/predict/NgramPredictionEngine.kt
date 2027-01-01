package dev.omakey.core.predict

import dev.omakey.core.db.WordDao
import dev.omakey.core.db.WordEntity
import dev.omakey.core.db.WordPairEntity
import dev.omakey.core.locale.LanguageProfile
import dev.omakey.core.locale.toLookupForm
import dev.omakey.core.predict.lm.LanguageModel

/**
 * Prediction over the bundled [LanguageModel], with the user's own saved words layered on top.
 *
 * Every candidate — whatever tier it was *found* in — is scored by the same
 * [LanguageModel.logProbability] backoff chain, so a trigram hit and a prefix-scan hit are directly
 * comparable and one ranking decides the final order. The alternative (concatenating per-tier
 * result lists) is what the previous engine did, and it meant a weak trigram continuation always
 * beat a strong bigram one purely because of the order the lists were appended in.
 *
 * No I/O happens here. The previous implementation issued two Room queries per keystroke — one of
 * them a `LIKE 'prefix%'` scan — plus a point query per candidate when re-ranking by context, all
 * inside a budget where a keypress should produce visible feedback in about 20ms.
 */
class NgramPredictionEngine(
    private val model: LanguageModel,
    private val wordDao: WordDao,
    private val personal: PersonalLanguageModel = PersonalLanguageModel(),
    /** Language whose personal vocabulary this engine reads and writes. */
    private val locale: String = WordEntity.DEFAULT_LOCALE,
    /** For elided forms: "l'hom" completes "hom" after "l'", and "l'homme" as context is "homme"
     * preceded by "l'" — the way the model was built. */
    private val profile: LanguageProfile = LanguageProfile.English,
    /** Which word this user types after which. */
    private val pairs: PersonalPairs = PersonalPairs(),
) : PredictionEngine {
    private val explicit = ExplicitWords.of(locale)

    override suspend fun suggestNext(
        beforePreviousWord: String?,
        previousWord: String?,
        currentPrefix: String,
        limit: Int,
    ): List<String> {
        if (limit <= 0) return emptyList()
        // A compound the model doesn't have ("кафе-бар") is followed by what follows its last part.
        if (previousWord != null && '-' in previousWord && !isRealWord(previousWord.toLookupForm(profile.casing))) {
            return suggestNext(null, previousWord.substringAfterLast('-'), currentPrefix, limit)
        }
        profile.splitClitic(previousWord.orEmpty())?.let { (clitic, rest) ->
            return suggestNext(clitic, rest, currentPrefix, limit)
        }
        profile.splitClitic(currentPrefix)?.let { (clitic, rest) ->
            return suggestNext(previousWord, clitic, rest, limit).map { clitic + it }
        }
        val prefix = currentPrefix.toLookupForm(profile.casing)
        val previousId = previousWord?.let { model.indexOf(it.toLookupForm(profile.casing)) } ?: LanguageModel.NO_WORD
        val beforePreviousId =
            beforePreviousWord?.let { model.indexOf(it.toLookupForm(profile.casing)) } ?: LanguageModel.NO_WORD

        // Asked by id, and only for words about to be kept, so it costs nothing on most offers.
        val explicitContext = prefix.isEmpty() && explicit.isExplicitContext(model, previousId)
        fun isWithheld(word: String) = if (prefix.isEmpty()) {
            explicit.isNeverGuessed(word) || (explicitContext && explicit.isAssociated(word))
        } else {
            word != prefix && explicit.isHidden(word) && !personal.isTrusted(word)
        }
        val best = TopCandidates(limit, model) { id -> isWithheld(model.wordAt(id)) }

        // Strongest context first. These rows are already probability-ordered, so the prefix filter
        // is the only work; scoring still goes through the common backoff chain below so that a
        // candidate found here is comparable with one found by the prefix scan.
        for (i in model.trigramRow(beforePreviousId, previousId)) {
            val id = model.trigramWordId(i)
            if (model.startsWith(id, prefix)) best.offer(id, model.logProbability(id, previousId, beforePreviousId))
        }
        for (i in model.bigramRow(previousId)) {
            val id = model.bigramWordId(i)
            if (model.startsWith(id, prefix)) best.offer(id, model.logProbability(id, previousId, beforePreviousId))
        }

        // Completion: every vocabulary word sharing the prefix is a candidate. Contiguous by
        // construction (the vocabulary is lexicographically ordered), so this is a bounded scan
        // over an id range, not a search.
        if (prefix.isNotEmpty()) {
            for (id in model.prefixRange(prefix)) {
                best.offer(
                    id,
                    // Interpolated against what this user actually types, so a name or piece of
                    // jargon they use often outranks corpus words of similar rarity.
                    personal.adjustById(id, model.logProbability(id, previousId, beforePreviousId)),
                )
            }
        } else if (best.isEmpty()) {
            // No prefix and no context the model recognises — the only honest answer left is
            // "words that are common in general".
            for (rank in 0 until minOf(model.topUnigramSize, TOP_UNIGRAM_FALLBACK)) {
                val id = model.topUnigramId(rank)
                best.offer(id, model.unigramLogProbability(id))
            }
        }

        val results = LinkedHashSet<String>()
        // User-saved words are offered ahead of the bundled vocabulary when they match: the user
        // went out of their way to teach the keyboard this word, which is a far stronger signal
        // than any corpus statistic about a word they have never typed.
        personal.matching(prefix, limit).forEach { results += it }
        val habits = previousWord?.let { pairs.after(it.toLookupForm(profile.casing)) }
        val ranked = if (habits == null) {
            best.words(model)
        } else {
            // The same candidates, plus the words this user follows the last one with, by one chance.
            val general = best.scored(model).toMap(HashMap())
            for (word in habits.words) {
                if (word in general || !word.startsWith(prefix) || word == prefix || isWithheld(word)) continue
                val id = model.indexOf(word)
                general[word] = if (id == LanguageModel.NO_WORD) Float.NEGATIVE_INFINITY else model.logProbability(id, previousId, beforePreviousId)
            }
            general.entries.sortedByDescending { (word, score) -> habits.chance(word, kotlin.math.exp(score.toDouble())) }.map { it.key }
        }
        ranked.forEach { if (results.size < limit) results += it }
        return results.take(limit).toList()
    }

    override suspend fun contextLogProbability(previousWord: String, word: String): Float? {
        val previousId = model.indexOf(previousWord.toLookupForm(profile.casing))
        val wordId = model.indexOf(word.toLookupForm(profile.casing))
        if (previousId == LanguageModel.NO_WORD || wordId == LanguageModel.NO_WORD) return null
        for (i in model.bigramRow(previousId)) {
            if (model.bigramWordId(i) == wordId) return model.bigramLogProbability(i)
        }
        return null
    }

    /** Ordinary typing. The personal model decides what is worth keeping — common corpus words are
     * declined, since re-counting "the" teaches nothing the corpus doesn't already say better and
     * would only consume the model's capacity. Callers gate this on the incognito/learning
     * preference before it gets here. */
    override suspend fun recordAcceptedWord(word: String, previousWord: String?) {
        persist(word, explicit = false)
    }

    /** Only between two words the keyboard knows: a typo must not become a habit. For an elided word
     * ("l'homme") the pair is its two halves, the way the model and [suggestNext] read it. */
    override suspend fun recordWordPair(previousWord: String, word: String) {
        val split = profile.splitClitic(word)
        val previous = (split?.first ?: withoutClitic(previousWord)).toLookupForm(profile.casing)
        val next = (split?.second ?: word).toLookupForm(profile.casing)
        if (!isRealWord(previous) || !isRealWord(next)) return
        val recorded = pairs.record(previous, next)
        val pair = recorded.pair
        wordDao.upsertPair(WordPairEntity(locale, pair.previous, pair.word, (pair.count * WordEntity.COUNT_SCALE).toInt(), pair.lastUsed))
        recorded.dropped.forEach { wordDao.deletePair(locale, it.previous, it.word) }
    }

    private fun isRealWord(word: String): Boolean {
        if (word.isEmpty()) return false
        val id = model.indexOf(word)
        return (id != LanguageModel.NO_WORD && !model.isFragment(id)) || personal.isTrusted(word)
    }

    override suspend fun recordKeptOverCorrection(word: String) {
        persist(word, explicit = false, weight = PersonalLanguageModel.KEPT_OVER_CORRECTION_WEIGHT)
    }

    /** Saved exactly as written: [word] with a capital ("iPhone") keeps that spelling. The caller
     * has already dropped a capital the keyboard added itself (`SavedSpelling`). */
    override suspend fun saveWord(word: String) {
        persist(word, explicit = true, display = withoutClitic(word.trim()).takeIf { w -> w.any { it.isUpperCase() } })
    }

    override fun spellingOf(word: String): String? = personal.spellingOf(withoutClitic(word))

    override suspend fun deleteWord(word: String) {
        val normalized = withoutClitic(word.trim()).toLookupForm(profile.casing)
        if (normalized.isEmpty()) return
        personal.forget(normalized)
        pairs.forget(normalized)
        wordDao.forget(locale, normalized)
    }

    /** The word a clitic is attached to — "homme" for "l'homme". What gets learned is the word, not
     * every elided form of it. */
    private fun withoutClitic(word: String): String = profile.splitClitic(word)?.second ?: word

    private suspend fun persist(
        word: String,
        explicit: Boolean,
        display: String? = null,
        weight: Float = if (explicit) PersonalLanguageModel.EXPLICIT_SAVE_WEIGHT else 1f,
    ) {
        val normalized = withoutClitic(word.trim()).toLookupForm(profile.casing)
        if (normalized.isEmpty()) return
        val entry = personal.record(normalized, explicit, display, weight) ?: return
        wordDao.upsert(
            WordEntity(
                word = entry.word,
                frequency = (entry.count * WordEntity.COUNT_SCALE).toInt(),
                isUserAdded = true,
                lastUsedTimestamp = entry.lastUsed,
                explicit = entry.explicit,
                locale = locale,
                // Written back on every use: leaving it out would erase the user's spelling.
                display = entry.display,
                source = entry.source,
            ),
        )
    }

    /** Fixed-size "keep the best N" over a stream of scored ids. Insertion-ordered rather than a
     * heap because N is the suggestion-strip limit — six — where the constant factors of a heap
     * cost more than the linear shifts it saves. */
    private class TopCandidates(
        private val limit: Int,
        private val model: LanguageModel,
        private val isWithheld: (Int) -> Boolean,
    ) {
        private val ids = IntArray(limit)
        private val scores = FloatArray(limit)
        private var size = 0

        fun isEmpty() = size == 0

        fun offer(id: Int, score: Float) {
            for (i in 0 until size) if (ids[i] == id) return
            if (size == limit && score <= scores[size - 1]) return
            // Only once it would actually be kept, so the check costs nothing on most offers.
            if (model.isFragment(id) || isWithheld(id)) return
            var position = size.coerceAtMost(limit - 1)
            while (position > 0 && scores[position - 1] < score) {
                ids[position] = ids[position - 1]
                scores[position] = scores[position - 1]
                position--
            }
            ids[position] = id
            scores[position] = score
            if (size < limit) size++
        }

        fun words(model: LanguageModel): List<String> = (0 until size).map { model.wordAt(ids[it]) }

        fun scored(model: LanguageModel): List<Pair<String, Float>> = (0 until size).map { model.wordAt(ids[it]) to scores[it] }
    }

    private companion object {
        // How much an explicit save is worth now lives in PersonalLanguageModel, where it is
        // expressed in that model's own units rather than as a magic number added to a raw count.
        const val TOP_UNIGRAM_FALLBACK = 64
    }
}
