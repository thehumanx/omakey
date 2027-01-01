package dev.omakey.core.predict.eval

import dev.omakey.core.predict.lm.LanguageModel
import dev.omakey.core.locale.ModelSource
import dev.omakey.core.pack.PackInstaller
import dev.omakey.core.predict.AutocorrectIndex
import dev.omakey.core.predict.PersonalLanguageModel
import dev.omakey.core.predict.spatial.KeyboardGeometry
import dev.omakey.core.predict.spatial.TouchTrace
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.random.Random

/** "Stronger autocorrect" against the usual one, on the same simulated typing with its tap positions.
 * The sweep that chose its limits is on [AutocorrectIndex]'s `STRONGER`. */
class StrongerAutocorrectTest {
    @get:Rule val temp = TemporaryFolder()

    private class Language(val index: AutocorrectIndex, val geometry: KeyboardGeometry, val sentences: List<List<String>>)
    private class Typed(val word: String, val typed: String, val taps: TouchTrace.Taps, val before: String?, val beforeThat: String?)
    private data class Rates(val fixed: Double, val wrong: Double, val damaged: Double) {
        override fun toString() = "fixed %4.1f wrong %4.1f damaged %.2f".format(fixed, wrong, damaged)
    }

    private fun english() = Language(
        AutocorrectIndex().apply { load(TestLanguageModel.load(), PersonalLanguageModel()) }, KeyboardGeometry.QWERTY, EvalCorpus.sentences(),
    )

    private fun pack(id: String): Language {
        val zip = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "build/packs") }.firstOrNull { it.isDirectory }
            ?.listFiles()?.filter { it.name.startsWith("$id-") && it.name.endsWith(".zip") }?.maxByOrNull { it.name }
        assumeTrue("no built $id pack in build/packs", zip != null)
        val locale = PackInstaller(temp.newFolder("languages")).install(zip!!)
        val geometry = KeyboardGeometry.from(locale.letterLayout, locale.profile::isWordChar)
        val model = LanguageModel.load(File((locale.languageModel as ModelSource.File).path))
        val lines = File(javaClass.classLoader!!.getResource("eval/$id/sentences.txt")!!.toURI()).readLines()
        return Language(
            AutocorrectIndex().apply { load(model, PersonalLanguageModel(), locale.profile, geometry) },
            geometry, lines.filter { it.isNotBlank() }.map { it.trim().split(' ') },
        )
    }

    /** The sentences typed with Gaussian taps, [noise] key widths wide. */
    private fun type(language: Language, noise: Float, words: Int): List<Typed> {
        val random = Random(2027)
        val geometry = language.geometry
        val out = ArrayList<Typed>()
        for (sentence in language.sentences.shuffled(random)) for ((i, word) in sentence.withIndex()) {
            if (out.size >= words) return out
            val centers = word.map { geometry.centerOf(it) ?: return@map null }
            if (word.length < 2 || centers.any { it == null }) continue
            val xs = FloatArray(word.length) { centers[it]!!.first + random.gaussian() * noise }
            val ys = FloatArray(word.length) { centers[it]!!.second + random.gaussian() * noise }
            val typed = String(CharArray(word.length) { at -> geometry.keys.minBy { geometry.squaredDistanceFromPoint(xs[at], ys[at], it) } })
            out += Typed(word, typed, TouchTrace.Taps(xs, ys), sentence.getOrNull(i - 1), sentence.getOrNull(i - 2))
        }
        return out
    }

    private fun Random.gaussian(): Float =
        (kotlin.math.sqrt(-2.0 * kotlin.math.ln(1.0 - nextDouble())) * kotlin.math.cos(2 * Math.PI * nextDouble())).toFloat()

    private fun rates(index: AutocorrectIndex, typed: List<Typed>): Rates {
        var slips = 0; var fixed = 0; var wrong = 0; var good = 0; var damaged = 0
        for (t in typed) {
            val got = index.correct(t.typed, index.contextOf(t.before, t.beforeThat), t.taps)?.lowercase() ?: t.typed
            if (t.typed == t.word) { good++; if (got != t.word) damaged++; continue }
            slips++
            if (got == t.word) fixed++ else if (got != t.typed) wrong++
        }
        return Rates(100.0 * fixed / slips, 100.0 * wrong / slips, 100.0 * damaged / good)
    }

    /**
     * [fixed]: how many more of the words typed fast it must fix, in points. Wrong fixes may rise by
     * two points at most, and correct words changed stay under a quarter of a percent.
     */
    private fun check(name: String, language: Language, fixed: Double) {
        val fast = type(language, FAST, 2000); val light = type(language, LIGHT, 2000); val clean = type(language, 0f, 6000)
        fun all(stronger: Boolean): List<Rates> {
            language.index.stronger = { stronger }
            return listOf(rates(language.index, light), rates(language.index, fast), rates(language.index, clean))
        }
        val usual = all(false); val stronger = all(true)
        val report = "$name usual: light ${usual[0]}, fast ${usual[1]}, correct words changed %.3f\n".format(usual[2].damaged) +
            "$name stronger: light ${stronger[0]}, fast ${stronger[1]}, correct words changed %.3f".format(stronger[2].damaged)
        println(report)
        assertTrue(report, stronger[1].fixed >= usual[1].fixed + fixed && stronger[0].fixed > usual[0].fixed + 2)
        assertTrue(report, (0..1).all { stronger[it].wrong <= usual[it].wrong + 2 })
        assertTrue(report, stronger[2].damaged <= 0.25)
    }

    @Test fun `English, typed fast`() = check("en", english(), fixed = 14.0)
    @Test fun `Russian, typed fast`() = check("ru", pack("ru_RU"), fixed = 14.0)
    @Test fun `German, typed fast`() = check("de", pack("de_DE"), fixed = 13.0)

    private companion object {
        /** Spread of the taps in key widths. At [FAST] about three words in four have a slip. */
        const val LIGHT = 0.30f
        const val FAST = 0.42f
    }
}
