package dev.omakey.core.feedback

/** What the phone's vibration motor can do, best first. Decided once per phone (and forced in
 * debug builds from Settings, to feel the lower tiers on a flagship). */
enum class HapticTier {
    /** Android 11+ primitives: short, shaped effects the motor driver renders precisely. */
    RICH,

    /** Amplitude control but no primitives: shaped one-shot buzzes. */
    AMPLITUDE,

    /** Neither: the phone's predefined click/tick/heavy-click. */
    BASIC,
}

/** The primitives omakey composes. The app maps them to `VibrationEffect.Composition` ids and
 * walks [FeedbackTuning.fallbackFor] when the motor lacks one. */
enum class HapticPrimitive { CLICK, TICK, LOW_TICK, THUD, QUICK_RISE, QUICK_FALL }

/** One haptic, described for the tier it will play on. Pure data, so the mapping is testable. */
sealed interface HapticRecipe {
    data class Composition(val steps: List<Step>) : HapticRecipe {
        data class Step(val primitive: HapticPrimitive, val scale: Float, val delayMs: Int)
    }

    data class OneShot(val durationMs: Long, val amplitude: Int) : HapticRecipe
    data class Preset(val heavy: Boolean, val tick: Boolean) : HapticRecipe
    data object None : HapticRecipe
}

/**
 * How each event feels and how loud it plays, from the user's two sliders and the chosen pack.
 * Pure numbers, kept apart from the Android calls that play them so the mapping can be tested.
 *
 * Why three tiers, and why primitives first: measured on the developer's phone (2026-10-22), a
 * plain 32 ms buzz at 50% amplitude was replaced by the system with its preset click at STRONG (the
 * strength slider did nothing), while primitives played at the scale asked. One-shots stay above
 * ~20 ms: below that several OEM engines swap in their own fixed tick and ignore amplitude.
 *
 * Rules (spec: docs/superpowers/specs/2026-12-02-premium-sound-haptics-design.md):
 *  - **Sound off means today's click.** With key sounds off, every keystroke is the one tuned
 *    [HapticCharacter.DEFAULT_CLICK], whatever pack is chosen: vibration-only users feel no change.
 *  - **Deleting a word feels like typing a key.** It repeats while held; a boosted buzz there was
 *    reported (Galaxy S25 Ultra) as far stronger than typing.
 *  - **The interface is lighter than typing** on every tier, or silent to the hand.
 *  - **Repeats only get lighter** (held backspace, cursor steps), so a hold never becomes a buzz.
 */
object FeedbackTuning {

    fun haptic(
        event: FeedbackEvent,
        character: HapticCharacter,
        tier: HapticTier,
        strength: Float,
        soundOn: Boolean,
        repeat: Int = 0,
    ): HapticRecipe {
        val c = if (!soundOn && event.isTyping) HapticCharacter.DEFAULT_CLICK else character
        val e = if (event == FeedbackEvent.SWIPE_DELETE) FeedbackEvent.LETTER else event
        val s = strength.coerceIn(0f, 1f)
        return when (tier) {
            HapticTier.RICH -> rich(e, c, s, repeat)
            HapticTier.AMPLITUDE -> amplitude(e, c, s, repeat)
            HapticTier.BASIC -> basic(e, c)
        }
    }

    /** The primitive to try when the motor lacks [primitive]; every chain ends at CLICK. */
    fun fallbackFor(primitive: HapticPrimitive): HapticPrimitive? = when (primitive) {
        HapticPrimitive.CLICK -> null
        HapticPrimitive.TICK, HapticPrimitive.THUD -> HapticPrimitive.CLICK
        HapticPrimitive.LOW_TICK, HapticPrimitive.QUICK_RISE, HapticPrimitive.QUICK_FALL -> HapticPrimitive.TICK
    }

    /** SoundPool volume, 0..1. Per-event levels are baked into the samples by
     * `scripts/build_sounds.py`; this only applies the slider and steps held repeats down 1 dB
     * each, floored at −6 dB. */
    fun soundVolume(event: FeedbackEvent, volume: Float, repeat: Int = 0): Float {
        val stepDown = maxOf(REPEAT_FLOOR_DB, -repeat.coerceAtLeast(0).toFloat())
        return BASE_VOLUME * volume.coerceIn(0f, 1f) * dbToGain(stepDown)
    }

    // ---- tiers --------------------------------------------------------------------------------

    private fun rich(e: FeedbackEvent, c: HapticCharacter, s: Float, repeat: Int): HapticRecipe {
        val base = (MIN_PRIMITIVE_SCALE + (1f - MIN_PRIMITIVE_SCALE) * s) * repeatFactor(repeat)
        if (c == HapticCharacter.DEFAULT_CLICK && e.isTyping) {
            return when (e) {
                FeedbackEvent.RELEASE -> HapticRecipe.None
                FeedbackEvent.SWIPE -> click(HapticPrimitive.CLICK, base * SWIPE_BOOST)
                else -> click(HapticPrimitive.CLICK, base)
            }
        }
        val letter = base * charScale(c)
        if (!e.isTyping) {
            val (primitive, k) = interfaceShape(e)
            return click(primitive, letter * k)
        }
        if (e == FeedbackEvent.RELEASE) return click(HapticPrimitive.TICK, letter * RELEASE_SCALE)
        val scale = letter * typingFactor(e)
        val primitive = when {
            c == HapticCharacter.HEAVY && (e == FeedbackEvent.SPACE || e == FeedbackEvent.ENTER) -> HapticPrimitive.THUD
            else -> mainPrimitive(c)
        }
        if (c == HapticCharacter.DOUBLE) {
            // A click-jacket switch: the press, then the jacket's click a beat later.
            return HapticRecipe.Composition(
                listOf(
                    HapticRecipe.Composition.Step(HapticPrimitive.CLICK, scale.coerceAtMost(1f), 0),
                    HapticRecipe.Composition.Step(HapticPrimitive.TICK, (scale * 0.6f).coerceAtMost(1f), DOUBLE_GAP_MS),
                ),
            )
        }
        return click(primitive, scale)
    }

    private fun amplitude(e: FeedbackEvent, c: HapticCharacter, s: Float, repeat: Int): HapticRecipe {
        val boosted = e == FeedbackEvent.SWIPE
        val duration = if (boosted) 35 + (s * 30).toLong() else 20 + (s * 25).toLong()
        val letterFraction = (s * charAmp(c)).coerceIn(MIN_AMPLITUDE_FRACTION, 1f)
        if (!e.isTyping) {
            // Lighter than a key, but never below the floor where OEM engines swap in their own
            // tick: at low strengths the interface sits at the floor, as strong as a key at most.
            val fraction = letterFraction * interfaceShape(e).second * repeatFactor(repeat)
            val amp = (fraction * 255).toInt().coerceIn(MIN_AMPLITUDE, (letterFraction * 255).toInt().coerceAtLeast(MIN_AMPLITUDE))
            return HapticRecipe.OneShot(20, amp)
        }
        if (e == FeedbackEvent.RELEASE) return HapticRecipe.None // a buzzy motor makes a lift feel cheap
        val factor = when {
            c == HapticCharacter.DEFAULT_CLICK -> if (boosted) SWIPE_BOOST else 1f
            else -> typingFactor(e)
        }
        val fraction = (s * charAmp(c) * factor * repeatFactor(repeat)).coerceIn(MIN_AMPLITUDE_FRACTION, 1f)
        return HapticRecipe.OneShot(duration, (fraction * 255).toInt().coerceIn(1, 255))
    }

    private fun basic(e: FeedbackEvent, c: HapticCharacter): HapticRecipe {
        val tickish = c in setOf(HapticCharacter.SOFT_LOW, HapticCharacter.SOFT, HapticCharacter.QUICK, HapticCharacter.LIGHTEST)
        if (!e.isTyping) {
            val toggle = e == FeedbackEvent.TOGGLE_ON || e == FeedbackEvent.TOGGLE_OFF
            return if (toggle && !tickish) HapticRecipe.Preset(heavy = false, tick = true) else HapticRecipe.None
        }
        return when {
            e == FeedbackEvent.RELEASE -> HapticRecipe.None
            c == HapticCharacter.DEFAULT_CLICK -> HapticRecipe.Preset(heavy = e == FeedbackEvent.SWIPE, tick = false)
            e == FeedbackEvent.SWIPE -> if (tickish) HapticRecipe.Preset(false, false) else HapticRecipe.Preset(true, false)
            e == FeedbackEvent.ENTER && c == HapticCharacter.HEAVY -> HapticRecipe.Preset(heavy = true, tick = false)
            e == FeedbackEvent.MODIFIER || tickish -> HapticRecipe.Preset(heavy = false, tick = true)
            else -> HapticRecipe.Preset(heavy = false, tick = false)
        }
    }

    // ---- shapes -------------------------------------------------------------------------------

    private fun click(p: HapticPrimitive, scale: Float) =
        HapticRecipe.Composition(listOf(HapticRecipe.Composition.Step(p, scale.coerceIn(0f, 1f), 0)))

    private fun mainPrimitive(c: HapticCharacter) = when (c) {
        HapticCharacter.SOFT_LOW -> HapticPrimitive.LOW_TICK
        HapticCharacter.SOFT, HapticCharacter.QUICK, HapticCharacter.LIGHTEST -> HapticPrimitive.TICK
        HapticCharacter.DEFAULT_CLICK, HapticCharacter.SHARP, HapticCharacter.DOUBLE, HapticCharacter.HEAVY -> HapticPrimitive.CLICK
    }

    /** Big keys feel bigger; modifiers lighter; a swipe a step above a keypress. */
    private fun typingFactor(e: FeedbackEvent) = when (e) {
        FeedbackEvent.SPACE -> 1.15f
        FeedbackEvent.ENTER -> 1.2f
        FeedbackEvent.BACKSPACE -> 0.9f
        FeedbackEvent.MODIFIER -> 0.7f
        FeedbackEvent.SWIPE -> SWIPE_BOOST
        else -> 1f
    }

    private fun charScale(c: HapticCharacter) = if (c == HapticCharacter.LIGHTEST) 0.6f else 1f

    private fun charAmp(c: HapticCharacter) = when (c) {
        HapticCharacter.SOFT_LOW, HapticCharacter.SOFT -> 0.85f
        HapticCharacter.QUICK -> 0.9f
        HapticCharacter.LIGHTEST -> 0.6f
        else -> 1f
    }

    /** Interface events, as a primitive and a fraction of the pack's letter (all ≤ 0.6). */
    private fun interfaceShape(e: FeedbackEvent): Pair<HapticPrimitive, Float> = when (e) {
        FeedbackEvent.PANEL_OPEN -> HapticPrimitive.QUICK_RISE to 0.5f
        FeedbackEvent.PANEL_CLOSE -> HapticPrimitive.QUICK_FALL to 0.5f
        FeedbackEvent.TOGGLE_ON -> HapticPrimitive.TICK to 0.55f
        FeedbackEvent.TOGGLE_OFF -> HapticPrimitive.TICK to 0.45f
        FeedbackEvent.PAGE_SWIPE -> HapticPrimitive.TICK to 0.4f
        FeedbackEvent.CURSOR_STEP -> HapticPrimitive.TICK to 0.35f
        FeedbackEvent.VARIANT_PICK -> HapticPrimitive.TICK to 0.4f
        else -> HapticPrimitive.TICK to 0.5f
    }

    private fun repeatFactor(repeat: Int): Float {
        var f = 1f
        repeat(repeat.coerceIn(0, 20)) { f *= 0.85f }
        return maxOf(0.5f, f)
    }

    private fun dbToGain(db: Float) = Math.pow(10.0, db / 20.0).toFloat()

    const val MIN_PRIMITIVE_SCALE = 0.25f
    private const val SWIPE_BOOST = 1.25f
    private const val RELEASE_SCALE = 0.3f
    private const val DOUBLE_GAP_MS = 30
    private const val MIN_AMPLITUDE_FRACTION = 0.25f
    private const val MIN_AMPLITUDE = 63
    private const val BASE_VOLUME = 0.5f
    private const val REPEAT_FLOOR_DB = -6f
}
