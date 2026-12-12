package dev.omakey.core.db

import dev.omakey.core.predict.PersonalLanguageModel

/**
 * Settings → Learned words, split by where each word came from ([WordSource]): what you added,
 * what you saved while typing, what the keyboard picked up from your typing. Kept out of the
 * screen so the grouping and the "still learning" rule are tested.
 */
object LearnedWordGroups {

    data class Group(val source: Int, val words: List<WordEntity>)

    /** Most deliberate first, each in the order given (the screen passes newest-used first).
     * Empty groups are left out. */
    fun group(words: List<WordEntity>): List<Group> =
        listOf(WordSource.ADDED, WordSource.SAVED, WordSource.TYPED).mapNotNull { source ->
            words.filter { WordSource.merged(it.source, WordSource.TYPED) == source }
                .takeIf { it.isNotEmpty() }
                ?.let { Group(source, it) }
        }

    /** How many uses a typed word needs before autocorrect leaves it alone. */
    val USES_TO_LEARN: Int = PersonalLanguageModel.IMPLICIT_TRUST_THRESHOLD.toInt()

    /**
     * For a typed word not yet trusted, how many of [USES_TO_LEARN] uses it has (at least 1, at
     * most one short); null once it counts as learned, or for a saved or added word, which is
     * trusted from the start. Matches the model's own rule
     * ([PersonalLanguageModel.IMPLICIT_TRUST_THRESHOLD]) on the stored count, which is the decayed
     * count as of the word's last use.
     */
    fun usesSoFar(word: WordEntity): Int? {
        if (word.explicit || word.source != WordSource.TYPED) return null
        val uses = word.frequency / WordEntity.COUNT_SCALE
        if (uses >= PersonalLanguageModel.IMPLICIT_TRUST_THRESHOLD) return null
        return uses.toInt().coerceIn(1, USES_TO_LEARN - 1)
    }

    /** A tab on the Learned words screen. [BLOCKED] holds words long-pressed away in the
     * suggestion bar, which live in preferences rather than here: the screen lists them itself. */
    enum class Tab { ALL, ADDED, SAVED, TYPED, BLOCKED }

    /** Learned, as the keyboard means it: saved, added, or typed [USES_TO_LEARN] times. */
    fun isLearned(word: WordEntity): Boolean = usesSoFar(word) == null

    /** Stored words not yet learned: counted under the list, not listed (developer, 2026-12-12),
     * so a backup holding more words than the screen shows is explained. */
    fun stillLearningCount(words: List<WordEntity>): Int = words.count { !isLearned(it) }

    /** The learned words a tab lists, in the order given. */
    fun wordsFor(tab: Tab, words: List<WordEntity>): List<WordEntity> {
        val learned = words.filter(::isLearned)
        val source = when (tab) {
            Tab.ALL -> return learned
            Tab.BLOCKED -> return emptyList()
            Tab.ADDED -> WordSource.ADDED
            Tab.SAVED -> WordSource.SAVED
            Tab.TYPED -> WordSource.TYPED
        }
        return learned.filter { WordSource.merged(it.source, WordSource.TYPED) == source }
    }

    /**
     * The tabs to show, each with its count: All, Added, Saved, Typed, Blocked, leaving out empty
     * ones. All only appears when two sources have words (otherwise it repeats the one tab), and
     * a lone tab means no tab row: an empty list.
     */
    fun tabs(words: List<WordEntity>, blockedCount: Int): List<Pair<Tab, Int>> {
        val sources = listOf(Tab.ADDED, Tab.SAVED, Tab.TYPED)
            .map { it to wordsFor(it, words).size }
            .filter { it.second > 0 }
        val all = if (sources.size > 1) listOf(Tab.ALL to sources.sumOf { it.second }) else emptyList()
        val blocked = if (blockedCount > 0) listOf(Tab.BLOCKED to blockedCount) else emptyList()
        return (all + sources + blocked).takeIf { it.size > 1 }.orEmpty()
    }
}
