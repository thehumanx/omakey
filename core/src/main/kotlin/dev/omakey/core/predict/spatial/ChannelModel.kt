package dev.omakey.core.predict.spatial

/**
 * `log P(typed | intended)` — how plausible it is that someone aiming for one word produced
 * another. The "SM" half of the noisy-channel decoding that mainstream keyboards use:
 * `ŵ = argmax SM(w | input) + LM(w | context)`.
 *
 * Returned as a **cost** (a non-negative penalty; higher means less plausible), which the caller
 * negates and adds to the language-model score.
 *
 * The costs below come from Gboard's spatial model, whose per-tap term is
 * `min((Δx² + Δy²) / 2σ², substitutionCost)` with Δ normalised by key size, plus fixed costs for
 * insertions, deletions and transpositions. The `min` matters: past a certain distance one wrong
 * key is no more informative than another, and without the cap a single far-away keypress would
 * dominate the whole score and veto an otherwise excellent candidate.
 *
 * What this replaces is plain Damerau-Levenshtein, where every edit costs exactly 1. Under that
 * model a substitution between neighbouring keys is indistinguishable from one between keys at
 * opposite corners, and candidates could only be ordered by `(edit distance, then raw frequency)`
 * — a lexicographic comparison in which a distance-1 match to a marginal word always beats a
 * distance-2 match to an overwhelmingly likely one.
 */
class ChannelModel(
    /** Where the keys are — per layout since AGENTS.md §66 Phase 2; QWERTY by default. */
    val geometry: KeyboardGeometry = KeyboardGeometry.QWERTY,
    /** Groups of letters that stand in for each other at [equivalentCost] regardless of where their
     * keys are — "eéèêë" for accent restoration in Spanish and French, "िी" for Nepali vowel length.
     * Each string is one group. From the language's [dev.omakey.core.locale.LanguageProfile]; empty
     * for English. */
    private val equivalentGroups: List<String> = emptyList(),
    private val sigma: Float = SIGMA,
    private val substitutionCap: Float = SUBSTITUTION_CAP,
    private val insertionCost: Float = INSERTION_COST,
    private val deletionCost: Float = DELETION_COST,
    private val transpositionCost: Float = TRANSPOSITION_COST,
    /** Weight on the language-model term relative to the channel term. Both are in log space, so
     * this is the exchange rate between "this doesn't look like what they typed" and "this isn't a
     * word people write". A constructor parameter rather than a constant so the tuning sweep in
     * `EngineTuningTest` can search over it. */
    private val equivalentCost: Float = EQUIVALENT_COST,
    val languageModelWeight: Float = LANGUAGE_MODEL_WEIGHT,
    /** Groups of letters people confuse in *spelling*, not by slipping onto a neighbouring key —
     * Russian й/и, unstressed о/а. Priced at [confusableCost]: dearer than an accent, about an
     * adjacent-key slip. From [dev.omakey.core.locale.LanguageProfile.confusableLetters]. */
    private val confusableGroups: List<String> = emptyList(),
    /** Letters commonly left out altogether (Russian ь, ъ): leaving one out costs [omissionCost]
     * instead of [deletionCost]. */
    private val omittableLetters: String = "",
    private val confusableCost: Float = CONFUSABLE_COST,
    private val omissionCost: Float = OMISSION_COST,
) {

    private val twoSigmaSquared = 2f * sigma * sigma

    /** Group number (1-based, 0 = none) per character below [GROUP_TABLE_SIZE] — a table rather
     * than a map because [substitution] runs inside the correction DP. Null when there are no
     * groups, so English pays one null check. */
    private val groupOf: IntArray? = groupTable(equivalentGroups)
    private val confusableGroupOf: IntArray? = groupTable(confusableGroups)

    /** Whether [a] and [b] are the same letter up to an accent, in the language's own groups. */
    fun areEquivalent(a: Char, b: Char): Boolean = sameGroup(groupOf, a, b)

    /** The cheapest of the key-distance price and any spelling relationship between the letters. */
    private fun related(typed: Char, intended: Char, spatial: Float): Float {
        var cost = spatial
        if (areEquivalent(typed, intended)) cost = minOf(cost, equivalentCost)
        if (sameGroup(confusableGroupOf, typed, intended)) cost = minOf(cost, confusableCost)
        return cost
    }

    /** The same model for another language: its keyboard and its equivalent letters, with every
     * tuned cost kept. */
    fun forLanguage(
        geometry: KeyboardGeometry,
        equivalentGroups: List<String>,
        confusableGroups: List<String> = emptyList(),
        omittableLetters: String = "",
        confusableCost: Float = this.confusableCost,
    ): ChannelModel = ChannelModel(
        geometry = geometry,
        equivalentGroups = equivalentGroups,
        confusableGroups = confusableGroups,
        omittableLetters = omittableLetters,
        confusableCost = confusableCost,
        omissionCost = omissionCost,
        sigma = sigma,
        substitutionCap = substitutionCap,
        insertionCost = insertionCost,
        deletionCost = deletionCost,
        transpositionCost = transpositionCost,
        equivalentCost = equivalentCost,
        languageModelWeight = languageModelWeight,
    )

    /** Cost of having typed [typed] while aiming for [intended], assuming the tap landed at the
     * centre of [typed]'s key. The degraded form of [substitutionAt], used when no touch data is
     * available — a hardware keyboard, a pasted word, an accent chosen from a long-press popup, or
     * a word being corrected retroactively long after it was typed. */
    fun substitution(typed: Char, intended: Char): Float {
        if (typed == intended) return 0f
        val spatial = minOf(geometry.squaredDistance(typed, intended) / twoSigmaSquared, substitutionCap)
        return related(typed, intended, spatial)
    }

    /**
     * Cost of the tap at [index] having been meant for [intended], using where the finger actually
     * landed.
     *
     * This is the form the model is built for. Resolving a tap to a key first and then asking "how
     * far apart are those two keys" discards the evidence that matters: a tap sitting on the
     * boundary between `k` and `l` is nearly free to read as either, while one dead centre on `k`
     * is strong evidence against `l`. Both collapse to the same number once the tap has been
     * rounded to a key.
     *
     * Falls back to [substitution] when [taps] is null or doesn't know the tap at [index].
     */
    fun substitutionAt(typed: Char, intended: Char, taps: TouchTrace.Taps?, index: Int): Float {
        if (typed == intended) return 0f
        if (taps == null || index < 0 || index >= taps.size || taps.x(index).isNaN()) return substitution(typed, intended)
        val squaredDistance = geometry.squaredDistanceFromPoint(taps.x(index), taps.y(index), intended)
        val spatial = minOf(squaredDistance / twoSigmaSquared, substitutionCap)
        return related(typed, intended, spatial)
    }

    /** A character present in the intended word that never got typed. */
    fun deletion(): Float = deletionCost

    /** [intended] present in the intended word but never typed: cheaper for an omittable letter. */
    fun deletion(intended: Char): Float = if (omittableLetters.isNotEmpty() && intended in omittableLetters) omissionCost else deletionCost

    /** A character typed that isn't in the intended word. */
    fun insertion(): Float = insertionCost

    /**
     * Two adjacent characters typed in the wrong order. Deliberately cheaper than the two
     * substitutions it would otherwise be scored as: transposition is one of the most common
     * typing errors there is (both letters were correct, only the timing was wrong), and pricing
     * "teh" as two independent substitution errors would put it level with genuinely unrelated
     * words.
     */
    fun transposition(): Float = transpositionCost

    companion object {
        /** Spread of the Gaussian over key distance, in key widths. At 0.85, landing on an
         * immediate neighbour (distance 1) costs ~1.0 while the cap is [SUBSTITUTION_CAP] — so a
         * near-miss is roughly three and a half times more forgivable than a wild one. */
        const val SIGMA = 0.7f

        /** Ceiling on one substitution. Beyond this the model stops distinguishing degrees of
         * wrongness, which keeps a single bad character from vetoing an otherwise strong word. */
        const val SUBSTITUTION_CAP = 3.5f

        const val INSERTION_COST = 3.0f

        /**
         * A letter left out. 3.0 at first, tuned on spelling mistakes, which put "this" (a letter
         * missing) behind "the" (a wrong key) for "ths". Swept on real sentences with a letter
         * dropped (2026-12-30): from 3.0 to 2.0, three-letter results fixed 18 → 34 % and made
         * worse 13 → 7 %, longer ones 45 → 60 % and 6.6 → 2.8 %; swapped letters 80 → 79 %; correct
         * words changed the same 0.15 %; unknown names rewritten 6.6 → 7.4 %. Lower still gains
         * less there and costs more in swaps.
         */
        const val DELETION_COST = 2.0f
        const val TRANSPOSITION_COST = 1.8f

        /**
         * Default exchange rate between the channel and language terms. Raising it makes the
         * engine trust "is this a likely word here" over "does this look like what was typed".
         *
         * The sweep in `EngineTuningTest` is nearly flat across 0.25–1.0 (net benefit varies by
         * under 0.01), so the aggregate does not choose a value here. The behavioural cases in
         * `AutocorrectIndexTest` do, and they are decisive: at 0.75 the language term is strong
         * enough for a much commoner word to beat the obviously intended one — "helko" corrected
         * to "help" rather than "hello", and "wierd" to "were" rather than "weird", purely on
         * frequency. Picking within a flat region using cases the aggregate is too coarse to see
         * is not overfitting; it is using the evidence that actually discriminates.
         */
        const val LANGUAGE_MODEL_WEIGHT = 0.35f

        /** Cost of swapping a letter for an equivalent one (e ↔ é). Well under an adjacent-key slip
         * (≈1.0 at the default σ), so a dropped accent is the cheapest explanation for a near miss.
         *
         * Swept on Spanish held-out accent restoration (2026-09-24): flat from 0.05 to 0.3 (91 %
         * fixed / 7.6 % wrong either way), worse above (0.6 → 90.3 / 8.1, 1.0 → 89.5 / 8.9). The
         * aggregate doesn't choose within the flat region, so the original value stands. */
        const val EQUIVALENT_COST = 0.3f

        /** Covers Latin, its extensions and Devanagari (U+0900–097F). */
        private const val GROUP_TABLE_SIZE = 0x1000

        /** Spelling confusion (й/и): about an adjacent-key slip. Tuned in `LanguagePackEvaluationTest`. */
        const val CONFUSABLE_COST = 1.0f

        /** Leaving out an omittable letter (ь): half an ordinary missed letter. Tuned likewise. */
        const val OMISSION_COST = 1.5f

        private fun groupTable(groups: List<String>): IntArray? = if (groups.isEmpty()) {
            null
        } else {
            IntArray(GROUP_TABLE_SIZE).also { table ->
                for ((group, letters) in groups.withIndex()) {
                    for (c in letters) if (c.code < GROUP_TABLE_SIZE) table[c.code] = group + 1
                }
            }
        }

        private fun sameGroup(table: IntArray?, a: Char, b: Char): Boolean {
            if (table == null) return false
            if (a.code >= GROUP_TABLE_SIZE || b.code >= GROUP_TABLE_SIZE) return false
            val group = table[a.code]
            return group != 0 && group == table[b.code]
        }
    }
}
