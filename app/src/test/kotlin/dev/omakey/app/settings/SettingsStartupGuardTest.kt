package dev.omakey.app.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Settings opened on a dark, blank screen for 3-4 seconds (2026-12-04): it loaded every sample of
 * every sound pack on the main thread before its first frame. And About crashed: painterResource
 * can't draw an adaptive (XML) launcher icon.
 */
class SettingsStartupGuardTest {
    private val root: File = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").exists() }
    private fun read(path: String) = File(root, path).readText()

    @Test fun `Settings doesn't load every sound pack`() {
        assertFalse(read("app/src/main/kotlin/dev/omakey/app/settings/SettingsActivity.kt").contains("preloadAllPacks"))
        val feedback = read("app/src/main/kotlin/dev/omakey/app/keyboard/KeyboardFeedback.kt")
        assertFalse("no option to load every pack", feedback.contains("preloadAllPacks"))
        assertTrue("previews load only their own takes", feedback.contains("previewAssets("))
        assertTrue("and after the first frame", feedback.contains("addIdleHandler"))
    }

    @Test fun `no launcher icon through painterResource`() {
        val offenders = File(root, "app/src/main/kotlin").walkTopDown().filter { it.extension == "kt" }
            .filter { Regex("""painterResource\(\s*R\.mipmap\.""").containsMatchIn(it.readText()) }.map { it.name }.toList()
        assertEquals(emptyList<String>(), offenders)
    }
}
