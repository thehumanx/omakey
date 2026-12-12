package dev.omakey.core.db

import dev.omakey.core.db.LearnedWordGroups.Tab
import org.junit.Assert.assertEquals
import org.junit.Test

class LearnedWordTabsTest {
    private fun word(w: String, source: Int, uses: Float = 5f) = WordEntity(
        word = w, frequency = (uses * WordEntity.COUNT_SCALE).toInt(), isUserAdded = true,
        lastUsedTimestamp = 0, explicit = source != WordSource.TYPED, source = source,
    )

    private val added = word("bibek", WordSource.ADDED)
    private val saved = word("iphone", WordSource.SAVED, uses = 1f)
    private val learned = word("omakey", WordSource.TYPED, uses = 3f)
    private val learning = word("fleksy", WordSource.TYPED, uses = 2f)
    private val all = listOf(added, learning, saved, learned)

    @Test
    fun `only learned words are listed, and the rest are counted`() {
        assertEquals(listOf(added, saved, learned), LearnedWordGroups.wordsFor(Tab.ALL, all))
        assertEquals(1, LearnedWordGroups.stillLearningCount(all))
    }

    @Test
    fun `each source tab holds its own learned words, in the given order`() {
        assertEquals(listOf(added), LearnedWordGroups.wordsFor(Tab.ADDED, all))
        assertEquals(listOf(saved), LearnedWordGroups.wordsFor(Tab.SAVED, all))
        assertEquals(listOf(learned), LearnedWordGroups.wordsFor(Tab.TYPED, all))
        assertEquals(emptyList<WordEntity>(), LearnedWordGroups.wordsFor(Tab.BLOCKED, all))
    }

    @Test
    fun `tabs carry counts, All first and Blocked last`() {
        assertEquals(
            listOf(Tab.ALL to 3, Tab.ADDED to 1, Tab.SAVED to 1, Tab.TYPED to 1, Tab.BLOCKED to 2),
            LearnedWordGroups.tabs(all, blockedCount = 2),
        )
    }

    @Test
    fun `empty tabs are left out, and a still-learning word fills no tab`() {
        assertEquals(listOf(Tab.ALL to 2, Tab.ADDED to 1, Tab.SAVED to 1), LearnedWordGroups.tabs(listOf(added, saved, learning), blockedCount = 0))
    }

    @Test
    fun `All is left out when one source would repeat it`() {
        assertEquals(listOf(Tab.TYPED to 1, Tab.BLOCKED to 1), LearnedWordGroups.tabs(listOf(learned, learning), blockedCount = 1))
    }

    @Test
    fun `a single tab means no tab row at all`() {
        assertEquals(emptyList<Pair<Tab, Int>>(), LearnedWordGroups.tabs(listOf(learned), blockedCount = 0))
        assertEquals(emptyList<Pair<Tab, Int>>(), LearnedWordGroups.tabs(listOf(learning), blockedCount = 0))
    }
}
