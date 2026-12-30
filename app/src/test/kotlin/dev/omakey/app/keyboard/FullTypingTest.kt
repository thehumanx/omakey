package dev.omakey.app.keyboard

import dev.omakey.app.keyboard.testing.KeyboardHarness
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Callable
import java.util.concurrent.Executors

class FullTypingTest {
    private val setups: List<Triple<String, Boolean, KeyboardHarness.Settings.() -> Unit>> = listOf(
        Triple("choices on the keys", true) {},
        Triple("choices in the bar", true) { prediction.setCandidatesOnKeys(false) },
        Triple("autocorrect off", false) {},
        Triple("all punctuation help on", true) {
            autocorrect.setAutoSpaceAfterPunctuation(true); autocorrect.setDoubleTapSpaceForPeriod(true)
            autocorrect.setCurlyQuotes(true); autocorrect.setSmartDashes(true)
        },
    )

    @Test fun `what must always hold while typing does`() {
        val sentences = Slips.sentences()
        val pool = Executors.newFixedThreadPool(4)
        val results = setups.mapIndexed { i, (name, autocorrect, configure) ->
            pool.submit(Callable {
                val check = FullTypingCheck(seed = 100 + i, configure = configure, autocorrect = autocorrect)
                check.run(sentences.drop(i * 150).take(150))
                name to check
            })
        }.map { it.get() }
        pool.shutdown()
        val report = results.joinToString("\n") { (name, check) ->
            "$name: ${check.actions} actions, ${check.broken.size} broken\n" + check.broken.groupBy { it.rule }.entries.sortedByDescending { it.value.size }
                .joinToString("\n") { (rule, all) -> "  ${all.size} × $rule\n" + all.take(4).joinToString("\n") { "      ${it.detail}" } }
        }
        println(report)
        assertTrue(report, results.all { it.second.broken.isEmpty() })
    }
}
