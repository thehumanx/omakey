package dev.omakey.core.pack

import dev.omakey.core.locale.toLookupForm

import dev.omakey.core.locale.LanguageProfile
import dev.omakey.core.locale.Script
import kotlinx.serialization.Serializable

/**
 * [LanguageProfile] as data, for a pack's `profile.json`. Character sets are plain strings ("¿¡")
 * because that is how a person writing the file thinks of them.
 */
@Serializable
data class ProfileSpec(
    val script: Script,
    val hasCase: Boolean,
    val extraWordChars: String = "",
    val capitalizeAfter: String = ".!?",
    val openingPunctuation: String = "",
    val doubleSpaceInserts: String = ".",
    val punctuationCycle: String = ".,?!;:'\"",
    val contractions: Map<String, String> = emptyMap(),
    val equivalentLetters: List<String> = emptyList(),
    /** Exact-word emoji suggestions, lowercase word → emoji. */
    val emojiWords: Map<String, List<String>> = emptyMap(),
    val clitics: List<String> = emptyList(),
    val autoApplyCorrections: Boolean = true,
    /** The language's digits 0–9; null means the script's default (see
     * [LanguageProfile.defaultDigits]). */
    val digits: String? = null,
    /** Shorthand autocorrect leaves alone ("pls"); see [LanguageProfile.keepAsTyped]. */
    val keepAsTyped: List<String> = emptyList(),
    /** See [LanguageProfile.confusableLetters]. Empty: the app's built-in table for the language
     * applies ([dev.omakey.core.locale.OrthographicConfusions]). */
    val confusableLetters: List<String> = emptyList(),
    /** See [LanguageProfile.omittableLetters]; same fallback. */
    val omittableLetters: String = "",
    /** Words never offered or produced by correction, though left in the dictionary; see
     * [LanguageProfile.neverProduce]. Absent in older packs. */
    val neverProduce: List<String> = emptyList(),
    /** Misspellings with one certain reading, fixed on space: "по-этому" → "поэтому", "как-будто" →
     * "как будто". See [LanguageProfile.respellings]. */
    val respellings: Map<String, String> = emptyMap(),
) {
    fun toProfile(casing: dev.omakey.core.locale.Casing = dev.omakey.core.locale.Casing.ROOT): LanguageProfile {
        require(doubleSpaceInserts.length == 1) { "doubleSpaceInserts must be one character" }
        require(punctuationCycle.isNotEmpty()) { "punctuationCycle must not be empty" }
        require(digits == null || digits.length == 10) { "digits must be ten characters" }
        val emoji = emojiWords.mapKeys { casing.lower(it.key) }
        return LanguageProfile(
            script = script,
            hasCase = hasCase,
            extraWordChars = extraWordChars.toSet(),
            capitalizeAfter = capitalizeAfter.toSet(),
            openingPunctuation = openingPunctuation.toSet(),
            doubleSpaceInserts = doubleSpaceInserts.single(),
            punctuationCycle = punctuationCycle.toList(),
            contractions = contractions.mapKeys { casing.lower(it.key) },
            emojiFor = { word -> emoji[casing.lower(word)].orEmpty().take(MAX_EMOJI) },
            equivalentLetters = equivalentLetters,
            clitics = clitics,
            autoApplyCorrections = autoApplyCorrections,
            digits = digits ?: LanguageProfile.defaultDigits(script),
            keepAsTyped = keepAsTyped.map { casing.lower(it) }.toSet(),
            confusableLetters = confusableLetters,
            omittableLetters = omittableLetters.toSet(),
            casing = casing,
            neverProduce = neverProduce.map { it.toLookupForm(casing) }.toSet(),
            respellings = respellings.mapKeys { it.key.toLookupForm(casing) },
        )
    }
}

/** Same cap as the English table's (`WordEmojiSuggestions`). Not in a companion object: the
 * serialization plugin puts `serializer()` there, and a private companion hides it. */
private const val MAX_EMOJI = 2
