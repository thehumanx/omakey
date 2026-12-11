package dev.omakey.core.emoji

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Runs against the real bundled table, so a regenerated asset that loses common searches fails. */
class EmojiSearchTest {

    private val search = EmojiSearch.parse(File("src/main/assets/emoji_keywords.tsv").readText())

    @Test
    fun `a pack's own names find emoji, and English still works`() {
        val local = EmojiSearch.parse("🐱\tcara de gato\tgato|mascota\n")
        val both = EmojiSearch.merged(local, search)
        assertTrue(both.search("gato").first() == "🐱")
        assertTrue(both.search("cat").contains("🐱"))
    }

    @Test
    fun `slang keywords find the face`() {
        assertTrue(search.search("lol").contains("😂"))
    }

    @Test
    fun `a whole name ranks its emoji first`() {
        assertEquals("🐈", search.search("cat").first())
        assertEquals("❤️", search.search("red heart").first())
    }

    @Test
    fun `a partly typed word already matches`() {
        assertTrue(search.search("hap").contains("😀"))
        assertTrue(search.search("thumbs u").contains("👍"))
    }

    @Test
    fun `every word of the query has to match`() {
        val results = search.search("cat heart")
        assertTrue(results.isNotEmpty())
        assertTrue("🐶" !in results)
        assertTrue("😻" in results)
    }

    @Test
    fun `flags are found by country`() {
        assertEquals("🇮🇳", search.search("india").first())
    }

    @Test
    fun `case and punctuation are ignored`() {
        assertEquals(search.search("cat"), search.search("  CAT! "))
    }

    @Test
    fun `nothing for a blank or unknown query`() {
        assertEquals(emptyList<String>(), search.search("   "))
        assertEquals(emptyList<String>(), search.search("qzxqzx"))
    }

    @Test
    fun `fully qualified forms, no skin tone variants`() {
        val all = search.search("hand", limit = 1000)
        assertTrue(all.none { e -> e.codePoints().anyMatch { it in 0x1F3FB..0x1F3FF } })
        // CLDR keys drop U+FE0F; the table restores it so the inserted emoji renders as emoji.
        assertTrue(search.search("keycap #").contains("#️⃣"))
    }

    @Test
    fun `results are capped`() {
        assertEquals(5, search.search("face", limit = 5).size)
    }
}
