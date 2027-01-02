package dev.omakey.core.pack

import dev.omakey.core.locale.LocaleRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PackUpdatesTest {
    @get:Rule val temp = TemporaryFolder()

    private val repo = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "languages/ru_RU").isDirectory }
    private val published = PackUpdates.parse(File(repo, "core/src/main/assets/${PackUpdates.ASSET}").readText())

    private fun entry(id: String, version: String, needs: Int = 0, format: Int = PackManifest.FORMAT) =
        PackIndexEntry(id, id, id, version, format, needs, 1, "", "$id.zip")
    private fun waiting(known: List<PackIndexEntry>, vararg installed: Pair<String, String>) =
        PackUpdates.waiting(known, mapOf(*installed), appVersionCode = 99).map { it.id to it.packVersion }

    @Test fun `an older pack has an update, a current or newer one has not`() {
        val known = listOf(entry("fr_FR", "1.3.0"), entry("ru_RU", "1.3.0"), entry("es_ES", "1.2.0"))
        assertEquals(listOf("ru_RU" to "1.3.0"), waiting(known, "ru_RU" to "1.2.0", "fr_FR" to "1.3.0", "es_ES" to "1.10.0", "xx_XX" to "1"))
    }

    @Test fun `the newest this app can use`() {
        val known = listOf(entry("ru_RU", "1.3.0"), entry("ru_RU", "1.4.0"), entry("ru_RU", "1.5.0", needs = 100), entry("ru_RU", "2.0.0", format = 2))
        assertEquals(listOf("ru_RU" to "1.4.0"), waiting(known, "ru_RU" to "1.2.0"))
    }

    @Test fun `a list that can't be read means no updates`() {
        assertEquals(emptyList<PackIndexEntry>(), PackUpdates.parse("not json"))
    }

    @Test fun `the app ships with the versions in languages`() {
        val manifests = File(repo, "languages").listFiles()!!.filter { File(it, "manifest.json").isFile }
            .map { PackLoader.readManifest(it) }.associate { it.id to it.packVersion }
        assertEquals(
            "run scripts/publish_index.py with the new packs built, and commit ${PackUpdates.ASSET}",
            manifests.toSortedMap(), published.associate { it.id to it.packVersion }.toSortedMap(),
        )
    }

    @Test fun `the chip shows until seen, tapped or glimpsed three times, and again for the next version`() {
        val updates = listOf(entry("ru_RU", "1.3.0"))
        val fresh = PackUpdateState()
        fun offered(state: PackUpdateState, of: List<PackIndexEntry> = updates) = PackUpdateNotice.shouldOffer(state, of)
        assertTrue(offered(fresh))
        assertFalse(offered(fresh, emptyList()))
        assertFalse(offered(PackUpdateNotice.afterShown(fresh, updates, 3_000, tapped = false)))
        assertFalse(offered(PackUpdateNotice.afterShown(fresh, updates, 100, tapped = true)))
        var glimpsed = fresh
        repeat(2) { glimpsed = PackUpdateNotice.afterShown(glimpsed, updates, 300, tapped = false); assertTrue(offered(glimpsed)) }
        glimpsed = PackUpdateNotice.afterShown(glimpsed, updates, 300, tapped = false)
        assertFalse(offered(glimpsed))
        assertTrue(offered(glimpsed, listOf(entry("ru_RU", "1.4.0"))))
        assertTrue(offered(glimpsed, updates + entry("fr_FR", "1.3.0")))
    }

    /** The open keyboard reloads a language only when it differs (the app's `LocaleManager`). */
    @Test fun `an updated pack is a different language, in the same place`() {
        val installer = PackInstaller(File(temp.root, "languages"))
        val registry = LocaleRegistry()
        val old = installer.install(TestPacks.zip(temp.newFile("v1.zip")))
        registry.register(old)
        registry.register(old.copy(id = "zz_ZZ"))
        val order = registry.available.value.map { it.id }
        val new = installer.install(TestPacks.zip(temp.newFile("v2.zip"), TestPacks.validEntries(version = "2.0.0")))
        assertNotEquals(old.languageModel, new.languageModel)
        registry.register(new)
        assertEquals(order, registry.available.value.map { it.id })
        assertEquals(new.languageModel, registry["es_ES"]!!.languageModel)
    }
}
