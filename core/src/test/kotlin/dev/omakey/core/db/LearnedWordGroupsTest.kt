package dev.omakey.core.db

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LearnedWordGroupsTest {
    private fun word(w: String, source: Int, uses: Float = 5f) = WordEntity(
        word = w, frequency = (uses * WordEntity.COUNT_SCALE).toInt(), isUserAdded = true,
        lastUsedTimestamp = 0, explicit = source != WordSource.TYPED, source = source,
    )

    @Test
    fun `added, then saved, then typed, each keeping the given order`() {
        val words = listOf(
            word("lol", WordSource.TYPED), word("bibek", WordSource.ADDED), word("iphone", WordSource.SAVED),
            word("gonna", WordSource.TYPED),
        )
        val groups = LearnedWordGroups.group(words)
        assertEquals(listOf(WordSource.ADDED, WordSource.SAVED, WordSource.TYPED), groups.map { it.source })
        assertEquals(listOf("lol", "gonna"), groups.last().words.map { it.word })
    }

    @Test
    fun `empty groups are left out, and every word is in exactly one`() {
        val words = listOf(word("lol", WordSource.TYPED), word("teh", WordSource.TYPED, uses = 1f))
        val groups = LearnedWordGroups.group(words)
        assertEquals(listOf(WordSource.TYPED), groups.map { it.source })
        assertEquals(words.size, groups.sumOf { it.words.size })
    }

    @Test
    fun `an unknown source from a newer build shows as added rather than vanishing`() =
        assertEquals(WordSource.ADDED, LearnedWordGroups.group(listOf(word("x", 9))).single().source)

    @Test
    fun `a typed word below the threshold is still learning`() {
        assertEquals(1, LearnedWordGroups.usesSoFar(word("teh", WordSource.TYPED, uses = 1f)))
        assertEquals(2, LearnedWordGroups.usesSoFar(word("teh", WordSource.TYPED, uses = 2.4f)))
        // Decayed below one use still reads as seen once, not zero.
        assertEquals(1, LearnedWordGroups.usesSoFar(word("teh", WordSource.TYPED, uses = 0.3f)))
    }

    @Test
    fun `learned, saved and added words are not marked`() {
        assertNull(LearnedWordGroups.usesSoFar(word("lol", WordSource.TYPED, uses = 3f)))
        assertNull(LearnedWordGroups.usesSoFar(word("iphone", WordSource.SAVED, uses = 1f)))
        assertNull(LearnedWordGroups.usesSoFar(word("bibek", WordSource.ADDED, uses = 1f)))
    }

    @Test
    fun `merging keeps the more deliberate source`() {
        assertEquals(WordSource.ADDED, WordSource.merged(WordSource.TYPED, WordSource.ADDED))
        assertEquals(WordSource.SAVED, WordSource.merged(WordSource.SAVED, WordSource.TYPED))
    }

    @Test
    fun `a word added in Settings is ADDED, even one already typed`() {
        val edit = LearnedWordEdits.Edit("bibek", "Bibek")
        assertEquals(WordSource.ADDED, LearnedWordEdits.added(null, edit, "en_US", 1).source)
        assertEquals(WordSource.ADDED, LearnedWordEdits.added(word("bibek", WordSource.TYPED), edit, "en_US", 1).source)
    }
}
