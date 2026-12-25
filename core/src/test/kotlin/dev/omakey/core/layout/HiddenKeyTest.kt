package dev.omakey.core.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class HiddenKeyTest {
    private fun shown(settings: LayoutSettings, layout: KeyboardLayout = Layouts.QwertyEnUS) =
        LetterDisplay.apply(layout, settings, switchTargets = 1, languageLabel = "EN", digits = "0123456789")

    private fun bottom(layout: KeyboardLayout) = layout.rows.last().keys
    private fun width(layout: KeyboardLayout) = bottom(layout).sumOf { it.widthWeight.toDouble() }
    private fun codes(layout: KeyboardLayout) = bottom(layout).map { it.code }

    private val plain = shown(LayoutSettings())
    private val space = bottom(plain).indexOfFirst { it.code == SpecialKeyCode.SPACE }
    private val left = bottom(plain)[space - 1]
    private val right = bottom(plain)[space + 1]

    private fun assertOnlyMissing(layout: KeyboardLayout, vararg gone: KeyDefinition) {
        assertEquals(codes(plain) - gone.map { it.code }.toSet(), codes(layout))
        // The spacebar takes the room, so every other key stays where it was.
        assertEquals(width(plain), width(layout), 0.001)
        assertEquals(
            bottom(plain)[space].widthWeight + gone.sumOf { it.widthWeight.toDouble() }.toFloat(),
            layout.keyForCode(SpecialKeyCode.SPACE)!!.widthWeight,
            0.001f,
        )
        assertEquals(emptyList<String>(), layout.validate())
    }

    @Test
    fun `right of the spacebar hidden`() = assertOnlyMissing(shown(LayoutSettings(spacebarSideKey = HIDDEN_KEY)), right)

    @Test
    fun `left of the spacebar hidden, and emoji moves to the bar`() {
        assertOnlyMissing(shown(LayoutSettings(emojiSlotKey = HIDDEN_KEY)), left)
        assertTrue(emojiKeyInBar(HIDDEN_KEY, languageCount = 1))
        assertTrue(SuggestionBarButtons.Trailing.EMOJI in SuggestionBarButtons.trailing(1, HIDDEN_KEY, false))
    }

    @Test
    fun `both hidden`() =
        assertOnlyMissing(shown(LayoutSettings(spacebarSideKey = HIDDEN_KEY, emojiSlotKey = HIDDEN_KEY)), left, right)

    @Test
    fun `every bundled English layout can lose both`() {
        for (layout in listOf(Layouts.QwertyEnUS, EnglishLayouts.Qwertz, EnglishLayouts.Azerty, EnglishLayouts.Dvorak)) {
            val both = shown(LayoutSettings(spacebarSideKey = HIDDEN_KEY, emojiSlotKey = HIDDEN_KEY), layout)
            assertEquals(layout.id, layout.rows.last().keys.size - 2, bottom(both).size)
            assertEquals(layout.id, emptyList<String>(), both.validate())
        }
    }

    @Test
    fun `a layout without the key is unchanged`() {
        val bare = Layouts.QwertyEnUS.copy(
            rows = Layouts.QwertyEnUS.rows.dropLast(1) + KeyRow(bottom(Layouts.QwertyEnUS).filter { it.code != left.code && it.code != right.code }),
        )
        assertSame(bare, bare.withSpacebarSideKey(HIDDEN_KEY))
        assertSame(bare, bare.withEmojiSlotKey(HIDDEN_KEY, languageCount = 1))
    }

    @Test
    fun `the full stop is still on the symbols page`() {
        assertFalse(shown(LayoutSettings(spacebarSideKey = HIDDEN_KEY)).rows.flatMap { it.keys }.any { it.committedText == "." })
        for (page in listOf(Layouts.Symbols1, Layouts.ClassicSymbols1)) {
            assertTrue(page.rows.flatMap { it.keys }.any { it.committedText == "." })
        }
    }

    @Test
    fun `the choice survives storage`() {
        assertEquals(HIDDEN_KEY, sanitizeSpacebarSideKey(HIDDEN_KEY))
        assertEquals(HIDDEN_KEY, sanitizeEmojiSlotKey(HIDDEN_KEY))
        assertEquals(HIDDEN_KEY, emojiSlotKeyFromStored(HIDDEN_KEY, legacySwap = true))
    }
}
