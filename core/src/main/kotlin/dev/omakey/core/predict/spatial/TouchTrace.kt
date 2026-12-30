package dev.omakey.core.predict.spatial

/**
 * Where the finger actually landed for each character of a word, in the same normalised key-grid
 * units [KeyboardGeometry] uses.
 *
 * Without this the correction engine only learns *which key* a tap resolved to, and has to treat
 * every tap as though it landed dead centre. A tap 40% of the way toward `l` is much weaker evidence
 * for `k` than one squarely on `k`, and the difference is what separates "helko → hello" from
 * "helko → help".
 *
 * Collected in `WordTracker`, letter by letter alongside the word, so the two can't drift apart.
 */
object TouchTrace {
    /** Tap positions for one word, aligned index-for-index with its characters. NaN where the
     * position isn't known; that letter then counts as tapped in the middle of its key. */
    class Taps(private val xs: FloatArray, private val ys: FloatArray) {
        val size: Int get() = xs.size
        fun x(index: Int): Float = xs[index]
        fun y(index: Int): Float = ys[index]
    }
}
