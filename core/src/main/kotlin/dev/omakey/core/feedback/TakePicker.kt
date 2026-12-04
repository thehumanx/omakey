package dev.omakey.core.feedback

import kotlin.random.Random

/** Which take to play, at what pitch ([rate], SoundPool's playback rate) and level ([gain]). */
data class TakeChoice(val index: Int, val rate: Float, val gain: Float)

/**
 * Keeps a keyboard from sounding like a machine gun: each press picks a different take than the
 * last press of the same event, nudged by up to ±3% in pitch and about −1.5 dB in level, the way
 * no two strokes on a real key are the same. Not thread-safe; call from the main thread.
 */
class TakePicker(private val random: Random = Random.Default) {
    private val last = IntArray(FeedbackEvent.entries.size) { -1 }

    /** [repeat] > 0 is a held repeat: no level jitter, so its step-down
     * ([FeedbackTuning.soundVolume]) is never undone by a louder draw. */
    fun next(event: FeedbackEvent, takeCount: Int, repeat: Int = 0): TakeChoice {
        val index = if (takeCount <= 1) {
            0
        } else {
            val prev = last[event.ordinal]
            // Draw from the other takeCount-1 takes, so the same take never plays twice running.
            var i = random.nextInt(if (prev in 0 until takeCount) takeCount - 1 else takeCount)
            if (prev in 0 until takeCount && i >= prev) i++
            i
        }
        last[event.ordinal] = index
        val rate = 1f + random.nextFloat() * 0.06f - 0.03f
        return TakeChoice(index, rate, gain = if (repeat > 0) 1f else jitterGain())
    }

    /** Kalimba plays a note per key position, so a word is always the same little phrase and any
     * layout or language stays in tune. Pitch is never nudged: it is the note. */
    fun kalimba(column: Int, row: Int, takeCount: Int): TakeChoice {
        val n = takeCount.coerceAtLeast(1)
        return TakeChoice(Math.floorMod(column + 2 * row, n), rate = 1f, gain = jitterGain())
    }

    private fun jitterGain() = 0.84f + random.nextFloat() * 0.16f
}

/**
 * Which pack plays while a newly chosen one loads. SoundPool loads asynchronously, and the old
 * pack carrying on until then was reported as a bug (2026-12-02: "the sound from the previous
 * choice is played for a second"): so nothing plays until the chosen pack is ready. The keyboard
 * starts loading a choice the moment it's made in Settings, so in practice it's ready first.
 */
class ActivePack(initial: String) {
    private val loaded = mutableSetOf<String>()
    private var requested = initial

    /** The pack to play now, or null while the chosen one is still loading. */
    val playing: String? get() = requested.takeIf { it in loaded }

    fun request(id: String) {
        requested = id
    }

    fun markLoaded(id: String) {
        loaded += id
    }
}
