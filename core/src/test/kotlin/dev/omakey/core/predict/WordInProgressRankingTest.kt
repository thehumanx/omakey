package dev.omakey.core.predict

import dev.omakey.core.predict.eval.InMemoryWordDao
import dev.omakey.core.predict.eval.TestLanguageModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The strip while a word is being typed, end to end on the real English model (2026-12-04 report:
 * "teach" offered reach, each, tech, tracy, yeah, track — not teach, not teacher). Completions, the
 * typed word and corrections are ranked on one scale; corrections used to go first, always.
 */
class WordInProgressRankingTest {
    private val model = TestLanguageModel.load()
    private val personal = PersonalLanguageModel()
    private val index = AutocorrectIndex().apply { load(model, personal) }
    private val composer = SuggestionComposer(index, NgramPredictionEngine(model, InMemoryWordDao(), personal, "en_US"))

    private fun strip(typed: String, context: String? = null): List<String> = runBlocking {
        val words = context?.split(" ")
        composer.forWordInProgress(typed, words?.last(), words?.getOrNull(words.size - 2)).words
    }

    private fun assertInTop(n: Int, word: String, typed: String, context: String? = null) {
        val s = strip(typed, context)
        assertTrue("$word in the top $n for \"$typed\": $s", word in s.take(n))
    }

    @Test fun `a word typed correctly is offered, with its completions`() {
        assertInTop(3, "teach", "teach")
        assertInTop(3, "teacher", "teach")
        assertInTop(3, "wanna", "wanna")
        assertFalse("tracy" in strip("teach"))
    }

    @Test fun `completions beat lookalike corrections`() {
        assertInTop(2, "computer", "comput")
        assertInTop(3, "interesting", "interes", "very")
        assertInTop(2, "beautiful", "beautif")
        assertInTop(2, "friend", "frien", "my")
    }

    @Test fun `typos are still fixed first`() {
        assertEquals("their", strip("thier").first())
        assertEquals("because", strip("becuase").first())
        assertEquals("people", strip("peopl").first())
        assertEquals("going", strip("goin", "i am").first())
        assertInTop(3, "hello", "helo")
    }

    @Test fun `completions follow the typed capitals`() {
        assertTrue(strip("Teach").take(3).all { it.first().isUpperCase() })
        assertTrue(strip("TEACH").take(3).all { it == it.uppercase() })
    }

    @Test fun `caps lock upper-cases whatever the strip shows`() {
        assertEquals(listOf("TEACHER", "I'M", "IPHONE"), WordCasing.forCapsLock(listOf("teacher", "I'm", "iPhone")))
    }
}
