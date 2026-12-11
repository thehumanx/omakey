package dev.omakey.core.backup

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupArchiveTest {

    private fun tempDir(): File = Files.createTempDirectory("backup-test").toFile()

    private fun manifest(version: Int = BackupArchive.VERSION, parts: List<String> = BackupPart.entries.map { it.id }) =
        BackupManifest(BackupArchive.FORMAT, version, "6.3.0", 1_700_000_000_000, parts)

    private val sample = BackupData(
        preferences = mapOf("settings" to mapOf("omakey_gesture_prefs" to mapOf("long_press_ms" to PrefValue.of(500)!!))),
        words = listOf(BackupWord("hello", 30, true, 5L, true, "en_US", "Hello")),
        snippets = listOf(
            BackupSnippet("Address", "1 Main St", false, "@@", 0, 1L, 2L),
            BackupSnippet("Bank PIN", null, true, null, 1, 1L, 2L),
        ),
        clipboard = listOf(BackupClip("copied", 9L, true, "text", null), BackupClip("", 10L, false, "image", "a.png")),
        packs = listOf(BackupPack("es_ES", "3")),
    )

    private fun zip(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z -> entries.forEach { (name, bytes) -> z.putNextEntry(ZipEntry(name)); z.write(bytes); z.closeEntry() } }
        return out.toByteArray()
    }

    @Test
    fun `a backup round trips with its files`() {
        val src = tempDir()
        val image = File(src, "a.png").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val pack = File(src, "es.zip").apply { writeBytes(byteArrayOf(9, 8, 7, 6)) }
        val out = ByteArrayOutputStream()
        BackupArchive.write(out, manifest(), sample, mapOf("clipboard/a.png" to image, "packs/es_ES.zip" to pack))

        val into = tempDir()
        val result = BackupArchive.read(ByteArrayInputStream(out.toByteArray()), into) as BackupReadResult.Ok
        assertEquals(sample, result.contents.data)
        assertEquals(BackupPart.entries.toSet(), result.contents.parts)
        assertArrayEquals(byteArrayOf(1, 2, 3), File(into, "clipboard/a.png").readBytes())
        assertArrayEquals(byteArrayOf(9, 8, 7, 6), File(into, "packs/es_ES.zip").readBytes())
    }

    @Test
    fun `a newer version is refused before extracting`() {
        val out = ByteArrayOutputStream()
        val newer = manifest(version = BackupArchive.VERSION + 1).copy(appVersion = "9.0.0")
        val other = File(tempDir(), "x").apply { writeBytes(byteArrayOf(1)) }
        BackupArchive.write(out, newer, sample, mapOf("clipboard/x" to other))
        val into = tempDir()
        assertEquals(BackupReadResult.TooNew("9.0.0"), BackupArchive.read(ByteArrayInputStream(out.toByteArray()), into))
        assertTrue(into.listFiles().isNullOrEmpty())
    }

    @Test
    fun `unknown keys and unknown parts are ignored`() {
        val bytes = zip(
            "manifest.json" to """{"format":"omakey-backup","version":1,"appVersion":"7.0","createdAt":1,"parts":["words","stickers"],"device":"x"}""".toByteArray(),
            "data.json" to """{"words":[{"word":"hi","frequency":1,"isUserAdded":true,"lastUsedTimestamp":1,"mood":"happy"}],"stickers":[]}""".toByteArray(),
        )
        val result = BackupArchive.read(ByteArrayInputStream(bytes), tempDir()) as BackupReadResult.Ok
        assertEquals(setOf(BackupPart.WORDS), result.contents.parts)
        assertEquals("hi", result.contents.data.words!!.single().word)
    }

    @Test
    fun `a file that is not a backup is not read`() {
        val notZip = ByteArray(200) { it.toByte() }
        val noManifest = zip("data.json" to "{}".toByteArray())
        val wrongFormat = zip(
            "manifest.json" to """{"format":"omakey-snippets","version":1}""".toByteArray(),
            "data.json" to "{}".toByteArray(),
        )
        val noData = zip("manifest.json" to """{"format":"omakey-backup","version":1}""".toByteArray())
        val good = ByteArrayOutputStream().also { BackupArchive.write(it, manifest(), sample, emptyMap()) }.toByteArray()
        val truncated = good.copyOf(good.size / 2)
        for (bytes in listOf(notZip, noManifest, wrongFormat, noData, truncated)) {
            val into = tempDir()
            assertEquals(BackupReadResult.NotABackup, BackupArchive.read(ByteArrayInputStream(bytes), into))
            assertFalse(into.exists() && !into.listFiles().isNullOrEmpty())
        }
    }

    @Test
    fun `entries escaping the folder are rejected`() {
        val parent = tempDir()
        val into = File(parent, "into")
        val bytes = zip(
            "manifest.json" to """{"format":"omakey-backup","version":1}""".toByteArray(),
            "../evil" to byteArrayOf(1),
            "data.json" to "{}".toByteArray(),
        )
        assertEquals(BackupReadResult.NotABackup, BackupArchive.read(ByteArrayInputStream(bytes), into))
        assertFalse(File(parent, "evil").exists())
    }

    @Test
    fun `oversized archives are rejected`() {
        val entries = (0..BackupArchive.MAX_ENTRIES).map { "clipboard/$it" to byteArrayOf(0) }.toTypedArray()
        val bytes = zip("manifest.json" to """{"format":"omakey-backup","version":1}""".toByteArray(), *entries)
        assertEquals(BackupReadResult.NotABackup, BackupArchive.read(ByteArrayInputStream(bytes), tempDir()))
    }

    @Test
    fun `pref values round trip every type`() {
        val values = listOf<Any>("text", 7, 7_000_000_000L, 1.5f, true, setOf("a", "b"))
        for (v in values) assertEquals(v, PrefValue.of(v)!!.toValue())
    }
}
