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
        assertEquals("clack", SoundPacks.byId("click_crisp").id)
        assertEquals("thock", SoundPacks.byId("click_deep").id)
        assertEquals("creamy", SoundPacks.byId("click_soft").id)
        assertEquals("clack", SoundPacks.byId("click_classic").id)
        assertEquals("thock", SoundPacks.byId("nonsense").id)
        assertEquals("kalimba", SoundPacks.byId("kalimba").id)
        assertEquals("thock", SoundPacks.DEFAULT)
    }

    @Test
    fun `a pack missing from the manifest resolves to a present keyboards pack, else any present pack`() {
        val keyboardsPresent = setOf("creamy", "kalimba")
        assertEquals("creamy", SoundPacks.resolve("click_deep", keyboardsPresent).id)
        val onlyFun = setOf("bubble", "kalimba")
        // Shelf order among present packs: kalimba comes before bubble.
        assertEquals("kalimba", SoundPacks.resolve("thock", onlyFun).id)
        assertEquals("bubble", SoundPacks.resolve("bubble", onlyFun).id)
    }

    @Test
    fun `key codes map to events`() {
        assertEquals(FeedbackEvent.SPACE, FeedbackEvents.forKeyDown(SpecialKeyCode.SPACE, isCharacter = false))
        assertEquals(FeedbackEvent.ENTER, FeedbackEvents.forKeyDown(SpecialKeyCode.ENTER, isCharacter = false))
        assertEquals(FeedbackEvent.BACKSPACE, FeedbackEvents.forKeyDown(SpecialKeyCode.BACKSPACE, isCharacter = false))
        for (code in listOf(SpecialKeyCode.SHIFT, SpecialKeyCode.SYMBOLS, SpecialKeyCode.LETTERS, SpecialKeyCode.EXTENSIONS, SpecialKeyCode.SETTINGS, SpecialKeyCode.LANGUAGE)) {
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
        assertEquals(10, SoundPacks.all.size)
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
