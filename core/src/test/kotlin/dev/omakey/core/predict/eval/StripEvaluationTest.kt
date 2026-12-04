package dev.omakey.core.predict.eval

import dev.omakey.core.predict.AutocorrectIndex
import dev.omakey.core.predict.NgramPredictionEngine
import dev.omakey.core.predict.PersonalLanguageModel
import dev.omakey.core.predict.SuggestionComposer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The strip *while a word is being typed* (the evaluator measures finished-word corrections), old
 * merge vs the single ranking (2026-12-04). "Visible" is the first three slots, what the strip
 * shows without swiping. Prints the table; the floors keep the gains from slipping back.
 */
class StripEvaluationTest {
    private val model = TestLanguageModel.load()
    private val personal = PersonalLanguageModel()
    private val index = AutocorrectIndex().apply { load(model, personal) }
    private val engine = NgramPredictionEngine(model, InMemoryWordDao(), personal, "en_US")
    private val composer = SuggestionComposer(index, engine)

    private fun new(typed: String, prev: String?, before: String?) = runBlocking { composer.forWordInProgress(typed, prev, before).words }

    /** What the strip was before: every correction, then completions. */
    private fun old(typed: String, prev: String?, before: String?): List<String> = runBlocking {
        val ctx = index.contextOf(prev, before)
        val alts = composer.alternatives(typed, ctx)
        val pred = engine.suggestNext(before, prev, typed, 6)
        (alts + pred.filterNot { p -> alts.any { it.equals(p, ignoreCase = true) } }).take(6)
    }

    private class Tally { var n = 0; var hit = 0; var saved = 0L; var letters = 0L
        fun pct(x: Int) = "%.1f%%".format(100.0 * x / n.coerceAtLeast(1)) }

    @Test fun compare() {
        val sentences = EvalCorpus.sentences(400)
        val strips = listOf("old" to ::old, "new" to ::new)
        val completion = strips.associate { it.first to Tally() }
        val exact = strips.associate { it.first to Tally() }
        for (s in sentences) for ((i, w) in s.withIndex()) {
            if (w.length < 5 || index.isKnown(w).not()) continue
            val prev = s.getOrNull(i - 1); val before = s.getOrNull(i - 2)
            for ((name, strip) in strips) {
                val c = completion.getValue(name); c.n++; c.letters += w.length
                val k = (2 until w.length).firstOrNull { k -> w in strip(w.substring(0, k), prev, before).take(3) }
                if (k != null) { c.hit++; c.saved += w.length - k }
                val e = exact.getValue(name); e.n++
                if (w in strip(w, prev, before).take(3)) e.hit++
            }
        }
        val typos = EvalCorpus.spellErrors(1200).filter { index.isKnown(it.correct) && !index.isKnown(it.typo) }
        val typoFirst = strips.associate { it.first to Tally() }
        val typoTop3 = strips.associate { it.first to Tally() }
        for (p in typos) for ((name, strip) in strips) {
            val got = strip(p.typo, null, null)
            typoFirst.getValue(name).apply { n++; if (got.firstOrNull() == p.correct) hit++ }
            typoTop3.getValue(name).apply { n++; if (p.correct in got.take(3)) hit++ }
        }
        val table = buildString {
            appendLine("STRIP                                    old      new")
            fun row(label: String, t: Map<String, Tally>, f: (Tally) -> String) =
                appendLine("STRIP ${label.padEnd(34)} ${f(t.getValue("old")).padEnd(8)} ${f(t.getValue("new"))}")
            row("word reached in visible 3 (any prefix)", completion) { it.pct(it.hit) }
            row("letters saved / word letters", completion) { "%.1f%%".format(100.0 * it.saved / it.letters) }
            row("typed word offered back in visible 3", exact) { it.pct(it.hit) }
            row("typo -> intended word first", typoFirst) { it.pct(it.hit) }
            row("typo -> intended word in visible 3", typoTop3) { it.pct(it.hit) }
            appendLine("STRIP (${completion.getValue("new").n} words, ${typos.size} typos)")
        }
        println(table)
        assertTrue(table, completion.getValue("new").saved >= completion.getValue("old").saved)
        assertTrue(table, exact.getValue("new").hit >= exact.getValue("old").hit)
        assertTrue(table, typoFirst.getValue("new").hit * 100 >= typoFirst.getValue("old").hit * 98)
    }
}
