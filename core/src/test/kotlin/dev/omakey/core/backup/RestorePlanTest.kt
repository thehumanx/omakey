package dev.omakey.core.backup

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Test

class RestorePlanTest {

    private fun contents(parts: Set<BackupPart>, data: BackupData, folder: File = Files.createTempDirectory("rp").toFile()) =
        BackupContents(BackupManifest(BackupArchive.FORMAT, 1, "6.3.0", 0, parts.map { it.id }), data, folder)

    private val words = (1..412).map { BackupWord("w$it") }
    private val blocked = mapOf(
        "words" to mapOf("omakey_blocked_words" to mapOf(
            "blocked_en_US" to PrefValue.of(setOf("a", "b", "c", "d", "e"))!!,
            "blocked_es_ES" to PrefValue.of(setOf("f", "g", "h", "i"))!!,
        )),
    )
    private val snippets = (1..12).map { BackupSnippet("s$it", "t") } + listOf(BackupSnippet("PIN", secret = true), BackupSnippet("Card", secret = true))
    private val clips = (1..38).map { BackupClip("c$it", pinned = it <= 5) }

    @Test
    fun `only parts present in the file are offered`() {
        val c = contents(setOf(BackupPart.WORDS, BackupPart.SNIPPETS), BackupData(words = words, snippets = snippets))
        assertEquals(listOf(BackupPart.WORDS, BackupPart.SNIPPETS), RestorePlanner.summaries(c) { it }.map { it.part })
    }

    @Test
    fun `unticked parts are reported as kept`() {
        val c = contents(setOf(BackupPart.WORDS, BackupPart.CLIPBOARD), BackupData(words = words, clipboard = clips))
        val plan = RestorePlanner.plan(c, setOf(BackupPart.WORDS), installedPacks = emptySet())
        assertEquals(setOf(BackupPart.WORDS), plan.chosen)
        assertEquals(setOf(BackupPart.CLIPBOARD), plan.kept)
    }

    @Test
    fun `a part not in the file can't be chosen`() {
        val c = contents(setOf(BackupPart.WORDS), BackupData(words = words))
        assertEquals(setOf(BackupPart.WORDS), RestorePlanner.plan(c, BackupPart.entries.toSet(), emptySet()).chosen)
    }

    @Test
    fun `languages chosen removes packs the file does not have, never built-in English`() {
        val c = contents(setOf(BackupPart.LANGUAGES), BackupData(packs = listOf(BackupPack("es_ES", "3"))))
        val plan = RestorePlanner.plan(c, setOf(BackupPart.LANGUAGES), installedPacks = setOf("de_DE", "en_US", "es_ES"))
        assertEquals(listOf("es_ES"), plan.packsToInstall)
        assertEquals(listOf("de_DE"), plan.packsToRemove)
    }

    @Test
    fun `languages unticked installs and removes nothing`() {
        val c = contents(setOf(BackupPart.LANGUAGES, BackupPart.WORDS), BackupData(words = words, packs = listOf(BackupPack("es_ES", "3"))))
        val plan = RestorePlanner.plan(c, setOf(BackupPart.WORDS), installedPacks = setOf("de_DE"))
        assertEquals(emptyList<String>(), plan.packsToInstall)
        assertEquals(emptyList<String>(), plan.packsToRemove)
    }

    @Test
    fun `secret snippets are listed by name to re-enter`() {
        val c = contents(setOf(BackupPart.SNIPPETS), BackupData(snippets = snippets))
        assertEquals(listOf("PIN", "Card"), RestorePlanner.plan(c, setOf(BackupPart.SNIPPETS), emptySet()).secretsToReenter)
        assertEquals(emptyList<String>(), RestorePlanner.plan(c, emptySet(), emptySet()).secretsToReenter)
    }

    @Test
    fun `summary wording`() {
        val folder = Files.createTempDirectory("rp").toFile()
        File(folder, "packs").mkdirs()
        File(folder, "packs/es_ES.zip").writeBytes(ByteArray(7 * 1024 * 1024))
        File(folder, "packs/ne_NP.zip").writeBytes(ByteArray(7 * 1024 * 1024))
        val c = contents(
            BackupPart.entries.toSet(),
            BackupData(
                preferences = blocked + mapOf("themes" to mapOf("omakey_custom_theme_prefs" to mapOf(
                    "custom_themes_json" to PrefValue.of("""[{"name":"a"},{"name":"b"},{"name":"c"}]""")!!,
                ))),
                words = words, snippets = snippets, clipboard = clips,
                packs = listOf(BackupPack("es_ES", "3"), BackupPack("ne_NP", "1")),
            ),
            folder,
        )
        val names = mapOf("es_ES" to "Spanish", "ne_NP" to "Nepali")
        val s = RestorePlanner.summaries(c) { names[it] ?: it }.associate { it.part to it.detail }
        assertEquals("All your settings", s[BackupPart.SETTINGS])
        assertEquals("3 of your own", s[BackupPart.THEMES])
        assertEquals("412 words, 9 blocked", s[BackupPart.WORDS])
        assertEquals("14 snippets, 2 secret to re-enter", s[BackupPart.SNIPPETS])
        assertEquals("38 items, 5 pinned", s[BackupPart.CLIPBOARD])
        assertEquals("Spanish, Nepali · 14 MB", s[BackupPart.LANGUAGES])
    }

    @Test
    fun `summary wording without extras`() {
        val c = contents(
            setOf(BackupPart.WORDS, BackupPart.SNIPPETS, BackupPart.CLIPBOARD, BackupPart.THEMES),
            BackupData(words = listOf(BackupWord("one")), snippets = listOf(BackupSnippet("a", "b")), clipboard = listOf(BackupClip("x"))),
        )
        val s = RestorePlanner.summaries(c) { it }.associate { it.part to it.detail }
        assertEquals("1 word", s[BackupPart.WORDS])
        assertEquals("1 snippet", s[BackupPart.SNIPPETS])
        assertEquals("1 item", s[BackupPart.CLIPBOARD])
        assertEquals("Your theme and font", s[BackupPart.THEMES])
    }
}
