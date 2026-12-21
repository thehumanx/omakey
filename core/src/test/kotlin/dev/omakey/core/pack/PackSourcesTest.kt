package dev.omakey.core.pack

import dev.omakey.core.layout.LayoutRepository
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Every pack's hand-written sources (`languages/<id>/`) parse the way the app reads them, before a
 * model is ever built: the manifest, its layouts, and the profile. */
class PackSourcesTest {
    private val json = Json { ignoreUnknownKeys = true }

    private val packs: List<File> by lazy {
        var dir: File? = File("").absoluteFile
        while (dir != null && !File(dir, "languages").isDirectory) dir = dir.parentFile
        File(dir ?: error("languages/ not found"), "languages").listFiles()!!.filter { File(it, "manifest.json").isFile }
    }

    @Test
    fun `every pack's manifest, layouts and profile load`() {
        assertTrue(packs.map { it.name }.containsAll(listOf("de_DE", "pl_PL", "uk_UA")))
        for (pack in packs) {
            val manifest = json.decodeFromString(PackManifest.serializer(), File(pack, "manifest.json").readText())
            assertEquals(pack.name, manifest.id)
            if (manifest.base != null) {
                // A variant of a built-in language (English (UK)): its layouts and rules are the
                // built-in one's, so it has none of its own; its notices ship in the zip.
                assertTrue("${pack.name}: base", dev.omakey.core.locale.KeyboardLocale.bundled.any { it.id == manifest.base })
                assertTrue("${pack.name}: no layouts of its own", manifest.layouts.isEmpty())
                assertTrue("${pack.name}: needs an app that reads base", manifest.minAppVersionCode > 77)
                File(pack, "LICENSE-varcon.txt").takeIf { pack.name == "en_GB" }?.let { assertTrue(it.isFile) }
                continue
            }
            val ids = manifest.layouts.map { LayoutRepository.parse(File(pack, it).readText()).id }
            assertTrue("${pack.name}: letter layout", manifest.letterLayout in ids)
            val profile = json.decodeFromString(ProfileSpec.serializer(), File(pack, manifest.profile).readText()).toProfile()
            // Every emoji word is one word as the keyboard sees it, or it could never be looked up.
            val spec = json.decodeFromString(ProfileSpec.serializer(), File(pack, manifest.profile).readText())
            for (word in spec.emojiWords.keys) assertTrue("${pack.name}: $word", profile.isWord(word))
        }
    }

    // 2026-12-21: each language's own sign in the dollar's places (CurrencySign).
    @Test
    fun `each pack names its own currency sign, one character`() {
        val expected = mapOf(
            "en_GB" to "£", "de_DE" to "€", "fr_FR" to "€", "es_ES" to "€", "it_IT" to "€", "pl_PL" to "€",
            "tr_TR" to "₺", "ru_RU" to "₽", "uk_UA" to "₴", "ne_NP" to "₨", "pt_BR" to null,
        )
        for (pack in packs) {
            val manifest = json.decodeFromString(PackManifest.serializer(), File(pack, "manifest.json").readText())
            assertEquals(pack.name, expected[pack.name], manifest.currency)
        }
    }
}
