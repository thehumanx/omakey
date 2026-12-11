package dev.omakey.core.emoji

import org.junit.Assert.assertEquals
import org.junit.Test

class SkinTonesTest {
    private val thumbs = "👍"

    @Test
    fun `an emoji's own tone wins over the keyboard's`() {
        val tones = SkinTones(EmojiSkinTone.LIGHT, mapOf(thumbs to EmojiSkinTone.DARK))
        assertEquals("👍🏿", tones.apply(thumbs))
        assertEquals("✋🏻", tones.apply("✋"))
        assertEquals("👍🏿", tones.apply("👍🏻")) // a recent stored in another tone re-tones
    }

    @Test
    fun `choices list every tone, default first, and nothing for an emoji without tones`() {
        assertEquals(listOf("👍", "👍🏻", "👍🏼", "👍🏽", "👍🏾", "👍🏿"), SkinTones().choices("👍🏽"))
        assertEquals(emptyList<String>(), SkinTones().choices("🍕"))
    }

    @Test
    fun `stored choices round-trip and junk is dropped`() {
        val map = mapOf(thumbs to EmojiSkinTone.MEDIUM, "✋" to EmojiSkinTone.DEFAULT)
        assertEquals(map, SkinTones.decode(SkinTones.encode(map)))
        assertEquals(emptyMap<String, EmojiSkinTone>(), SkinTones.decode("🍕=dark;👍=purple;nonsense"))
    }
}
