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
}
