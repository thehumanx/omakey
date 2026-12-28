package dev.omakey.core.emoji

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The emoji names in `languages/<id>/emoji_keywords.tsv` that ship in the language packs. */
class PackEmojiKeywordsTest {
    private val languages: File = generateSequence(File("").absoluteFile) { it.parentFile }
        .map { File(it, "languages") }.first { it.isDirectory }

    private fun table(id: String) = EmojiSearch.parse(File(languages, "$id/emoji_keywords.tsv").readText())

    @Test
    fun `every pack language finds a cat, a pizza and a heart by its own words`() {
        val words = mapOf(
            "de_DE" to listOf("katze", "pizza", "herz"),
            "es_ES" to listOf("gato", "pizza", "corazón"),
            "fr_FR" to listOf("chat", "pizza", "cœur"),
            "it_IT" to listOf("gatto", "pizza", "cuore"),
            "ne_NP" to listOf("बिरालो", "पिज्जा", "मुटु"),
            "pl_PL" to listOf("kot", "pizza", "serce"),
            "pt_BR" to listOf("gato", "pizza", "coração"),
            "ru_RU" to listOf("кошка", "пицца", "сердце"),
            "tr_TR" to listOf("kedi", "pizza", "kalp"),
            "uk_UA" to listOf("кіт", "піца", "серце"),
        )
        val withKeywords = languages.listFiles()!!.filter { File(it, "emoji_keywords.tsv").isFile }.map { it.name }.toSet()
        assertEquals(words.keys, withKeywords)
        for ((id, queries) in words) {
            val search = table(id)
            assertTrue(id, search.entries.size > 1800)
            for ((query, expected) in queries.zip(listOf(setOf("🐱", "🐈"), setOf("🍕"), setOf("❤️", "💘", "💝", "💖")))) {
                val found = search.search(query, limit = 12)
                assertTrue("$id $query: $found", found.any { it in expected })
            }
        }
    }

    @Test
    fun `a Nepali word is matched whole, not by its bare consonants`() {
        // Its vowel signs are marks, not letters; splitting on them made "बिरालो" (cat) match any
        // emoji whose words have a ब, a र and a ल somewhere.
        val table = EmojiSearch.parse("🐱\tबिरालो\t\n🧱\tब र ल\t")
        assertEquals(listOf("🐱"), table.search("बिरालो"))
    }

    @Test
    fun `each table is listed in its pack's manifest`() {
        for (dir in languages.listFiles()!!.filter { File(it, "emoji_keywords.tsv").isFile }) {
            assertTrue(dir.name, "\"emojiKeywords\": \"emoji_keywords.tsv\"" in File(dir, "manifest.json").readText())
        }
    }
}
