package dev.omakey.app.keyboard

import dev.omakey.app.keyboard.testing.KeyboardHarness
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.random.Random

/**
 * What still goes wrong, ranked: real sentences typed with one slip in about one word in six, one
 * kind of slip at a time, and what ends up in the text compared with what was meant. Printed
 * rather than pinned (the accuracy of the engine is pinned elsewhere); the limits here only catch
 * a collapse. Simulated slips, so the ranking is a guide, not a promise about real typing.
 */
class TypingReportTest {
    private class Tally {
        var slips = 0; var fixed = 0; var wrong = 0; var left = 0; var offered = 0; var good = 0; var damaged = 0
        val wrongs = HashMap<String, Int>(); val damages = HashMap<String, Int>(); val lefts = HashMap<String, Int>()
    }

    @Test fun `ranked list of what goes wrong`() {
        val sentences = Slips.sentences().drop(600).filter { it.size in 3..14 }
        val pool = Executors.newFixedThreadPool(4)
        val results = Slips.Kind.entries.map { kind -> pool.submit(Callable { kind to run(kind, sentences.shuffled(Random(kind.ordinal)).take(SENTENCES)) }) }.map { it.get() }
        pool.shutdown()
        val report = results.sortedByDescending { (_, t) -> (t.wrong + t.left).toDouble() / t.slips }.joinToString("\n") { (kind, t) ->
            "%-16s %4d slips: fixed %4.1f%%, left %4.1f%% (%4.1f%% offered), made worse %4.1f%%; correct words changed %.2f%% of %d\n".format(
                kind, t.slips, pct(t.fixed, t.slips), pct(t.left, t.slips), pct(t.offered, t.slips), pct(t.wrong, t.slips), pct(t.damaged, t.good), t.good,
            ) + "    worse: ${top(t.wrongs)}\n    left: ${top(t.lefts)}\n    changed: ${top(t.damages)}"
        }
        println(report)
        assertTrue(report, results.all { (_, t) -> t.slips > 50 && t.damaged < t.good / 50 })
    }

    private fun pct(n: Int, of: Int) = if (of == 0) 0.0 else 100.0 * n / of
    private fun top(m: Map<String, Int>) = m.entries.sortedByDescending { it.value }.take(12).joinToString { it.key + if (it.value > 1) "×${it.value}" else "" }

    private fun run(kind: Slips.Kind, sentences: List<List<String>>): Tally {
        val random = Random(7 + kind.ordinal)
        val tally = Tally()
        val board = KeyboardHarness()
        for (sentence in sentences) {
            board.openField("")
            var i = 0
            while (i < sentence.size) {
                val word = sentence[i]
                val before = board.text
                val next = sentence.getOrNull(i + 1)
                val slip = random.nextInt(6) == 0
                val (typed, meant) = when {
                    slip && kind == Slips.Kind.MISSED_SPACE && next != null && i + 2 < sentence.size -> word + next to "$word $next"
                    slip && kind == Slips.Kind.SPACE_AS_LETTER && next != null && i + 2 < sentence.size -> word + "bnvc".random(random) + next to "$word $next"
                    slip -> (Slips.apply(word, kind, random) ?: word) to word
                    else -> word to word
                }
                i += if (' ' in meant) 2 else 1
                if (kind == Slips.Kind.NEIGHBOUR && typed.length == word.length) typeWithPositions(board, typed, word, random) else board.type("$typed ")
                val got = board.text.removePrefix(before).trim()
                if (typed == meant) {
                    tally.good++
                    if (!got.equals(meant, true)) { tally.damaged++; tally.damages.merge("$meant→$got", 1, Int::plus) }
                    continue
                }
                tally.slips++
                when {
                    got.equals(meant, true) -> tally.fixed++
                    got.equals(typed, true) -> {
                        tally.left++
                        if (board.suggestions.any { it.equals(meant, true) }) tally.offered++
                        tally.lefts.merge("$typed($meant)", 1, Int::plus)
                    }
                    else -> { tally.wrong++; tally.wrongs.merge("$typed($meant)→$got", 1, Int::plus) }
                }
            }
        }
        board.close()
        return tally
    }

    /** The slipped letter landed just over the edge of its key, towards the one meant. */
    private fun typeWithPositions(board: KeyboardHarness, typed: String, meant: String, random: Random) {
        val keys = dev.omakey.core.predict.spatial.KeyboardGeometry.QWERTY
        for (i in typed.indices) {
            val at = keys.centerOf(typed[i])
            val aim = keys.centerOf(meant[i])
            if (at == null || aim == null) { board.type(typed[i].toString()); continue }
            val over = if (typed[i] == meant[i]) 0f else 0.25f + 0.2f * random.nextFloat()
            board.tapAt(typed[i], (aim.first - at.first) * over + 0.1f * (random.nextFloat() - 0.5f), (aim.second - at.second) * over + 0.1f * (random.nextFloat() - 0.5f))
        }
        board.space()
    }

    private companion object { const val SENTENCES = 500 }
}
