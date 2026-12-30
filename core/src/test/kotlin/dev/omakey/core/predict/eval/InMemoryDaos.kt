package dev.omakey.core.predict.eval

import dev.omakey.core.db.WordDao
import dev.omakey.core.db.WordEntity

/**
 * Pure-JVM stand-in for [WordDao], so the engine can be exercised without an Android device or
 * Robolectric. Query semantics mirror the `@Query` annotations in [dev.omakey.core.db.Daos] — a
 * fake that ranked or filtered differently from production would make every number the evaluation
 * harness prints a measurement of the fake.
 */
class InMemoryWordDao(seed: List<WordEntity> = emptyList()) : WordDao {
    private val byWord = LinkedHashMap<Pair<String, String>, WordEntity>().apply { seed.forEach { put(it.locale to it.word, it) } }

    val pairs = LinkedHashMap<Triple<String, String, String>, dev.omakey.core.db.WordPairEntity>()
    override suspend fun pairs(locale: String) = pairs.values.filter { it.locale == locale }
    override suspend fun pairCount() = pairs.size
    override suspend fun upsertPair(pair: dev.omakey.core.db.WordPairEntity) { pairs[Triple(pair.locale, pair.previous, pair.word)] = pair }
    override suspend fun deletePair(locale: String, previous: String, word: String) { pairs.remove(Triple(locale, previous, word)) }
    override suspend fun deletePairsWith(locale: String, word: String) { pairs.values.removeIf { it.locale == locale && (it.previous == word || it.word == word) } }
    override suspend fun deleteAllPairs() = pairs.clear()
    override suspend fun findExact(locale: String, word: String): WordEntity? = byWord[locale to word]

    override suspend fun upsert(word: WordEntity) { byWord[word.locale to word.word] = word }

    override suspend fun all(): List<WordEntity> = byWord.values.toList()

    override suspend fun count(): Int = byWord.size

    override suspend fun deleteAll() = byWord.clear()

    override suspend fun insertAll(words: List<WordEntity>) = words.forEach { byWord[it.locale to it.word] = it }

    override suspend fun allUserAdded(locale: String): List<WordEntity> = byWord.values.filter { it.isUserAdded && it.locale == locale }

    override suspend fun findAllLearned(query: String, limit: Int): List<WordEntity> =
        byWord.values.filter { it.isUserAdded && it.word.startsWith(query) }
            .sortedByDescending { it.lastUsedTimestamp }.take(limit)

    override suspend fun delete(locale: String, word: String) { byWord.remove(locale to word) }

    override suspend fun deleteAllUserAdded() { byWord.values.removeIf { it.isUserAdded } }

    override suspend fun setDisplay(locale: String, word: String, display: String?) {
        byWord[locale to word]?.let { byWord[locale to word] = it.copy(display = display) }
    }

    override suspend fun rename(locale: String, oldWord: String, newWord: String) {
        byWord.remove(locale to oldWord)?.let { byWord[locale to newWord] = it.copy(word = newWord) }
    }
}
