package dev.omakey.core.predict.eval

import dev.omakey.core.locale.KeyboardLocale
import dev.omakey.core.pack.PackInstaller
import dev.omakey.core.db.WordEntity
import dev.omakey.core.predict.AutocorrectIndex
import dev.omakey.core.predict.NgramPredictionEngine
import dev.omakey.core.predict.PersonalLanguageModel
import dev.omakey.core.predict.lm.LanguageModel
import dev.omakey.core.predict.spatial.KeyboardGeometry
import dev.omakey.core.locale.ModelSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.text.Normalizer
import kotlin.random.Random

/**
 * Scores a built language pack (`scripts/build_pack.py`) the way [EngineEvaluationTest] scores
 * English — installed through the real [PackInstaller], corrected by the real [AutocorrectIndex]
 * with the pack's own profile and a geometry derived from its own layout.
 *
 * Skipped unless `build/packs/<id>-*.zip` exists: packs are build outputs, not committed.
 *
 * Measured on Tatoeba sentences held out of training (`test/resources/eval/<id>/sentences.txt`):
 *  - **Accent restoration**, split in two because they are different jobs. A stripped form that is
 *    not a word ("tambien") is autocorrect's to fix silently. One that *is* a word ("esta" for
 *    "está", "si" for "sí") never is — rewriting a real word needs the user's say-so — so there the
 *    question is whether the suggestion strip offers the accented form.
 *  - **Touch noise** — words typed with Gaussian tap noise on the pack's layout (0.35 key widths).
 *  - **Damage** — correctly typed words that correction changes anyway.
 *
 * Spanish, 2026-09-24 (pack 1.0.0, 150,000 words, 4.6 MB):
 *   accent restoration, non-words    fixed 91.8 %   wrong 6.8 %
 *   accent restoration, real words   offered in the strip 79.2 %
 *   touch noise 0.35                 fixed 61.1 %   wrong 6.0 %
 *   correct words damaged            0.54 %
 *
 * French, same date (pack 1.0.0, 150,000 words, 5.6 MB, AZERTY):
 *   accent restoration, non-words    fixed 87.4 %   wrong 9.3 %
 *   touch noise 0.35                 fixed 57.8 %   wrong 6.0 %
 *   correct words damaged            0.19 %
 *
 * Portuguese (Brazil), 2026-09-26 (pack 1.0.0, 150,000 words, 4.6 MB):
 *   accent restoration, non-words    fixed 93.3 %   wrong 2.8 %
 *   accent restoration, real words   offered in the strip 50.8 %
 *   touch noise 0.35                 fixed 63.9 %   wrong 7.2 %
 *   correct words damaged            0.38 %
 * The lower "offered" figure is largely "e"/"é" and "a"/"à": roughly two in five of these pairs, and
 * alternatives() never considers them because it skips words under three letters.
 *
 * Italian, 2026-10-02 (pack 1.0.0, 150,000 words, 6.0 MB):
 *   accent restoration, non-words    fixed 95.2 %   wrong 4.8 %
 *   touch noise 0.35                 fixed 62.3 %   wrong 7.0 %
 *   correct words damaged            0.16 %
 *
 * Russian, same date (pack 1.0.0, 200,000 words, 7.3 MB):
 *   touch noise 0.35, ЙЦУКЕН         fixed 60.3 %   wrong 7.9 %
 *   touch noise 0.35, phonetic       fixed 60.0 %   wrong 7.9 %
 *   correct words damaged            0.35 %
 *   translit, words as romanized     top-1 98.2 %   top-3 99.7 %
 *   translit, casual spellings       top-3 94.8 % (х as "h", щ "sch", ц "c", й "j", ё "e", ы "i")
 * 2026-11-18, same pack, with the spelling-confusion table (`OrthographicConfusions`: й/и, о/а,
 * е/и at 1.0, a left-out ь/ъ at 1.5) — swept over {0.6, 1.0, 1.5, 3.5} × {1.0, 1.5, 3.0}:
 *   orthography (synthetic)          fixed 73.9 % → 85.1 %   wrong 20.3 % → 9.0 %
 *   orthography offered in strip     84.5 % → 86.1 %
 *   touch noise 0.35, ЙЦУКЕН         fixed 60.3 % → 60.0 %   wrong 7.9 % → 8.2 %
 *   correct words damaged            0.34 % → 0.34 %
 * The orthography set is generated from the same confusions the table encodes, so its gain is an
 * upper bound on what real typing will see; the touch-noise cost is real.
 * The translit figures are optimistic: the typing is generated from the same romanization the
 * index is keyed on, so they measure the folding and ranking, not how varied real typing is.
 * Remaining misses are mostly "-tsya" verb endings and words outside the vocabulary.
 *
 * 2026-11-23, every pack, after `AutocorrectIndex` gained its confidence gates (a minimum score and
 * a margin over the runner-up, with exact accent restorations exempt from the margin) — the fix
 * for autocorrect "changing words into different words". Fixed / wrong, before → after:
 *                      accent restoration          touch noise 0.35            damage
 *   es_ES              91.8 / 6.8 → 91.8 / 1.0     61.1 / 6.0 → 56.6 / 1.1     0.54 → 0.18 %
 *   fr_FR              87.6 / 9.1 → 87.6 / 4.5     57.8 / 6.0 → 54.2 / 0.9     0.23 → 0.12 %
 *   pt_BR              93.3 / 2.8 → 93.3 / 0.7     63.9 / 7.2 → 59.3 / 1.1     0.38 → 0.10 %
 *   it_IT              95.3 / 4.7 → 95.3 / 0.3     64.9 / 6.6 → 60.9 / 1.8     0.17 → 0.04 %
 *   ru_RU ЙЦУКЕН                                   60.0 / 8.2 → 56.4 / 1.4     0.35 → 0.05 %
 *   ru_RU orthography  85.2 / 9.0 → 79.3 / 1.6
 * Touch noise gives up about four fixes for every five to seven wrong words it stops producing;
 * accent restoration loses nothing. The floors below were moved to these numbers on purpose,
 * the wrong-rate ceilings tightened with them so the gain cannot quietly erode.
 *
 * 2026-12-17, issue #29: a word differing from what was typed only by accents is always a
 * candidate, however many it lacks (Polish "zolw" → "żółw" is three), and words under three
 * letters get their accented forms in the strip ("ze" → "że"), never applied. Before → after:
 *                      accent restoration          touch noise 0.35            in strip
 *   pl_PL              87.2 / 1.5 → 89.6 / 1.5     57.4 / 1.2 → 57.4 / 1.2     1–2 letters 0 → 100 %
 *   pl_PL 3 diacritics  0.0 / 10.1 → 78.9 / 7.3
 *   es_ES              91.8 / 1.0 → 92.1 / 0.9     56.6 / 1.1 → 56.6 / 1.1     79.2 → 97.0 %
 *   fr_FR              87.6 / 4.5 → 89.5 / 4.1     54.2 / 0.9 → 54.2 / 0.9
 *   pt_BR              93.3 / 0.7 → 93.5 / 0.6     59.3 / 1.1 → 59.3 / 1.1     50.8 → 99.0 %
 *   de_DE              85.9 / 1.0 → 86.8 / 0.9     62.0 / 1.6 → 62.0 / 1.6
 *   it_IT, ru_RU unchanged. Damage unchanged everywhere.
 * Also tried: counting accents as free inside the ordinary edit bound (a slip plus a missing
 * accent then fits in fewer edits), and applying short words' accented forms. Each made 0.2–0.5 %
 * more mistyped words into wrong ones (Spanish, French, Portuguese) for little gain.
 *
 * German, 2026-12-17 (pack 1.1.0), on QWERTZ and on "QWERTZ (letters)" (no ü/ö/ä keys, issue #25):
 *                      umlaut restoration          touch noise 0.35            damage
 *   de_DE QWERTZ       85.9 / 1.0                  62.0 / 1.6                  0.14 %
 *   de_DE letters      85.8 / 1.1                  63.4 / 1.7                  0.14 %
 * A quarter of umlaut words (24.8 % of 1,556) are words without it too ("schon"/"schön"); those
 * are left as typed, so on the letters layout they need the long-press.
 *
 * For comparison, English on its own tap-noise simulation is 66 % / 13 % with 0.73 % damage (§51.1),
 * and 59.6 % / 2.5 % after the gates.
 * Accent-only restorations freed from the frequency floor (issue #33, 2026-12-20). The floor is
 * a rank (25,000 most common words); most forms of an inflected language sit below it, so a word
 * in the pack got no fix and no strip entry. Fixed / wrong %, before → after:
 *   pl_PL restoration  89.6 / 1.5 → 97.5 / 1.1    (strip, 3+ letters, 90.8 → 98.9 % offered)
 *   es_ES              92.1 / 0.9 → 97.7 / 0.3
 *   fr_FR              89.5 / 4.1 → 95.2 / 3.2
 *   de_DE QWERTZ       86.8 / 0.9 → 93.2 / 0.5
 *   pt_BR              95.1 / 0.7 → 97.4 / 0.3
 *   it_IT              95.3 / 0.3 → 98.5 / 0.3
 * Touch noise unchanged; damage to correct words +0.01–0.03 points (pl 0.18, es 0.21, pt 0.12 %).
 * The remaining accent misses are mostly vocabulary coverage (rare verb forms, proper names).
 * Floors below sit just under these.
 *
 * Words with a hyphen ("кто-то", "peut-être"), 2027-01-01, packs 1.2.0 → 1.3.0. The builder dropped
 * them all before, so none was known. Fixed / wrong %, held-out words typed without the hyphen:
 *   ru_RU  0.0 / 6.7 → 81.3 / 0.7     uk_UA  0.0 / 4.2 → 75.0 / 4.2     fr_FR  0.0 / 24.9 → 81.7 / 1.1
 * with the hyphen and one slip:
 *   ru_RU 61.9 / 3.0 → 76.9 / 0.0     uk_UA 53.8 / 0.0 → 73.1 / 0.0     fr_FR 57.0 / 2.4 → 73.7 / 1.3
 * Damage to correct words, all of them: ru 0.069 → 0.061, uk unchanged, fr 0.151 → 0.126 %. Touch
 * noise and accent restoration within 0.3 points, phonetic +1.2. Misses are one-off compounds.
 */
class LanguagePackEvaluationTest {

    @get:Rule val temp = TemporaryFolder()

    private fun packZip(id: String): File? {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val packs = File(dir, "build/packs")
            packs.listFiles()?.filter { it.name.startsWith("$id-") && it.name.endsWith(".zip") }?.maxByOrNull { it.name }?.let { return it }
            dir = dir.parentFile
        }
        return null
    }

    private fun sentences(id: String): List<List<String>> {
        val url = javaClass.classLoader!!.getResource("eval/$id/sentences.txt") ?: return emptyList()
        return File(url.toURI()).readLines().filter { it.isNotBlank() }.map { it.trim().split(' ') }
    }

    private class Engine(val locale: KeyboardLocale) {
        val model = LanguageModel.load(File((locale.languageModel as ModelSource.File).path))
        val geometry = KeyboardGeometry.from(locale.letterLayout, locale.profile::isWordChar)
        val index = AutocorrectIndex().apply { load(model, PersonalLanguageModel(), locale.profile, geometry) }
        val prediction = NgramPredictionEngine(model, InMemoryWordDao(), PersonalLanguageModel(), locale.id, locale.profile)
    }

    private fun install(id: String): Engine {
        val zip = packZip(id)
        assumeTrue("no built $id pack in build/packs", zip != null)
        return Engine(PackInstaller(temp.newFolder("languages")).install(zip!!))
    }

    private fun stripAccents(word: String): String =
        Normalizer.normalize(word, Normalizer.Form.NFD).filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }

    data class Score(val total: Int, val fixed: Int, val wrong: Int) {
        val fixedRate get() = 100.0 * fixed / total
        val wrongRate get() = 100.0 * wrong / total
        override fun toString() = "n=$total fixed %.1f %% wrong %.1f %%".format(fixedRate, wrongRate)
    }

    private fun measure(
        engine: Engine,
        sentences: List<List<String>>,
        index: AutocorrectIndex = engine.index,
        corrupt: (String) -> String?,
    ): Score {
        var total = 0; var fixed = 0; var wrong = 0
        for (sentence in sentences) {
            for (i in sentence.indices) {
                val word = sentence[i]
                val typed = corrupt(word) ?: continue
                if (typed == word) continue
                total++
                val context = index.contextOf(sentence.getOrNull(i - 1), sentence.getOrNull(i - 2))
                when (index.correct(typed, context) ?: typed) {
                    word -> fixed++
                    typed -> Unit
                    else -> wrong++
                }
            }
        }
        return Score(total, fixed, wrong)
    }

    @Test
    fun spanish() {
        val engine = install("es_ES")
        val sentences = sentences("es_ES")
        assumeTrue("no held-out Spanish sentences", sentences.isNotEmpty())

        // Behavioural cases — the ones a Spanish typist would notice first.
        val index = engine.index
        assertEquals("también", index.correct("tambien"))
        assertEquals("canción", index.correct("cancion"))
        assertEquals("después", index.correct("despues"))
        assertTrue(index.alternatives("porfavor", 3).contains("por favor"))
        assertEquals(null, index.correct("esta")) // a real word: never touched, "está" only offered
        assertTrue(index.alternatives("esta", 6).contains("está"))

        // Split, because they are different jobs: a stripped form that is not a word ("tambien") is
        // autocorrect's to fix silently; one that is itself a word ("esta" for "está", "si" for
        // "sí") never is — changing a real word needs the user's say-so — so there the question is
        // whether the strip offers it.
        val accents = measure(engine, sentences) { w -> stripAccents(w).takeIf { it != w && !index.isKnown(it) } }
        var pairTotal = 0; var pairOffered = 0
        val misses = mutableListOf<String>()
        for (sentence in sentences) for (i in sentence.indices) {
            val word = sentence[i]
            val stripped = stripAccents(word)
            if (stripped == word || !index.isKnown(stripped)) continue
            pairTotal++
            val context = index.contextOf(sentence.getOrNull(i - 1), sentence.getOrNull(i - 2))
            if (index.alternatives(stripped, 6, context).contains(word)) pairOffered++
        }
        for (sentence in sentences.take(400)) for (i in sentence.indices) {
            val word = sentence[i]; val stripped = stripAccents(word)
            if (stripped == word || index.isKnown(stripped)) continue
            val got = index.correct(stripped, index.contextOf(sentence.getOrNull(i - 1), sentence.getOrNull(i - 2)))
            if (got != word && misses.size < 40) misses += "$stripped->$got (want $word)"
        }
        println("es_ES misses: $misses")
        println("es_ES accent pairs offered in strip: %.1f %% of %d".format(100.0 * pairOffered / pairTotal, pairTotal))

        val random = Random(66)
        val noise = measure(engine, sentences.take(1500)) { w -> typeWithNoise(engine.geometry, w, 0.35f, random) }

        var clean = 0; var damaged = 0
        for (sentence in sentences) for (i in sentence.indices) {
            val word = sentence[i]
            if (word.length < 3) continue
            clean++
            val context = index.contextOf(sentence.getOrNull(i - 1), sentence.getOrNull(i - 2))
            val result = index.correct(word, context)
            if (result != null && result != word) damaged++
        }
        val damage = 100.0 * damaged / clean

        println("es_ES accent restoration: $accents")
        println("es_ES touch noise 0.35:  $noise")
        println("es_ES correct words damaged: %.2f %% of %d".format(damage, clean))

        val offeredRate = 100.0 * pairOffered / pairTotal
        assertTrue("accent restoration regressed: $accents", accents.fixedRate >= 89.0 && accents.wrongRate <= 2.5)
        assertTrue("accented real words stopped being offered: $offeredRate", offeredRate >= 76.0)
        assertTrue("touch-noise correction regressed: $noise", noise.fixedRate >= 54.0 && noise.wrongRate <= 2.5)
        assertTrue("damage to correct words regressed: $damage", damage <= 0.35)
    }

    @Test
    fun french() {
        val engine = install("fr_FR")
        val sentences = sentences("fr_FR")
        assumeTrue("no held-out French sentences", sentences.isNotEmpty())
        val index = engine.index

        assertEquals("azerty_fr", engine.locale.letterLayout.id)
        assertEquals(listOf("azerty_fr", "qwerty_fr"), engine.locale.letterLayoutChoices.map { it.id })
        assertEquals("qwerty_fr", engine.locale.withLetterLayout("qwerty_fr").letterLayout.id)

        assertEquals("très", index.correct("tres"))
        assertEquals("être", index.correct("etre"))
        assertEquals("français", index.correct("francais"))
        // Elision: the word after the clitic is corrected, with the clitic as its context.
        assertEquals("l'homme", index.correct("l'homne"))
        assertEquals("L'homme", index.correct("L'homne")) // the clitic keeps its typed case
        assertEquals(null, index.correct("aujourd'hui"))
        assertTrue(index.isKnown("c'est"))
        assertTrue(index.alternatives("cest", 3).contains("c'est"))
        kotlinx.coroutines.runBlocking {
            assertTrue(engine.prediction.suggestNext(null, "je", "", 5).contains("suis"))
            assertTrue(engine.prediction.suggestNext(null, null, "l'hom", 5).contains("l'homme"))
            assertTrue(engine.prediction.suggestNext(null, "c'est", "", 10).isNotEmpty())
        }

        val accents = measure(engine, sentences) { w -> stripAccents(w).takeIf { it != w && !index.isKnown(it) } }
        val random = Random(66)
        val noise = measure(engine, sentences.take(1500)) { w -> typeWithNoise(engine.geometry, w, 0.35f, random) }
        var clean = 0; var damaged = 0
        for (sentence in sentences) for (i in sentence.indices) {
            val word = sentence[i]
            if (word.length < 3) continue
            clean++
            val result = index.correct(word, index.contextOf(sentence.getOrNull(i - 1), sentence.getOrNull(i - 2)))
            if (result != null && result != word) damaged++
        }
        val damage = 100.0 * damaged / clean
        println("fr_FR accent restoration: $accents")
        println("fr_FR touch noise 0.35 (AZERTY): $noise")
        println("fr_FR correct words damaged: %.2f %% of %d".format(damage, clean))

        assertTrue("accent restoration regressed: $accents", accents.fixedRate >= 85.0 && accents.wrongRate <= 6.0)
        // 2.6 since a missing letter costs 2, not 3 (2026-12-30): the same words with a letter left out
        // went from 26.7 % fixed, 6.9 % wrong to 39.5 % and 2.7 %.
        assertTrue("touch-noise correction regressed: $noise", noise.fixedRate >= 52.0 && noise.wrongRate <= 2.7)
        assertTrue("damage to correct words regressed: $damage", damage <= 0.3)
    }

    @Test
    fun portuguese() {
        val engine = install("pt_BR")
        val sentences = sentences("pt_BR")
        assumeTrue("no held-out Portuguese sentences", sentences.isNotEmpty())
        val index = engine.index

        assertEquals("não", index.correct("nao"))
        assertEquals("você", index.correct("voce"))
        assertEquals("também", index.correct("tambem"))
        assertEquals("coração", index.correct("coracao"))
        assertEquals(null, index.correct("esta")) // a real word ("this"): "está" is only offered
        assertTrue(index.alternatives("esta", 6).contains("está"))
        kotlinx.coroutines.runBlocking {
            assertTrue(engine.prediction.suggestNext(null, null, "obrig", 3).contains("obrigado"))
        }

        val accents = measure(engine, sentences) { w -> stripAccents(w).takeIf { it != w && !index.isKnown(it) } }
        var pairTotal = 0; var pairOffered = 0
        for (sentence in sentences) for (i in sentence.indices) {
            val word = sentence[i]
            val stripped = stripAccents(word)
            if (stripped == word || !index.isKnown(stripped)) continue
            pairTotal++
            val context = index.contextOf(sentence.getOrNull(i - 1), sentence.getOrNull(i - 2))
            if (index.alternatives(stripped, 6, context).contains(word)) pairOffered++
        }
        val random = Random(66)
        val noise = measure(engine, sentences.take(1500)) { w -> typeWithNoise(engine.geometry, w, 0.35f, random) }
        var clean = 0; var damaged = 0
        for (sentence in sentences) for (i in sentence.indices) {
            val word = sentence[i]
            if (word.length < 3) continue
            clean++
            val result = index.correct(word, index.contextOf(sentence.getOrNull(i - 1), sentence.getOrNull(i - 2)))
            if (result != null && result != word) damaged++
        }
        val damage = 100.0 * damaged / clean
        val offeredRate = 100.0 * pairOffered / pairTotal
        println("pt_BR accent restoration: $accents")
        println("pt_BR accent pairs offered in strip: %.1f %% of %d".format(offeredRate, pairTotal))
        println("pt_BR touch noise 0.35:  $noise")
        println("pt_BR correct words damaged: %.2f %% of %d".format(damage, clean))

        assertTrue("accent restoration regressed: $accents", accents.fixedRate >= PT_ACCENT_FIXED && accents.wrongRate <= PT_ACCENT_WRONG)
        assertTrue("accented real words stopped being offered: $offeredRate", offeredRate >= PT_OFFERED)
        assertTrue("touch-noise correction regressed: $noise", noise.fixedRate >= PT_NOISE_FIXED && noise.wrongRate <= PT_NOISE_WRONG)
        assertTrue("damage to correct words regressed: $damage", damage <= PT_DAMAGE)
    }

    @Test
    fun nepali() {
        val engine = install("ne_NP")
        val locale = engine.locale
        assertEquals("qwerty_ne", locale.letterLayout.id)
        assertTrue(locale.letterLayout.transliteration)
        val devanagari = locale.withLetterLayout("devanagari_ne").letterLayout
        assertEquals("devanagari_ne_shift", devanagari.shiftLayoutId)
        assertTrue(locale.extraLayouts.any { it.id == "devanagari_ne_shift" })
        assertEquals(false, locale.profile.autoApplyCorrections)
        assertEquals('।', locale.profile.doubleSpaceInserts)
        // A conjunct on long-press commits all three code points.
        assertTrue(devanagari.rows.flatMap { it.keys }.single { it.label == "क" }.popupChars.contains("क्ष"))

        // The transliteration index builds inside the installed pack, as the keyboard builds it.
        val packDir = File((locale.languageModel as ModelSource.File).path).parentFile
        val index = dev.omakey.core.translit.TransliterationIndex.openOrBuild(File(packDir, "translit.idx"), engine.model, dev.omakey.core.translit.NepaliScheme)
        val transliterator = dev.omakey.core.translit.Transliterator(engine.model, index, dev.omakey.core.translit.NepaliScheme)
        assertTrue("नमस्ते" in transliterator.candidates("namaste", limit = 3))
        assertTrue(File(packDir, "translit.idx").isFile)

        // Devanagari autocorrect: व for ब is an equivalent-letter slip, and the model knows किताब.
        val geometry = KeyboardGeometry.from(devanagari, locale.profile::isWordChar)
        val index2 = AutocorrectIndex().apply { load(engine.model, PersonalLanguageModel(), locale.profile, geometry) }
        assertTrue(index2.isKnown("किताब"))
        assertTrue(index2.alternatives("किताव", 3).contains("किताब"))
        assertTrue(index2.alternatives("तिमि", 3).contains("तिमी"))
    }

    /**
     * German, and its Fleksy-style "QWERTZ (letters)" (issue #25): no ü, ö, ä keys, so umlauts are
     * typed without them ("tur") and autocorrect puts them back ("tür"). Measured on both layouts:
     * the letters layout's wider keys change the touch geometry, and an umlaut is no longer a key
     * that neighbours anything.
     */
    @Test
    fun german() {
        val pack = install("de_DE")
        val sentences = sentences("de_DE")
        assumeTrue("no held-out German sentences", sentences.isNotEmpty())
        assertEquals("qwertz_de", pack.locale.letterLayout.id)
        assertEquals(listOf("qwertz_de", "qwertz_letters_de"), pack.locale.letterLayoutChoices.map { it.id })
        assertEquals(setOf("qwertz_letters_de"), pack.locale.layoutsOffByDefault)

        val letters = Engine(pack.locale.withLetterLayout("qwertz_letters_de"))
        val layout = letters.locale.letterLayout
        val labels = layout.rows.flatMap { it.keys }.map { it.label }
        assertTrue("no umlaut keys", labels.none { it in setOf("ü", "ö", "ä") })
        assertEquals("ü", layout.rows.flatMap { it.keys }.first { it.label == "u" }.popupChars.first())
        assertEquals("ö", layout.rows.flatMap { it.keys }.first { it.label == "o" }.popupChars.first())
        assertEquals("ä", layout.rows.flatMap { it.keys }.first { it.label == "a" }.popupChars.first())

        for ((name, engine) in listOf("QWERTZ" to pack, "QWERTZ (letters)" to letters)) {
            val index = engine.index
            assertEquals(name, "tür", index.correct("tur"))
            assertEquals(name, "für", index.correct("fur"))
            assertEquals(name, "über", index.correct("uber"))

            val umlauts = measure(engine, sentences) { w -> stripAccents(w).takeIf { it != w && !index.isKnown(it) } }
            val random = Random(66)
            val noise = measure(engine, sentences.take(1500)) { w -> typeWithNoise(engine.geometry, w, 0.35f, random) }
            val damage = damage(engine, sentences)
            // Umlaut words whose plain spelling is a word too ("schon"/"schön"): autocorrect leaves
            // those, so they need the long-press on either layout.
            var ambiguous = 0; var umlautWords = 0
            for (sentence in sentences) for (w in sentence) {
                val plain = stripAccents(w)
                if (plain == w || w.none { it in "üöäÜÖÄ" }) continue
                umlautWords++
                if (index.isKnown(plain)) ambiguous++
            }
            println("de_DE $name umlaut restoration: $umlauts")
            println("de_DE $name umlaut words also a word without: %.1f %% of %d".format(100.0 * ambiguous / umlautWords, umlautWords))
            println("de_DE $name touch noise 0.35: $noise")
            println("de_DE $name correct words damaged: %.2f %%".format(damage))

            assertTrue("$name umlaut restoration regressed: $umlauts", umlauts.fixedRate >= 84.0 && umlauts.wrongRate <= 2.0)
            assertTrue("$name touch-noise correction regressed: $noise", noise.fixedRate >= 60.0 && noise.wrongRate <= 2.5)
            assertTrue("$name damage to correct words regressed: $damage", damage <= 0.25)
        }
    }

    /** [word] with every letter replaced by the plain letter of its [groups] ("żółw" → "zolw"). NFD
     * alone can't do this for Polish: "ł" has no decomposition. */
    private fun fold(word: String, groups: List<String>): String =
        word.map { c -> groups.firstOrNull { c.lowercaseChar() in it }?.first() ?: c }.joinToString("")

    /**
     * Polish (issue #29): diacritics typed without their long-press. Most Polish words with them
     * have several ("żółw", "źródło"), and short ones matter ("że", "są"), so measured three ways:
     * restoration of non-words, restoration by number of diacritics, and whether the right word is
     * at least offered in the strip, short words included.
     */
    @Test
    fun polish() {
        val engine = install("pl_PL")
        val sentences = sentences("pl_PL")
        assumeTrue("no held-out Polish sentences", sentences.isNotEmpty())
        val index = engine.index
        val groups = engine.locale.profile.equivalentLetters

        val restoration = measure(engine, sentences) { w -> fold(w, groups).takeIf { it != w && !index.isKnown(it) } }
        val byCount = (1..4).associateWith { n ->
            measure(engine, sentences) { w ->
                fold(w, groups).takeIf { f -> f != w && !index.isKnown(f) && w.indices.count { w[it] != f[it] } .let { if (n == 4) it >= 4 else it == n } }
            }
        }
        var offeredTotal = 0; var offered = 0; var shortTotal = 0; var shortOffered = 0
        for (sentence in sentences) for (i in sentence.indices) {
            val word = sentence[i]
            val typed = fold(word, groups)
            if (typed == word) continue
            val alts = index.alternatives(typed, 3, index.contextOf(sentence.getOrNull(i - 1), sentence.getOrNull(i - 2)))
            val hit = alts.any { it.equals(word, ignoreCase = true) }
            if (word.length < 3) { shortTotal++; if (hit) shortOffered++ } else { offeredTotal++; if (hit) offered++ }
        }
        val random = Random(66)
        val noise = measure(engine, sentences.take(1500)) { w -> typeWithNoise(engine.geometry, w, 0.35f, random) }
        val damage = damage(engine, sentences)
        println("pl_PL diacritic restoration: $restoration")
        byCount.forEach { (n, score) -> println("pl_PL   ${if (n == 4) "4+" else "$n "} diacritics: $score") }
        println("pl_PL offered in top 3, 3+ letters: %.1f %% of %d".format(100.0 * offered / offeredTotal, offeredTotal))
        println("pl_PL offered in top 3, 1-2 letters: %.1f %% of %d".format(100.0 * shortOffered / shortTotal, shortTotal))
        println("pl_PL touch noise 0.35: $noise")
        println("pl_PL correct words damaged: %.2f %%".format(damage))

        // The words from the report, and others with three or four diacritics.
        assertEquals("żółw", index.correct("zolw"))
        assertEquals("żółty", index.correct("zolty"))
        assertEquals("źródło", index.correct("zrodlo"))
        assertEquals("łódź", index.correct("lodz"))
        // Issue #33: a form past the 25,000 most common words, restored all the same.
        assertEquals("oczekujących", index.correct("oczekujacych"))
        assertTrue(index.alternatives("oczekujacych", 3).contains("oczekujących"))
        assertEquals(null, index.correct("ze")) // a word too: offered, never forced
        assertTrue(index.alternatives("ze", 3).contains("że"))

        assertTrue("restoration regressed: $restoration", restoration.fixedRate >= 96.5 && restoration.wrongRate <= 2.0)
        assertTrue("3-diacritic restoration regressed: ${byCount[3]}", byCount.getValue(3).fixedRate >= 75.0)
        assertTrue("short words stopped being offered", 100.0 * shortOffered / shortTotal >= 95.0)
        assertTrue("touch-noise correction regressed: $noise", noise.fixedRate >= 55.0 && noise.wrongRate <= 2.0)
        assertTrue("damage to correct words regressed: $damage", damage <= 0.25)
    }

    /**
     * Turkish: letters typed without the Turkish keyboard (ç ğ ı ö ş ü), and the guard that keeps
     * vulgar forms out. ı ↔ i is one of the pairs, and several clean ı-words have a vulgar i-form
     * ("sıkıcı" / its i-form), so no correction or offer may ever be on `neverProduce`.
     */
    @Test
    fun turkish() {
        val engine = install("tr_TR")
        val sentences = sentences("tr_TR")
        assumeTrue("no held-out Turkish sentences", sentences.isNotEmpty())
        val index = engine.index
        val profile = engine.locale.profile
        val groups = profile.equivalentLetters

        val restoration = measure(engine, sentences) { w -> fold(w, groups).takeIf { it != w && !index.isKnown(it) } }
        var guardedOffers = 0
        for (sentence in sentences) for (word in sentence) {
            val typed = fold(word, groups)
            if (typed == word) continue
            if (index.alternatives(typed, 6).any { it in profile.neverProduce }) guardedOffers++
            if (index.correct(typed) in profile.neverProduce) guardedOffers++
        }
        val random = Random(66)
        val noise = measure(engine, sentences.take(1500)) { w -> typeWithNoise(engine.geometry, w, 0.35f, random) }
        val damage = damage(engine, sentences)
        println("tr_TR letter restoration: $restoration")
        println("tr_TR touch noise 0.35: $noise")
        println("tr_TR correct words damaged: %.2f %%".format(damage))
        println("tr_TR guarded words offered: $guardedOffers")

        assertEquals("günaydın", index.correct("gunaydin"))
        assertEquals("teşekkürler", index.correct("tesekkurler"))
        assertEquals("sıkıldım", index.correct("sikildim"))
        assertTrue(index.alternatives("sikici", 6).none { it in profile.neverProduce })
        // Review, 2026-12-21: a guarded word that scored first took a clean one with it, as its
        // duplicate but for case, and then was dropped itself, leaving neither.
        assertTrue(index.alternatives("sıkildim", 6).toString(), "sıkıldım" in index.alternatives("sıkildim", 6))
        assertTrue(index.alternatives("kirmizi", 6).toString(), "kırmızı" in index.alternatives("kirmizi", 6))
        assertEquals("a vulgar form was offered or applied", 0, guardedOffers)

        // First build, 2026-12-21 (5,380 restorable words): restoration 85.5 / 1.4 wrong, touch
        // noise 62.4 / 1.6, damage 0.13 %; with the accent floor (#33) restoration is 97.0 / 0.7
        // and damage 0.18 %. Floors sit just under these.
        assertTrue("restoration regressed: $restoration", restoration.fixedRate >= 96.0 && restoration.wrongRate <= 1.5)
        assertTrue("touch-noise correction regressed: $noise", noise.fixedRate >= 60.0 && noise.wrongRate <= 2.0)
        assertTrue("damage to correct words regressed: $damage", damage <= 0.25)
    }

    @Test
    fun italian() {
        val engine = install("it_IT")
        val sentences = sentences("it_IT")
        assumeTrue("no held-out Italian sentences", sentences.isNotEmpty())
        val index = engine.index

        assertEquals("perché", index.correct("perche"))
        assertEquals("più", index.correct("piu"))
        assertEquals("città", index.correct("citta"))
        assertEquals("perché", index.correct("perchè")) // the wrong accent, not just a missing one
        assertEquals("l'uomo", index.correct("l'uomi")) // elided article kept, the rest corrected
        assertEquals(null, index.correct("e")) // "e" and "è" are both words: never forced
        kotlinx.coroutines.runBlocking {
            assertTrue(engine.prediction.suggestNext(null, "c'", "", 3).contains("è"))
        }

        val accents = measure(engine, sentences) { w -> stripAccents(w).takeIf { it != w && !index.isKnown(it) } }
        val random = Random(66)
        val noise = measure(engine, sentences.take(1500)) { w -> typeWithNoise(engine.geometry, w, 0.35f, random) }
        val damage = damage(engine, sentences)
        println("it_IT accent restoration: $accents")
        println("it_IT touch noise 0.35:  $noise")
        println("it_IT correct words damaged: %.2f %%".format(damage))

        assertTrue("accent restoration regressed: $accents", accents.fixedRate >= IT_ACCENT_FIXED && accents.wrongRate <= IT_ACCENT_WRONG)
        assertTrue("touch-noise correction regressed: $noise", noise.fixedRate >= IT_NOISE_FIXED && noise.wrongRate <= IT_NOISE_WRONG)
        assertTrue("damage to correct words regressed: $damage", damage <= IT_DAMAGE)
    }

    @Test
    fun russian() {
        val engine = install("ru_RU")
        val sentences = sentences("ru_RU")
        assumeTrue("no held-out Russian sentences", sentences.isNotEmpty())
        val locale = engine.locale
        assertEquals("jcuken_ru", locale.letterLayout.id)
        assertEquals(listOf("jcuken_ru", "phonetic_ru", "translit_ru"), locale.letterLayoutChoices.map { it.id })
        assertTrue(locale.withLetterLayout("translit_ru").letterLayout.transliteration)
        assertEquals(dev.omakey.core.locale.Script.CYRILLIC, locale.profile.script)
        val index = engine.index

        assertEquals("привет", index.correct("привер")) // т/р are neighbours on ЙЦУКЕН
        assertEquals("спасибо", index.correct("спасиьо")) // б/ь are neighbours too; the view model restores case
        assertTrue(index.isKnown("ещё") && index.isKnown("еще"))
        assertEquals(null, index.correct("еще")) // ё is optional in Russian: never forced
        kotlinx.coroutines.runBlocking {
            assertTrue(engine.prediction.suggestNext(null, "доброе", "", 3).contains("утро"))
        }

        val random = Random(66)
        val noise = measure(engine, sentences.take(1500)) { w -> typeWithNoise(engine.geometry, w, 0.35f, random) }
        val phonetic = locale.withLetterLayout("phonetic_ru").letterLayout
        val phoneticGeometry = KeyboardGeometry.from(phonetic, locale.profile::isWordChar)
        val phoneticEngine = AutocorrectIndex().apply { load(engine.model, PersonalLanguageModel(), locale.profile, phoneticGeometry) }
        val phoneticNoise = measure(engine, sentences.take(1500), phoneticEngine) { w -> typeWithNoise(phoneticGeometry, w, 0.35f, random) }
        val damage = damage(engine, sentences)
        println("ru_RU touch noise 0.35 (ЙЦУКЕН):  $noise")
        println("ru_RU touch noise 0.35 (phonetic): $phoneticNoise")
        println("ru_RU correct words damaged: %.2f %%".format(damage))

        // Orthographic slips (й/и, dropped ь/ъ, a doubled consonant written once, unstressed
        // vowels, -тся/-ться) — synthetic, see RussianOrthography. Only misspellings that are not
        // themselves words: a real word is never rewritten silently, so those are the strip's job.
        val orthoRandom = Random(66)
        val orthography = measure(engine, sentences) { w ->
            RussianOrthography.misspell(w, orthoRandom)?.takeIf { !index.isKnown(it) }
        }
        var orthoStripTotal = 0; var orthoStripOffered = 0
        val orthoStripRandom = Random(66)
        for (sentence in sentences.take(800)) for (i in sentence.indices) {
            val word = sentence[i]
            val typed = RussianOrthography.misspell(word, orthoStripRandom)?.takeIf { !index.isKnown(it) } ?: continue
            orthoStripTotal++
            val context = index.contextOf(sentence.getOrNull(i - 1), sentence.getOrNull(i - 2))
            if (word in index.alternatives(typed, 3, context)) orthoStripOffered++
        }
        val orthoStripRate = 100.0 * orthoStripOffered / orthoStripTotal
        println("ru_RU orthography (synthetic): $orthography")
        println("ru_RU orthography offered in strip (top 3): %.1f %% of %d".format(orthoStripRate, orthoStripTotal))

        // Transliteration, built inside the installed pack as the keyboard builds it.
        val packDir = File((locale.languageModel as ModelSource.File).path).parentFile
        val scheme = dev.omakey.core.translit.RussianScheme
        val translitIndex = dev.omakey.core.translit.TransliterationIndex.openOrBuild(File(packDir, "translit.idx"), engine.model, scheme)
        val transliterator = dev.omakey.core.translit.Transliterator(engine.model, translitIndex, scheme)
        var top1 = 0; var top3 = 0; var total = 0
        val misses = ArrayList<String>()
        for (sentence in sentences.take(400)) for (i in sentence.indices) {
            val word = sentence[i]
            val typed = scheme.romanize(word)
            if (typed.isEmpty()) continue
            total++
            val context = transliterator.contextOf(sentence.getOrNull(i - 1), sentence.getOrNull(i - 2))
            val candidates = transliterator.candidates(typed, context, 3)
            if (candidates.firstOrNull() == word) top1++
            if (word in candidates) top3++ else if (misses.size < 30) misses += "$typed→$word $candidates"
        }
        val top1Rate = 100.0 * top1 / total
        val top3Rate = 100.0 * top3 / total
        println("ru_RU translit (romanized held-out words): top-1 %.1f %%, top-3 %.1f %% of %d".format(top1Rate, top3Rate, total))
        println("ru_RU translit misses: $misses")
        // The same words in the looser spellings people actually use: х as "h", щ as "sch", ц as
        // "c", й as "j", ё as plain "e" — the variations the scheme's folding exists for.
        val casual = mapOf('х' to "h", 'щ' to "sch", 'ц' to "c", 'й' to "j", 'ё' to "e", 'ы' to "i")
        var casualTop3 = 0; var casualTotal = 0
        for (sentence in sentences.take(400)) for (i in sentence.indices) {
            val word = sentence[i]
            if (word.none { it in casual }) continue
            val typed = word.map { casual[it] ?: scheme.romanize(it.toString()) }.joinToString("")
            casualTotal++
            val context = transliterator.contextOf(sentence.getOrNull(i - 1), sentence.getOrNull(i - 2))
            if (word in transliterator.candidates(typed, context, 3)) casualTop3++
        }
        val casualRate = 100.0 * casualTop3 / casualTotal
        println("ru_RU translit, casual spellings: top-3 %.1f %% of %d".format(casualRate, casualTotal))
        for ((latin, cyrillic) in listOf("privet" to "привет", "spasibo" to "спасибо", "horosho" to "хорошо",
                "kak dela" to "как", "pozhaluysta" to "пожалуйста", "segodnya" to "сегодня", "eto" to "это")) {
            assertTrue("$latin → $cyrillic", cyrillic in transliterator.candidates(latin.substringBefore(' '), limit = 3))
        }

        assertTrue("touch-noise correction regressed: $noise", noise.fixedRate >= RU_NOISE_FIXED && noise.wrongRate <= RU_NOISE_WRONG)
        assertTrue("phonetic touch-noise correction regressed: $phoneticNoise", phoneticNoise.fixedRate >= RU_NOISE_FIXED && phoneticNoise.wrongRate <= RU_NOISE_WRONG)
        assertTrue("damage to correct words regressed: $damage", damage <= RU_DAMAGE)
        assertTrue("orthographic correction regressed: $orthography", orthography.fixedRate >= RU_ORTHO_FIXED && orthography.wrongRate <= RU_ORTHO_WRONG)
        assertTrue("orthographic strip recall regressed: $orthoStripRate", orthoStripRate >= RU_ORTHO_STRIP)
        assertTrue("transliteration regressed: top-1 $top1Rate top-3 $top3Rate", top1Rate >= RU_TRANSLIT_TOP1 && top3Rate >= RU_TRANSLIT_TOP3)
        assertTrue("casual-spelling transliteration regressed: $casualRate", casualRate >= RU_TRANSLIT_CASUAL_TOP3)
    }

    @Test fun russianHyphens() = hyphens("ru_RU", fixed = 79.0, wrong = 2.0) { index ->
        // The words of the report (email, 2026-12-30), typed with the hyphen and without.
        for (word in listOf("кто-то", "как-то", "по-моему", "когда-нибудь")) {
            assertEquals(null, index.correct(word))
            assertEquals(word, index.correct(word.replace("-", "")))
        }
        for (word in listOf("всё-таки", "все-таки")) assertEquals(null, index.correct(word))
        assertTrue(index.correct("всетаки") in setOf("всё-таки", "все-таки"))
        assertEquals("поэтому", index.correct("по-этому"))
        assertEquals("когда-нибудь", index.hyphenatedFrom("когда", "нибудь"))
        assertEquals("кто-то", index.hyphenatedFrom("кто", "то"))
        // Right as they are at least as often as not.
        assertEquals(null, index.hyphenatedFrom("я", "то"))
    }
    @Test fun ukrainianHyphens() = hyphens("uk_UA", fixed = 70.0, wrong = 8.0) { index ->
        assertEquals("коли-небудь", index.correct("колинебудь"))
        assertEquals("будь ласка", index.correct("будь-ласка"))
    }
    @Test fun frenchHyphens() = hyphens("fr_FR", fixed = 79.0, wrong = 2.5) { index ->
        assertEquals("peut-être", index.correct("peut-etre"))
        assertEquals("là-bas", index.correct("la-bas"))
        assertEquals("rendez-vous", index.correct("rendezvous"))
        assertEquals("qu'est-ce", index.correct("qu'estce"))
        assertEquals(null, index.hyphenatedFrom("peut", "être"))
    }

    /**
     * Words with a hyphen ("кто-то", "peut-être") in the held-out text, typed four ways: right,
     * without the hyphen, with a slip on one letter, and with accents left off.
     */
    private fun hyphens(id: String, fixed: Double, wrong: Double, check: (AutocorrectIndex) -> Unit) {
        val engine = install(id)
        val sentences = sentences(id)
        assumeTrue("no held-out $id sentences", sentences.isNotEmpty())
        val index = engine.index
        val random = Random(66)
        fun hyphenated(corrupt: (String) -> String?) = measure(engine, sentences) { w -> if ('-' in w) corrupt(w) else null }
        var total = 0; var known = 0; var changed = 0
        val changes = LinkedHashSet<String>()
        for (sentence in sentences) for (i in sentence.indices) {
            val word = sentence[i].takeIf { '-' in it } ?: continue
            total++
            if (index.isKnown(word)) known++
            index.correct(word, index.contextOf(sentence.getOrNull(i - 1), sentence.getOrNull(i - 2)))?.let { changed++; changes += "$word→$it" }
        }
        val misses = LinkedHashSet<String>()
        val dropped = hyphenated { w -> w.replace("-", "").takeIf { !index.isKnown(it) } }
        for (sentence in sentences) for (w in sentence) if ('-' in w) {
            val typed = w.replace("-", "")
            if (!index.isKnown(typed)) index.correct(typed).let { if (it != w) misses += "$typed→$it" }
        }
        val slip = hyphenated { w ->
            val at = w.indices.filter { w[it] != '-' }.random(random)
            val key = w[at]
            val near = engine.geometry.keys.filter { it != key && engine.geometry.areAdjacent(key, it) }
            if (near.isEmpty()) null else w.replaceRange(at, at + 1, near.random(random).toString()).takeIf { !index.isKnown(it) }
        }
        val bare = hyphenated { w -> stripAccents(w).takeIf { it != w && !index.isKnown(it) } }
        println("$id hyphenated: $total in text, %.1f %% known, %.2f %% changed though right $changes".format(100.0 * known / total, 100.0 * changed / total))
        println("$id hyphen left out: $dropped")
        println("$id hyphen left out, misses: ${misses.take(40)}")
        println("$id hyphenated, one slip: $slip")
        println("$id hyphenated, accents left off: $bare")
        println("$id correct words damaged (all words): %.3f %%".format(damage(engine, sentences)))
        if (!index.hasHyphenatedWords) return // A pack from before 1.3.0: measured, not held to this.
        check(index)
        assertTrue("hyphen restoration regressed: $dropped", dropped.fixedRate >= fixed && dropped.wrongRate <= wrong)
        assertTrue("words typed right were changed: $changes", 100.0 * changed / total <= 2.0)
    }

    /** Percentage of correctly typed words of three letters or more that correction changes. */
    private fun damage(engine: Engine, sentences: List<List<String>>): Double {
        var clean = 0; var damaged = 0
        for (sentence in sentences) for (i in sentence.indices) {
            val word = sentence[i]
            if (word.length < 3) continue
            clean++
            val result = engine.index.correct(word, engine.index.contextOf(sentence.getOrNull(i - 1), sentence.getOrNull(i - 2)))
            if (result != null && result != word) damaged++
        }
        return 100.0 * damaged / clean
    }

    /** [word] typed with Gaussian tap noise on [geometry], resolved to the nearest key; null if the
     * word has a character that isn't a key. */
    private fun typeWithNoise(geometry: KeyboardGeometry, word: String, noise: Float, random: Random): String? {
        val keys = geometry.keys
        val out = StringBuilder()
        for (c in word) {
            val (cx, cy) = geometry.centerOf(c) ?: return null
            val x = cx + gaussian(random) * noise
            val y = cy + gaussian(random) * noise
            out.append(keys.minBy { geometry.squaredDistanceFromPoint(x, y, it) })
        }
        return out.toString()
    }

    private fun gaussian(random: Random): Float {
        val u = 1.0 - random.nextDouble()
        val v = random.nextDouble()
        return (kotlin.math.sqrt(-2.0 * kotlin.math.ln(u)) * kotlin.math.cos(2 * Math.PI * v)).toFloat()
    }

    /** English (UK), the bundled English model re-spelled from VarCon (Reddit, 2026-12-20). */
    @Test
    fun britishEnglish() {
        val engine = install("en_GB")
        val index = engine.index
        assertEquals("EN GB", engine.locale.spacebarName)
        for (word in listOf("colour", "favourite", "organise", "travelled", "centre", "behaviour")) {
            assertTrue("$word should be a word", index.isKnown(word))
            assertEquals(null, index.correct(word))
        }
        // US spellings are typos now, put right.
        assertEquals("colour", index.correct("color"))
        assertEquals("favourite", index.correct("favorite"))
        assertEquals("organise", index.correct("organize"))
        assertEquals("colour", index.alternatives("color", 3).first())
        // British in another sense, so left alone; ordinary English unchanged.
        for (word in listOf("meter", "check", "program")) assertTrue("$word should stay a word", index.isKnown(word))
        assertEquals("the", index.correct("teh"))
        assertEquals("receive", index.correct("recieve"))
    }
}

// Portuguese floors, set just under the measured values in the class doc.
private const val PT_ACCENT_FIXED = 91.0
private const val PT_ACCENT_WRONG = 2.0
private const val PT_OFFERED = 48.0
private const val PT_NOISE_FIXED = 57.0
private const val PT_NOISE_WRONG = 2.5
private const val PT_DAMAGE = 0.3

// Italian and Russian floors, set just under the measured values in the class doc.
private const val IT_ACCENT_FIXED = 93.0
private const val IT_ACCENT_WRONG = 1.5
private const val IT_NOISE_FIXED = 58.5
private const val IT_NOISE_WRONG = 3.0
private const val IT_DAMAGE = 0.2
private const val RU_NOISE_FIXED = 54.0
private const val RU_NOISE_WRONG = 3.0
private const val RU_DAMAGE = 0.25
private const val RU_ORTHO_FIXED = 77.0
private const val RU_ORTHO_WRONG = 3.0
private const val RU_ORTHO_STRIP = 84.0
private const val RU_TRANSLIT_TOP1 = 96.0
private const val RU_TRANSLIT_TOP3 = 99.0
private const val RU_TRANSLIT_CASUAL_TOP3 = 92.0
