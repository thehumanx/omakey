package dev.omakey.core.backup

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupPartTest {

    @Test
    fun `every preference file in the code belongs to a part or is excluded`() {
        val names = listOf(File("src/main"), File("../app/src/main"))
            .flatMap { it.walkTopDown().filter { f -> f.extension == "kt" }.toList() }
            .flatMap { f -> Regex("""PREFS_NAME = "(omakey_[a-z_]+)"""").findAll(f.readText()).map { it.groupValues[1] }.toList() }
            .toSet()
        assertTrue("found only $names", names.size >= 20)
        assertEquals(emptySet<String>(), names - BackupPrefs.OWNER.keys - BackupPrefs.NEVER)
    }

    @Test
    fun `no file is both owned and excluded`() =
        assertEquals(emptySet<String>(), BackupPrefs.OWNER.keys intersect BackupPrefs.NEVER)

    @Test
    fun `part ids round trip and unknown is null`() {
        BackupPart.entries.forEach { assertEquals(it, BackupPart.fromId(it.id)) }
        assertNull(BackupPart.fromId("stickers"))
    }
}
