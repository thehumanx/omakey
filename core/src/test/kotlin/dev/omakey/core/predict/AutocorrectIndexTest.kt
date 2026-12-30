package dev.omakey.core.predict

import dev.omakey.core.predict.eval.TestLanguageModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Exercises correction against the **real shipping language model** rather than a synthetic
 * hundred-word dictionary.
 *
 * The previous version of these tests built a fake vocabulary per case, which let each one state
 * an exact expected string. That isolation turned out to be a liability: it meant the suite could
 * pass in full while the actual bundled data was ordered alphabetically, because no test ever
 * touched the shipped asset. Assertions here are correspondingly framed as properties that must
 * hold of any usable English model ("teh" is "the"; a correctly-spelled word is left alone) rather
 * than as exact outputs of a fixture.
 */
class AutocorrectIndexTest {

    private lateinit var index: AutocorrectIndex

    @Before
    fun setUp() {
        index = AutocorrectIndex().apply { load(TestLanguageModel.load(), PersonalLanguageModel()) }
    }

    @Test
    fun `corrects a transposition to the obvious word`() {
        assertEquals("the", index.correct("teh"))
    }

    @Test
    fun `corrects common human misspellings`() {
        assertEquals("receive", index.correct("recieve"))
        assertEquals("definitely", index.correct("definately"))
        assertEquals("believe", index.correct("beleive"))
        // Ranked first, but "desperate" is too close behind for a silent change: offered instead.
        assertEquals("separate", topCandidate("seperate"))
    }

    /** What [AutocorrectIndex.correct] would pick if its confidence gates let it act — for the
     * tests about *reaching* and *ranking* the right word, which the gates are not about. */
    private fun topCandidate(typed: String, context: AutocorrectIndex.Context = AutocorrectIndex.Context.NONE): String? =
        index.rankedCorrections(typed, context).firstOrNull()?.text

    /**
     * A word the vocabulary does not hold is far more often a name, a brand or slang than a typo,
     * so it is only changed when the correction is clearly better than leaving it. Before the
     * confidence gates every one of these was rewritten — the "autocorrect changes my words into
     * different words" reports — and 82% of the unknown words in the evaluation corpus with them.
     */
    @Test
    fun `leaves names, slang and jargon the vocabulary lacks alone`() {
        for (word in listOf("bibek", "Bibek", "priya", "rohan", "zoya", "omakey", "lmao", "airpods", "refinancing", "passcode", "noncompete", "namaste")) {
            assertNull("$word was changed", index.correct(word))
        }
    }

    @Test
    fun `does not guess between two equally good readings`() {
        // "home" (g→h) and "gone" (m→n) are each one neighbouring-key slip away.
        assertNull(index.correct("gome"))
        assertEquals("home", topCandidate("gome"))
        // Context that settles it lets the correction through.
        assertEquals("home", index.correct("gome", index.contextOf("go", null)))
    }

    /** Reddit, 2026-12-30: "noce" was left alone, "once" being close behind "nice". */
    @Test
    fun `a strong guess needs only a small lead`() {
        assertEquals("nice", index.correct("noce"))
        assertEquals("nice", index.correct("noce", index.contextOf("a", "have")))
    }

    @Test
    fun `a slip that is a rare dictionary word is fixed`() {
        for (typed in listOf("gere", "thar")) assertTrue("$typed is in the dictionary", index.isKnown(typed))
        assertEquals("here", index.correct("gere", index.contextOf("am", "i")))
        assertEquals("that", index.correct("thar", index.contextOf("think", "i")))
    }

    @Test
    fun `rare words that were meant stay`() {
        for (word in listOf("GPU", "celt", "pave", "nave", "parr", "rickets", "stricture", "tithe")) {
            assertNull(word, index.correct(word))
        }
    }

    @Test
    fun `other languages need a clearer case to change a rare word, English (UK) doesn't`() {
        assertEquals(3f, dev.omakey.core.pack.ProfileSpec(script = dev.omakey.core.locale.Script.LATIN, hasCase = true).toProfile().rareWordLead)
        val english = dev.omakey.core.locale.LanguageProfile.English
        assertEquals(english.rareWordLead, english.withRespellings(mapOf("color" to "colour")).rareWordLead)
    }

    @Test
    fun `the next word shows a real word was a typo`() {
        assertEquals("good", index.recheck("food", index.contextOf("a", null), "idea"))
        assertEquals("not", index.recheck("nor", index.contextOf("i", "am"), "sure"))
        assertEquals("form", index.recheck("corm", index.contextOf("the", "in"), "of"))
        assertEquals("of", index.recheck("pf", index.contextOf("part", null), "the"))
    }

    @Test
    fun `words that fit the next one are not questioned`() {
        for ((word, next) in listOf("can" to "you", "big" to "fan", "good" to "day", "form" to "of", "from" to "the", "of" to "the"))
            assertNull(word, index.recheck(word, index.contextOf(null, null), next))
        // Nothing to go by: the next word is unknown.
        assertNull(index.recheck("food", index.contextOf("a", null), "zzqx"))
    }

    @Test
    fun `a word the user taught is never questioned`() {
        index.learn("corm")
        assertNull(index.recheck("corm", index.contextOf("the", "in"), "of"))
    }

    @Test
    fun `a rare word the user taught is never fixed`() {
        index.learn("gere")
        assertNull(index.correct("gere", index.contextOf("am", "i")))
    }

    @Test
    fun `does not correct an already-known word`() {
        assertNull(index.correct("help"))
        assertNull(index.correct("keyboard"))
    }

    @Test
    fun `does not correct a word with no close common candidate`() {
        assertNull(index.correct("qwzxjv"))
    }

    @Test
    fun `ignores words shorter than the minimum length`() {
        assertNull(index.correct("ab"))
    }

    /**
     * The first letter is a letter like any other.
     *
     * This was a documented limitation for a long time: candidates were the vocabulary words
     * sharing the typed word's exact first letter, so a slip at position 0 put the intended word in
     * a range that was never scanned. Cases are grouped by which of the four position-0 error types
     * they exercise, because each one is reached by a different part of the candidate generation
     * and a regression in one would otherwise hide behind the others.
     *
     * Deliberately not just "qccount" — that was the reported symptom, and a fix that only moved
     * that one string would be indistinguishable from a fix that works.
     */
    @Test
    fun `corrects a word whose first letter was typed on an adjacent key`() {
        assertEquals("account", index.correct("qccount")) // q sits directly above a
        assertEquals("apple", index.correct("wpple"))
        assertEquals("world", index.correct("qorld"))
        assertEquals("home", topCandidate("gome")) // tied with "gone" without context: see above
        assertEquals("call", index.correct("xall"))
        assertEquals("people", index.correct("oeople"))
    }

    @Test
    fun `corrects a first-letter transposition`() {
        // The long-standing worked example of the limitation: "the" is one transposition from
        // "hte" but starts with a different letter, so it used to resolve to "he".
        assertEquals("the", index.correct("hte"))
    }

    @Test
    fun `corrects a word whose first letter was never typed`() {
        assertEquals("account", topCandidate("ccount")) // "count" is close behind, so offered, not applied
        assertEquals("hello", index.correct("ello"))
    }

    @Test
    fun `does not substitute a first letter from across the keyboard`() {
        // The prune was narrowed, not removed: a first-letter *substitution* is only considered
        // between keys that physically touch. "z" is nowhere near "a", so the "qccount" fix must
        // not generalise into "any first letter goes" — that version was measured and made the
        // engine worse.
        //
        // Not asserted as null: "zccount" legitimately reaches "count" by dropping the stray "z",
        // which is the insertion route doing its job and has nothing to do with adjacency. The
        // claim under test is specifically that the "a" range is not scanned from a typed "z".
        assertNotEquals("account", index.correct("zccount"))
    }

    @Test
    fun `leaves correctly typed words alone despite the wider candidate set`() {
        // The guard that matters most: a wider search must not start rewriting valid words.
        assertNull(index.correct("very"))
        assertNull(index.correct("people"))
        assertNull(index.correct("dinner"))
    }

    @Test
    fun `learn marks a word as known so it is never corrected away`() {
        assertEquals("receive", index.correct("recieve"))
        index.learn("recieve")
        assertNull(index.correct("recieve"))
        index.unlearn("recieve")
        assertEquals("receive", index.correct("recieve"))
    }

    @Test
    fun `unlearn refuses to touch a word from the bundled vocabulary`() {
        // Otherwise a second swipe-up on an ordinary word would quietly turn autocorrect against
        // it for the rest of the session.
        assertFalse(index.isUserAdded("cat"))
        index.unlearn("cat")
        assertTrue(index.isKnown("cat"))
    }

    @Test
    fun `splits two concatenated words missing a space`() {
        assertEquals("this is", index.correct("thisis"))
    }

    @Test
    fun `splits with one stray character where the space should have been`() {
        // "this" + a fat-fingered 'b' where the spacebar should have been + "is".
        // Ranked first; a stray letter on top of a missing space is too costly to apply silently.
        assertEquals("this is", topCandidate("thisbis"))
    }

    @Test
    fun `prefers an obvious single-word typo fix over a coincidental split`() {
        // "helko" is one edit from "hello", but also splits into two individually common short
        // words. The single-word fix has to win.
        assertEquals("hello", index.correct("helko"))
    }

    @Test
    fun `scores a split as a whole sequence, not by its weaker half`() {
        // Both of these were mangled by the earlier scoring, which compared a split's weaker half
        // against the single-word candidate — not a like-for-like comparison, since a split gets
        // to explain the same letters with two words. "seperate" became "see rate" and "wierd"
        // became "ie rd".
        assertEquals("separate", topCandidate("seperate"))
        assertEquals("weird", topCandidate("wierd"))
    }

    @Test
    fun `corrects a two-edit typo when no one-edit candidate exists`() {
        // Reaches the distance-2 fallback at all. Deliberately not asserting a specific word: the
        // tie between "keyboard" and "keyword" (equal edit distance) is broken by the combined
        // channel + language score, which is sensitive to tuning in a way this test should not
        // pin down. The comment here used to claim it resolved to "keyword"; it resolves to
        // "keyboard", and had done since the noisy-channel scoring landed.
        assertNotNull(index.correct("keynaord"))
    }

    // "plotholes" is two words in the dictionary ("plot holes"), and "plotholws" adds a slip on
    // top of the missing space (developer report, 2026-12-20): both used to get no choices at all.
    @Test
    fun `a missing space with one slipped key still finds the two words`() {
        assertEquals("plot holes", topCandidate("plotholes"))
        assertEquals("plot holes", topCandidate("plotholws"))
        assertTrue("plot holes" in index.alternatives("plotholws", limit = 3))
    }

    @Test
    fun `a slip in a split is offered, never applied by itself`() {
        assertNull(index.correct("plotholws"))
    }

    @Test
    fun `does not split when one half is not a real word`() {
        assertNull(index.correct("helloqwzxjv"))
    }

    @Test
    fun `realWordNeighbors finds valid words one edit away from another valid word`() {
        // "thus" is itself real (correct() refuses to touch it), but "this" is still a valid
        // one-edit neighbour for a context-aware caller to weigh.
        assertTrue(index.realWordNeighbors("thus").contains("this"))
    }

    @Test
    fun `contractionFor returns curated apostrophe fixes and null otherwise`() {
        assertEquals("I'm", index.contractionFor("im"))
        assertEquals("we've", index.contractionFor("weve"))
        assertEquals("don't", index.contractionFor("dont"))
        assertEquals("should've", index.contractionFor("shouldve"))
        assertNull(index.contractionFor("hello"))
    }

    @Test
    fun `contractionFor fuzzy-matches a typo of a contraction`() {
        // "shoudve" is "shouldve" missing the 'l'.
        assertEquals("should've", index.contractionFor("shoudve"))
        // "dont" is below MIN_FUZZY_CONTRACTION_LENGTH, so a typo of it isn't fuzzy-matched —
        // short keys are exact-match only, to avoid colliding with unrelated short words.
        assertNull(index.contractionFor("dnot"))
    }

    @Test
    fun `alternatives surfaces contractions for short words below the general min length`() {
        // "im"/"id" are 2 letters, below MIN_LENGTH — the contraction lookup must not be gated out.
        assertTrue(index.alternatives("im", limit = 5).contains("I'm"))
        assertTrue(index.alternatives("id", limit = 5).contains("I'd"))
    }

    @Test
    fun `isKnown reflects the bundled vocabulary and learned words`() {
        assertTrue(index.isKnown("hello"))
        assertFalse(index.isKnown("zzzznotaword"))
        index.learn("zzzznotaword")
        assertTrue(index.isKnown("zzzznotaword"))
        assertTrue(index.isUserAdded("zzzznotaword"))
    }

    @Test
    fun `alternatives offers a contraction even though the bare word is already valid`() {
        // "well" is a perfectly real word — correct() would never touch it — but "we'll" is worth
        // offering to swipe to, since only the user knows which was meant.
        assertTrue(index.alternatives("well", 6).contains("we'll"))
    }

    @Test
    fun `alternatives finds close real-word neighbours even for an already-valid word`() {
        assertTrue(index.alternatives("well", 6).contains("wall"))
    }

    @Test
    fun `alternatives leads with the correction when the word is not real`() {
        assertEquals("receive", index.alternatives("recieve", 6).first())
    }

    @Test
    fun `alternatives offers several cyclable candidates, all real words`() {
        // The strip is browsable, so breadth matters — but every entry still has to be something
        // the user recognises, or swiping through it is worse than useless.
        val alternatives = index.alternatives("helo", 6)
        assertTrue(alternatives.size > 1)
        assertTrue(alternatives.contains("hello"))
        // Splits read as two words; everything else must be a word the vocabulary knows.
        assertTrue(alternatives.all { candidate -> candidate.split(" ").all { index.isKnown(it) } })
    }

    @Test
    fun `alternatives respects the limit`() {
        assertEquals(2, index.alternatives("cat", 2).size)
    }

    @Test
    fun `a word learned just by typing it can be unlearned, a bundled word cannot`() {
        // Reported as swipe-up "sometimes working": a word typed often enough to be learned was
        // trusted by autocorrect, yet a swipe up on it neither learned nor unlearned anything.
        val personal = PersonalLanguageModel()
        val learning = AutocorrectIndex().apply { load(TestLanguageModel.load(), personal) }
        repeat(PersonalLanguageModel.IMPLICIT_TRUST_THRESHOLD.toInt()) { personal.record("bibek", explicit = false) }

        assertTrue(learning.isKnown("bibek"))
        assertTrue(learning.isUserAdded("bibek"))
        learning.unlearn("bibek")
        assertFalse(learning.isKnown("bibek"))

        repeat(PersonalLanguageModel.IMPLICIT_TRUST_THRESHOLD.toInt()) { personal.record("keyboard", explicit = false) }
        assertFalse(learning.isUserAdded("keyboard"))
    }

    @Test
    fun `a two-letter typo is offered fixes, never changed into one`() {
        // Developer report: "wt are", delete "are", swipe down gave "the" — "wt" had nothing to
        // swipe to, so the swipe typed a next-word guess.
        val fixes = index.alternatives("wt", 6)
        assertTrue(fixes.toString(), fixes.any { it == "we" || it == "it" || it == "at" })
        assertEquals(null, index.correct("wt"))
    }

    @Test
    fun `a two-letter slip typed often keeps its fixes, one saved on purpose doesn't`() {
        val personal = PersonalLanguageModel()
        val learning = AutocorrectIndex().apply { load(TestLanguageModel.load(), personal) }
        repeat(PersonalLanguageModel.IMPLICIT_TRUST_THRESHOLD.toInt()) { personal.record("yo", explicit = false) }
        val fixes = learning.alternatives("yo", 6, learning.contextOf("have", null))
        assertTrue(fixes.toString(), "to" in fixes)
        assertEquals(null, learning.correct("yo"))
        personal.record("yo", explicit = true)
        assertEquals(emptyList<String>(), learning.alternatives("yo", 6, learning.contextOf("have", null)))
    }

    @Test
    fun `a two-letter word that is a word gets no fixes`() {
        assertTrue(index.alternatives("to", 6).none { it == "go" || it == "do" })
    }

    @Test
    fun `a lone o or j becomes i, a chat letter stays`() {
        // Reddit report, 2026-12-17: "o", "u" or "j" for "I" was never corrected.
        assertEquals("i", index.correct("o"))
        assertEquals("i", index.correct("j"))
        assertEquals(null, index.correct("u"))
        assertEquals(null, index.correct("k"))
        // Typed with shift, it's meant: "type O".
        assertEquals(null, index.correct("O"))
        // Still offered, to swipe to.
        assertTrue("i" in index.alternatives("u", 6))
    }

    @Test
    fun `an unknown two-letter word gets a clear fix, a real one is left alone`() {
        assertEquals("is", index.correct("js"))
        assertEquals("it", index.correct("jt"))
        assertEquals(null, index.correct("ot"))
        assertEquals(null, index.correct("JS"))
    }

    // Reddit, 2026-12-20: "amd" is a dictionary word, so typing it for "and" was never fixed.
    // Swiping up on it removes it; removed, it is a typo like any other.
    @Test
    fun `a word removed from the dictionary is corrected like a typo`() {
        assertTrue(index.isKnown("amd"))
        assertNull(index.correct("amd"))
        index.removedWords = { setOf("amd") }
        assertFalse(index.isKnown("amd"))
        assertEquals("and", index.correct("amd"))
    }

    @Test
    fun `a removed word is never a correction`() {
        index.removedWords = { setOf("and") }
        assertNotEquals("and", index.correct("anf"))
        assertFalse(index.alternatives("anf", 5).contains("and"))
    }

    @Test
    fun `the most common words are marked as such and rare ones are not`() {
        assertTrue(index.isCommon("the"))
        assertTrue(index.isCommon("and"))
        assertFalse(index.isCommon("amd"))
        assertFalse(index.isCommon("zzqx"))
    }

    // A pack's neverProduce list (Turkish: vulgar i-forms of clean ı-words). "the" stands in for
    // such a word because the English test model knows it.
    private fun guarded(): AutocorrectIndex {
        val english = dev.omakey.core.locale.LanguageProfile.English
        val profile = dev.omakey.core.pack.ProfileSpec(
            script = english.script, hasCase = true, neverProduce = listOf("The"),
        ).toProfile()
        return AutocorrectIndex().apply { load(TestLanguageModel.load(), PersonalLanguageModel(), profile) }
    }

    @Test
    fun `a never-produce word is never a correction`() {
        val index = guarded()
        assertNotEquals("the", index.correct("teh"))
        assertFalse("the" in index.alternatives("teh", limit = 6))
    }

    @Test
    fun `a never-produce word is never offered while typing`() {
        val index = guarded()
        assertFalse("the" in index.rankInProgress("th", listOf("the", "they"), 6).words)
    }

    private fun guarding(word: String, personal: PersonalLanguageModel = PersonalLanguageModel()): AutocorrectIndex {
        val english = dev.omakey.core.locale.LanguageProfile.English
        val profile = dev.omakey.core.pack.ProfileSpec(script = english.script, hasCase = true, neverProduce = listOf(word)).toProfile()
        return AutocorrectIndex().apply { load(TestLanguageModel.load(), personal, profile) }
    }

    @Test
    fun `a never-produce word is not reached through a digit read as a letter`() {
        assertEquals("the look-alike reading of th1s", "this", AutocorrectIndex().apply { load(TestLanguageModel.load(), PersonalLanguageModel()) }.correct("th1s"))
        assertNotEquals("this", guarding("this").correct("th1s"))
    }

    @Test
    fun `a never-produce word the user trusts is left alone`() {
        // Review, 2026-12-21: someone who means the word would otherwise undo it every time.
        assertEquals("typed, a guarded word is open to correction", "receive", guarding("recieve").correct("recieve"))
        val personal = PersonalLanguageModel().apply { record("recieve", explicit = true) }
        assertEquals(null, guarding("recieve", personal).correct("recieve"))
    }
}
