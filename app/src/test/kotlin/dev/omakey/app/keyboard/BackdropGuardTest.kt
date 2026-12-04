package dev.omakey.app.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards "a painting never changes the keyboard's size" (crafted themes spec, anti-goal).
 *
 * The theme-lab spike's painted themes left a band of sky above the suggestion strip. The rule now:
 * the backdrop is a draw-only modifier, applied exactly where the keyboard's solid background was,
 * so it fills the box the keyboard already is and takes part in no measurement.
 */
class BackdropGuardTest {

    private val repoRoot: File = generateSequence(File("").absoluteFile) { it.parentFile }
        .first { File(it, "settings.gradle.kts").exists() }

    private val ui = File(repoRoot, "app/src/main/kotlin/dev/omakey/app/keyboard/ui")
    private val backdrop by lazy { File(ui, "ThemeBackdrop.kt").readText() }
    private val root by lazy { File(ui, "KeyboardRoot.kt").readText() }

    /** The body of `fun Modifier.craftedBackdrop(...)`, up to the next top-level declaration. */
    private val modifierBody by lazy {
        val start = backdrop.indexOf("fun Modifier.craftedBackdrop(")
        assertTrue("craftedBackdrop not found", start >= 0)
        val end = Regex("\n(private |internal )?(fun|object|class|val) ").find(backdrop, start + 1)?.range?.first ?: backdrop.length
        backdrop.substring(start, end)
    }

    @Test fun `the backdrop modifier only draws`() {
        val sizing = listOf(".height(", ".size(", "fillMax", "aspectRatio", ".layout", ".padding(", ".offset(", "wrapContent", ".requiredHeight(")
        val found = sizing.filter { modifierBody.contains(it) }
        assertEquals("craftedBackdrop must not measure or place", emptyList<String>(), found)
        assertTrue("craftedBackdrop must draw via drawWithCache", modifierBody.contains("drawWithCache"))
    }

    @Test fun `the backdrop's drawing is remembered, so a keystroke doesn't rebuild it`() {
        assertTrue("craftedBackdrop must remember its draw modifier", modifierBody.contains("remember("))
    }

    @Test fun `the image cache is sized in bytes`() {
        assertTrue(backdrop.contains("override fun sizeOf"))
    }

    @Test fun `the keyboard draws the backdrop where its solid background was, and nowhere else`() {
        assertEquals("craftedBackdrop call sites in KeyboardRoot", 2, Regex("\\.craftedBackdrop\\(").findAll(root).count())
        // The two are the floating card and the docked/one-handed box, the old `.background` sites.
        assertTrue(root.contains(".craftedBackdrop(theme, androidx.compose.foundation.shape.RoundedCornerShape(24.dp))"))
        assertTrue(root.contains("Modifier.craftedBackdrop(theme)"))
        assertTrue(
            "the old solid keyboard background is gone from the keyboard box",
            !root.contains(".background(theme.keyboardBackground.toComposeColor(), androidx.compose.foundation.shape.RoundedCornerShape(24.dp))"),
        )
    }
}
