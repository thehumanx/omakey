package dev.omakey.core.pack

import kotlinx.serialization.Serializable

/**
 * `manifest.json` at the root of a language pack — a zip of data only, never code (AGENTS.md §66
 * Phase 7). Describes the language and where its parts are inside the pack.
 */
@Serializable
data class PackManifest(
    /** The language's `KeyboardLocale.id`, e.g. `es_ES`. Also the install directory's name. */
    val id: String,
    val displayName: String,
    val nativeName: String,
    /** How the spacebar names the language, when the bare language code would be ambiguous —
     * "PT BR", since Brazilian and European Portuguese are different keyboards. Omitted, it's the
     * language code ("FR"). */
    val shortLabel: String? = null,
    /** Semver of the pack's *data*, independent of the app's version. */
    val packVersion: String,
    /** Layout of the pack itself; an app refuses packs whose format it doesn't know. */
    val packFormat: Int,
    /** Oldest app `versionCode` that can use this pack. */
    val minAppVersionCode: Int = 0,
    /**
     * A language built into the app (`en_US`) this pack is a variant of: its layouts, layout
     * choices and text rules are the built-in language's, and only the model (with the names) come
     * from the pack. English (UK) is English (US) re-spelled (`scripts/build_en_gb.py`), and
     * English's rules (contractions, shorthand, "i" → "I") live in code, not in a profile.json. A
     * pack with a base has no layouts or profile, so it also raises [minAppVersionCode]: an older
     * app's index filter never offers it.
     */
    val base: String? = null,
    /** With [base]: a TSV of `typed<TAB>replacement` spellings applied on space as certain fixes
     * ([dev.omakey.core.locale.LanguageProfile.respellings]): US "color" → "colour". */
    val respellings: String? = null,
    /** The language's currency sign, one character ("€", "£"), put in the dollar's places
     * ([dev.omakey.core.layout.CurrencySign]). Null: the dollar. Older apps ignore it. */
    val currency: String? = null,
    /** Id of the layout in [layouts] that is the language's letter layout. Unused with [base]. */
    val letterLayout: String = "",
    /** Letter layouts the user can choose between (AZERTY or QWERTY for French), first the
     * default; empty when there's only [letterLayout]. */
    val letterLayoutChoices: List<String> = emptyList(),
    /** Ids among [letterLayoutChoices] that stay off until the user turns them on, so a pack
     * update that adds a layout doesn't put it on everyone's globe key (German's "QWERTZ
     * (letters)"). Additive, so no [FORMAT] bump; an older app ignores it and shows the layout
     * on, which is why a pack using it also raises [minAppVersionCode]. */
    val layoutsOffByDefault: List<String> = emptyList(),
    /** Paths inside the pack of every layout JSON, the letter layout included. */
    val layouts: List<String> = emptyList(),
    val model: String = "lm.bin",
    val profile: String = "profile.json",
    /** Optional: emoji names and keywords in this language (research 5.3), same TSV as the app's
     * English `emoji_keywords.tsv`, written by `scripts/build_emoji_keywords.py --out`. Additive,
     * so no [FORMAT] bump: an older app ignores the field and the file. */
    val emojiKeywords: String? = null,
    /** Licence of the pack's data as a whole, and what it was built from — shown in Settings. */
    val license: String = "",
    val sources: List<PackSource> = emptyList(),
) {
    companion object {
        /** The pack format this app reads. */
        const val FORMAT = 1
    }
}

@Serializable
data class PackSource(val name: String, val url: String = "", val license: String = "")
