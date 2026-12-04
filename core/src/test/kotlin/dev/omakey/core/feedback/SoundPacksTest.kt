package dev.omakey.core.feedback

import dev.omakey.core.layout.SpecialKeyCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class SoundPacksTest {

    @Test
    fun `legacy ids map to packs`() {
        // The original clicks are back under their own ids (developer, 2026-12-02).
        assertEquals("click_crisp", SoundPacks.byId("click_crisp").id)
        assertEquals("click_deep", SoundPacks.byId("click_deep").id)
        assertEquals("click_soft", SoundPacks.byId("click_soft").id)
        assertEquals("click_classic", SoundPacks.byId("click_classic").id)
        assertEquals("click_deep", SoundPacks.DEFAULT)
        assertEquals("click_deep", SoundPacks.byId("nonsense").id)
        assertEquals("kalimba", SoundPacks.byId("kalimba").id)
        // Ids only the 2026-12-02 test build stored.
        assertEquals("click_deep", SoundPacks.byId("thock").id)
        assertEquals("click_soft", SoundPacks.byId("creamy").id)
        assertEquals("click_crisp", SoundPacks.byId("clack").id)
        assertEquals("click_deep", SoundPacks.byId("retro").id)
    }

    @Test
    fun `a pack missing from the manifest resolves to a present keyboards pack, else any present pack`() {
        val keyboardsPresent = setOf("click_soft", "kalimba")
        assertEquals("click_soft", SoundPacks.resolve("click_deep", keyboardsPresent).id)
        val onlyFun = setOf("bubble", "kalimba")
        // Shelf order among present packs: kalimba comes before bubble.
        assertEquals("kalimba", SoundPacks.resolve("click_deep", onlyFun).id)
        assertEquals("bubble", SoundPacks.resolve("bubble", onlyFun).id)
    }

    @Test
    fun `key codes map to events`() {
        assertEquals(FeedbackEvent.SPACE, FeedbackEvents.forKeyDown(SpecialKeyCode.SPACE, isCharacter = false))
        assertEquals(FeedbackEvent.ENTER, FeedbackEvents.forKeyDown(SpecialKeyCode.ENTER, isCharacter = false))
        assertEquals(FeedbackEvent.BACKSPACE, FeedbackEvents.forKeyDown(SpecialKeyCode.BACKSPACE, isCharacter = false))
        // The emoji/extensions key opens a panel: it pairs with the panel's own close (ABC).
        assertEquals(FeedbackEvent.PANEL_OPEN, FeedbackEvents.forKeyDown(SpecialKeyCode.EXTENSIONS, isCharacter = false))
        for (code in listOf(SpecialKeyCode.SHIFT, SpecialKeyCode.SYMBOLS, SpecialKeyCode.LETTERS, SpecialKeyCode.SETTINGS, SpecialKeyCode.LANGUAGE)) {
            assertEquals("code $code", FeedbackEvent.MODIFIER, FeedbackEvents.forKeyDown(code, isCharacter = false))
        }
        assertEquals(FeedbackEvent.LETTER, FeedbackEvents.forKeyDown('a'.code, isCharacter = true))
        assertEquals(FeedbackEvent.LETTER, FeedbackEvents.forKeyDown('?'.code, isCharacter = true))
    }

    @Test
    fun `typing events are exactly the keystroke family`() {
        val typing = FeedbackEvent.entries.filter { it.isTyping }.toSet()
        assertEquals(
            setOf(
                FeedbackEvent.LETTER, FeedbackEvent.SPACE, FeedbackEvent.ENTER, FeedbackEvent.BACKSPACE,
                FeedbackEvent.MODIFIER, FeedbackEvent.RELEASE, FeedbackEvent.SWIPE, FeedbackEvent.SWIPE_DELETE,
            ),
            typing,
        )
    }

    @Test
    fun `pack ids are unique and shelf has both groups`() {
        val ids = SoundPacks.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(SoundPacks.all.any { it.group == PackGroup.KEYBOARDS })
        assertTrue(SoundPacks.all.any { it.group == PackGroup.FUN })
        assertEquals(listOf("click_deep", "click_crisp", "click_soft", "click_classic", "kalimba", "bubble", "pencil"), ids)
    }

    @Test
    fun `every manifest pack is in the registry`() {
        val manifest = File("../app/src/main/assets/sounds/manifest.json")
        assumeTrue("manifest not built", manifest.exists())
        val ids = Regex("\"id\":\\s*\"([a-z_]+)\"").findAll(manifest.readText()).map { it.groupValues[1] }.toList()
        assertTrue(ids.isNotEmpty())
        for (id in ids) assertEquals(id, SoundPacks.byId(id).id)
    }
}
