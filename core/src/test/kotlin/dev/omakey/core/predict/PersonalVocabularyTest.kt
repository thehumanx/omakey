package dev.omakey.core.predict

import dev.omakey.core.predict.eval.InMemoryWordDao
import dev.omakey.core.predict.eval.TestLanguageModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonalVocabularyTest {
    private val model = TestLanguageModel.load()
    private val personal = PersonalLanguageModel()
    private val index = AutocorrectIndex().apply { load(model, personal) }
    private val dao = InMemoryWordDao()
    private val engine = NgramPredictionEngine(model, dao, personal)
    private var lists = BlockedWords()
    private fun edit(removed: Boolean, change: (Set<String>) -> Set<String>) {
        lists = if (removed) lists.copy(removedByLocale = mapOf(EN to change(lists.removedOf(EN))))
        else lists.copy(byLocale = mapOf(EN to change(lists.of(EN))))
    }

    // Unconfined: the stored dictionary's writes finish before the next line.
    private val vocabulary = PersonalVocabulary(
        index, engine, localeId = { EN }, lists = { lists },
        block = { _, w -> edit(removed = false) { it + w } },
        remove = { _, w -> edit(removed = true) { it + w } },
        restore = { _, w -> edit(removed = true) { it - w } },
        scope = CoroutineScope(Dispatchers.Unconfined),
    )

    private fun stored(word: String) = runBlocking { dao.findExact(EN, word) }

    @Test fun `an unknown word is learned in memory and stored, and a second swipe forgets both`() {
        assertEquals(PersonalVocabulary.Toggle.LEARNED, vocabulary.toggle("bibek", "Bibek"))
        assertTrue(index.isUserAdded("bibek"))
        assertNotNull(stored("bibek"))
        assertEquals(PersonalVocabulary.Toggle.UNLEARNED, vocabulary.toggle("bibek", "Bibek"))
        assertFalse(index.isUserAdded("bibek"))
        assertNull(stored("bibek"))
    }

    @Test fun `a dictionary word is taken out, then put back`() {
        assertEquals(PersonalVocabulary.Toggle.REMOVED, vocabulary.toggle("amd", "amd"))
        assertEquals(setOf("amd"), lists.removedOf(EN))
        assertEquals(PersonalVocabulary.Toggle.RESTORED, vocabulary.toggle("amd", "amd"))
        assertEquals(emptySet<String>(), lists.removedOf(EN))
    }

    @Test fun `a removed word stops being a word for autocorrect`() {
        assertTrue(index.isKnown("amd"))
        vocabulary.toggle("amd", "amd")
        assertFalse(index.isKnown("amd"))
    }

    @Test fun `a common word is kept, and nothing is written`() {
        assertEquals(PersonalVocabulary.Toggle.KEPT_COMMON, vocabulary.toggle("the", "the"))
        assertEquals(BlockedWords(), lists)
        assertNull(stored("the"))
    }

    @Test fun `own capitals on a dictionary word keep that spelling`() {
        assertEquals(PersonalVocabulary.Toggle.SAVED_SPELLING, vocabulary.toggle("iphone", "iPhone"))
        assertEquals("iPhone", engine.spellingOf("iphone"))
    }

    @Test fun `never suggest blocks the word and forgets it if it was learned`() {
        vocabulary.toggle("bibek", "Bibek")
        vocabulary.neverSuggest("bibek")
        assertEquals(setOf("bibek"), lists.of(EN))
        assertFalse(index.isUserAdded("bibek"))
        assertNull(stored("bibek"))
    }

    @Test fun `never suggest on a dictionary word only blocks it`() {
        vocabulary.neverSuggest("hello")
        assertEquals(setOf("hello"), lists.of(EN))
        assertTrue(index.isKnown("hello"))
    }

    private companion object { const val EN = "en_US" }
}
