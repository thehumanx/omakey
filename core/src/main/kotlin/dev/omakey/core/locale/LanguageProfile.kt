package dev.omakey.core.locale

import dev.omakey.core.emoji.WordEmojiSuggestions

/** Writing system of a language, where it changes behaviour rather than just which glyphs appear. */
enum class Script { LATIN, DEVANAGARI, CYRILLIC }

/**
 * The text rules that differ between languages: what counts as part of a word, how sentences end,
 * and the language's own data tables.
 *
 * Before this existed, every one of these was an English assumption written inline — most damagingly
 * `Char.isLetter()` as the definition of "part of a word". Devanagari vowel signs (ि ा ु), the halant
 * (्) and anusvara (ं) are Unicode *marks*, not letters, so under that rule typing कि ended the word
 * halfway through its only syllable: autocorrect, suggestion refresh and learning all fired
 * mid-syllable. That is what an earlier Nepali attempt ran into (AGENTS.md §66.1).
 *
 * Deliberately **not** in here: casing. Kotlin's `uppercase()`/`isUpperCase()` are already identity
 * and false for caseless scripts, so `matchCase` and keycap uppercasing are correct for Devanagari
 * without a flag. [hasCase] exists only for what *does* differ — whether Shift and auto-capitalise
 * mean anything.
 */
class LanguageProfile(
    val script: Script,
    /** Whether letters have upper/lower forms. When false, auto-capitalise is a no-op, and (from
     * AGENTS.md §66 Phase 2) Shift switches to a second layer instead of changing case. */
    val hasCase: Boolean,
    /** Characters that are part of a word although they are neither letters nor combining marks —
     * the apostrophe for French elision, ZWJ/ZWNJ for Devanagari conjunct control. Empty for
     * English, whose contractions are handled by [contractions] rather than by the word buffer. */
    val extraWordChars: Set<Char> = emptySet(),
    /** Characters after which auto-capitalise capitalises the next word — sentence-ending
     * punctuation. */
    val capitalizeAfter: Set<Char>,
    /** Punctuation that opens a sentence *before* its first letter — Spanish "¿" and "¡". Typing
     * one keeps a pending one-shot capital for the letter after it, instead of spending it on the
     * punctuation mark, so "¿Cómo" comes out capitalised where the sentence starts. */
    val openingPunctuation: Set<Char> = emptySet(),
    /** What double-tap-space inserts before the space: '.' for English, '।' (danda) for Nepali. */
    val doubleSpaceInserts: Char,
    /** Punctuation that swipe up/down rotates through when it sits just left of the cursor, in
     * rotation order. Also the set that counts as "finishing a word" for retroactive correction. */
    val punctuationCycle: List<Char>,
    /** Apostrophe-less spellings mapped to their contraction ("im" → "I'm"), offered but never
     * auto-applied. See `AutocorrectIndex.contractionFor`. */
    val contractions: Map<String, String> = emptyMap(),
    /** Exact-word emoji suggestions for this language. Empty by default — an English table applied
     * to another language is not "fewer suggestions", it is wrong ones. */
    val emojiFor: (String) -> List<String> = { emptyList() },
    /** Letters that stand in for each other nearly for free in correction, one group per string —
     * "eéèêë" lets "cancion" find "canción". See `ChannelModel.equivalentGroups`. */
    val equivalentLetters: List<String> = emptyList(),
    /** Elided forms written joined to the next word — French "l'", "qu'", "jusqu'". The model
     * stores them as tokens of their own ("l'homme" is "l'" then "homme"), so correction and
     * prediction split them off with [splitClitic] and work on the rest with the clitic as context.
     * Must match the builder's list (`build_lang_lm.py`); `CliticTokenizerTest` checks they agree. */
    val clitics: List<String> = emptyList(),
    /** Whether autocorrect may replace a word silently at a word boundary. Off where the model is
     * not yet trusted for that — suggestions are still offered; nothing is changed unasked. */
    val autoApplyCorrections: Boolean = true,
    /** The ten digits 0–9 as this language writes them, in order. What the number tab and the
     * symbols page type; the Western digits stay reachable by long-press when these differ. See
     * [defaultDigits]. */
    val digits: String = defaultDigits(script),
    /** Words the language always writes capitalised, lowercase → proper form: English "i" → "I".
     * Fixed at the word boundary when auto-capitalise or autocorrect is on, and always shown that
     * way in suggestions. See `AutoCapitalization`. */
    val alwaysCapitalized: Map<String, String> = emptyMap(),
    /** Words autocorrect never silently rewrites even though the dictionary doesn't know them —
     * chat shorthand like "pls" or "idk", which people type on purpose. Lookup form (lowercase).
     * They still get alternatives in the suggestion strip. */
    val keepAsTyped: Set<String> = emptySet(),
    /** Letter groups people confuse when *spelling* (Russian й/и, unstressed о/а), priced by
     * autocorrect like a near-miss rather than a far-apart key. See [OrthographicConfusions]. */
    val confusableLetters: List<String> = emptyList(),
    /** What one of those costs, in `ChannelModel`'s units: 1 is about a slip onto the next key. */
    val confusableCost: Float = 1f,
    /** Letters commonly left out altogether (Russian ь, ъ), cheap for autocorrect to restore. */
    val omittableLetters: Set<Char> = emptySet(),
    /** Lone lowercase letters that are no word of the language, each autocorrected to the
     * one-letter word whose key it sits next to: English "o" and "j" → "i" (then "I"). Only letters
     * nobody types alone on purpose: "u" and "k" are words in chat and stay out. */
    val strayLetters: Map<String, String> = emptyMap(),
    /** Spellings of another variety of the language, each replaced by this one's on space: US
     * "color" → "colour" in English (UK). Exact and certain, like [contractions], so applied
     * without the gates a guessed correction needs. From a variant pack (`PackManifest.base`). */
    val respellings: Map<String, String> = emptyMap(),
    /** How this language capitalises: [Casing.TURKIC] for Turkish's two i's, [Casing.ROOT]
     * otherwise. From the locale id ([Casing.forLocale]), not the pack's profile. */
    val casing: Casing = Casing.ROOT,
    /** Words autocorrect, accent restoration and the bar never offer, in lookup form: vulgar
     * forms one letter from a clean word (Turkish i/ı). See `AutocorrectIndex.neverProduces`. */
    val neverProduce: Set<String> = emptySet(),
    /** How far a fix must outscore a rare dictionary word, as typed, before autocorrect replaces it
     * ("gere" → "here"; `AutocorrectIndex.correctRareWord`). Higher where a word has many endings,
     * most of them rare and meant: at English's 1.5, Turkish and Russian changed 0.05–0.12 points more
     * correctly typed words ("açmam" → "açmak"); at 3 that all but disappears (2026-12-30). */
    val rareWordLead: Float = 3f,
    /** Letters over the spacebar: one of them inside "ibam" is likely the space, missed upwards. */
    val keysAboveSpace: String = "",
    /** Words of one letter, which a missing space can hide ("ihave" → "I have"). */
    val oneLetterWords: Set<String> = emptySet(),
) {
    /** This profile with other spelling-confusion tables; everything else unchanged. */
    fun withOrthography(confusable: List<String>, omittable: Set<Char>): LanguageProfile =
        rebuilt(confusable = confusable, omittable = omittable)

    /** This profile with [respellings] (lookup forms); everything else unchanged. */
    fun withRespellings(respellings: Map<String, String>): LanguageProfile = rebuilt(respellings = respellings)

    private fun rebuilt(
        confusable: List<String> = confusableLetters,
        omittable: Set<Char> = omittableLetters,
        respellings: Map<String, String> = this.respellings,
    ): LanguageProfile = LanguageProfile(
        script = script,
        hasCase = hasCase,
        extraWordChars = extraWordChars,
        capitalizeAfter = capitalizeAfter,
        openingPunctuation = openingPunctuation,
        doubleSpaceInserts = doubleSpaceInserts,
        punctuationCycle = punctuationCycle,
        contractions = contractions,
        emojiFor = emojiFor,
        equivalentLetters = equivalentLetters,
        clitics = clitics,
        autoApplyCorrections = autoApplyCorrections,
        digits = digits,
        alwaysCapitalized = alwaysCapitalized,
        keepAsTyped = keepAsTyped,
        confusableLetters = confusable,
        omittableLetters = omittable,
        strayLetters = strayLetters,
        respellings = respellings,
        casing = casing,
        neverProduce = neverProduce,
        rareWordLead = rareWordLead,
        keysAboveSpace = keysAboveSpace,
        oneLetterWords = oneLetterWords,
        confusableCost = confusableCost,
    )

    init {
        require(digits.length == 10) { "digits must be exactly ten characters, got ${digits.length}" }
    }

    private val cliticsLongestFirst = clitics.map { it.toLookupForm(casing) }.sortedByDescending { it.length }

    /**
     * [word] split into its leading clitic and the rest ("L'homme" → "L'", "homme"), each part in
     * the case it was typed; null when there's no clitic or nothing after it. Longest clitic first,
     * so "jusqu'à" is "jusqu'" + "à" rather than a failed "qu'" match.
     */
    fun splitClitic(word: String): Pair<String, String>? {
        if (cliticsLongestFirst.isEmpty()) return null
        val lookup = word.toLookupForm(casing)
        val clitic = cliticsLongestFirst.firstOrNull { lookup.startsWith(it) && lookup.length > it.length } ?: return null
        return word.substring(0, clitic.length) to word.substring(clitic.length)
    }

    /** Whether [c] belongs to a word: a letter, a combining mark (so Devanagari vowel signs and the
     * halant stay inside the word they modify), or one of [extraWordChars]. */
    fun isWordChar(c: Char): Boolean = c.isLetter() || isCombiningMark(c) || c in extraWordChars

    fun isWord(text: CharSequence): Boolean = text.isNotEmpty() && text.all(::isWordChar)

    /** [isWord], or words joined by hyphens ("кто-то"). */
    fun isWordOrHyphenated(text: CharSequence): Boolean =
        isWord(text) || dev.omakey.core.input.HyphenatedWords.isHyphenated(text, ::isWordChar)

    companion object {
        const val WESTERN_DIGITS = "0123456789"
        const val DEVANAGARI_DIGITS = "०१२३४५६७८९"

        /** What a script's own languages type by default. A pack can override it in
         * `profile.json` (Hindi users, for one, mostly type Western digits). Derived from the
         * script rather than read only from the pack so packs already installed — whose
         * profile.json predates the field — get the right digits without a re-download. */
        fun defaultDigits(script: Script): String = when (script) {
            Script.DEVANAGARI -> DEVANAGARI_DIGITS
            Script.LATIN, Script.CYRILLIC -> WESTERN_DIGITS
        }

        /** Non-spacing (Mn) and spacing-combining (Mc) marks. Enclosing marks (Me) are left out:
         * they draw a circle or keycap around what precedes them and are emoji machinery, not
         * spelling. */
        fun isCombiningMark(c: Char): Boolean = when (Character.getType(c).toByte()) {
            Character.NON_SPACING_MARK, Character.COMBINING_SPACING_MARK -> true
            else -> false
        }

        val English = LanguageProfile(
            script = Script.LATIN,
            hasCase = true,
            capitalizeAfter = setOf('.', '!', '?'),
            doubleSpaceInserts = '.',
            punctuationCycle = listOf('.', ',', '?', '!', ';', ':', '\'', '"'),
            contractions = EnglishContractions.map,
            emojiFor = WordEmojiSuggestions::suggest,
            alwaysCapitalized = mapOf("i" to "I"),
            keepAsTyped = EnglishShorthand.words,
            strayLetters = mapOf("o" to "i", "j" to "i"),
            rareWordLead = 1.5f,
            // "seperate", "definately", "spoak": unsure which vowel. At 3, misspellings fixed
            // 16.7 → 17.7 %, with no more wrong ones; at 2.5, "thisis" was "thesis" and not "this is"
            // (2026-12-30).
            confusableLetters = listOf("aeiou"),
            confusableCost = 3f,
            keysAboveSpace = "cvbnm",
            oneLetterWords = setOf("i", "a"),
        )
    }
}
