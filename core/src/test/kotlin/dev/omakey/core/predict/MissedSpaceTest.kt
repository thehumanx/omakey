package dev.omakey.core.predict

import dev.omakey.core.predict.eval.TestLanguageModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Slips around the spacebar, the two worst kinds in the typing report of 2026-12-30. */
class MissedSpaceTest {
    private val index = AutocorrectIndex().apply { load(TestLanguageModel.load(), PersonalLanguageModel()) }

    @Test fun `a key above the spacebar typed for the space is one slip`() {
        assertEquals("did you", index.correct("didbyou", index.contextOf("what", null)))
        // Too close to "force" to choose unasked, but no longer turned into it.
        assertEquals(null, index.correct("forcme", index.contextOf("it", null)))
        assertTrue("for me" in index.alternatives("forcme", 6))
    }

    @Test fun `a one-letter word is offered and never silently lost`() {
        for ((typed, meant) in listOf("ihave" to "i have", "icalled" to "i called", "havea" to "have a", "iworked" to "i worked")) {
            assertTrue("$typed → ${index.alternatives(typed, 6)}", meant in index.alternatives(typed, 6))
            assertTrue("$typed → ${index.correct(typed)}", index.correct(typed) in listOf(null, meant))
        }
    }

    @Test fun `a doubled first letter is still just that`() = assertEquals("about", index.correct("aabout"))

    @Test fun `real words are not taken apart`() {
        for (word in listOf("about", "again", "ago", "idea", "invite", "combine", "anywhere", "scandal")) assertEquals(null, index.correct(word))
    }
}
