package dev.omakey.app.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards "only key faces may be see-through" (crafted themes spec).
 *
 * A crafted theme's keyboardBackground is clear, so its painting shows behind the keys. Anything
 * that draws *over* other content and filled itself with keyboardBackground (or drew text in it on
 * an ink fill) turned invisible: the theme-lab spike's blank white tile and white key popup. Those
 * surfaces use OmakeyTheme.floatSurface / onInk / solidBackground instead, which are the old
 * colours for every other theme and solid colours for crafted ones.
 */
class FloatingSurfaceGuardTest {

    private val repoRoot: File = generateSequence(File("").absoluteFile) { it.parentFile }
        .first { File(it, "settings.gradle.kts").exists() }

    private val sources: Map<String, String> by lazy {
        listOf("app/src/main/kotlin/dev/omakey/app/keyboard", "extensions-builtin/src/main")
            .flatMap { File(repoRoot, it).walkTopDown().filter { f -> f.isFile && f.extension == "kt" }.toList() }
            .associate { it.name to it.readText() }
    }

    private fun offenders(pattern: Regex) = sources.filter { (_, text) -> pattern.containsMatchIn(text) }.keys.sorted()

    @Test fun `nothing draws text or icons in the keyboard background colour`() {
        // Text on an ink (label-coloured) fill: the banner, the active quick-access tile, "Done".
        assertEquals(emptyList<String>(), offenders(Regex("""color = theme\.keyboardBackground\.""")))
        assertEquals(emptyList<String>(), offenders(Regex("""tile\.active\) theme\.keyboardBackground""")))
    }

    @Test fun `overlays that cover the keys are solid`() {
        // The trackpad, the symbols peek and the long-press strip are drawn over the keys.
        assertEquals(emptyList<String>(), offenders(Regex("""\.alpha\(alpha\)\s*\n\s*\.background\(theme\.keyboardBackground""")))
        // The resize scrim.
        assertEquals(emptyList<String>(), offenders(Regex("""keyboardBackground\.toComposeColor\(\)\.copy\(alpha""")))
        // The clipboard's action sheet.
        assertEquals(emptyList<String>(), offenders(Regex("""\.background\(theme\.keyboardBackground\.toComposeColor\(\), RoundedCornerShape\(topStart""")))
    }

    @Test fun `ink chips draw their content in onInk, not a clear strip colour`() {
        // The snippet chip drew its icon and text in stripSurface, which is clear on a crafted theme.
        assertEquals(emptyList<String>(), offenders(Regex("""val onInk = stripSurface\.toComposeColor\(\)""")))
    }

    @Test fun `the clipboard notice pill is solid`() {
        assertEquals(emptyList<String>(), offenders(Regex("""\.background\(theme\.keyBackground\.toComposeColor\(\), RoundedCornerShape\(50\)\)""")))
    }

    @Test fun `the Settings size preview draws the theme's backdrop`() {
        val overlays = File(repoRoot, "app/src/main/kotlin/dev/omakey/app/settings/SettingsOverlays.kt").readText()
        assertTrue(overlays.contains("craftedBackdrop(theme"))
        assertEquals(0, Regex("""\.background\(theme\.keyboardBackground\.toComposeColor\(\)\)""").findAll(overlays).count())
    }

    @Test fun `autofill chips are solid`() {
        // Android draws them in its own surface: a see-through key colour has nothing behind it.
        assertTrue(sources.getValue("InlineAutofillStyle.kt").contains("theme.floatSurface"))
    }

    @Test fun `the key popup sits on the floating surface`() {
        val tap = sources.getValue("TapPreview.kt")
        assertTrue(tap.contains("theme.floatSurface"))
        assertTrue(tap.contains("theme.labelOn(theme.floatSurface)"))
    }
}
