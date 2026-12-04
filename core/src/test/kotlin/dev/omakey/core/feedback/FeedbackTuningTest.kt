package dev.omakey.core.feedback

import dev.omakey.core.feedback.HapticRecipe.Composition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedbackTuningTest {

    private val strengths = listOf(
        HapticSoundSettings.MIN_HAPTIC_STRENGTH, 0.25f, HapticSoundSettings.DEFAULT_HAPTIC_STRENGTH, 0.75f,
        HapticSoundSettings.MAX_HAPTIC_STRENGTH,
    )
    private val typing = FeedbackEvent.entries.filter { it.isTyping && it != FeedbackEvent.RELEASE }
    private val interfaceEvents = FeedbackEvent.entries.filter { !it.isTyping }

    /** How strongly a recipe is felt, comparable within one tier. */
    private fun felt(r: HapticRecipe): Float = when (r) {
        is Composition -> r.steps.maxOf { it.scale }
        is HapticRecipe.OneShot -> r.amplitude / 255f
        is HapticRecipe.Preset -> if (r.heavy) 1.5f else if (r.tick) 0.5f else 1f
        HapticRecipe.None -> 0f
    }

    private fun rich(e: FeedbackEvent, s: Float, c: HapticCharacter = HapticCharacter.DEFAULT_CLICK, soundOn: Boolean = true, repeat: Int = 0) =
        FeedbackTuning.haptic(e, c, HapticTier.RICH, s, soundOn, repeat)

    @Test
    fun `the strength slider changes the click, low to high`() {
        for (e in typing) {
            val scales = strengths.map { felt(rich(e, it)) }
            assertEquals("$e should rise with strength", scales.sorted(), scales)
            assertTrue("$e never vanishes at the low end", scales.first() >= FeedbackTuning.MIN_PRIMITIVE_SCALE * 0.7f - 1e-4f)
            assertTrue("$e stays within 0..1", scales.all { it in 0f..1f })
        }
        val low = felt(rich(FeedbackEvent.LETTER, HapticSoundSettings.MIN_HAPTIC_STRENGTH))
        val high = felt(rich(FeedbackEvent.LETTER, HapticSoundSettings.MAX_HAPTIC_STRENGTH))
        assertTrue("a felt difference across the slider: $low..$high", high - low > 0.5f)
    }

    @Test
    fun `a swipe is felt more than a keypress, until both are at full strength`() {
        for (s in strengths) {
            val key = felt(rich(FeedbackEvent.LETTER, s))
            val swipe = felt(rich(FeedbackEvent.SWIPE, s))
            assertTrue(swipe >= key)
            if (key < 0.8f) assertTrue("strength $s: swipe $swipe vs key $key", swipe > key)
        }
    }

    @Test
    fun `deleting a word feels the same as typing a key`() {
        // Reported on a Galaxy S25 Ultra: swipe-to-delete buzzed noticeably harder than typing,
        // and held, it repeats every 150 ms. The swoosh sound already tells it apart.
        for (tier in HapticTier.entries) for (c in HapticCharacter.entries) for (s in strengths) {
            assertEquals(
                FeedbackTuning.haptic(FeedbackEvent.LETTER, c, tier, s, true),
                FeedbackTuning.haptic(FeedbackEvent.SWIPE_DELETE, c, tier, s, true),
            )
        }
    }

    @Test
    fun `sound off keeps today's typing haptic for every pack`() {
        for (tier in HapticTier.entries) for (pack in SoundPacks.all) for (s in strengths) for (e in typing) {
            assertEquals(
                "$tier ${pack.id} $e",
                FeedbackTuning.haptic(e, HapticCharacter.DEFAULT_CLICK, tier, s, soundOn = true),
                FeedbackTuning.haptic(e, pack.haptic, tier, s, soundOn = false),
            )
        }
        // Today's click: one CLICK primitive at the slider's scale, a swipe a step above.
        val s = HapticSoundSettings.DEFAULT_HAPTIC_STRENGTH
        val base = FeedbackTuning.MIN_PRIMITIVE_SCALE + (1 - FeedbackTuning.MIN_PRIMITIVE_SCALE) * s
        assertEquals(Composition(listOf(Composition.Step(HapticPrimitive.CLICK, base, 0))), rich(FeedbackEvent.LETTER, s, HapticCharacter.SOFT_LOW, soundOn = false))
        assertEquals(HapticRecipe.None, rich(FeedbackEvent.RELEASE, s, HapticCharacter.SOFT_LOW, soundOn = false))
    }

    @Test
    fun `interface haptics lighter than typing on every tier`() {
        for (tier in HapticTier.entries) for (c in HapticCharacter.entries) for (s in strengths) {
            val letter = felt(FeedbackTuning.haptic(FeedbackEvent.LETTER, c, tier, s, true))
            for (e in interfaceEvents) {
                val f = felt(FeedbackTuning.haptic(e, c, tier, s, true))
                val ok = when (tier) {
                    HapticTier.RICH -> f <= letter * 0.6f + 1e-4f
                    // A one-shot can't go below the OEM floor, so at the lowest strengths the
                    // interface sits at the floor: never stronger than a key.
                    HapticTier.AMPLITUDE -> f <= maxOf(letter * 0.6f, 63 / 255f) + 1e-4f && f <= letter + 1e-4f
                    HapticTier.BASIC -> f < letter
                }
                assertTrue("$tier $c $s $e: $f vs letter $letter", ok)
            }
        }
    }

    @Test
    fun `repeat haptics never exceed a keypress`() {
        for (tier in HapticTier.entries) for (c in HapticCharacter.entries) for (s in strengths) {
            for (e in listOf(FeedbackEvent.BACKSPACE, FeedbackEvent.CURSOR_STEP)) {
                val levels = (0..12).map { felt(FeedbackTuning.haptic(e, c, tier, s, true, repeat = it)) }
                assertEquals("$tier $c $e never rises", levels.sortedDescending(), levels)
                assertTrue(levels.first() <= felt(FeedbackTuning.haptic(FeedbackEvent.LETTER, c, tier, s, true)) + 1e-4f)
            }
        }
    }

    @Test
    fun `DOUBLE character is two clicks within 40 ms on RICH`() {
        val r = rich(FeedbackEvent.LETTER, 0.5f, HapticCharacter.DOUBLE)
        r as Composition
        assertEquals(2, r.steps.size)
        assertTrue(r.steps.sumOf { it.delayMs } <= 40)
    }

    @Test
    fun `every primitive has a fallback chain ending in CLICK`() {
        for (p in HapticPrimitive.entries) {
            var cur: HapticPrimitive = p
            var hops = 0
            while (cur != HapticPrimitive.CLICK) {
                cur = assertNotNullAndGet(FeedbackTuning.fallbackFor(cur), p)
                assertTrue(++hops < 5)
            }
        }
        assertEquals(null, FeedbackTuning.fallbackFor(HapticPrimitive.CLICK))
    }

    private fun assertNotNullAndGet(next: HapticPrimitive?, from: HapticPrimitive): HapticPrimitive {
        assertNotNull("$from has no fallback", next)
        return next!!
    }

    @Test
    fun `one-shot fallback stays above the OEM tick floor and inside the amplitude range`() {
        for (c in HapticCharacter.entries) for (e in FeedbackEvent.entries) for (s in strengths) {
            val r = FeedbackTuning.haptic(e, c, HapticTier.AMPLITUDE, s, true)
            if (r is HapticRecipe.OneShot) {
                assertTrue("$c $e ${r.durationMs}", r.durationMs >= 20)
                assertTrue("$c $e ${r.amplitude}", r.amplitude in 63..255)
            } else {
                assertEquals(HapticRecipe.None, r)
            }
        }
    }

    @Test
    fun `sound follows the volume slider`() {
        assertEquals(0.5f, FeedbackTuning.soundVolume(FeedbackEvent.LETTER, 1f), 0.001f)
        assertEquals(0.05f, FeedbackTuning.soundVolume(FeedbackEvent.LETTER, 0.1f), 0.001f)
        // Per-event levels are baked into the assets by scripts/build_sounds.py.
        for (e in FeedbackEvent.entries) {
            assertEquals(FeedbackTuning.soundVolume(FeedbackEvent.LETTER, 0.6f), FeedbackTuning.soundVolume(e, 0.6f), 0.001f)
        }
    }

    @Test
    fun `backspace repeats get quieter`() {
        val levels = (0..10).map { FeedbackTuning.soundVolume(FeedbackEvent.BACKSPACE, 1f, repeat = it) }
        assertEquals(levels.sortedDescending(), levels)
        assertTrue(levels[1] < levels[0])
        val floor = levels.last() / levels.first()
        assertEquals("floored at -6 dB", 0.501f, floor, 0.01f)
    }

    @Test
    fun `interface events still vibrate on amplitude-only motors at the default strength`() {
        val s = HapticSoundSettings.DEFAULT_HAPTIC_STRENGTH
        for (c in HapticCharacter.entries) for (e in interfaceEvents) {
            val r = FeedbackTuning.haptic(e, c, HapticTier.AMPLITUDE, s, soundOn = true)
            assertTrue("$c $e", r is HapticRecipe.OneShot)
        }
    }
}
