package dev.omakey.core.predict

import kotlin.math.pow

/**
 * Which word this person types after which, so "what comes next" follows their own habits and not
 * only what people write on the internet (developer, 2026-12-30). [PersonalLanguageModel] knows the
 * words themselves; this knows their order, one word back and no further: enough to guess with,
 * and never a whole sentence.
 *
 * A pair changes nothing until it has been typed [MIN_USES] times, and fades with a half-life of
 * [HALF_LIFE_DAYS], as learned words do. Words are in their lookup form.
 *
 * Not thread-safe: read and written on the main thread, after [load].
 */
class PersonalPairs(private val clock: () -> Long = { System.currentTimeMillis() }) {

    data class Pair(val previous: String, val word: String, val count: Float, val lastUsed: Long)

    /** @property dropped the oldest habits, let go to stay within [MAX_PAIRS]. */
    data class Recorded(val pair: Pair, val dropped: List<Pair>)

    private val byPrevious = HashMap<String, HashMap<String, Pair>>()
    var size = 0
        private set

    fun load(pairs: List<Pair>) {
        byPrevious.clear()
        size = 0
        pairs.forEach(::put)
    }

    fun record(previous: String, word: String): Recorded {
        val now = clock()
        val pair = Pair(previous, word, (byPrevious[previous]?.get(word)?.countAt(now) ?: 0f) + 1f, now)
        put(pair)
        return Recorded(pair, if (size > MAX_PAIRS) dropWeakest(now) else emptyList())
    }

    /** Forgets every pair [word] is part of. */
    fun forget(word: String) {
        size -= byPrevious.remove(word)?.size ?: 0
        for (row in byPrevious.values) if (row.remove(word) != null) size--
    }

    /** What this person types after [previous], or null when nothing is known yet. */
    fun after(previous: String): Habits? {
        val row = byPrevious[previous] ?: return null
        val now = clock()
        val counts = HashMap<String, Float>()
        var total = 0f
        for (pair in row.values) {
            val count = pair.countAt(now)
            total += count
            if (count >= MIN_USES) counts[pair.word] = count
        }
        return if (counts.isEmpty()) null else Habits(counts, total)
    }

    class Habits internal constructor(private val counts: Map<String, Float>, private val total: Float) {
        val words: Set<String> get() = counts.keys

        /**
         * The chance of [word] next, given the general model's [general]. That model counts as
         * [GENERAL_WEIGHT] uses of its own, so it decides at first and the person's habits take over
         * as they add up.
         */
        fun chance(word: String, general: Double): Double =
            (GENERAL_WEIGHT * general + (counts[word] ?: 0f)) / (GENERAL_WEIGHT + total)
    }

    private fun put(pair: Pair) {
        if (byPrevious.getOrPut(pair.previous) { HashMap() }.put(pair.word, pair) == null) size++
    }

    private fun dropWeakest(now: Long): List<Pair> {
        val dropped = byPrevious.values.flatMap { it.values }.sortedBy { it.countAt(now) }.take(size - MAX_PAIRS + DROP_AT_ONCE)
        for (pair in dropped) {
            val row = byPrevious[pair.previous] ?: continue
            if (row.remove(pair.word) != null) size--
            if (row.isEmpty()) byPrevious.remove(pair.previous)
        }
        return dropped
    }

    private fun Pair.countAt(now: Long): Float {
        val days = (now - lastUsed).coerceAtLeast(0L) / MILLIS_PER_DAY
        return (count * 0.5.pow(days / HALF_LIFE_DAYS)).toFloat()
    }

    companion object {
        /** Twice, with a little room for the first to have faded. Once is not a habit. */
        const val MIN_USES = 1.5f
        const val GENERAL_WEIGHT = 4.0
        const val MAX_PAIRS = 4_000
        private const val DROP_AT_ONCE = 200
        const val HALF_LIFE_DAYS = 45.0
        private const val MILLIS_PER_DAY = 86_400_000.0
    }
}
