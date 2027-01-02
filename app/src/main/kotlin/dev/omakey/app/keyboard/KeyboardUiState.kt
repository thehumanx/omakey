package dev.omakey.app.keyboard

import android.view.inputmethod.EditorInfo
import dev.omakey.core.locale.KeyboardLocale
import dev.omakey.core.feedback.HapticSoundSettings
import dev.omakey.core.gesture.GestureSettings
import dev.omakey.core.layout.KeyboardLayout
import dev.omakey.core.layout.LayoutSettings
import dev.omakey.core.layout.Layouts
import dev.omakey.core.predict.AutocorrectIndex
import dev.omakey.core.theme.FontChoices
import dev.omakey.core.theme.LayoutMode
import dev.omakey.core.theme.OmakeyTheme
import dev.omakey.core.theme.Presets

/*
 * What the keyboard is currently showing, split out of KeyboardViewModel.kt — which was 1600 lines
 * and where this sat as preamble before any behaviour started. Pure data with no behaviour of its
 * own, so the move carries no risk and takes the state description out of the file that changes
 * most.
 */

/** What the strip above the key grid is currently showing. Fleksy-style: one shared strip slot,
 * not three permanently-visible rows — suggestions is the default/most-used tab, the other two
 * are a tap away. */
enum class TopStripTab { SUGGESTIONS, TOOLS, NUMBERS, SNIPPETS }

/** Whether `suggestions[0]` is an [AutocorrectIndex.alternatives] result (a fix/variant of a
 * specific word — quoted in the strip) or an ordinary next-word prediction (unquoted). Purely a
 * rendering hint; *how* accepting a suggestion is applied is governed by
 * [KeyboardViewModel.ActiveCorrection], not this. */
enum class SuggestionKind { PLAIN, CORRECTION }

data class KeyboardUiState(
    /** Right after an autocorrect, the word as typed: its chip is marked so a tap reads as "put
     * back what I typed" (research 3.5). Null otherwise. */
    val revertWord: String? = null,
    val layout: KeyboardLayout = KeyboardLocale.Default.letterLayout,
    /** Row count of the active language's letter layout — the unit row height is divided by, so
     * keys keep one size across letters, symbols and shift layers. Per language because not every
     * alphabet fits in four rows. */
    val baseRowCount: Int = KeyboardLocale.Default.letterLayout.rows.size,
    /** Enabled languages, in switching order; the language key and picker only appear with 2+. */
    val languages: List<LanguageOption> = emptyList(),
    val activeLanguageId: String = KeyboardLocale.Default.id,
    /** The active language's letter layout, for highlighting it in the language panel. */
    val activeLetterLayoutId: String = KeyboardLocale.Default.letterLayout.id,
    /** The active language's digits 0–9, for the number tab. See [dev.omakey.core.locale.LanguageProfile.digits]. */
    val digits: String = KeyboardLocale.Default.profile.digits,
    /** The active language's casing (Turkish i/İ, ı/I), for key labels drawn in capitals. */
    val casing: dev.omakey.core.locale.Casing = dev.omakey.core.locale.Casing.ROOT,
    /** The active language's currency sign, null for the dollar (CurrencySign). */
    val currency: String? = null,
    /** The language picker occupies the key-grid slot, like quick access. */
    val languagePickerOpen: Boolean = false,
    val shiftOn: Boolean = false,
    /** True once shift has been long-pressed into caps-lock — every letter is capitalized until
     * shift is tapped again, unlike plain [shiftOn] which is a one-shot "capitalize just the next
     * letter" that clears itself after a single character (see [commitTypedText]). */
    val capsLockOn: Boolean = false,
    val suggestions: List<String> = emptyList(),
    /** [suggestions] are candidates for a word in focus (being typed, just finished, under the
     * cursor) rather than guesses at the next word. With "Word candidates on the keys" they are
     * drawn over the first letter row, and the bar shows [nextWords] instead. See
     * [dev.omakey.core.predict.CandidatePlacement]. */
    val suggestionsAreCandidates: Boolean = false,
    /** What tends to follow the candidate shown in the middle of the keys, for the bar while
     * candidates are on the keys. Tapping one types that candidate, a space and the word. */
    val nextWords: List<String> = emptyList(),
    /** Mirrors the "Word candidates on the keys" setting; the keyboard still keeps them in the bar
     * where the keys can't hold them (accessible mode, see CandidatePlacement). */
    val candidatesOnKeysSetting: Boolean = false,
    /** Emoji matching the word currently being typed/just finished (see
     * [dev.omakey.core.emoji.WordEmojiSuggestions]), rendered as extra chips alongside
     * [suggestions] — an entirely separate, independent row: tapping one inserts the emoji next
     * to the word rather than replacing/cycling it, so it never interacts with [firstSuggestionKind]
     * / [activeSuggestionIndex] / correction-cycling state at all. */
    val emojiSuggestions: List<String> = emptyList(),
    /** What the user *picked*, mirroring [ThemeRepository.currentTheme] — **not something to draw**.
     * It can be the `Auto`/`Accent` sentinel, whose own colours are only fallbacks. The service
     * resolves it (`resolveEffectiveTheme`) and provides the result as `LocalOmakeyTheme`; keyboard
     * UI reads that. Named this way after rendering it directly left the emoji panel dark on light
     * phones; `ThemeProvisionGuardTest` keeps it out of keyboard UI. */
    val storedTheme: OmakeyTheme = Presets.Dark,
    /** Mirrors [ThemeRepository.useSystemAccent] — kept alongside [storedTheme] rather than inside it
     * since it's an orthogonal flag (see `resolveEffectiveTheme`, which is what actually applies
     * it), not a property of the theme data itself. */
    val useSystemAccent: Boolean = false,
    /** Mirrors [ThemeRepository.themeMode]: which version of the theme the service resolves. */
    val themeMode: dev.omakey.core.theme.ThemeMode = dev.omakey.core.theme.ThemeMode.PHONE,
    /** What the Theme tile calls the theme that's on ("Plain", "Wallpaper", "Aurora"): a label,
     * so keyboard UI never needs [storedTheme] itself. */
    val themeName: String = "Plain",
    /** Mirrors [ThemeRepository.layoutMode] — Normal vs. Grid keyboard structure, orthogonal to
     * [storedTheme]'s color. See [dev.omakey.core.theme.LayoutMode]'s doc. */
    val layoutMode: dev.omakey.core.theme.LayoutMode = dev.omakey.core.theme.LayoutMode.NORMAL,
    val activeExtensionId: String? = null,
    val layoutSettings: LayoutSettings = LayoutSettings(),
    val fontId: String = FontChoices.SYSTEM_DEFAULT,
    val gestureSettings: GestureSettings = GestureSettings(),
    val topStripTab: TopStripTab = TopStripTab.SUGGESTIONS,
    /** The strip pages the user hasn't turned off, in swipe order; see [TopStripSettings]. */
    val topStripPages: List<TopStripTab> = TopStripSettings.PAGE_ORDER,
    val firstSuggestionKind: SuggestionKind = SuggestionKind.PLAIN,
    /** Mirrors the private `suggestionCycleIndex` in [KeyboardViewModel] — -1 means "nothing's
     * been cycled yet, treat index 0 as the highlighted candidate," >=0 is the actual index into
     * [suggestions] currently applied via swipe up/down cycling. The suggestion strip highlights
     * this index (falling back to 0 when -1), not always index 0. */
    val activeSuggestionIndex: Int = -1,
    /** The word in focus as it stands in the text right now (what space keeps), or null. The
     * line on the keys leaves its middle blank when that is all the active choice would say;
     * see [dev.omakey.core.predict.CandidatePlacement.blankActive]. */
    val wordOnScreen: String? = null,
    /** Resolved from the focused field's [EditorInfo.imeOptions] each time a new field is
     * focused — drives both the Enter key's label (e.g. "Go", "Send") and what it actually does
     * on tap. [EditorInfo.IME_ACTION_NONE] (the default) means "just insert a newline." */
    val enterAction: Int = EditorInfo.IME_ACTION_NONE,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    /** The phone has a voice typing keyboard, so a microphone the user placed is shown. */
    val voiceAvailable: Boolean = false,
    /** Text is selected in the field: the Tools page offers bold, italic and strikethrough. */
    val textSelected: Boolean = false,
    /** A short-lived confirmation ("hello learned"/"hello unlearned") shown as an overlay above
     * whichever extension bar content is currently active, for ~0.5s — see
     * [KeyboardViewModel.showBanner]. */
    val bannerMessage: String? = null,
    /** True while nothing typed is being remembered — either the user toggled it, or the focused
     * field is a password. Purely a rendering hint; the authority is [IncognitoPreferences]. */
    val incognito: Boolean = false,
    /** The quick-access tile panel is open, replacing the key grid. Same slot [activeExtensionId]
     * drives, and mutually exclusive with it — opening one closes the other. */
    val quickAccessOpen: Boolean = false,
    /** Drag-to-resize is armed: the keyboard draws corner handles and a Done bar, and ordinary
     * typing is suspended. What can be dragged depends on [LayoutSettings.placement]. */
    val resizing: Boolean = false,
    /** True until the language model has finished memory-mapping. Only the suggestion strip cares:
     * it is legitimately empty during a cold start, and without this that is indistinguishable from
     * "there is nothing to suggest for this word". */
    val suggestionsLoading: Boolean = false,
    /** A short code was just typed: the suggestion bar offers this snippet in front of the words.
     * See KeyboardViewModel.acceptSnippetOffer. */
    val snippetOffer: SnippetOffer? = null,
    /** Text copied a moment ago, offered as a paste chip (see KeyboardViewModel.offerRecentClip). */
    val clipOffer: ClipOffer? = null,
    /** An update is waiting. See KeyboardViewModel.offerUpdate. */
    val updateOffer: UpdateOffer? = null,
    /** A fix for the word before the one just finished. See KeyboardViewModel.acceptWordFix. */
    val wordFix: WordFix? = null,
    /** A long-pressed suggestion the strip is asking about ("Never suggest …?"), or null. */
    val suggestionToBlock: String? = null,
    /** A held letter is showing the ?123 page under the finger (the symbol peek): the bar's number
     * page shows symbols instead of a second row of digits. */
    val symbolPeekOpen: Boolean = false,
    /** Emoji search is open: the search bar replaces the top strip and typing fills it. */
    val emojiSearch: EmojiSearchUi? = null,
    /** Clipboard search is open: a search bar and a row of matching clips replace the top strip,
     * and typing fills the search. Shares the in-keyboard search box with [emojiSearch]; only one
     * of the two is ever open. */
    val clipboardSearch: ClipboardSearchUi? = null,
    /** The clipboard panel lists text, so the bar above it offers search. */
    val clipboardSearchable: Boolean = false,
)

/** What the emoji search bar shows: the query as typed and the emoji it found, best first. */
data class EmojiSearchUi(val query: String = "", val results: List<String> = emptyList())

/** What the clipboard search shows: the query as typed and the clips that match, pinned first. */
data class ClipboardSearchUi(val query: String = "", val results: List<ClipSearchResult> = emptyList())

/** One clip in the clipboard search results. */
data class ClipSearchResult(val id: Long, val text: String, val pinned: Boolean)

/** One enabled language, as the picker lists it. */
/** See [dev.omakey.core.locale.switchTargets]: the same count, from what the UI holds. */
fun List<LanguageOption>.switchTargets(): Int = sumOf { maxOf(1, it.layouts.size) }

data class LanguageOption(
    val id: String,
    val nativeName: String,
    /** The language's letter layouts as (id, short name), when it has more than one to choose. */
    val layouts: List<Pair<String, String>> = emptyList(),
)

/** The snippet a typed short code offers: [label] for the chip, and [code] exactly as typed
 * before the cursor, which accepting it replaces (only if it is still there). */
data class SnippetOffer(val id: Long, val label: String, val code: String)

/** [typed], the word before the one just finished, is probably [fix]. [through] is the text from
 * [typed] to the cursor when it was offered; accepting changes nothing if that is no longer there. */
data class WordFix(val typed: String, val fix: String, val through: String)

/** [text] is what a tap pastes; [label] the chip's shortened, one-line form of it. */
data class ClipOffer(val text: String, val label: String)

/** Whether the word in focus has its candidates drawn over the first letter row right now; see
 * [dev.omakey.core.predict.CandidatePlacement]. [accessibleMode] is the keyboard's (TalkBack),
 * which only the UI knows. */
fun KeyboardUiState.showsCandidatesOnKeys(accessibleMode: Boolean): Boolean =
    dev.omakey.core.predict.CandidatePlacement.onKeys(
        settingOn = candidatesOnKeysSetting,
        accessibleMode = accessibleMode,
        wordInFocus = suggestionsAreCandidates && suggestions.isNotEmpty(),
        // The view model never marks a transliteration strip as candidates.
        translitComposing = false,
        layoutId = layout.id,
        emojiSearchOpen = emojiSearch != null || clipboardSearch != null,
    )

/** Whether the extension panel [id] is what the key area shows now. The language list and quick
 * access are drawn in front of an open panel, so it can be open without showing. */
fun KeyboardUiState.panelShowing(id: String): Boolean =
    activeExtensionId == id && !languagePickerOpen && !quickAccessOpen

/** What the update chip on the bar is for. */
enum class UpdateOffer {
    /** A newer omakey in the Play Store (Play build only). */
    APP,

    /** A newer version of an installed language pack. */
    LANGUAGE_PACK,
}
