package dev.omakey.core.predict

import dev.omakey.core.predict.eval.InMemoryWordDao
import dev.omakey.core.predict.eval.TestLanguageModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The bar once offered "sex, porn, gay, anal, lesbian" after "Hardc" (developer report, 2026-12-30). */
class ExplicitWordsTest {
    private val model = TestLanguageModel.load()
    private val personal = PersonalLanguageModel()
    private val engine = NgramPredictionEngine(model, InMemoryWordDao(), personal)
    private val index = AutocorrectIndex().apply { load(model, personal) }
    private val words = ExplicitWords.of("en_US")

    private fun after(word: String) = runBlocking { engine.suggestNext(null, word, "", 6) }
    private fun completing(prefix: String) = runBlocking { engine.suggestNext(null, null, prefix, 6) }

    @Test fun `no word in the dictionary is followed by an explicit guess`() {
        for (id in 0 until model.vocabularySize) {
            val word = model.wordAt(id)
            val guesses = after(word)
            assertTrue("$word → $guesses", guesses.none(words::isNeverGuessed))
        }
    }

    @Test fun `ordinary words are dropped only from a row that is porn already`() {
        assertTrue(after("hardcore").none { it in setOf("gay", "lesbian", "teen", "girls") })
        assertTrue("${after("black")}", "gay" in after("black") || "cat" in after("black"))
        assertTrue("marriage" in after("gay"))
    }

    @Test fun `an explicit word is not completed until it is typed or the user's own`() {
        assertFalse("porn" in completing("por"))
        assertTrue("porn" in completing("porn"))
        runBlocking { engine.saveWord("cocks") }
        assertTrue("cocks" in completing("coc"))
    }

    @Test fun `typing one is left alone, and swearing is still completed and fixed`() {
        for (word in listOf("porn", "sex", "fuck", "shit", "dick")) assertEquals(null, index.correct(word))
        assertTrue("fuck" in completing("fuc"))
        assertEquals("fuck", index.correct("fucj"))
    }

    @Test fun `a real word is never offered swearing instead`() {
        for (word in listOf("duck", "shut", "ship", "count", "witch", "as")) {
            val offered = index.alternatives(word, 6).filterNot { it.startsWith(word) }
            assertTrue("$word → $offered", offered.none(words::isNeverGuessed))
        }
    }

    @Test fun `every language has the international words, and lists are lookup form`() {
        assertTrue(ExplicitWords.of("xx_XX").isHidden("porn"))
        for (locale in listOf("en_GB", "de_DE", "es_ES", "fr_FR", "it_IT", "pl_PL", "pt_BR", "ru_RU", "tr_TR", "uk_UA", "ne_NP")) {
            assertTrue(locale, ExplicitWords.of(locale).isHidden("porno"))
        }
        assertFalse(ExplicitWords.of("fr_FR").isHidden("salopette"))
        assertFalse(ExplicitWords.of("es_ES").isNeverGuessed("corrida"))
    }
}
