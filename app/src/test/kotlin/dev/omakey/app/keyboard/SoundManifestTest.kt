package dev.omakey.app.keyboard

import dev.omakey.core.feedback.FeedbackEvent
import dev.omakey.core.feedback.SoundPacks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class SoundManifestTest {

    private val json = """
        {"version":1,"future_field":true,
         "packs":[{"id":"bubble","new_thing":1,"takes":{"letter":["bubble/letter_0.ogg","bubble/letter_1.ogg"],
                   "enter":["bubble/enter_0.ogg"],"sparkle":["bubble/sparkle_0.ogg"]}}],
         "interface":{"panel_open":["interface/panel_open_0.ogg"],"action":["interface/action_0.ogg"]}}
    """.trimIndent()

    @Test
    fun `parses manifest and ignores unknown keys`() {
        val m = SoundManifest.parse(json)
        assertEquals(setOf("bubble"), m.packIds)
        assertEquals(listOf("bubble/enter_0.ogg"), m.takes("bubble", FeedbackEvent.ENTER))
        assertEquals("unknown event 'sparkle' is skipped", 2, m.packs.getValue("bubble").size)
    }

    @Test
    fun `missing interface event falls back to family`() {
        val m = SoundManifest.parse(json)
        assertEquals(listOf("interface/panel_open_0.ogg"), m.takes("bubble", FeedbackEvent.PANEL_OPEN))
        assertEquals(emptyList<String>(), m.takes("bubble", FeedbackEvent.TOGGLE_ON))
    }

    @Test
    fun `missing typing event falls back to pack letter`() {
        val m = SoundManifest.parse(json)
        assertEquals(m.takes("bubble", FeedbackEvent.LETTER), m.takes("bubble", FeedbackEvent.SPACE))
    }

    @Test
    fun `a pack without release sounds plays no release`() {
        val m = SoundManifest.parse(json)
        assertEquals(emptyList<String>(), m.takes("bubble", FeedbackEvent.RELEASE))
    }

    @Test
    fun `an unknown pack has no takes`() {
        assertEquals(emptyList<String>(), SoundManifest.parse(json).takes("nope", FeedbackEvent.LETTER))
    }

    @Test
    fun `real manifest parses and every pack resolves every event`() {
        val file = File("src/main/assets/sounds/manifest.json")
        assumeTrue("manifest not built", file.exists())
        val m = SoundManifest.parse(file.readText())
        assertTrue(m.packIds.isNotEmpty())
        for (id in m.packIds) {
            assertEquals(id, SoundPacks.byId(id).id)
            for (e in FeedbackEvent.entries) {
                if (e == FeedbackEvent.RELEASE) continue
                val takes = m.takes(id, e)
                assertTrue("$id $e has takes", takes.isNotEmpty())
                for (t in takes) assertTrue("$t exists", File("src/main/assets/sounds/$t").exists())
            }
        }
    }

    @Test
    fun `a preview loads one sound's takes, not the whole pack`() {
        // Settings used to load every take of every pack (370 files) as it opened: 3-4 s of a
        // blank screen (2026-12-04). A preview plays one keystroke, so that is all it needs.
        val file = File("src/main/assets/sounds/manifest.json")
        assumeTrue("manifest not built", file.exists())
        val m = SoundManifest.parse(file.readText())
        for (id in m.packIds) assertEquals(id, m.takes(id, FeedbackEvent.LETTER).toSet(), m.previewAssets(id))
        val previews = m.packIds.sumOf { m.previewAssets(it).size }
        val everything = m.packIds.flatMap { m.allAssets(it) }.toSet().size
        assertTrue("previews $previews of $everything", previews * 4 < everything)
    }
}
