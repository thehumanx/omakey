package dev.omakey.app.keyboard

import android.view.inputmethod.EditorInfo
import dev.omakey.core.locale.switchTargets
import dev.omakey.core.locale.FixedLocaleController
import dev.omakey.core.locale.KeyboardLocale
import dev.omakey.core.locale.LocaleController
import dev.omakey.core.locale.LanguageProfile
import dev.omakey.core.emoji.EmojiSkinTone
import dev.omakey.core.gesture.GesturePreferences
import dev.omakey.core.gesture.GestureSettings
import dev.omakey.core.input.SelectionCase
import dev.omakey.core.input.TextEdit
import dev.omakey.core.input.AutoCapitalization
import dev.omakey.core.input.SavedSpelling
import dev.omakey.core.input.BoundarySpaces
import dev.omakey.core.input.PunctuationSpacing
import dev.omakey.core.input.AutocorrectPolicy
import dev.omakey.core.input.SwipeUpAction
import dev.omakey.core.input.TextEditor
import dev.omakey.core.input.TransliterationSession
import dev.omakey.core.translit.Transliterator
import dev.omakey.core.input.UndoHistory
import dev.omakey.core.input.isSensitiveField
import dev.omakey.core.predict.WordCasing
import dev.omakey.core.predict.PersonalVocabulary
import dev.omakey.core.predict.splitCorrection
import dev.omakey.core.input.WordMemory
import dev.omakey.core.input.WordTracker
import dev.omakey.core.layout.KeyDefinition
import dev.omakey.core.layout.KeyboardLayout
import dev.omakey.core.layout.KeyboardPlacement
import dev.omakey.core.layout.withSymbolsSlot
import dev.omakey.core.layout.LayoutPreferences
import dev.omakey.core.layout.LayoutRepository
import dev.omakey.core.layout.flippedOneHandedSide
import dev.omakey.core.layout.nextOneHanded
import dev.omakey.core.layout.toggledWith
import dev.omakey.core.layout.LayoutSettings
import dev.omakey.core.layout.withSpaceLabel
import dev.omakey.core.layout.Layouts
import dev.omakey.core.layout.NumberPadKind
import dev.omakey.core.layout.NumberPads
import dev.omakey.core.layout.withDigits
import dev.omakey.core.layout.withSymbolsPage
import dev.omakey.core.layout.withPopupSymbols
import dev.omakey.core.layout.withSpacebarSideKey
import dev.omakey.core.layout.withEmojiSlotKey
import dev.omakey.core.theme.nextTheme
import dev.omakey.core.layout.SpecialKeyCode
import dev.omakey.core.predict.AutocorrectIndex
import dev.omakey.core.predict.AutocorrectPreferences
import dev.omakey.core.predict.IncognitoPreferences
import dev.omakey.core.predict.Calculator
import dev.omakey.core.predict.PredictionEngine
import dev.omakey.core.predict.PredictionPreferences
import dev.omakey.core.predict.SuggestionComposer
import dev.omakey.core.theme.FontChoices
import dev.omakey.core.theme.FontPreferences
import dev.omakey.core.theme.OmakeyTheme
import dev.omakey.core.theme.Presets
import dev.omakey.core.theme.ThemeRepository
import dev.omakey.extapi.ExtensionHost
import dev.omakey.extapi.ExtensionRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update


/**
 * Owns the current typing session's state: active layout, shift state, suggestions, and which
 * extension panel (if any) is open. Routes all committed text through TextEditor and all
 * gesture-derived actions through the same handler as tap-derived ones, so gestures are strictly
 * additive to (not a separate path from) the tap-based key actions from M1.
 */
class KeyboardViewModel(
    private val textEditor: TextEditor,
    private val predictionEngine: PredictionEngine,
    /** Emits once the language model is mapped. Separate from [predictionEngine] itself because the
     * engine handed in during a cold start is a [dev.omakey.core.predict.DeferredPredictionEngine]
     * that answers every call with nothing until then. */
    private val predictionReady: StateFlow<Boolean> = MutableStateFlow(true),
    private val autocorrectIndex: AutocorrectIndex,
    private val autocorrectPreferences: AutocorrectPreferences,
    private val predictionPreferences: PredictionPreferences,
    private val incognitoPreferences: IncognitoPreferences,
    val extensionRegistry: ExtensionRegistry,
    private val themeRepository: ThemeRepository,
    /** The user's own themes, in Settings order, read when the Theme tile is tapped. */
    private val customThemes: () -> List<dev.omakey.core.theme.OmakeyTheme> = { emptyList() },
    private val layoutPreferences: LayoutPreferences,
    fontPreferences: FontPreferences,
    gesturePreferences: GesturePreferences,
    private val topStripTabPreferences: TopStripTabPreferences,
    private val scope: CoroutineScope,
    // Called with the copied/cut text right before the actual system copy/cut fires, so the host
    // service can record it into clipboard history itself and suppress its own listener's
    // primaryClip read for that one change — see OmakeyInputMethodService's clipboardListener for
    // why avoiding that read is what actually avoids the second "read your clipboard" toast.
    private val onClipboardCopy: (String) -> Unit = {},
    // The clipboard's current text, or null if it holds no text (or can't be read). Injected rather
    // than read through a ClipboardManager here so this class stays free of Android system
    // services — and so tests can paste without one. See [onPaste] for why omakey reads the
    // clipboard on this path at all, and why doing so is toast-free.
    private val clipboardText: () -> CharSequence? = { null },
    /** Words the user said never to suggest, and how to add one (see [dev.omakey.core.predict.BlockedWords]). */
    private val blockedWords: () -> dev.omakey.core.predict.BlockedWords = { dev.omakey.core.predict.BlockedWords() },
    private val blockWord: (localeId: String, word: String) -> Unit = { _, _ -> },
    /** Takes a dictionary word out of the dictionary, and puts one back (swipe up; see
     * [dev.omakey.core.predict.BlockedWords]). */
    private val removeWord: (localeId: String, word: String) -> Unit = { _, _ -> },
    private val restoreWord: (localeId: String, word: String) -> Unit = { _, _ -> },
    // The user's chosen emoji skin tone, read per use rather than captured — it can change from
    // Settings while the keyboard is open.
    private val emojiSkinTone: () -> dev.omakey.core.emoji.SkinToner = { EmojiSkinTone.DEFAULT },
    /** What the user set for an app (research 3.4), by package name; null for none. */
    private val appRule: (packageName: String?) -> dev.omakey.core.apps.AppRule? = { null },
    /** A field opened in this app: listed first in Settings → App rules → Add app. */
    private val onAppSeen: (packageName: String) -> Unit = {},
    /** Typing statistics (counts only); null counts nothing. */
    private val typingStats: dev.omakey.core.stats.TypingStatsPreferences? = null,
    private val typingSlips: dev.omakey.core.stats.TypingSlipsPreferences? = null,
    // The active language and the ones the user switches between (AGENTS.md §66 Phase 5). Every
    // language-dependent rule below reads through [locale] rather than assuming English.
    private val localeController: LocaleController = FixedLocaleController(),
    // Resolves shift layers for languages without letter case.
    private val layouts: LayoutRepository = LayoutRepository(),
    // The active language's transliterator, when it has one and it has loaded (Nepali typed in
    // Latin letters). Read per use: it changes with the language.
    private val transliterator: () -> Transliterator? = { null },
    // The user's snippets (the Snippets page above the keys); null leaves the page empty.
    private val snippetRepository: dev.omakey.core.snippets.SnippetRepository? = null,
    // Opens a snippet's edit form (null id: a new snippet) in omakey's own, non-exported screen.
    private val openSnippetEditor: (Long?) -> Unit = {},
    // Whether the phone is locked right now, read live (KeyguardManager). The cached
    // [deviceLocked] decides which chips are drawn; this is the last word at tap time.
    private val isDeviceLockedNow: () -> Boolean = { false },
    // omakey's own package: its screens (the snippet form) are never learned from. See
    // isSensitiveField.
    private val ownPackage: String? = null,
    // Reads the bundled emoji keyword table for emoji search, on first use, off the main thread.
    private val loadEmojiSearch: () -> dev.omakey.core.emoji.EmojiSearch? = { null },
    // Records an emoji picked from search in the panel's Recent list.
    private val recordEmojiUse: (String) -> Unit = {},
    // Time since boot, for the short windows that tell this keyboard's own edits from the app's.
    // Parameters so tests control time; the keyboard always uses the defaults.
    private val uptimeMillis: () -> Long = { android.os.SystemClock.uptimeMillis() },
    // Wall-clock time: the double-space window and the recent-clip offer.
    private val wallClockMillis: () -> Long = { System.currentTimeMillis() },
    // Where SuggestionComposer runs its edit-distance scans; see there.
    private val backgroundDispatcher: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.Default,
) {
    private fun locale(): KeyboardLocale = localeController.active.value

    private val profile: LanguageProfile get() = locale().profile

    private val _uiState = MutableStateFlow(
        KeyboardUiState(
            storedTheme = themeRepository.currentTheme.value,
            useSystemAccent = themeRepository.useSystemAccent.value,
            themeMode = themeRepository.themeMode.value,
            themeName = dev.omakey.core.theme.themeDisplayName(themeRepository.currentTheme.value),
            layoutMode = themeRepository.layoutMode.value,
            layoutSettings = layoutPreferences.settings.value,
            fontId = fontPreferences.fontId.value,
            gestureSettings = gesturePreferences.settings.value,
            topStripTab = topStripTabPreferences.settings.value.tab,
            topStripPages = topStripTabPreferences.settings.value.pages(layoutPreferences.settings.value.numberRow),
        ),
    )
    val uiState: StateFlow<KeyboardUiState> = _uiState.asStateFlow()

    /** A password manager's inline autofill chips for the focused field (Android 11+), ready to
     * host on the Suggestions page. Views drawn by the autofill service: omakey shows them and
     * never reads them. Kept out of [KeyboardUiState], which is plain data. */
    private val _inlineChips = MutableStateFlow<List<android.view.View>>(emptyList())
    val inlineChips: StateFlow<List<android.view.View>> = _inlineChips.asStateFlow()

    fun setInlineChips(chips: List<android.view.View>) {
        _inlineChips.value = chips
    }

    /**
     * The word being typed and the two finished before it — see [WordTracker], which owns the
     * three-field invariant these used to maintain by hand at eight separate call sites.
     */
    private val words = WordTracker()

    /** Owns candidate selection; this class owns *when* to ask and what to do with the answer.
     * Constructed here rather than injected because both its dependencies are already constructor
     * parameters — it is a regrouping of what this class already had, not a new collaborator. */
    private val suggestionComposer = SuggestionComposer(
        autocorrectIndex, predictionEngine, SUGGESTION_LIMIT,
        profile = { profile },
        spellingOf = predictionEngine::spellingOf,
        isBlocked = { word -> blockedWords().isBlocked(locale().id, word) },
        background = backgroundDispatcher,
    )

    /** What the last word boundary left pending about its space; see [BoundarySpaces]. */
    private val spaces = dev.omakey.core.input.BoundarySpaces(wallClockMillis)

    /** True once a symbol/digit has actually been typed while on `Symbols1`/`Symbols2` (set in
     * [commitTypedText]) — the *next* [onSpace] then switches back to the letters layout after
     * inserting the space, matching how the space bar behaves on mainstream keyboards after
     * punctuation. Reset on entering symbols mode fresh or leaving it (see [onKeyTap]'s
     * `SYMBOLS`/`LETTERS` branches) so a plain page-switch with nothing typed doesn't trigger it. */
    private var symbolTypedInSymbolsMode = false

    /** The number pad the focused field opens on ([NumberPads.kindFor]), or null for letters. Set
     * per field in [resetForNewField]; a language switch rebuilds the same pad in the new language
     * rather than dropping to letters, since the field still only takes numbers. */
    private var fieldNumberPad: NumberPadKind? = null

    /** Which field [resetForNewField] last started: package, field id, input type. */
    private var lastField: Triple<String?, Int, Int>? = null

    /** -1 = not currently cycling (buffer holds what was actually typed, or nothing's been
     * cycled yet); >=0 = index into the frozen suggestions snapshot currently applied, via swipe
     * up/down. Kept in sync with [KeyboardUiState.activeSuggestionIndex] via
     * [setSuggestionCycleIndex] — every assignment site goes through that function (not a plain
     * `=`), since the suggestion strip needs to know which candidate is actually applied to
     * highlight it. Real bug, fixed: this used to be a private field the UI never saw, so
     * `SuggestionsTabContent` always highlighted index 0 regardless of which candidate cycling
     * had actually landed on. */
    private var suggestionCycleIndex = -1
        set(value) {
            field = value
            _uiState.update { it.copy(activeSuggestionIndex = value, wordOnScreen = activeCorrection?.shownText) }
        }
    private var refreshJob: Job? = null
    /** Asks for the bar's [KeyboardUiState.nextWords]; see refreshNextWords. */
    private var nextWordsJob: Job? = null

    /** Set the moment an autocorrect swap fires, cleared by anything else. Lets the very next
     * backspace revert to what was actually typed (Gboard/iOS convention) instead of just
     * deleting one character of the "fixed" word — checked in onDeleteCharacter(). */
    private data class AutocorrectRecord(val original: String, val corrected: String)
    private var lastAutocorrect: AutocorrectRecord? = null

    /** Set the moment a backspace reverts an autocorrect swap back to what was actually typed;
     * cleared alongside [lastAutocorrect] everywhere else. Stops the very next word-boundary
     * commit (e.g. pressing space right after the revert) from immediately re-correcting the
     * same word right back to the version the user just explicitly rejected. */
    private var revertedWord: String? = null

    /** Set by [maybeAutocorrectBufferedWord] when the word at this boundary is [revertedWord] being
     * kept, and read (then cleared) by the [flushWordBuffer] that always follows it, which stages
     * the word to be learned as kept over a correction rather than as an ordinary use. */
    private var keepingRevertedWord = false

    /** Word/character-level undo/redo (Tools tab "Undo"/"Redo", also wired to Ctrl+Z/Ctrl+Shift+Z-
     * equivalent gestures) — scoped to raw text mutation: a word finishing (space/punctuation/
     * Enter), a word being deleted (swipe-left), plain character-by-character backspacing through
     * already-committed text, and every non-typing edit that moves text in one gesture (paste, cut,
     * deleting a selection, an emoji chip, an extension insertion).
     *
     * Autocorrect/suggestion corrections are deliberately *not* here — they already have dedicated,
     * more precise revert gestures (backspace-reverts-the-swap, swipe up/down cycling), and folding
     * them into this generic stack would fight with that machinery rather than complement it.
     * Android's `InputConnection` has no standardized cross-app undo API
     * (`performContextMenuAction(android.R.id.undo)` isn't reliably implemented by host apps), so
     * this is necessarily omakey's own app-level history, not a passthrough to the host app's.
     *
     * The sequencing rules — what coalesces, what breaks a run, what invalidates redo — live in
     * [UndoHistory] in `core`, which has no Android dependency and is unit-tested directly. This
     * class only decides *what counts as one edit* and applies the result via
     * [TextEditor.replaceBackward]. That split is what made the rules testable at all:
     * `KeyboardViewModel` needs a `Context` for every one of its preference dependencies and cannot
     * be constructed in a plain JVM test.
     *
     * **The bug this replaced**: paste wasn't recorded at all — it went straight to
     * `performContextMenuAction(android.R.id.paste)`, which the host app services, so omakey never
     * learned what landed in the field. Undo then popped whatever *typed* step happened to be on
     * top and deleted that many characters, chewing backwards through the pasted text a fragment at
     * a time and leaving the stack describing text that no longer existed. Cut, delete-selection,
     * emoji chips and extension insertions were untracked for the same reason.
     *
     * Every recorded edit carries the *exact* text on both sides, so nothing is inferred: a
     * finished word carries whatever real separator followed it (space, punctuation, or newline;
     * assuming a plain space used to silently corrupt it, a real bug), and a word deletion carries
     * whatever whitespace [TextEditor.deleteWordBackward] actually consumed with it. */
    private val undoHistory = UndoHistory()

    /** What was typed for the words in this field that were changed; see [focusRememberedWord]. */
    private val wordMemory = WordMemory()

    /** How to apply whichever `suggestions[index]` the user swipes/taps to, for a word currently
     * "in focus" for the strip — unifying the three different ways a word gets there so cycling
     * (repeated swipe up/down through the *same* frozen list) works identically regardless of
     * which one. [occupiedBefore]/[occupiedAfter] track how many characters *currently* sit where
     * the word is (updated after every cycle step, since each candidate can be a different
     * length) — not the original word's length, except before the first step. */
    private enum class CorrectionApplyMode {
        /** Word is still being actively typed (the [WordTracker] buffer is it) — delete the buffer,
         * retype, leave it open for further editing (matches ordinary completion-cycling). */
        LIVE_BUFFER,

        /** Word was just finished (space/punctuation/Enter already committed [WordTracker.boundarySeparator]
         * right after it) — delete back through the word *and* the separator, retype both. */
        RETROACTIVE,

        /** Cursor is sitting inside an already-committed word reached by navigation, not typing
         * (tap, arrow keys, ...) — delete around the cursor via [TextEditor.replaceWordAtCursor].
         * After the first replacement, [occupiedAfter] is always 0 (the replacement lands fully
         * before the cursor), so further cycles behave like [RETROACTIVE] without a separator. */
        CURSOR,
    }

    private data class ActiveCorrection(
        val mode: CorrectionApplyMode,
        val originalWord: String,
        /** Exactly what sits in the text for the word right now — the typed word, the
         * correction, or whichever candidate cycling last applied. Checked before every swap
         * ([TextEditor.replaceBefore]), so a field that changed underneath is left alone. */
        var shownText: String,
        var occupiedBefore: Int,
        var occupiedAfter: Int,
        val separator: String,
        /** What to put in the text for a strip entry, when that differs from what the strip shows.
         * The calculator shows "1+1=2" so the answer reads as an answer, but inserts just "2". */
        val appliedAs: Map<String, String> = emptyMap(),
        /** Put in focus from [wordMemory], not by typing it just now. */
        val cameBackTo: Boolean = false,
    )
    private var activeCorrection: ActiveCorrection? = null

    /** The word being typed in Latin and shown in Devanagari, while a transliteration layout is up
     * (AGENTS.md §66 Phase 9). Every hook below that consults it does so first and returns, so
     * ordinary typing never runs through it. */
    private val translit = TransliterationSession(textEditor)

    private fun transliterating(): Boolean = _uiState.value.layout.transliteration && transliterator() != null

    private fun translitCandidates(latin: String): List<String> {
        val engine = transliterator() ?: return emptyList()
        val context = engine.contextOf(words.lastCommitted, words.previousToLastCommitted)
        return engine.candidates(latin, context, SUGGESTION_LIMIT - 1)
    }

    private fun showTranslitStrip() {
        _uiState.update {
            it.copy(
                suggestions = translit.strip,
                suggestionsAreCandidates = false,
                nextWords = emptyList(),
                activeSuggestionIndex = translit.selected,
                firstSuggestionKind = SuggestionKind.PLAIN,
                emojiSuggestions = emptyList(),
            )
        }
    }

    /** Ends the word being transliterated with [word] (or the selected candidate) and [separator],
     * and records it the way a typed word is recorded: in the word history for context, and as one
     * undo step. */
    private fun commitTranslit(separator: String, word: String? = null) {
        val committed = if (word != null) translit.commit(word, separator) else translit.commit(separator) ?: return
        pushUndo(TextEdit(removed = takeSelectionReplacement(), inserted = committed + separator))
        words.commitWord(committed)
        words.boundarySeparator = separator
        updateEmojiSuggestions(committed)
    }

    // Declared above init on purpose: init can refresh suggestions synchronously (the model is
    // already loaded when the input view is recreated), and that reads these. Declared below, they
    // were still null then.
    /** The focused field is one omakey must not remember anything from (a password, omakey's own
     * screens). Short codes are never offered there. */
    private var fieldSensitive = false

    /** A password field: the only place short codes aren't offered (see isPasswordField). */
    private var passwordField = false

    /** Every snippet, codes included, for matching what was just typed. */
    private val allSnippets: StateFlow<List<dev.omakey.core.snippets.Snippet>> =
        (snippetRepository?.snippets ?: kotlinx.coroutines.flow.flowOf(emptyList()))
            .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, emptyList())

    /** Learning, forgetting, removing and restoring the user's words; see [PersonalVocabulary]. */
    private val vocabulary = dev.omakey.core.predict.PersonalVocabulary(
        index = autocorrectIndex,
        engine = predictionEngine,
        localeId = { locale().id },
        lists = blockedWords,
        block = blockWord,
        remove = removeWord,
        restore = restoreWord,
        scope = scope,
    )

    init {
        autocorrectIndex.stronger = { autocorrectPreferences.settings.value.strongerAutocorrect }
        textEditor.isHyphenatedWord = { it == words.bufferedWord || autocorrectIndex.isKnown(it) }
        // Keeps an already-open keyboard in sync if the user changes theme/layout settings from
        // Settings while the IME view is alive (same process, different Activity).
        themeRepository.currentTheme
            .onEach { theme -> _uiState.update { it.copy(storedTheme = theme, themeName = dev.omakey.core.theme.themeDisplayName(theme)) } }
            .launchIn(scope)
        themeRepository.useSystemAccent
            .onEach { enabled -> _uiState.update { it.copy(useSystemAccent = enabled) } }
            .launchIn(scope)
        themeRepository.themeMode
            .onEach { mode -> _uiState.update { it.copy(themeMode = mode) } }
            .launchIn(scope)
        themeRepository.layoutMode
            .onEach { mode -> _uiState.update { it.copy(layoutMode = mode) } }
            .launchIn(scope)
        layoutPreferences.settings
            // Re-displayed too: the emoji/language swap changes the bottom row itself.
            .onEach { settings ->
                _uiState.update {
                    it.copy(
                        layoutSettings = settings,
                        layout = display(it.layout),
                        // The number row takes the bar's Numbers page away (TopStripSettings.pages).
                        topStripPages = topStripTabPreferences.settings.value.pages(settings.numberRow),
                    )
                }
            }
            .launchIn(scope)
        fontPreferences.fontId
            .onEach { id -> _uiState.update { it.copy(fontId = id) } }
            .launchIn(scope)
        topStripTabPreferences.settings
            .onEach { settings -> _uiState.update { it.copy(topStripPages = settings.pages(layoutPreferences.settings.value.numberRow)) } }
            .launchIn(scope)
        gesturePreferences.settings
            .onEach { settings -> _uiState.update { it.copy(gestureSettings = settings) } }
            .launchIn(scope)
        incognitoPreferences.incognito
            .onEach { enabled -> _uiState.update { it.copy(incognito = enabled) } }
            .launchIn(scope)
        predictionPreferences.settings
            .map { it.candidatesOnKeys }
            .distinctUntilChanged()
            .onEach { onKeys ->
                _uiState.update { it.copy(candidatesOnKeysSetting = onKeys) }
                // The list's length and the bar's contents both depend on it.
                refreshSuggestions()
            }
            .launchIn(scope)
        localeController.active
            .onEach(::applyLocale)
            .launchIn(scope)
        localeController.enabled
            .onEach { languages ->
                _uiState.update {
                    it.copy(
                        languages = languages.map { l ->
                            LanguageOption(
                                id = l.id,
                                nativeName = l.nativeName,
                                layouts = l.letterLayoutChoices.takeIf { it.size > 1 }.orEmpty()
                                    .map { layout -> layout.id to dev.omakey.core.layout.shortName(layout) },
                            )
                        },
                        layout = display(it.layout),
                    )
                }
            }
            .launchIn(scope)
        predictionReady
            .onEach { ready ->
                _uiState.update { it.copy(suggestionsLoading = !ready) }
                // The strip was built from an engine that could not answer yet, so whatever is on
                // screen right now is the degraded result. Re-deriving it is what turns the
                // placeholder into real suggestions for the word already being typed, rather than
                // leaving the user to type another character before anything appears.
                if (ready) refreshSuggestions()
            }
            .launchIn(scope)
    }

    /** Manual incognito toggle, from the keyboard's own toolbar. Deliberately session state rather
     * than a saved preference — see [IncognitoPreferences]: someone who turns it on to type one
     * password should not silently lose personalisation forever afterwards. */
    fun toggleIncognito() {
        incognitoPreferences.setIncognito(!incognitoPreferences.incognito.value)
    }

    val extensionHost = object : ExtensionHost {
        /** Whatever an extension inserts is one undo step, whatever its length — tapping an entry
         * in the clipboard-history panel is the other way a user "pastes a paragraph", and it was
         * untracked in exactly the same way [onPaste] was. Committed as one batch rather than a
         * character at a time, so the host app sees one edit — and so an emoji panel selection
         * arrives as a whole code point instead of two `commitText` calls each carrying one half of
         * a surrogate pair, which host apps happen to reassemble but are under no obligation to. */
        override fun insertText(text: String) {
            if (text.isEmpty()) return
            settleLiveWord()
            textEditor.insertText(text)
            pushUndo(TextEdit(inserted = text))
            resetTypingState()
            // The bar still held the choices for the word before what was just inserted.
            refreshSuggestions()
        }
        /** The emoji panel's ABC: back to the letters, even when a symbols page opened it. */
        override fun close() {
            _uiState.update { it.copy(activeExtensionId = null) }
            if (_uiState.value.layout.id in SYMBOLS_LAYOUT_IDS) onKeyTap(SpecialKeyCode.LETTERS)
        }
        /** The same backspace as the key: selection, undo and whole-emoji rules included. The emoji
         * panel's backspace used to delete through the text editor directly and skipped all three. */
        override fun deleteBackward(): Boolean {
            onDeleteCharacter()
            return canDeleteBackward()
        }
        override fun openEmojiSearch() = this@KeyboardViewModel.openEmojiSearch()
        override fun clipboardItemsShown(items: List<dev.omakey.extapi.ClipboardItem>) {
            clipboardPanelItems = items.filter { it.contentType == dev.omakey.extapi.ClipboardContentType.TEXT }
            _uiState.update { it.copy(clipboardSearchable = clipboardPanelItems.isNotEmpty()) }
        }
    }

    // --- emoji search ------------------------------------------------------------------------------

    /**
     * The emoji search box, while it is open. [TextEditor] reads its connection through the
     * service, which hands it this instead of the app's field ([searchConnection]) — so every way
     * of typing (taps, swipe typing, backspace, word deletion, the cursor drag) fills the search
     * without each path needing its own "am I searching?" branch.
     *
     * Opening it is treated like focusing a new field: the word tracker, undo history and shift
     * state belong to the app's field and are reset, and closing it resets again from the app's
     * field ([realFieldInfo]), as when focus returns to it. The box is described to the rest of the
     * view model as a no-suggestions text field ([SEARCH_FIELD_INFO]), which turns autocorrect off
     * (a search for "lol" must not become "lot") and keeps what is typed out of learning.
     */
    private var searchField: dev.omakey.core.input.BufferInputConnection? = null

    /** The field [TextEditor] should type into while searching, or null for the app's own. */
    val searchConnection: android.view.inputmethod.InputConnection? get() = searchField

    /** The app's field as last focused, to restore when the search closes. */
    private var realFieldInfo: EditorInfo? = null

    private var emojiIndex: dev.omakey.core.emoji.EmojiSearch? = null
    /** The language [emojiIndex] was built for: a pack can add its own emoji names (5.3). */
    private var emojiIndexLocale: String? = null

    fun openEmojiSearch() {
        if (searchField != null) return
        searchField = dev.omakey.core.input.BufferInputConnection(onChange = ::onSearchQueryChanged)
        resetFieldState(SEARCH_FIELD_INFO, restarting = false)
        _uiState.update { it.copy(emojiSearch = EmojiSearchUi()) }
        // Anything typed while the table was loading gets its results now.
        ensureEmojiIndex { searchField?.let { onSearchQueryChanged(it.content) } }
    }

    /** Loads the emoji name table for this language if it isn't, then calls [onLoaded]. */
    private fun ensureEmojiIndex(onLoaded: () -> Unit) {
        if (emojiIndex != null && emojiIndexLocale == locale().id) return
        val forLocale = locale().id
        scope.launch {
            emojiIndex = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching(loadEmojiSearch).getOrNull()
            }
            emojiIndexLocale = forLocale
            onLoaded()
        }
    }

    /** The word being typed when it follows an opening colon (":smil"), as the emoji search to
     * run; null otherwise. See [dev.omakey.core.emoji.ColonEmoji]. */
    private fun colonEmojiQuery(): String? {
        if (!predictionPreferences.settings.value.colonEmojiSearch || !fieldAllowsAutocorrect || transliterating()) return null
        val word = words.bufferedWord
        if (word.length < dev.omakey.core.emoji.ColonEmoji.MIN_QUERY) return null
        return dev.omakey.core.emoji.ColonEmoji.query(textEditor.textBeforeCursor(word.length + 2), word)
    }

    /** Whether [rawText], about to be typed, is a colon that opens an emoji search. */
    private fun colonOpensEmojiSearch(rawText: String): Boolean =
        rawText == ":" && predictionPreferences.settings.value.colonEmojiSearch && fieldAllowsAutocorrect &&
            !transliterating() && dev.omakey.core.emoji.ColonEmoji.opensAt(textEditor.textBeforeCursor(1))

    /** The word after the colon the emoji chips on screen were found for, or null. */
    private var colonEmojiWord: String? = null

    /** The bar for ":smil": emoji only, no word choices, nothing to correct. */
    private fun showColonEmoji(query: String) {
        activeCorrection = null
        suggestionCycleIndex = -1
        nextWordsJob?.cancel()
        colonEmojiWord = words.bufferedWord
        emojiSourceWord = null
        val tone = emojiSkinTone()
        val results = dev.omakey.core.emoji.EmojiSupport.drawable(emojiIndex?.search(query, COLON_EMOJI_LIMIT).orEmpty()).map(tone::apply)
        _uiState.update {
            it.copy(suggestions = emptyList(), nextWords = emptyList(), suggestionsAreCandidates = false, emojiSuggestions = results)
        }
        syncColonEmojiPage()
        // First use in this language: the table loads, then the bar fills.
        ensureEmojiIndex { refreshSuggestions() }
    }

    /** Back to the panel the search came from ([backToPanel]) or straight to the keys, typing into
     * the app again. Closes clipboard search too: the two share the search box. */
    fun closeEmojiSearch(backToPanel: Boolean = true) {
        if (searchField == null) return
        val panel = if (_uiState.value.clipboardSearch != null) CLIPBOARD_EXTENSION_ID else PREFERRED_EXTENSION_ID
        searchField = null
        clipSearchItems = emptyList()
        resetFieldState(realFieldInfo, restarting = true)
        _uiState.update {
            it.copy(emojiSearch = null, clipboardSearch = null, activeExtensionId = if (backToPanel) panel else null)
        }
    }

    /** The text clips clipboard search looks through, pinned first, as the panel listed them. */
    private var clipSearchItems: List<ClipSearchResult> = emptyList()

    /** The text clips the clipboard panel lists right now. Images are left out; there is no text
     * in them to match. */
    private var clipboardPanelItems: List<dev.omakey.extapi.ClipboardItem> = emptyList()

    /**
     * Opens clipboard search over the clipboard panel's own list: the same in-keyboard search box
     * emoji search types into (see [searchField]), with the matching clips shown under it.
     */
    fun openClipboardSearch() {
        if (searchField != null || clipboardPanelItems.isEmpty()) return
        clipSearchItems = clipboardPanelItems
            .sortedByDescending { it.pinned }
            .map { ClipSearchResult(it.id, it.content, it.pinned) }
        searchField = dev.omakey.core.input.BufferInputConnection(onChange = ::onSearchQueryChanged)
        resetFieldState(SEARCH_FIELD_INFO, restarting = false)
        _uiState.update { it.copy(clipboardSearch = ClipboardSearchUi(results = clipSearchItems)) }
    }

    /** A clip picked from the search results: pasted into the app's field, and the search closes
     * to the keys, as a tap in the panel closes nothing but leaves the user typing. */
    fun onClipboardSearchResult(text: String) {
        val field = searchField ?: return
        searchField = null
        try {
            textEditor.insertText(text)
        } finally {
            searchField = field
        }
        closeEmojiSearch(backToPanel = false)
    }

    /** A search result goes into the app's field; the search stays open for another, as the
     * panel does. Written to the app's field directly: undo history and the word tracker describe
     * the search box right now, and are rebuilt from the app's field when the search closes. */
    fun onEmojiSearchResult(emoji: String) {
        val field = searchField ?: return
        val toned = emojiSkinTone().apply(emoji)
        searchField = null
        try {
            textEditor.insertText(toned)
        } finally {
            searchField = field
        }
        recordEmojiUse(toned)
    }

    private fun onSearchQueryChanged(query: String) {
        if (_uiState.value.clipboardSearch != null) {
            val results = dev.omakey.core.clipboard.ClipSearch.filter(clipSearchItems, query) { it.text }
            _uiState.update { it.copy(clipboardSearch = ClipboardSearchUi(query, results)) }
            return
        }
        val tone = emojiSkinTone()
        val results = dev.omakey.core.emoji.EmojiSupport.drawable(emojiIndex?.search(query).orEmpty()).map(tone::apply)
        _uiState.update { if (it.emojiSearch == null) it else it.copy(emojiSearch = EmojiSearchUi(query, results)) }
    }

    /** Something other than text went into the field (an image from the clipboard panel): the
     * word being typed and any backspace run no longer describe what's before the cursor. */
    fun onContentInserted() {
        undoHistory.breakCoalescing()
        resetTypingState()
        refreshSuggestions()
    }

    // --- snippets ------------------------------------------------------------------------------
    // Whether the phone is locked (a reply typed from a lock-screen notification). The service
    // sets it each time the keyboard opens and when the phone is unlocked. Secrets hide while it
    // is true: the phone's lock is what protects them.
    private val deviceLocked = MutableStateFlow(false)

    fun setDeviceLocked(locked: Boolean) {
        deviceLocked.value = locked
    }

    /** The chips on the Snippets page: every snippet, in the user's order, minus secrets while
     * the phone is locked. Separate from [uiState] so a snippet edit doesn't touch typing state. */
    val snippetChips: StateFlow<List<dev.omakey.core.snippets.Snippet>> =
        (snippetRepository?.snippets ?: kotlinx.coroutines.flow.flowOf(emptyList()))
            .combine(deviceLocked) { all, locked -> dev.omakey.core.snippets.SnippetRules.visible(all, locked) }
            .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, emptyList())

    /**
     * Types snippet [s]. Through [extensionHost] like a clipboard-history tap: one batch, one undo
     * step, and never autocorrected, learned or kept as a suggestion. The lock is checked again
     * here, so a chip drawn before the phone locked still can't type a secret. A secret that
     * can't be opened types nothing and opens its edit form instead.
     */
    fun onSnippetTap(s: dev.omakey.core.snippets.Snippet) {
        val repository = snippetRepository ?: return
        if (s.secret && (deviceLocked.value || isDeviceLockedNow())) {
            deviceLocked.value = true
            return
        }
        scope.launch {
            val text = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { repository.textToType(s.id) }
            when {
                text == null -> openSnippetEditor(s.id)
                // A secret is typed exactly as saved; only plain snippets fill in placeholders. The
                // undo history is then cleared, so the password isn't held there (where undo/redo
                // could also bring it back) after it's typed.
                s.secret -> {
                    extensionHost.insertText(text)
                    undoHistory.clear()
                    _uiState.update { it.copy(canUndo = false, canRedo = false) }
                }
                else -> extensionHost.insertText(expandPlaceholders(text))
            }
        }
    }

    /** Opens the edit form for snippet [id], or the add form when null. */
    fun editSnippet(id: Long?) = openSnippetEditor(id)


    private var updateShownAtMs = 0L
    private var onUpdateGone: ((visibleMs: Long, tapped: Boolean) -> Unit)? = null

    /**
     * Shows the chip for [offer] (`StoreUpdateNotice`, `PackUpdateNotice` decide when) until a
     * letter is typed, another field opens or the keyboard closes. [onGone] is told how long it was
     * up and whether it was tapped. Not where it couldn't be seen, or in a sensitive field.
     */
    fun offerUpdate(offer: UpdateOffer, onGone: (visibleMs: Long, tapped: Boolean) -> Unit) {
        if (passwordField || fieldSensitive || deviceLocked.value || recentClip != null ||
            _uiState.value.topStripTab != TopStripTab.SUGGESTIONS
        ) return
        dismissUpdate()
        updateShownAtMs = uptimeMillis()
        onUpdateGone = onGone
        _uiState.update { it.copy(updateOffer = offer) }
    }

    fun dismissUpdate(tapped: Boolean = false) {
        val gone = onUpdateGone ?: return
        onUpdateGone = null
        _uiState.update { it.copy(updateOffer = null) }
        gone(uptimeMillis() - updateShownAtMs, tapped)
    }

    private var clipOfferExpiry: kotlinx.coroutines.Job? = null

    /**
     * Text was just copied and recorded in clipboard history (so it passed every capture rule):
     * offer it as a paste chip for what's left of [RecentClipOffer.WINDOW_MS]. Kept across fields —
     * copy in one app, paste in the next is the point — but never shown in a password field, and
     * gone once used, once a letter is typed, or once the window ends.
     */
    fun offerRecentClip(text: String, copiedAtMs: Long) {
        val remaining = dev.omakey.core.clipboard.RecentClipOffer.remainingMs(copiedAtMs, wallClockMillis())
        if (remaining <= 0 || text.isBlank()) return
        clipOfferExpiry?.cancel()
        recentClip = ClipOffer(text, dev.omakey.core.clipboard.RecentClipOffer.label(text))
        updateClipOffer()
        clipOfferExpiry = scope.launch {
            kotlinx.coroutines.delay(remaining)
            dismissClipOffer()
        }
    }

    /** The clip waiting to be offered, whether or not this field may show it right now. */
    private var recentClip: ClipOffer? = null

    private fun updateClipOffer() {
        val offer = recentClip?.takeIf { !passwordField && !fieldSensitive }
        if (offer != _uiState.value.clipOffer) _uiState.update { it.copy(clipOffer = offer) }
    }

    private fun dismissClipOffer() {
        if (recentClip == null && _uiState.value.clipOffer == null) return
        recentClip = null
        clipOfferExpiry?.cancel()
        clipOfferExpiry = null
        updateClipOffer()
    }

    /** The paste chip was tapped: paste it as the Paste tool would, as one undo step. */
    fun acceptClipOffer() {
        val offer = _uiState.value.clipOffer ?: return
        dismissClipOffer()
        maybeAutocorrectBufferedWord()
        flushWordBuffer()
        val replaced = textEditor.selectedText().orEmpty()
        textEditor.insertText(offer.text)
        pushUndo(TextEdit(removed = replaced, inserted = offer.text))
        resetTypingState()
        refreshSuggestionsAfterDeletion()
    }

    /** A suggestion was long-pressed: the strip asks whether to stop suggesting it. */
    fun onSuggestionLongPress(word: String) {
        if (word.isBlank() || ' ' in word.trim()) return
        _uiState.update { it.copy(suggestionToBlock = word) }
    }

    fun cancelBlockSuggestion() {
        if (_uiState.value.suggestionToBlock != null) _uiState.update { it.copy(suggestionToBlock = null) }
    }

    /**
     * Never suggest the long-pressed word again in this language. A word the keyboard learned from
     * the user is forgotten too, so it isn't trusted by autocorrect either. Undone from Settings →
     * Learned words.
     */
    fun confirmBlockSuggestion() {
        val word = _uiState.value.suggestionToBlock ?: return
        _uiState.update { it.copy(suggestionToBlock = null) }
        vocabulary.neverSuggest(word)
        showBanner("“$word” won't be suggested")
        refreshSuggestions()
    }

    /** The last finished word and the one before it, if the user typed them and they were left that
     * way: null for one autocorrect changed, picked from the choices, or put back after a
     * correction. Those are settled, and never questioned by [offerWordFix]. */
    private var lastLeftAsTyped: String? = null
    private var previousLeftAsTyped: String? = null

    /** The word a choice or a correction put in the buffer, until it is finished. */
    private var pickedWord: String? = null
    private var wordFixJob: kotlinx.coroutines.Job? = null

    /**
     * A word was just finished: with it known, was the one before it a typo? "food" is a word, but
     * "a food idea" is likely "a good idea" ([AutocorrectIndex.recheck]). Offered as a chip in the bar until
     * the next key, never applied by itself.
     */
    private fun offerWordFix() {
        if (offerHyphen()) return
        val typed = previousLeftAsTyped ?: return
        val next = words.lastCommittedCased ?: return
        if (!fieldAllowsAutocorrect || !profile.autoApplyCorrections || selectionActive || transliterating()) return
        val found = dev.omakey.core.input.PreviousWord.find(
            textEditor.textBeforeCursor(dev.omakey.core.input.PreviousWord.READ_LENGTH), next, profile::isWordChar,
        ) ?: return
        if (found.word != typed) return
        wordFixJob = scope.launch {
            val fix = withContext(backgroundDispatcher) {
                autocorrectIndex.recheck(typed, autocorrectIndex.contextOf(found.before, found.beforeThat), next)
            } ?: return@launch
            if (blockedWords().isBlocked(locale().id, fix)) return@launch
            val cased = WordCasing.forTyped(typed, fix, profile, predictionEngine::spellingOf)
            if (cased != typed) _uiState.update { it.copy(wordFix = WordFix(typed, cased, found.through)) }
        }
    }

    /** "когда нибудь" was typed for "когда-нибудь": offers the two joined, in the same chip. */
    private fun offerHyphen(): Boolean {
        if (!autocorrectIndex.hasHyphenatedWords || !fieldAllowsAutocorrect || selectionActive || transliterating()) return false
        val second = lastLeftAsTyped ?: return false
        val first = previousLeftAsTyped ?: return false
        val through = "$first $second${words.boundarySeparator}"
        val text = textEditor.textBeforeCursor(through.length + 1)
        // Whole words only: not the end of "кое-кто то".
        if (!text.endsWith(through) || (text.length > through.length && !text.first().isWhitespace())) return false
        val joined = autocorrectIndex.hyphenatedFrom(first, second) ?: return false
        if (blockedWords().isBlocked(locale().id, joined)) return false
        val typed = "$first $second"
        val cased = WordCasing.forTyped(first, joined, profile, predictionEngine::spellingOf)
        _uiState.update { it.copy(wordFix = WordFix(typed, cased, through)) }
        return true
    }

    private fun clearWordFix() {
        wordFixJob?.cancel()
        wordFixJob = null
        if (_uiState.value.wordFix != null) _uiState.update { it.copy(wordFix = null) }
    }

    /** The offered fix was tapped: only that word changes, as one undo step. */
    fun acceptWordFix() {
        val offer = _uiState.value.wordFix ?: return
        clearWordFix()
        val fixed = offer.fix + offer.through.removePrefix(offer.typed)
        if (!textEditor.replaceBefore(offer.through, fixed)) return
        undoHistory.breakCoalescing()
        pushUndo(TextEdit(removed = offer.through, inserted = fixed))
        previousLeftAsTyped = null
        if (' ' in offer.typed) {
            // Two words became one: it is the last word now, with what came before them as context.
            discardPendingLearn()
            lastLeftAsTyped = null
            rereadContext()
            refreshSuggestions(checkContextualCorrection = true)
            return
        }
        words.retargetPreviousToLast(offer.fix)
        // Finishing the next word counted it as used; it was a typo, so that is taken back. A word
        // the user really uses or saved is trusted, and so was never offered a fix.
        scope.launch { predictionEngine.deleteWord(offer.typed) }
        refreshSuggestions(checkContextualCorrection = true)
    }

    /** Offers the snippet whose short code was just typed (see SnippetCodes), or clears the offer. */
    private fun updateSnippetOffer() {
        val snippets = allSnippets.value
        // No offer in a password field, over a selection (accepting would replace it), mid
        // composition (romanized Nepali's composing word isn't text yet), or when no snippet has a
        // code at all, which also spares a read of the field on every keystroke.
        val offer = if (snippetRepository == null || passwordField || selectionActive ||
            (transliterating() && translit.isComposing) || snippets.none { it.shortcut != null }
        ) {
            null
        } else {
            val before = textEditor.textBeforeCursor(dev.omakey.core.snippets.SnippetCodes.MAX_LENGTH + 1)
            dev.omakey.core.snippets.SnippetCodes.match(before, snippets)?.let {
                SnippetOffer(it.id, dev.omakey.core.snippets.SnippetRules.chipLabel(it), dev.omakey.core.snippets.SnippetCodes.tokenBeforeCursor(before))
            }
        }
        if (offer != _uiState.value.snippetOffer) _uiState.update { it.copy(snippetOffer = offer) }
    }

    /**
     * The offer was tapped: the code before the cursor becomes the snippet's text, placeholders
     * filled in, as one undo step that is never learned or autocorrected.
     */
    fun acceptSnippetOffer() {
        val offer = _uiState.value.snippetOffer ?: return
        val repository = snippetRepository ?: return
        scope.launch {
            val stored = withContext(Dispatchers.IO) { repository.textToType(offer.id) } ?: return@launch
            // The read took a moment: if the user typed on, moved, or the snippet changed (made
            // secret, code edited), the offer no longer describes what is before the cursor.
            if (_uiState.value.snippetOffer != offer ||
                !dev.omakey.core.snippets.SnippetCodes.stillOffered(offer.id, offer.code, allSnippets.value)
            ) return@launch
            val text = expandPlaceholders(stored)
            // Replaces the code only if the code is still exactly what sits before the cursor.
            settleLiveWord()
            if (!textEditor.replaceBefore(offer.code, text)) return@launch
            pushUndo(TextEdit(removed = offer.code, inserted = text))
            resetTypingState()
            _uiState.update { it.copy(snippetOffer = null) }
            refreshSuggestions()
        }
    }

    /**
     * Space after a short code whose snippet has "Expand on space" (research 3.9): the code
     * becomes the snippet's text and the space, as one undo step (undo brings the code back).
     * Synchronous: a code only ever belongs to a plain snippet, whose text is already in the
     * list, so the space is never left waiting on a database read.
     */
    private fun expandSnippetOnSpace(): Boolean {
        val offer = _uiState.value.snippetOffer ?: return false
        val snippet = allSnippets.value.firstOrNull { it.id == offer.id } ?: return false
        val stored = snippet.text
        if (!snippet.expandOnSpace || snippet.secret || stored == null ||
            !dev.omakey.core.snippets.SnippetCodes.stillOffered(offer.id, offer.code, allSnippets.value)
        ) return false
        val text = expandPlaceholders(stored) + " "
        settleLiveWord()
        if (!textEditor.replaceBefore(offer.code, text)) return false
        pushUndo(TextEdit(removed = offer.code, inserted = text))
        resetTypingState()
        _uiState.update { it.copy(snippetOffer = null) }
        refreshSuggestions()
        maybeAutoCapitalize()
        return true
    }

    /** {date}, {time} and {clipboard} filled in now (see SnippetPlaceholders). Plain snippets only. */
    private fun expandPlaceholders(text: String): String =
        dev.omakey.core.snippets.SnippetPlaceholders.expand(
            text, java.util.Date(), java.util.Locale.getDefault(), java.util.TimeZone.getDefault(),
        ) { clipboardText()?.toString() }

    /** [info] is the newly-focused field's [EditorInfo] (null if unavailable) — resolves what the
     * Enter key should do in this field. A field that opts out of an enter action
     * ([EditorInfo.IME_FLAG_NO_ENTER_ACTION]) or simply doesn't declare one always gets a plain
     * newline; anything else (Go/Search/Send/Next/Done/Previous, e.g. a URL bar's "Go") is passed
     * straight through to [TextEditor.sendEditorAction] instead. */
    /**
     * [restarting] is the framework's "same field as before": an app that replaces its own text
     * (formatting "5823" as "5 823", a masked SMS-code box) restarts input without the user going
     * anywhere. The page they are typing on stays — resetting it here is what used to throw them
     * off the symbols page after every fourth digit (real bug report). Everything else still
     * resets, since the text under the word tracker and undo history was just rewritten.
     *
     * [restarting] alone isn't trusted: moving between fields of one app can arrive with it set
     * too (see the service's onStartInputView), and a different field must start fresh. So the
     * field also has to match the last one by package, id and input type.
     */
    fun resetForNewField(info: EditorInfo? = null, restarting: Boolean = false) {
        // A real field took focus (or the keyboard reopened): any emoji search belonged to the
        // moment before, and typing goes to this field again.
        searchField = null
        clipSearchItems = emptyList()
        realFieldInfo = info
        _uiState.update { it.copy(emojiSearch = null, clipboardSearch = null) }
        resetFieldState(info, restarting)
    }

    private fun resetFieldState(info: EditorInfo?, restarting: Boolean) {
        // A lookup still running for the last field's word would land here: it would set a word in
        // focus that isn't in this field and replay waiting swipes against this field's text.
        // First, so anything the reset below starts is for this field.
        refreshJob?.cancel()
        nextWordsJob?.cancel()
        finishedWordLookup = null
        swipesWaitingForWord = 0
        // Engaged before anything else, so no word from this field can be learned even if the very
        // first keystroke arrives immediately. This is the case that actually matters: a user
        // typing a password or a recovery phrase will never think to reach for a toggle, and words
        // captured from one would sit in the dictionary indefinitely.
        // An app the user set to always be incognito counts as a sensitive field (research 3.4).
        val rule = appRule(info?.packageName)
        fieldPackage = info?.packageName
        // Asked once per field, not per redraw: it's a call to the system. Before the layout is
        // chosen below, which places the microphone by it.
        voiceAvailable = voiceInputAvailable()
        if (_uiState.value.voiceAvailable != voiceAvailable) _uiState.update { it.copy(voiceAvailable = voiceAvailable) }
        fieldSensitive = isSensitiveField(info, ownPackage) || rule?.incognito == true
        passwordField = dev.omakey.core.input.isPasswordField(info)
        incognitoPreferences.onFieldChanged(fieldSensitive)
        info?.packageName?.takeIf { it != ownPackage }?.let(onAppSeen)
        // Before the layout is chosen below, so a field that asks for a language opens in it, and
        // an app returns to the language last chosen in it.
        localeController.onAppStarted(info?.packageName?.takeIf { it != ownPackage })
        localeController.onFieldStarted(hintLanguagesOf(info))
        val enterAction = when {
            info == null -> EditorInfo.IME_ACTION_NONE
            (info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0 -> EditorInfo.IME_ACTION_NONE
            else -> info.imeOptions and EditorInfo.IME_MASK_ACTION
        }
        fieldCapsMode = AutoCapitalization.fieldMode(info?.inputType ?: android.text.InputType.TYPE_NULL)
        fieldAllowsAutocorrect = AutocorrectPolicy.fieldAllows(info?.inputType ?: android.text.InputType.TYPE_NULL) &&
            rule?.autocorrectOff != true
        // Not just an empty field: one opened with the cursor after "Hello. " or on a fresh line is
        // at a sentence start too.
        val capitalizeFieldStart = autocorrectPreferences.settings.value.autoCapitalizeEnabled &&
            AutoCapitalization.shouldCapitalize(textEditor.textBeforeCursor(AUTO_CAP_CONTEXT_CHARS), profile, fieldCapsMode)
        shiftFromAutoCapitalize = capitalizeFieldStart
        fieldNumberPad = NumberPads.kindFor(info?.inputType ?: android.text.InputType.TYPE_NULL, layoutPreferences.settings.value)
        // A pad is rebuilt rather than kept, so a field that changed class on restart gets the
        // right one; there is no page to lose on a pad.
        val field = info?.let { Triple(it.packageName, it.fieldId, it.inputType) }
        val sameField = restarting && field != null && field == lastField
        lastField = field
        // Except when the restart emptied the box: that is the app sending (Telegram and others
        // restart rather than report the cursor), and the next message starts on the letters.
        val sentByApp = sameField && info != null && fieldEmptiedByApp(info.initialSelStart, info.initialSelEnd)
        val keepLayout = sameField && !sentByApp && fieldNumberPad == null && _uiState.value.layout.id !in NumberPads.IDS
        _uiState.update {
            it.copy(
                layout = if (keepLayout) it.layout else fieldLayout(locale()),
                baseRowCount = locale().letterLayout.rows.size,
                shiftOn = capitalizeFieldStart,
                capsLockOn = false,
                suggestions = emptyList(),
                suggestionsAreCandidates = false,
                nextWords = emptyList(),
                emojiSuggestions = emptyList(),
                firstSuggestionKind = SuggestionKind.PLAIN,
                activeExtensionId = null,
                // Deliberately NOT reset to SUGGESTIONS here — the whole point of persisting it
                // (TopStripTabPreferences) is that it survives ordinary field-to-field navigation,
                // not just app relaunches. Whatever's already in uiState.topStripTab stays.
                enterAction = enterAction,
                canUndo = false,
                canRedo = false,
                quickAccessOpen = false,
                languagePickerOpen = false,
                resizing = false,
            )
        }
        words.clear()
        resumableWord = null
        pendingSelectionReplacement = null
        selectionActive = false
        _uiState.update { it.copy(textSelected = false) }
        showToolsWhileSelecting(false, immediately = true)
        // An app restarting input in the same field isn't a reason to take it away.
        if (!restarting || passwordField || fieldSensitive) dismissUpdate()
        // A new field may be a password field, where the clip chip never shows.
        updateClipOffer()
        // The word being composed belonged to the field being left; it is gone with it.
        translit.clear()
        if (!keepLayout) symbolTypedInSymbolsMode = false
        suggestionCycleIndex = -1
        lastAutocorrect = null
        revertedWord = null
        activeCorrection = null
        wordMemory.clear()
        // What the last word boundary left pending belongs to the field being left too. Kept, a
        // space typed first here did nothing (a "picked word's" space), a mark typed first here
        // could take back a space that isn't the boundary's, and a quick space here could turn
        // into a double-space period.
        spaces.reset()
        keepingRevertedWord = false
        // A new field is a new editing context — undo history from whatever was focused before
        // isn't meaningful here, same lifecycle as every other per-field piece of state above.
        undoHistory.clear()
        clearWordFix()
        lastLeftAsTyped = null
        previousLeftAsTyped = null
        pickedWord = null
        // A word staged in the field being left never gets its confirming next word, and carrying
        // it into an unrelated field would learn it on the strength of typing that has nothing to
        // do with it.
        discardPendingLearn()
        retypeWatch.reset()
    }

    // --- placement (floating / one-handed / resize) ----------------------------------------------

    /** Opens or closes the quick-access panel. Closes any extension panel on the way in — both use
     * the key-grid slot, so they cannot both be showing. */
    fun toggleQuickAccess() {
        _uiState.update {
            val opening = !it.quickAccessOpen
            it.copy(
                quickAccessOpen = opening,
                activeExtensionId = if (opening) null else it.activeExtensionId,
                resizing = if (opening) false else it.resizing,
            )
        }
    }

    fun closeQuickAccess() = _uiState.update { it.copy(quickAccessOpen = false) }

    /** Set by the service: hides the keyboard (two thumbs down on the letters, when allowed). */
    var hideKeyboard: () -> Unit = {}

    /** Set by the service: whether the phone has a voice typing keyboard to hand over to. */
    var voiceInputAvailable: () -> Boolean = { false }

    /** [voiceInputAvailable], as of the field's start. */
    private var voiceAvailable = false

    /** Set by the service: switches to that voice keyboard, which returns here when done. */
    var startVoiceInput: () -> Unit = {}

    /** Set by the service: opens omakey's Settings (two thumbs up, when that is the choice). */
    var openSettings: () -> Unit = {}

    /** Whether two thumbs on the top row's corners start a swipe down right now: off the letters
     * it brings them back, so always; on the letters only to hide, which is opt-in. */
    fun twoThumbDownAvailable(): Boolean {
        val state = _uiState.value
        if (dev.omakey.core.gesture.TwoThumbSwipe.Action.of(state.gestureSettings.twoThumbAction) == dev.omakey.core.gesture.TwoThumbSwipe.Action.OFF) return false
        return !onLetters() || state.gestureSettings.twoThumbDownHides ||
            dev.omakey.core.gesture.TwoThumbSwipe.Action.of(state.gestureSettings.twoThumbAction) == dev.omakey.core.gesture.TwoThumbSwipe.Action.UNDO_REDO
    }

    private fun onLetters(): Boolean = _uiState.value.layout.id in setOfNotNull(locale().letterLayout.id, locale().letterLayout.shiftLayoutId)

    /**
     * Two thumbs swiped together ([dev.omakey.core.gesture.TwoThumbSwipe]). [up]: open the chosen
     * action from the keys. Down: one step back to the letters (close a panel, leave the symbols),
     * or from the letters hide the keyboard when that is on. Returns whether anything happened.
     */
    fun onTwoThumbSwipe(up: Boolean): Boolean {
        val state = _uiState.value
        val action = dev.omakey.core.gesture.TwoThumbSwipe.Action.of(state.gestureSettings.twoThumbAction)
        if (action == dev.omakey.core.gesture.TwoThumbSwipe.Action.OFF) return false
        if (up) {
            when (action) {
                dev.omakey.core.gesture.TwoThumbSwipe.Action.QUICK_SETTINGS -> if (!state.quickAccessOpen) toggleQuickAccess()
                dev.omakey.core.gesture.TwoThumbSwipe.Action.EMOJI -> selectExtension(PREFERRED_EXTENSION_ID)
                dev.omakey.core.gesture.TwoThumbSwipe.Action.CLIPBOARD -> selectExtension(CLIPBOARD_EXTENSION_ID)
                dev.omakey.core.gesture.TwoThumbSwipe.Action.SYMBOLS -> if (state.layout.id !in SYMBOLS_LAYOUT_IDS) onKeyTap(SpecialKeyCode.SYMBOLS)
                dev.omakey.core.gesture.TwoThumbSwipe.Action.VOICE -> {
                    if (!voiceInputAvailable()) { showBanner("No voice typing on this phone", 1200); return false }
                    resetTypingState()
                    startVoiceInput()
                }
                dev.omakey.core.gesture.TwoThumbSwipe.Action.SETTINGS -> openSettings()
                dev.omakey.core.gesture.TwoThumbSwipe.Action.UNDO_REDO -> {
                    if (!undoHistory.canUndo && words.bufferLength == 0 && !translit.isComposing) return false
                    undo()
                }
                dev.omakey.core.gesture.TwoThumbSwipe.Action.OFF -> return false
            }
            return true
        }
        when {
            state.languagePickerOpen -> closeLanguagePicker()
            state.quickAccessOpen -> closeQuickAccess()
            state.emojiSearch != null || state.clipboardSearch != null -> closeEmojiSearch(backToPanel = false)
            state.activeExtensionId != null -> _uiState.update { it.copy(activeExtensionId = null) }
            !onLetters() -> onKeyTap(SpecialKeyCode.LETTERS)
            // On the letters, Undo and redo takes the swipe down for redo, over hiding.
            action == dev.omakey.core.gesture.TwoThumbSwipe.Action.UNDO_REDO -> {
                if (!undoHistory.canRedo) return false
                redo()
            }
            state.gestureSettings.twoThumbDownHides -> hideKeyboard()
            else -> return false
        }
        return true
    }

    /** For the Quick access Autocorrect tile. */
    val autocorrectOn: StateFlow<Boolean> by lazy {
        autocorrectPreferences.settings.map { it.autocorrectEnabled }
            .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, autocorrectPreferences.settings.value.autocorrectEnabled)
    }

    fun toggleAutocorrect() =
        autocorrectPreferences.setAutocorrectEnabled(!autocorrectPreferences.settings.value.autocorrectEnabled)

    /** For the Quick access Number row tile. */
    val numberRowOn: StateFlow<Boolean> by lazy {
        layoutPreferences.settings.map { it.numberRow }
            .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, layoutPreferences.settings.value.numberRow)
    }

    fun toggleNumberRow() = layoutPreferences.setNumberRow(!layoutPreferences.settings.value.numberRow)

    /** For the Quick access Word choices tile: the "Word choices above letters" setting. */
    fun toggleCandidatesOnKeys() =
        predictionPreferences.setCandidatesOnKeys(!predictionPreferences.settings.value.candidatesOnKeys)

    /** For the Quick access Voice typing tile. */
    fun startVoiceTyping() {
        resetTypingState()
        startVoiceInput()
    }

    /**
     * Switches placement, closing the panel so the result is immediately visible — the whole point
     * of these tiles is the change they make to the keyboard behind the panel.
     *
     * Toggling: tapping the tile for the mode you are already in returns to [KeyboardPlacement.DOCKED],
     * so every tile is its own off switch and there is no separate "back to normal" control.
     */
    fun setPlacement(placement: KeyboardPlacement) {
        layoutPreferences.setPlacement(layoutPreferences.settings.value.placement.toggledWith(placement))
        _uiState.update { it.copy(quickAccessOpen = false) }
    }

    /** One-handed from a single tile: picks the right-hand side first (the majority hand), and a
     * second tap flips sides rather than switching it off — matching the gutter's own switch-side
     * button, so the tile and the gutter don't disagree. */
    fun toggleOneHanded() {
        layoutPreferences.setPlacement(layoutPreferences.settings.value.placement.nextOneHanded())
        _uiState.update { it.copy(quickAccessOpen = false) }
    }

    fun switchOneHandedSide() {
        layoutPreferences.setPlacement(layoutPreferences.settings.value.placement.flippedOneHandedSide())
    }

    /** Persists the result of a resize/move drag. Called once on drag end, never per frame — the
     * live value lives in the UI until then (see `PlacementState`). Routed through the view model
     * so the UI layer never has to build its own [LayoutPreferences], which would register a second
     * SharedPreferences listener per composition. */
    fun commitPlacementBounds(widthDp: Int, heightDp: Int, xDp: Int, yDp: Int, bottomOffsetDp: Int) {
        when (layoutPreferences.settings.value.placement) {
            KeyboardPlacement.FLOATING -> layoutPreferences.setFloatingBounds(widthDp, heightDp, xDp, yDp)
            KeyboardPlacement.ONE_HANDED_LEFT, KeyboardPlacement.ONE_HANDED_RIGHT -> {
                layoutPreferences.setOneHandedWidthDp(widthDp)
                layoutPreferences.setKeyboardHeightDp(heightDp)
                layoutPreferences.setBottomOffsetDp(bottomOffsetDp)
            }
            // Docked and one-handed keyboards can be raised off the bottom edge as well as
            // resized — the quick-access overlay does both now, matching Settings. Floating has no
            // bottom offset: its position is already free.
            KeyboardPlacement.DOCKED -> {
                layoutPreferences.setKeyboardHeightDp(heightDp)
                layoutPreferences.setBottomOffsetDp(bottomOffsetDp)
            }
        }
    }

    fun setResizing(resizing: Boolean) =
        _uiState.update { it.copy(resizing = resizing, quickAccessOpen = false) }

    /** The Theme tile: Plain → Wallpaper → the theme last picked — see [nextTheme]. */
    fun cycleTheme() {
        // Plain and, where the phone has wallpaper colours (Android 12+), Wallpaper.
        val plainAndWallpaper = themePresetChoices(android.os.Build.VERSION.SDK_INT, themeRepository.currentTheme.value.id)
        val next = nextTheme(themeRepository.currentTheme.value.id, plainAndWallpaper, themeRepository.pickedTheme.value)
        themeRepository.setTheme(next)
        showBanner(dev.omakey.core.theme.themeDisplayName(next))
    }

    /** The Light / dark tile: Phone → Light → Dark. Themes you made yourself have one look. */
    fun cycleThemeMode() {
        if (themeRepository.currentTheme.value.id.startsWith(dev.omakey.core.theme.CustomThemePreferences.ID_PREFIX)) {
            showBanner("This theme has one look", durationMs = 1200)
            return
        }
        val next = themeRepository.themeMode.value.next()
        themeRepository.setThemeMode(next)
        showBanner(themeModeLabel(next))
    }

    fun selectTopStripTab(tab: TopStripTab) {
        // The user picked a tab: it stays when the selection or the colon search ends.
        tabBeforeSelection = null
        tabBeforeColonEmoji = null
        // During a colon search, the rest of that search too: the next letter doesn't turn it.
        pageChosenDuringColonEmoji = colonEmojiWord != null
        _uiState.update { it.copy(topStripTab = tab) }
        topStripTabPreferences.setTab(tab)
    }

    fun onSelectAll() = textEditor.selectAll()

    /** The cursor or selection from before the trackpad's Select all, for [undoSelectAll]. */
    private var beforeSelectAll: Pair<Int, Int>? = null

    /** The trackpad's Select all pill reached: select all, remembering where the cursor was. */
    fun selectAllKeepingPlace() {
        maybeAutocorrectBufferedWord()
        flushWordBuffer()
        beforeSelectAll = selectionStartPos to selectionEndPos
        textEditor.selectAll()
    }

    /** The finger left the pill: the cursor or selection goes back to where it was. */
    fun undoSelectAll() {
        val (start, end) = beforeSelectAll ?: return
        beforeSelectAll = null
        textEditor.setSelection(start, end)
    }

    fun onCopy() {
        textEditor.selectedText()?.let(onClipboardCopy)
        textEditor.copySelection()
    }

    fun onCut() {
        lastDeletionAtMs = uptimeMillis()
        val cut = textEditor.selectedText()
        cut?.let(onClipboardCopy)
        textEditor.cutSelection()
        // One step for the whole selection, however large — a cut is a single gesture, so it is a
        // single undo, the same as UID_CUT is on Windows.
        if (!cut.isNullOrEmpty()) pushUndo(TextEdit(removed = cut))
    }

    /**
     * Pastes, as **one** undo step covering the whole clip.
     *
     * Prefers committing the clip text directly over delegating to the host app's paste, for the
     * sole reason that it is the only way to know what was inserted: `performContextMenuAction`
     * hands the whole operation to the host, which reads the clipboard itself and reports nothing
     * back. That left paste entirely absent from the undo history, so undoing right after a paste
     * popped an unrelated typed step and deleted that many characters off the end of the pasted
     * text — the reported symptom of a four-word paste undoing a word at a time.
     *
     * Reading the clipboard here does **not** fire Android 12+'s "pasted from your clipboard"
     * toast: `ClipboardService.showAccessNotificationLocked` exempts the current IME, which omakey
     * is by definition at the moment the user taps its own Paste button. (That exemption is why
     * this is safe *here* specifically, and not a general licence to read the clipboard — see
     * `OmakeyInputMethodService.captureCurrentClipboardIfNew`, which runs from a background
     * listener where omakey may not be the focused IME.)
     *
     * Falls back to the host-app paste when the clip has no text to offer — an image, an empty
     * clip, a `ClipboardManager` that returns null. That path still pastes correctly; it just
     * cannot be undone, which is strictly what happened before for every paste.
     */
    fun onPaste() {
        val clip = clipboardText()?.toString()
        if (clip.isNullOrEmpty()) {
            textEditor.pasteFromClipboard()
            return
        }
        // commitText replaces the selection, so a paste over selected text is one replacement —
        // and has to be recorded as one, or undo would put the clip back without the text it
        // displaced.
        val replaced = textEditor.selectedText().orEmpty()
        settleLiveWord()
        textEditor.insertText(clip)
        pushUndo(TextEdit(removed = replaced, inserted = clip))
        // The pasted text is not typed text: none of the word-in-progress bookkeeping describes it.
        resetTypingState()
        refreshSuggestionsAfterDeletion()
    }

    /**
     * A tap on [code], [dx] and [dy] key widths and heights from the key's middle. A letter near the
     * edge of its key is weaker evidence for it, which autocorrect weighs: about 4 more typos in a
     * hundred fixed on simulated taps, with thumbs that lean to one side too (2026-12-30). Kept only
     * with the word being typed.
     */
    fun onKeyTap(code: Int, dx: Float, dy: Float) {
        tapBeingTyped = dx to dy
        try {
            onKeyTap(code)
        } finally {
            tapBeingTyped = null
        }
    }

    /** The tap [onKeyTap] is handling, for the letter it types. */
    private var tapBeingTyped: Pair<Float, Float>? = null

    fun onKeyTap(code: Int) {
        // Typing on means the question about a suggestion is no longer being answered.
        cancelBlockSuggestion()
        when (code) {
            SpecialKeyCode.SHIFT -> if (!cycleSelectionCase()) toggleShift()
            SpecialKeyCode.BACKSPACE -> onDeleteCharacter()
            SpecialKeyCode.SPACE -> onSpace()
            // In the emoji search box, Enter (drawn as Done) returns to the panel: there is
            // nothing to submit, and a newline in a search box would only be a stray space.
            SpecialKeyCode.ENTER -> if (searchField != null) closeEmojiSearch() else onEnter()
            SpecialKeyCode.VOICE -> {
                // Whatever is half-typed is finished as it stands, so the voice keyboard's text
                // lands after it rather than inside a word this keyboard still tracks.
                resetTypingState()
                startVoiceInput()
            }
            SpecialKeyCode.SYMBOLS -> {
                // Entering symbols mode fresh (from letters) starts a new "haven't typed a
                // symbol yet this visit" session for symbolTypedInSymbolsMode; toggling between
                // the two symbols pages is still the same visit, so the flag survives that.
                if (_uiState.value.layout.id !in SYMBOLS_LAYOUT_IDS) symbolTypedInSymbolsMode = false
                switchLayout(
                    when (_uiState.value.layout.id) {
                        Layouts.Symbols1.id -> Layouts.Symbols2
                        Layouts.Symbols2.id -> Layouts.Symbols1
                        else -> Layouts.Symbols1
                    },
                )
            }
            SpecialKeyCode.LETTERS -> {
                symbolTypedInSymbolsMode = false
                switchLayout(locale().letterLayout)
            }
            SpecialKeyCode.EXTENSIONS -> if (searchField != null) closeEmojiSearch() else toggleExtensionPanel()
            SpecialKeyCode.LANGUAGE -> nextLanguage()
            else -> onCharacter(code)
        }
    }

    fun onSwipeLeft() = onDeleteWord()
    fun onSwipeRight() = onSpace()

    /** Sentence-ending/quoting punctuation, in the fixed cycle order swipe up/down rotates
     * through once one of these sits immediately left of the cursor — e.g. double-tap-space
     * commits ". ", cursor ends up right after it, and a swipe down/up should turn that "."
     * into "," / "!" / etc. rather than cycling word suggestions (which is what swipe up/down
     * normally does — see [onSwipeUp]/[onSwipeDown]). */
    private val punctuationCycle: List<Char> get() = profile.punctuationCycle

    /** Only fires when the cursor isn't inside a word-in-progress (the [WordTracker] buffer is empty —
     * a live word is what "cursor is inside the word" means here, since a mid-word cursor from
     * navigation is otherwise indistinguishable from "just finished typing") and one of
     * [punctuationCycle]'s characters sits immediately left of the cursor, *or* exactly one space
     * left of it (e.g. double-tap-space-for-period commits ". " and moves the cursor past the
     * space — the period itself, not the space, is what should cycle; real bug report, fixed:
     * this used to require the cursor to be touching the punctuation directly, missing the single-
     * trailing-space case that's actually the common one). Replaces just the punctuation character
     * with the next/previous entry (wrapping), leaving any trailing space untouched, and returns
     * true; returns false (no-op) otherwise so the caller falls through to its normal suggestion-
     * cycling behavior. */
    private fun tryCyclePunctuation(forward: Boolean): Boolean {
        if (words.isBufferNotEmpty) return false
        val before = textEditor.textBeforeCursor(2)
        val last = before.lastOrNull() ?: return false
        val trailingSpace = last == ' ' && before.length >= 2
        val char = if (trailingSpace) before[before.length - 2] else last
        val index = punctuationCycle.indexOf(char)
        if (index == -1) return false
        val next = punctuationCycle[(index + if (forward) 1 else -1).mod(punctuationCycle.size)]
        if (trailingSpace) {
            if (!textEditor.replaceBefore("$char ", "$next ")) return false
            pushUndo(TextEdit(removed = "$char ", inserted = "$next "))
            // "." → "," must take back the capital the "." turned on, and "," → "?" add one.
            reevaluateAutoCapitalize()
        } else {
            if (!textEditor.replaceBefore("$char", "$next")) return false
            pushUndo(TextEdit(removed = "$char", inserted = "$next"))
        }
        return true
    }

    /** Long-press-and-drag on the spacebar (see `KeyGrid`'s gesture loop in `KeyboardRoot.kt`) —
     * synthesizes a DPAD key event rather than tracking an absolute cursor position, which works
     * uniformly across every host app's InputConnection without needing to know the field's total
     * text length (something [TextEditor] deliberately doesn't expose — see its own doc comment,
     * only a windowed 128-char cursor context). Whatever is currently buffered as "still being
     * typed" is flushed first — cursor movement always means the word at the old position is
     * done, the same as any other word-boundary action (space, punctuation, Enter). Doesn't touch
     * suggestions itself — the DPAD event moves the host app's real cursor, which fires
     * `onUpdateSelection` -> [onCursorMoved] the same as a tap would, and that's what refreshes
     * the strip. */
    fun moveCursor(forward: Boolean, select: Boolean = false) =
        stepCursor(if (forward) android.view.KeyEvent.KEYCODE_DPAD_RIGHT else android.view.KeyEvent.KEYCODE_DPAD_LEFT, select)

    /** The trackpad slid up or down: a line, as the arrow key moves it. Sent only where a line break
     * lies that way (TextEditor.stepCaret). [select] extends the selection instead of moving the cursor (the trackpad's select mode). */
    fun moveCursorLine(down: Boolean, select: Boolean = false) =
        stepCursor(if (down) android.view.KeyEvent.KEYCODE_DPAD_DOWN else android.view.KeyEvent.KEYCODE_DPAD_UP, select)

    /** In the trackpad's select mode, how far the selection's moving end has gone past where it
     * started (forward positive); a line counts as [LINE_WEIGHT] characters. Its sign says which
     * end of the selection moves. Reset by any plain move. */
    private var selectHeadOffset = 0

    private fun stepCursor(keyCode: Int, select: Boolean) {
        maybeAutocorrectBufferedWord()
        flushWordBuffer()
        if (!select || !textEditor.hasSelection()) selectHeadOffset = 0
        // Only sends the arrow when the field will use it: an unused one moves focus out of the
        // field, scrolls the page or selects the page's text (TextEditor.stepCaret).
        val sent = textEditor.stepCaret(keyCode, select, headAfterAnchor = selectHeadOffset > 0)
        if (sent && select) {
            selectHeadOffset += when (keyCode) {
                android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> 1
                android.view.KeyEvent.KEYCODE_DPAD_LEFT -> -1
                android.view.KeyEvent.KEYCODE_DPAD_DOWN -> LINE_WEIGHT
                else -> -LINE_WEIGHT
            }
        }
        suggestionCycleIndex = -1
        undoHistory.breakCoalescing()
    }

    /** Swipe up: see [SwipeUpAction] for the rule — restore the typed word if a candidate is
     * showing, save it if the typed word already is. Walks back through the frozen suggestions
     * snapshot (no re-query, so the candidate set stays stable while cycling). */
    fun onSwipeUp() {
        if (translit.isComposing) {
            translit.select(translit.selected - 1)
            showTranslitStrip()
            return
        }
        if (tryCyclePunctuation(forward = false)) return
        // Nothing in focus after a mark: a word that was changed goes back, rather than be saved or
        // removed as if it had been typed.
        if (activeCorrection == null && suggestionCycleIndex < 0 && words.isBufferEmpty && !selectionActive) focusRememberedWord()
        val suggestions = _uiState.value.suggestions
        // A guess swiped in after a space is the live buffer, word for word.
        val showingGuess = activeCorrection == null && suggestionCycleIndex >= 0 &&
            suggestions.getOrNull(suggestionCycleIndex) == words.bufferedWord
        when (SwipeUpAction.decide(suggestionCycleIndex, hasWordInFocus = activeCorrection != null, showingGuess = showingGuess)) {
            SwipeUpAction.STEP_BACK ->
                if (suggestionCycleIndex - 1 < suggestions.size) applySuggestion(suggestionCycleIndex - 1) else restoreTypedWord()
            SwipeUpAction.RESTORE_TYPED -> restoreTypedWord()
            SwipeUpAction.SAVE -> saveOrUnsaveWordInFocus()
            SwipeUpAction.REMOVE_GUESS -> removeSwipedGuess()
        }
    }

    /** Cycles right through the frozen suggestions snapshot; clamps at the last candidate. Unless
     * [tryCyclePunctuation] claims this swipe first (cursor sitting right after one of
     * [punctuationCycle]'s characters) — that's the *only* way a swipe down turns into a comma
     * now. A previous "double space + swipe down for comma" feature used to trigger a comma from
     * *any* space within the double-tap window, with no punctuation involved at all — real bug
     * report: swiping down after an ordinary "hello " (just a plain space, no period anywhere)
     * inserted a comma the user never asked for, and doing it again could corrupt the word itself
     * (see [convertPrecedingSpaceToPeriod]'s doc on the separator-bookkeeping bug the equivalent
     * comma path shared and that this removal sidesteps entirely). Removed outright rather than
     * gated further — [punctuationCycle] already covers both of that
     * feature's intended uses (double-tap-space-for-period, then swipe to cycle onward to a
     * comma; or swiping on a period typed directly) without the false-positive-on-plain-space
     * behavior. */
    fun onSwipeDown() {
        if (translit.isComposing) {
            translit.select(translit.selected + 1)
            showTranslitStrip()
            return
        }
        if (tryCyclePunctuation(forward = true)) return
        // The word just finished is still being looked up: the bar shows the list from before the
        // space, with no word in focus, and acting on it typed one of those as a new word instead
        // of changing the last one ("sometimes just adds the next suggested word", user report,
        // 2026-12-17). Held until the lookup lands, then applied to that word.
        if (finishedWordLookup?.isActive == true) {
            swipesWaitingForWord++
            return
        }
        // The keyboard lost the word before the cursor (the app reset its text, or the cursor was
        // elsewhere in between): found again in the text, so the swipe changes it rather than
        // typing a guess after it.
        if (activeCorrection == null && suggestionCycleIndex < 0 && words.isBufferEmpty) {
            if (words.lastCommitted == null) focusWordBeforeCursor(singleSpaceOnly = true) else focusUnknownWordBeforeCursor()
        }
        val suggestions = _uiState.value.suggestions
        if (suggestions.isEmpty()) return
        // Never onto the word already showing: with "you" typed the list starts with "you", and
        // the first swipe changed nothing (developer report, 2026-12-21).
        val next = activeCorrection?.let {
            dev.omakey.core.predict.CandidatePlacement.nextDifferent(suggestions, suggestionCycleIndex, it.shownText) ?: return
        }
        // No word in focus: this swipe would type a next-word guess. Not glued into a word, and
        // not after one the dictionary doesn't know: that swipe was meant to fix the word, and
        // "plotholws" + swipe down became "plotholws the" (developer report, 2026-12-20).
        if (activeCorrection == null && suggestionCycleIndex < 0) {
            if (cursorTouchesWord()) return
            textEditor.wordBeforeCursor()
                ?.takeIf { it.separator == " " && !autocorrectIndex.isKnown(it.word) }
                ?.let {
                    showBanner("No other spellings for ${it.word}", durationMs = 1200)
                    return
                }
        }
        applySuggestion(next ?: (suggestionCycleIndex + 1).coerceIn(0, suggestions.size - 1))
    }

    /** [dev.omakey.core.input.WordFragment.touchesWord], read now. */
    private fun cursorTouchesWord(): Boolean = dev.omakey.core.input.WordFragment.touchesWord(
        textEditor.textBeforeCursor(1), textEditor.textAfterCursor(1), profile::isWordChar,
    )

    /** The lookup of a just-finished word's choices, while it runs; see [onSwipeDown]. */
    private var finishedWordLookup: kotlinx.coroutines.Job? = null

    /** Swipes down that arrived during [finishedWordLookup], applied when it lands. */
    private var swipesWaitingForWord = 0

    /** Takes away the first next-word guess a swipe down typed, back to the text before it. The
     * guesses stay on the bar, so a swipe down brings it back. */
    private fun removeSwipedGuess() {
        val guess = words.bufferedWord
        if (guess.isEmpty() || !textEditor.replaceBefore(guess, "")) return
        words.replaceBuffer("")
        suggestionCycleIndex = -1
        undoHistory.breakCoalescing()
    }

    private fun applySuggestion(index: Int) {
        val word = _uiState.value.suggestions.getOrNull(index) ?: return
        lastAutocorrect = null
        revertedWord = null
        undoHistory.breakCoalescing()
        if (activeCorrection != null) {
            applyActiveCorrection(word, keepSplitInFocus = true)
            finishSwipedWord()
            suggestionCycleIndex = index
            emojiForActiveCorrection()
            refreshNextWords()
            return
        }
        // No word "in focus" being corrected/varied — this suggestion is a plain next-word
        // prediction instead, typed fresh (matches the pre-swipe-cycling behavior: left open for
        // further editing, no trailing space, unlike tap-accepting one via onSuggestionAccepted).
        val wasSplit = commitCorrection(word) ?: return
        if (wasSplit) {
            suggestionCycleIndex = -1
            refreshSuggestions()
        } else {
            suggestionCycleIndex = index
        }
    }

    /**
     * A swipe picked a word for the one being typed: it is finished, with its space, as a tap on
     * it would (developer report, 2026-12-21: "the space is what's expected"). It stays in focus
     * as the word just finished, like an autocorrected one, so further swipes still change it,
     * swipe up still goes back, and a comma typed next still goes before the space. Words
     * already finished (after a space, or under the cursor) keep their own separator.
     */
    private fun finishSwipedWord() {
        val active = activeCorrection ?: return
        if (active.mode != CorrectionApplyMode.LIVE_BUFFER || words.isBufferEmpty) return
        finishPickedWord()
        resumableWord = null
        lastWordEndAtMs = uptimeMillis()
        activeCorrection = ActiveCorrection(
            mode = CorrectionApplyMode.RETROACTIVE,
            originalWord = active.originalWord,
            shownText = active.shownText,
            occupiedBefore = active.shownText.length,
            occupiedAfter = 0,
            separator = " ",
            appliedAs = active.appliedAs,
        ).also(::rememberCorrection)
    }

    /**
     * Puts back the word as typed, replacing whatever candidate — swiped to, or applied by
     * autocorrect — is showing. When it undoes an autocorrect, the word is staged to be learned as
     * kept over a correction ([PendingLearn.keptOverCorrection]): it is learned at the next word
     * boundary unless the user backspaces or corrects it first. It is not an explicit save; a
     * further swipe up does that ([saveOrUnsaveWordInFocus]).
     *
     * Applies to any way the word got into focus (being typed, just finished, or reached by moving
     * the cursor), through the same [applyActiveCorrection] every cycle step uses, so further swipes
     * keep working afterwards.
     */
    private fun restoreTypedWord() {
        val active = activeCorrection ?: return
        val original = active.originalWord
        val undoesAutocorrect = lastAutocorrect?.original == original && words.isBufferEmpty
        if (undoesAutocorrect) lastAutocorrect?.let { noteSlip(it.original, it.corrected, dev.omakey.core.stats.TypingSlip.UNDONE) }
        applyActiveCorrection(original)
        // Restoring a word autocorrect replaced is the swipe version of backspace-to-revert; the
        // record must go, or the next backspace would "revert" a correction no longer on screen.
        lastAutocorrect = null
        // And it must stick: a word still being typed would otherwise be corrected straight back
        // at the next space.
        revertedWord = original
        suggestionCycleIndex = -1
        undoHistory.breakCoalescing()
        discardPendingLearn()
        // The word is already finished (autocorrect only fires at a boundary), so no later
        // flushWordBuffer will stage it: stage it here, to survive the next word like any other.
        if (undoesAutocorrect && incognitoPreferences.shouldLearn() && profile.isWordOrHyphenated(original)) {
            pendingLearn = PendingLearn(word = original, previousWord = null, keptOverCorrection = true)
        }
        refreshNextWords()
    }

    /**
     * The typed word is what's showing: save it, or unsave it if the user taught it — with a short
     * banner either way.
     *
     * Applies uniformly to any mode a word can be in focus in; there's no reason learning should
     * care how the word got there, only whether it's a real word the user wants remembered.
     */
    private fun saveOrUnsaveWordInFocus() {
        // The buffer is already empty once a trailing separator (space, punctuation) has
        // flushed it — e.g. cursor sitting right after "bibek " with nothing typed since. Falling
        // back to wordBeforeCursor() recovers "bibek" (not "bibek " — its separator is reported
        // separately and never included) instead of silently no-op'ing the swipe-up-to-save.
        // A word edited in the middle ("oczekujacych", "a" fixed to "ą") is the whole word around
        // the cursor, not the letters typed since the cursor was put there (issue #33).
        val atCursor = textEditor.wordAtCursor()
        val inFocus = activeCorrection?.originalWord
            ?: dev.omakey.core.input.WordFragment.wordInFocus(words.bufferedWord, atCursor)
                .ifBlank { textEditor.wordBeforeCursor()?.word.orEmpty() }
        if (inFocus.isBlank()) return
        // The whole of "что-то", also where the keyboard has only the "то" in focus because it knows
        // no such word: that is what is being taught, and "то" must not be removed for it (email,
        // 2027-01-01).
        val original = textEditor.hyphenatedWhole(inFocus) ?: inFocus
        lastAutocorrect = null
        suggestionCycleIndex = -1
        undoHistory.breakCoalescing()
        // Either branch below decides this word's fate explicitly; the staged implicit learn would
        // only duplicate or contradict it.
        discardPendingLearn()
        // Saved exactly as written ("iPhone", "Bibek"), minus a capital the keyboard added itself
        // at a sentence start to a word it already knows; see SavedSpelling.
        val spelling = SavedSpelling.of(
            original,
            // Up to the word's end, which is past the cursor when it sits inside the word.
            textEditor.textBeforeCursor(AUTO_CAP_CONTEXT_CHARS + original.length + 2) +
                (atCursor?.takeIf { it.word == original }?.let { it.word.takeLast(it.charsAfterCursor) } ?: ""),
            profile,
            fieldCapsMode,
            autocorrectPreferences.settings.value.autoCapitalizeEnabled,
            known = autocorrectIndex.isKnown(original),
        )
        when (vocabulary.toggle(original, spelling, putBack = inFocus == revertedWord)) {
            PersonalVocabulary.Toggle.UNLEARNED -> showBanner("$original unlearned")
            PersonalVocabulary.Toggle.RESTORED -> {
                showBanner("$original is back in the dictionary", durationMs = 1200)
                refreshSuggestions()
            }
            // Saved means trusted: nothing should correct it at the next space any more.
            PersonalVocabulary.Toggle.LEARNED, PersonalVocabulary.Toggle.SAVED_SPELLING -> {
                revertedWord = null
                showBanner("$spelling learned")
            }
            PersonalVocabulary.Toggle.KEPT_COMMON -> showBanner("$original is a common word, kept", durationMs = 1200)
            // Corrected like a typo from now on ("amd" kept "and" from being fixed; Reddit
            // 2026-12-20). Swipe up again, or Settings, puts it back.
            PersonalVocabulary.Toggle.REMOVED -> {
                showBanner("$original removed from the dictionary", durationMs = 1200)
                refreshSuggestions()
            }
        }
    }

    private var bannerJob: Job? = null

    /** Flashes [message] in the suggestion strip's slot for ~0.5s, matching the plan's ask for a
     * short learn/unlearn confirmation rather than a system Toast (which would interrupt typing
     * flow and, per Android 12+, may not even be visible while a keyboard has focus). */
    private fun showBanner(message: String, durationMs: Long = 500) {
        bannerJob?.cancel()
        _uiState.update { it.copy(bannerMessage = message) }
        bannerJob = scope.launch {
            delay(durationMs)
            _uiState.update { it.copy(bannerMessage = null) }
        }
    }

    /** Replaces whatever partial word is currently buffered/committed with the accepted
     * suggestion, then finishes it (adds a trailing space) — tapping means "I'm done with this
     * word," unlike swipe-accepting via [applySuggestion]/[onSwipeUp]/[onSwipeDown], which leaves
     * a still-being-typed word open for further editing. Does not learn/record anything (see
     * [flushWordBuffer]'s doc) — the word came from the suggestion strip, so it was already a
     * known word or an already-vetted correction. */
    fun onSuggestionAccepted(word: String) {
        spaces.settle()
        countStat { suggestionUsed(dev.omakey.core.stats.TypingStats.keystrokesSaved(words.bufferedWord, word)) }
        if (translit.isComposing) {
            commitTranslit(separator = " ", word = word)
            refreshSuggestions()
            return
        }
        // Accepting a suggestion for the word just committed is the user saying it was wrong; a next
        // word picked after it is the user carrying on from it.
        if (activeCorrection == null && words.isBufferEmpty) commitPendingLearn() else discardPendingLearn()
        lastAutocorrect = null
        revertedWord = null
        undoHistory.breakCoalescing()
        val active = activeCorrection
        if (active != null) {
            applyActiveCorrection(word)
            if (active.mode == CorrectionApplyMode.LIVE_BUFFER) {
                forgetWordAt(word)
                // "Done with this word" — close it out with a trailing space, same as accepting a
                // plain next-word prediction below. RETROACTIVE/CURSOR corrections are already
                // sitting in finished text; nothing more to close out for those.
                if (words.isBufferNotEmpty) finishPickedWord()
            }
            suggestionCycleIndex = -1
            refreshSuggestions()
            return
        }
        commitCorrection(word) ?: return
        forgetWordAt(word)
        finishPickedWord()
        refreshSuggestions()
    }

    /** Ends a word picked on the bar or swiped to, with its space, as one undo step. */
    private fun finishPickedWord() {
        textEditor.commitCharacter(' ')
        // An empty buffer records nothing, rather than an empty string as the last word.
        words.commitBufferedWord()?.let {
            pushUndo(TextEdit(removed = takeSelectionReplacement(), inserted = it.word + " "))
            watchFinishedWord()
            // Choosing a word is typing it, as far as what follows what goes.
            typedRightAfter(it.previousWord, words.lastCommitted)?.let { previous ->
                pendingLearn = PendingLearn(it.word, it.previousWord, follows = previous, whole = words.lastCommitted, picked = true)
            }
        }
        spaces.pickedWordFinished()
    }

    /** Applies [replacement] wherever the currently-tracked [activeCorrection] says the word in
     * focus actually is, updating its occupied-character counts for whatever the *next* cycle
     * step needs (each candidate can be a different length than the last). Handles [replacement]
     * containing a single embedded space (a "missing space" split fix, e.g. "this is" — see
     * [AutocorrectIndex.alternatives]) only in [CorrectionApplyMode.LIVE_BUFFER]: the embedded
     * space is a real word boundary, so the first word is committed there and then (bookkeeping
     * only, no learning — see [flushWordBuffer]'s doc) while the second becomes the new live
     * buffer, ending this cycling session — a split mid-sentence via RETROACTIVE/CURSOR modes
     * isn't a case [AutocorrectIndex.alternatives] produces, so it isn't handled here. */
    /** [keepSplitInFocus]: a swipe that turned the word being typed into two ("plotholws" →
     * "plot holes") keeps the pair in focus, so [finishSwipedWord] finishes it with its space and
     * the next swipe cycles it like any other word. Dropping focus there made the next swipe type
     * the other choice over the second word ("plot Plotholws", 2026-12-22). A tap on the bar still
     * drops it: [onSuggestionAccepted] finishes the word itself. */
    private fun applyActiveCorrection(shown: String, keepSplitInFocus: Boolean = false) {
        val active = activeCorrection ?: return
        val replacement = active.appliedAs[shown] ?: shown
        // Chosen, so settled: a word in progress is marked until it is finished.
        if (active.mode == CorrectionApplyMode.LIVE_BUFFER) pickedWord = replacement else lastLeftAsTyped = null
        when (active.mode) {
            CorrectionApplyMode.LIVE_BUFFER -> {
                if (!textEditor.replaceBefore(words.bufferedWord, replacement)) return abandonCorrection()
                val split = splitCorrection(replacement)
                if (split == null) {
                    words.replaceBuffer(replacement)
                    active.shownText = replacement
                    active.occupiedBefore = replacement.length
                } else {
                    recordSplit(split)
                    if (keepSplitInFocus) {
                        active.shownText = replacement
                        active.occupiedBefore = replacement.length
                    } else {
                        activeCorrection = null
                    }
                }
            }
            CorrectionApplyMode.RETROACTIVE -> {
                // The word waiting to be learned is being replaced.
                discardPendingLearn()
                val expected = active.shownText + active.separator
                if (!textEditor.replaceBefore(expected, replacement + active.separator)) return abandonCorrection()
                pushUndo(TextEdit(removed = expected, inserted = replacement + active.separator))
                val last = words.lastCommittedCased.orEmpty()
                val start = if (last.endsWith("'" + active.shownText)) last.dropLast(active.shownText.length) else ""
                words.retargetLastCommitted(start + replacement)
                active.shownText = replacement
                active.occupiedBefore = replacement.length
                rememberCorrection(active)
            }
            CorrectionApplyMode.CURSOR -> {
                settleLiveWord()
                words.clearBuffer()
                pushUndo(TextEdit(removed = active.shownText, inserted = replacement))
                textEditor.replaceWordAtCursor(
                    TextEditor.WordAtCursor(active.originalWord, active.occupiedBefore, active.occupiedAfter),
                    replacement,
                )
                active.shownText = replacement
                active.occupiedBefore = replacement.length
                active.occupiedAfter = 0
            }
        }
    }

    /**
     * The text isn't what the correction in focus says it is — the host app changed it, or dropped
     * part of an edit — so nothing was replaced. Everything describing that word is stale; drop it
     * and re-read the field, rather than keep swapping text by a count that no longer matches.
     */
    private fun abandonCorrection() {
        activeCorrection = null
        lastAutocorrect = null
        revertedWord = null
        suggestionCycleIndex = -1
        words.clearBuffer()
        refreshSuggestionsAfterDeletion()
    }

    /** Deletes the currently-buffered raw text and commits [replacement] in its place — the
     * fallback path when there's no [activeCorrection] tracked, i.e. [replacement] is a plain
     * next-word prediction rather than a fix/variant of a specific word (see
     * [AutocorrectIndex.alternatives]), and also used by [maybeAutocorrectBufferedWord] for the
     * silent, automatic correction. Also the one remaining place that still special-cases a
     * two-word split result on its own (see [applyActiveCorrection]'s doc for why the two paths
     * don't share that handling directly): a "missing space" split correction, e.g. "thisbis" ->
     * "this is" — the embedded space is a real word boundary, so the first word is committed and
     * flushed (bookkeeping only, no learning) while the second becomes the new active buffer.
     * Returns true if [replacement] was a two-word split, false for a plain single word, and null
     * when the text wasn't what the buffer says, so nothing was changed (see [abandonCorrection]).
     * Callers must not record a correction on null. */
    private fun commitCorrection(replacement: String): Boolean? {
        // Nothing buffered: a plain next-word prediction, typed fresh.
        if (!textEditor.replaceBefore(words.bufferedWord, replacement)) {
            abandonCorrection()
            return null
        }
        pickedWord = replacement
        val split = splitCorrection(replacement)
        if (split == null) {
            words.replaceBuffer(replacement)
            return false
        }
        recordSplit(split)
        return true
    }

    /** Bookkeeping for a [splitCorrection] already in the text ("this is", typed as one swap):
     * the first word is finished then and there (no learning — see [flushWordBuffer]'s doc), the
     * second becomes the new live buffer. Shared by [commitCorrection] and
     * [applyActiveCorrection], which each carried their own copy of this — including the
     * [WordTracker] assignments, the exact invariant that had already been got wrong once by being
     * written out more than once. */
    private fun recordSplit(split: Pair<String, String>) {
        val (firstWord, secondWord) = split
        words.commitWord(firstWord)
        pushUndo(TextEdit(removed = takeSelectionReplacement(), inserted = "$firstWord "))
        words.replaceBuffer(secondWord)
    }

    /** Called whenever the cursor/selection changes for a reason outside the normal typing flow —
     * a tap elsewhere in the text, arrow-key navigation, autofill, etc (see
     * `OmakeyInputMethodService.onUpdateSelection`). Independent of the [WordTracker] buffer's typing-
     * order tracking entirely: derives "the word at the cursor" straight from the live text via
     * [TextEditor.wordAtCursor] and looks up alternatives for *that* word, which is the only way
     * to catch "cursor moved into the middle of an already-committed word" — nothing about normal
     * keystroke handling ever sees that case, since it isn't a keystroke at all. */
    /**
     * Selection changed. With a word composing, a change that leaves the cursor at the end of the
     * composing region is the keyboard's own update; anything else is the user moving the cursor
     * away, and the word is left as shown. [composingEnd] is -1 when the editor reports no
     * composing region.
     */
    fun onSelectionChanged(selectionStart: Int, selectionEnd: Int, composingEnd: Int) {
        // The app's field reporting its own cursor (a search result just went in) says nothing
        // about the search box typing is going to; the state is rebuilt when the search closes.
        if (searchField != null) return
        // The app emptied the field — a chat's own Send button, which never reaches the keyboard
        // as an editor action. Back to the letters for the next message, as Enter-to-send does,
        // and the words of the one sent are gone.
        // Not when this keyboard emptied it (backspacing a number away stays on the numbers).
        if (selectionStart == 0 && selectionEnd == 0 && fieldEmptiedByApp(selectionStart, selectionEnd)) {
            wordMemory.clear()
            returnToLetters()
        }
        selectionActive = selectionStart != selectionEnd
        selectionStartPos = minOf(selectionStart, selectionEnd)
        selectionEndPos = maxOf(selectionStart, selectionEnd)
        // A Backspace slide selects as it goes; that is not a selection to show Tools or
        // corrections for, and the slide's end deletes it or puts the cursor back.
        if (backspaceSlide != null) return
        if (_uiState.value.textSelected != selectionActive) _uiState.update { it.copy(textSelected = selectionActive) }
        showToolsWhileSelecting(selectionActive)
        // A cursor move or a selection makes the text before the cursor something else.
        updateSnippetOffer()
        _uiState.value.wordFix?.let {
            if (selectionActive || textEditor.textBeforeCursor(it.through.length) != it.through) clearWordFix()
        }
        if (translit.isComposing && (composingEnd < 0 || selectionStart != selectionEnd || selectionEnd != composingEnd)) {
            translit.abandon()
            refreshSuggestions()
            return
        }
        if (translit.isComposing) return
        onCursorMoved()
    }

    fun onCursorMoved() {
        // The cursor moved to after "Hello. " or onto a new line by a tap, or away from one: the
        // reason for an automatic capital may have appeared or gone. Not mid-word, where the
        // keystroke handlers already decided.
        if (words.isBufferEmpty && !translit.isComposing) reevaluateAutoCapitalize()
        val wordAtCursor = textEditor.wordAtCursor()
        // The cursor sitting right at the end of a word that exactly matches what's actively
        // being typed is the ordinary, extremely common case (every keystroke moves the cursor)
        // — already handled by the normal typing pipeline (refreshSuggestions already ran for
        // it), so this only needs to act when the cursor is somewhere *else*.
        val isOrdinaryTypingPosition = wordAtCursor != null &&
            wordAtCursor.charsAfterCursor == 0 &&
            wordAtCursor.word == words.bufferedWord
        // The cursor put right after a word: typing goes on with it (see [resumableWord]). Not
        // just after this keyboard ended a word: its own cursor update can arrive before the app's
        // text shows the space, and would reopen the word just finished.
        if (words.isBufferEmpty) {
            val sinceOwnWordEnd = uptimeMillis() - lastWordEndAtMs
            resumableWord = wordAtCursor?.takeIf { it.charsAfterCursor == 0 && sinceOwnWordEnd > OWN_WORD_END_WINDOW_MS }?.word
        }
        if (wordAtCursor == null || isOrdinaryTypingPosition) {
            if (activeCorrection?.mode == CorrectionApplyMode.CURSOR) {
                activeCorrection = null
                // Moved from a word to just past its space: it keeps its choices on the bar, as
                // when the space was just typed. The app reporting the cursor late looks the same.
                if (words.isBufferNotEmpty || !focusWordBeforeCursor(singleSpaceOnly = true)) refreshSuggestions()
            }
            return
        }

        // This keyboard's own delete or swipe left the cursor right after a corrected word, and
        // what was typed for it is in focus already.
        if (wordAtCursor.charsAfterCursor == 0 && rememberedWordInFocus()) return

        // Deliberately NOT gated on autocorrectEnabled — that toggle controls only the silent,
        // automatic correction in maybeAutocorrectBufferedWord(). Every suggestion-strip
        // alternative (this one included) is manually swipe/tap-accepted, so it stays available
        // regardless of whether auto-apply is on.
        val alternatives = wordAlternatives(wordAtCursor.word)
        if (alternatives.isEmpty()) {
            if (activeCorrection?.mode == CorrectionApplyMode.CURSOR) {
                activeCorrection = null
                refreshSuggestions()
            }
            return
        }
        activeCorrection = ActiveCorrection(
            mode = CorrectionApplyMode.CURSOR,
            originalWord = wordAtCursor.word,
            shownText = wordAtCursor.word,
            occupiedBefore = wordAtCursor.charsBeforeCursor,
            occupiedAfter = wordAtCursor.charsAfterCursor,
            separator = "",
        )
        suggestionCycleIndex = -1
        _uiState.update { it.copy(suggestions = alternatives, suggestionsAreCandidates = true, firstSuggestionKind = SuggestionKind.CORRECTION) }
        refreshNextWords()
    }

    /** A tap on a character key. Looked up in the current layout rather than decoded from [code]
     * alone, because a key may type more than one character ([KeyDefinition.text]). */
    private fun onCharacter(code: Int) {
        val text = _uiState.value.layout.keyForCode(code)?.committedText ?: String(Character.toChars(code))
        commitTypedText(text)
    }

    /** Also used for accent-popup selections (long-press on a key with popupChars), which arrive
     * as text rather than a key code since accent variants aren't part of the base layout. */
    fun onAccentSelected(text: String) = commitTypedText(text)

    private fun commitTypedText(rawText: String) {
        if (rawText.isEmpty()) return
        dismissUpdate()
        // Typing means the user isn't pasting the clip just copied.
        dismissClipOffer()
        cancelBlockSuggestion()
        if (!profile.isWord(rawText)) closeOpenHyphen()
        // Before anything is typed: the space that just ended a word goes after a mark typed now
        // ("test ," → "test, "), and a space this keyboard just added after punctuation may have
        // to go first ("?!", "3.14").
        // A colon opening an emoji search (":smil") keeps its place and gets no space after it.
        val colonOpens = colonOpensEmojiSearch(rawText)
        val tookSpace = if (colonOpens) false.also { spaces.settle() } else takeBackSpace(rawText)
        captureSelectionBeingReplaced()
        if (transliterating()) {
            if (rawText.all { it in 'a'..'z' || it in 'A'..'Z' }) {
                suggestionCycleIndex = -1
                // Shift capitalises the Latin, and the session carries that case onto the
                // candidates ("Privet" → "Привет"); a caseless script ignores it.
                val state = _uiState.value
                val shifted = state.shiftOn && profile.hasCase
                translit.type(if (shifted) rawText.uppercase() else rawText.lowercase(), ::translitCandidates)
                showTranslitStrip()
                if (state.shiftOn && !state.capsLockOn) releaseShift()
                return
            }
            // Anything else ends the word before it is typed, as punctuation does in English.
            if (translit.isComposing) commitTranslit(separator = "")
        }
        suggestionCycleIndex = -1
        undoHistory.breakCoalescing()
        // Per character, not String.uppercase(): that can change the length ("ß" → "SS"), and a
        // key tap must type what the key shows.
        val cased = if (_uiState.value.shiftOn && profile.hasCase) {
            profile.casing.upperKeystroke(rawText)
        } else {
            rawText
        }
        // Smart punctuation (Settings, off by default): only where autocorrect may act, so a URL,
        // email, password or code field keeps its straight characters. Not tied to "don't learn":
        // a messenger that asks not to be learned from (Instagram) still gets curly quotes.
        val marks = autocorrectPreferences.settings.value
        val smart = if ((marks.curlyQuotes || marks.smartDashes) && fieldAllowsAutocorrect) {
            dev.omakey.core.input.SmartPunctuation.rewrite(
                cased, textEditor.textBeforeCursor(1), curlyQuotes = marks.curlyQuotes, dashes = marks.smartDashes,
            )
        } else {
            null
        }
        if (smart is dev.omakey.core.input.SmartPunctuation.Rewrite.ReplaceBefore &&
            textEditor.replaceBefore(smart.previous, smart.text)
        ) {
            // One undo step puts back what was there (the hyphen, the < or the =).
            pushUndo(TextEdit(removed = smart.previous, inserted = smart.text))
            refreshSuggestions()
            return
        }
        val text = (smart as? dev.omakey.core.input.SmartPunctuation.Rewrite.Type)?.text ?: cased
        // A digit typed inside a word stays part of it ("autocorr3ction"), so the word is
        // corrected as one — the digit is usually a long-press slip off a letter key (DigitSlips).
        // It used to end the word, and both halves were then judged as words of their own:
        // neither got fixed, and the half after the digit could be "corrected" into nonsense.
        // A word that only ends in digits ("covid19", "user123") is left as typed by correction.
        val digitInWord = words.isBufferNotEmpty && text.all { it.isDigit() } && !transliterating()
        val isWordText = profile.isWord(text) || digitInWord
        // With "Space after punctuation" on, the mark and its space are one separator throughout:
        // the correction, the undo step and the word tracker all see what is really on screen.
        // A space that was taken back goes in again after the mark whatever that setting says.
        val autoSpaced = !isWordText && !colonOpens && (
            (tookSpace && PunctuationSpacing.respacesAfter(text)) ||
                (autoSpaceAfterPunctuationApplies() && PunctuationSpacing.addsSpace(text, textEditor.textAfterCursor(1)))
            )
        val separator = if (autoSpaced) "$text " else text
        // Punctuation typed directly after a word (no space) is a word boundary too — correct
        // before committing the punctuation itself, so it lands after the fixed word.
        if (!isWordText) {
            maybeAutocorrectBufferedWord(separator = separator)
        }
        // Read before the letter goes in, so the check sees the word as it stands.
        val resumed = resumableWord?.takeIf {
            isWordText && words.isBufferEmpty &&
                dev.omakey.core.input.WordFragment.canResume(textEditor.textBeforeCursor(it.length + 1), it, profile::isWordChar)
        }
        resumableWord = null
        // "кто-" with its hyphen typed earlier (deleted back to, or after a fix to "кто").
        if (resumed == null && isWordText && words.isBufferEmpty) openHyphen()
        if (resumed != null) {
            // The word's own choices were on the bar for it as a finished word; it is being typed now.
            activeCorrection = null
            words.resumeWord(resumed)
            // On the undo stack already: the step this word ends in replaces it, not adds to it.
            pendingSelectionReplacement = resumed + pendingSelectionReplacement.orEmpty()
            rereadContext()
        }
        textEditor.insertText(separator)
        if (_uiState.value.layout.id in SYMBOLS_LAYOUT_IDS) symbolTypedInSymbolsMode = true
        if (isWordText) {
            words.appendToBuffer(text)
            tapBeingTyped?.let { (dx, dy) ->
                val center = text.singleOrNull()?.let(autocorrectIndex::keyCenter) ?: return@let
                words.tapped(center.first + dx, center.second + dy)
            }
            refreshSuggestions()
        } else {
            val endsWord = words.isBufferNotEmpty
            flushWordBuffer(separator = separator)
            // The buffer is empty when the apostrophe was deleted and typed again: then the text says.
            words.apostropheOpen = separator.length == 1 && separator[0] in dev.omakey.core.input.WordTracker.APOSTROPHES &&
                (endsWord || textEditor.textBeforeCursor(2).let { it.length == 2 && profile.isWordChar(it[0]) })
            words.boundarySeparator = separator
            val char = text.singleOrNull()
            // Not after a fix, which a backspace now takes back; then the next letter opens it.
            val opened = char == dev.omakey.core.input.HyphenatedWords.HYPHEN && lastAutocorrect == null && openHyphen()
            // Real bug, fixed: this used to pass checkContextualCorrection = true for *every*
            // non-letter character, including digits and arbitrary symbols-page characters (@, #,
            // $, ...) that never actually end a word the way sentence punctuation does. Since
            // words is empty for these (nothing was being typed), refreshSuggestions'
            // "just finished a word" branch fired off words.lastCommittedCased instead — the last
            // word actually finished with a *real* separator, which for a fresh digit run could be
            // from several words ago (typing digits never itself updates words.lastCommitted). This
            // made the suggestion strip appear "stuck" on whatever word was last genuinely
            // committed, reappearing every time the user typed a digit/symbol with no live word
            // buffered. Only [punctuationCycle]'s actual sentence-ending/quoting characters (also
            // reused by swipe up/down's own punctuation-cycling) should re-trigger that check.
            refreshSuggestions(checkContextualCorrection = char != null && char in punctuationCycle && !opened)
            if (char == '=') tryShowCalculatorResult()
        }
        val opensSentence = text.length == 1 && text[0] in profile.openingPunctuation
        if (_uiState.value.shiftOn && !_uiState.value.capsLockOn && !opensSentence) {
            releaseShift() // one-shot shift, matches typical mobile keyboard behavior
            // A field that wants every letter capitalised gets the next one too.
            if (fieldCapsMode == AutoCapitalization.FieldMode.CHARACTERS) maybeAutoCapitalize()
        }
        if (autoSpaced) {
            spaces.autoSpaceAdded()
            // "Hello. " is a sentence start like any other; the space just wasn't typed by hand.
            maybeAutoCapitalize()
        }
    }


    /**
     * Right after "кто-", when words of the language start that way: the word goes on over the
     * hyphen, so "кто-то" is completed, corrected, learned and followed as one word. Anything else
     * before a hyphen stays a finished word, as in a language without such words. True when opened.
     */
    private fun openHyphen(): Boolean {
        if (words.isBufferNotEmpty || transliterating()) return false
        val head = dev.omakey.core.input.HyphenatedWords
            .headsBefore(textEditor.textBeforeCursor(CONTEXT_CHARS), profile::isWordChar)
            .firstOrNull(autocorrectIndex::startsHyphenated) ?: return false
        val open = head + dev.omakey.core.input.HyphenatedWords.HYPHEN
        // The first half was staged, and noted, as a word of its own.
        discardPendingLearn()
        lastLeftAsTyped = previousLeftAsTyped
        activeCorrection = null
        words.resumeWord(open)
        // Typed a moment ago, its step becomes the whole word's; older, the whole word's replaces it.
        val step = undoHistory.takeBackLast(open)
        pendingSelectionReplacement = if (step != null) step.removed.ifEmpty { null } else open
        rereadContext()
        return true
    }

    /** No letter followed the hyphen of [openHyphen] ("кто- ", "кто--"): the word ended before it. */
    private fun closeOpenHyphen() {
        if (!words.bufferedWord.endsWith(dev.omakey.core.input.HyphenatedWords.HYPHEN)) return
        settleLiveWord()
        words.clearBuffer()
        pendingSelectionReplacement = null
        activeCorrection = null
        rereadContext()
        words.boundarySeparator = dev.omakey.core.input.HyphenatedWords.HYPHEN.toString()
    }

    /** Takes back the space this keyboard or the spacebar just put in, when [next] is a mark or a
     * closer that belongs before it ([PunctuationSpacing.takesSpace]); returns whether it did. The
     * space then goes in again after [next], which also swallows one typed by habit. Checked
     * against the text, not trusted from [BoundarySpaces] alone, since the host can move the
     * cursor without telling us in time. */
    private fun takeBackSpace(next: String): Boolean {
        val pending = spaces.take()
        if (pending == BoundarySpaces.Pending.NONE) return false
        // fieldAllowsAutocorrect already keeps passwords out; "don't learn" isn't a reason here.
        if (!fieldAllowsAutocorrect) return false
        val afterMark = pending == BoundarySpaces.Pending.AFTER_MARK
        if (!afterMark && !autocorrectPreferences.settings.value.punctuationAgainstWord) return false
        val before = textEditor.textBeforeCursor(PunctuationSpacing.contextFor(next))
        if (!PunctuationSpacing.takesSpace(next, before, pending, locale().language)) return false
        if (!textEditor.replaceBefore(" ", "")) return false
        // The mark goes in where the space was: one step.
        pendingSelectionReplacement = " "
        words.boundarySeparator = words.boundarySeparator.removeSuffix(" ")
        // The capital "Hello. " turned on no longer has a sentence start behind it.
        if (afterMark) reevaluateAutoCapitalize()
        return true
    }

    private fun autoSpaceAfterPunctuationApplies(): Boolean =
        autocorrectPreferences.settings.value.autoSpaceAfterPunctuation && fieldAllowsAutocorrect

    /** Whether the space typed now is already there: "Space after punctuation" added it, and it is
     * still right before the cursor. */
    private fun autoSpaceAlreadyThere(): Boolean =
        spaces.takeAutoSpace() && PunctuationSpacing.endsWithMarkSpace(textEditor.textBeforeCursor(2))

    /** Inline calculator — typing "12+7=" offers the full "12+7=19" in the suggestion strip
     * (never auto-applied, same convention as every other correction), so what you tap reads as
     * a complete, self-explanatory answer rather than a bare number floating with no context.
     * Tapping it deletes the typed "12+7=" and retypes "12+7=19" in its place — same
     * [CorrectionApplyMode.RETROACTIVE] mechanism as every other correction, so on screen the net
     * effect is just the missing "19" getting appended.
     *
     * Called right after '=' itself has already been committed as ordinary punctuation (see
     * [commitTypedText]), so [textBeforeCursor] already includes it — but also re-derived from
     * [refreshSuggestionsAfterDeletion] on every backspace, not just fresh '=' keystrokes. Real
     * bug, fixed: this used to be a one-shot side effect of typing '=', with nothing re-running
     * it afterward — backspacing away just the applied result (leaving the cursor sitting right
     * after "12+7=" again) fell through to the plain word-suggestion logic, which has no idea
     * what a calculator expression is, silently dropping the suggestion and forcing the whole
     * expression to be retyped from scratch to get it back. Returns whether a suggestion was
     * actually shown, so deletion-refresh callers know whether to fall through to their own
     * (non-calculator) suggestion logic instead.
     *
     * Scoped to plain `+ - * /` per [Calculator]'s own doc — deliberately not reusing
     * the [WordTracker] buffer (letters-only, never sees digits/operators in the first place), a
     * separate read of the actual committed text instead. */
    private fun tryShowCalculatorResult(): Boolean {
        val textBefore = textEditor.textBeforeCursor(64)
        if (textBefore.isEmpty() || textBefore.last() != '=') return false
        val beforeEquals = textBefore.dropLast(1)
        val digits = profile.digits
        val exprStart = beforeEquals.indexOfLast { it !in "0123456789+-*/. " && it !in digits }
        val expression = beforeEquals.substring(exprStart + 1)
        val formatted = Calculator.evaluateIn(expression, digits) ?: return false
        val display = "$expression=$formatted"
        activeCorrection = ActiveCorrection(
            mode = CorrectionApplyMode.RETROACTIVE,
            originalWord = expression + "=",
            shownText = expression + "=",
            occupiedBefore = expression.length + 1,
            occupiedAfter = 0,
            separator = "",
            appliedAs = mapOf(display to formatted),
        )
        suggestionCycleIndex = -1
        _uiState.update { it.copy(suggestions = listOf(display), suggestionsAreCandidates = true, nextWords = emptyList(), firstSuggestionKind = SuggestionKind.CORRECTION) }
        return true
    }

    private fun onSpace() {
        closeOpenHyphen()
        if (transliterating() && translit.isComposing) {
            commitTranslit(separator = " ")
            spaces.spaceCommitted()
            refreshSuggestions()
            // Russian Translit has letter case too; this path used to return before it.
            maybeAutoCapitalize()
            return
        }
        if (shouldConvertDoubleSpaceToPeriod()) {
            convertPrecedingSpaceToPeriod()
            return
        }
        if (autoSpaceAlreadyThere()) {
            // The space after the punctuation is already there; one typed by habit isn't a second.
            // Not a space commit for double-tap-period either, or the next space would add "..".
            if (symbolTypedInSymbolsMode) {
                symbolTypedInSymbolsMode = false
                switchLayout(locale().letterLayout)
            }
            return
        }
        if (spaces.swallowsHabitSpace { textEditor.textBeforeCursor(1) }) return
        if (expandSnippetOnSpace()) return
        // A short code the user saved is left exactly as typed, the way a saved word is.
        if (_uiState.value.snippetOffer == null) maybeAutocorrectBufferedWord(separator = " ")
        captureSelectionBeingReplaced()
        flushWordBuffer(separator = " ")
        textEditor.insertSpace()
        words.boundarySeparator = " "
        spaces.spaceTyped(endsWord = textEditor.textBeforeCursor(2).let { it.length == 2 && it[0].isLetterOrDigit() })
        if (symbolTypedInSymbolsMode) {
            symbolTypedInSymbolsMode = false
            switchLayout(locale().letterLayout)
        }
        refreshSuggestions(checkContextualCorrection = true)
        maybeAutoCapitalize()
    }

    /** "Double tap space for period" (off by default — `AutocorrectSettings
     * .doubleTapSpaceForPeriod`): two spaces in quick succession become ". " instead, same
     * convention as most mainstream keyboards. Also covers double *swipe-right*, with zero extra
     * wiring — [onSwipeRight] already just calls [onSpace] when "swipe right for space" is
     * enabled, so both gestures share this exact same detection.
     *
     * Time-based, not a tap counter: [BoundarySpaces.spaceTyped] only ever runs at the bottom of a
     * *plain* space commit, so anything else happening in between (typing a letter, deleting,
     * moving the cursor) simply never refreshes it and the window quietly expires — no explicit
     * "cancel" needed anywhere else. Also verified against the live text (the character
     * immediately before the cursor really is the space this same mechanism just committed, not
     * e.g. one the user pasted or moved the cursor back onto within the window) rather than
     * trusting elapsed time alone. */
    private fun shouldConvertDoubleSpaceToPeriod(): Boolean {
        return spaces.isDoubleSpace(
            enabled = autocorrectPreferences.settings.value.doubleTapSpaceForPeriod,
            windowMs = { autocorrectPreferences.settings.value.doubleTapSpaceWindowMs },
            textBefore = { textEditor.textBeforeCursor(1) },
        )
    }

    private fun convertPrecedingSpaceToPeriod() {
        val terminator = profile.doubleSpaceInserts
        // A word taken back letter by letter ("I ", then two Backspaces) is a step of its own first.
        settleLiveWord()
        if (textEditor.replaceBefore(" ", "$terminator ")) pushUndo(TextEdit(removed = " ", inserted = "$terminator "))
        // Real bug, fixed: this used to record just " " here, but the actual text sitting
        // between the word and the cursor is ". " (period *and* space, 2 characters) — the very
        // next RETROACTIVE correction (whether swiped or tapped) would then delete only
        // originalWord.length + 1 characters instead of + 2, leaving one stray leading character
        // of the old word behind every time (e.g. "hello. " cycling to "hhell. "). See
        // [ActiveCorrection.separator]'s doc — it's retyped verbatim after the replacement on
        // every cycle step, so it must match the real on-screen separator exactly.
        words.boundarySeparator = "$terminator "
        spaces.doubleSpaceUsed()
        refreshSuggestions(checkContextualCorrection = true)
        maybeAutoCapitalize()
    }

    /** Off by default (per user request). Turns Shift on where [AutoCapitalization] says the next
     * letter starts a sentence (or a word, or every letter, if the field asks for that). Caps lock
     * always wins over this. */
    private fun maybeAutoCapitalize() {
        if (!autocorrectPreferences.settings.value.autoCapitalizeEnabled || !profile.hasCase) return
        if (_uiState.value.capsLockOn) return
        val textBefore = textEditor.textBeforeCursor(AUTO_CAP_CONTEXT_CHARS)
        if (AutoCapitalization.shouldCapitalize(textBefore, profile, fieldCapsMode)) {
            _uiState.update { it.copy(shiftOn = true) }
            shiftFromAutoCapitalize = true
        }
    }

    /** Whether the focused field lets the keyboard change a word unasked; see [AutocorrectPolicy]. */
    private var fieldAllowsAutocorrect = true

    /** What the focused field allows auto-capitalise to do; see [AutoCapitalization.fieldMode]. */
    private var fieldCapsMode = AutoCapitalization.FieldMode.SENTENCES

    /**
     * Whether the Shift currently on was turned on by [maybeAutoCapitalize] rather than by the
     * user — the only kind [reevaluateAutoCapitalize] may take back.
     */
    private var shiftFromAutoCapitalize = false

    /**
     * Re-decides an automatic capital after the text before the cursor changed underneath it.
     *
     * Real bug, reported by a user: double-space typed ". " and capitalised the next word, a swipe
     * then turned that "." into "," — and the capital stayed, so the word after the comma came out
     * capitalised. Deleting the "." had the same effect. Auto-capitalise was only ever *added*
     * after a space; nothing removed it when its reason went away. A Shift the user tapped is left
     * alone — only one this class turned on is withdrawn.
     */
    private fun reevaluateAutoCapitalize() {
        if (shiftFromAutoCapitalize && _uiState.value.shiftOn && !_uiState.value.capsLockOn) releaseShift()
        maybeAutoCapitalize()
    }

    private fun onEnter() {
        closeOpenHyphen()
        spaces.settle()
        if (translit.isComposing) commitTranslit(separator = "")
        val action = _uiState.value.enterAction
        val willInsertNewline = action == EditorInfo.IME_ACTION_NONE || action == EditorInfo.IME_ACTION_UNSPECIFIED
        if (willInsertNewline) {
            maybeAutocorrectBufferedWord(separator = "\n")
        } else {
            // Search, Go, Send, Done: what was typed is sent this instant, so it's sent as typed.
            // A correction applied now couldn't be seen or undone first (GitHub issue #9: "whenever
            // I type a word and press search, it autocorrects"). See [AutocorrectPolicy].
            lastAutocorrect = null
            revertedWord = null
        }
        // A real editor action (Go/Search/Send/...) doesn't insert anything of its own after the
        // word — nothing to record as a trailing separator for undo in that case.
        if (willInsertNewline) captureSelectionBeingReplaced()
        flushWordBuffer(separator = if (willInsertNewline) "\n" else "")
        if (willInsertNewline) {
            textEditor.insertNewline()
            words.boundarySeparator = "\n"
            refreshSuggestions(checkContextualCorrection = true)
            maybeAutoCapitalize()
        } else {
            // A real editor action (Go/Search/Send/...) commonly submits or navigates away —
            // the field this word lived in may no longer even be there, so there's nothing
            // sensible to retroactively correct. Not calling refreshSuggestions here at all
            // (rather than calling it without the contextual check) also avoids a pointless
            // query racing whatever the action itself triggers.
            textEditor.sendEditorAction(action)
            // Sent: the next message starts on the letters, as it would in a fresh field. Apps
            // that send keep the same field open, so nothing else brings the letters back.
            returnToLetters()
        }
    }

    /**
     * When this keyboard last removed text (backspace, word delete, cut, undo, redo). A field that
     * empties within [OWN_DELETION_WINDOW_MS] of it was emptied by the user; otherwise the app
     * emptied it, which is what sending from a chat's own Send button looks like. A time rather
     * than a flag consumed by the next selection update: those arrive asynchronously, and two
     * quick backspaces would have used the flag up on the first. See [onSelectionChanged].
     */
    private var lastDeletionAtMs = 0L

    /**
     * A finished word the cursor sits right after, with nothing being typed: its space was
     * backspaced away, or the cursor was put there. A letter typed now continues it — "pack",
     * space, backspace, "age" is "package" — instead of starting a word of its own, which got
     * "age"'s suggestions and corrections (developer report, 2026-12-20). Checked against the
     * text again before use ([WordFragment.canResume]); null otherwise.
     */
    private var resumableWord: String? = null

    /** When this keyboard last ended a word (space, punctuation, a choice); see [resumableWord]. */
    private var lastWordEndAtMs = 0L

    /** [appEmptiedField], read now. */
    private fun fieldEmptiedByApp(selectionStart: Int, selectionEnd: Int): Boolean = appEmptiedField(
        selectionStart, selectionEnd,
        textEditor.textBeforeCursor(1), textEditor.textAfterCursor(1),
        sinceOwnDeletionMs = uptimeMillis() - lastDeletionAtMs,
        ownDeletionWindowMs = OWN_DELETION_WINDOW_MS,
    )

    /** From a symbols page back to the letters — for a message just sent, which [onEnter] and
     * [onSelectionChanged] detect. The letters are where the next message starts. */
    private fun returnToLetters() {
        if (_uiState.value.layout.id !in SYMBOLS_LAYOUT_IDS) return
        symbolTypedInSymbolsMode = false
        switchLayout(locale().letterLayout)
        reevaluateAutoCapitalize()
    }

    /** Checked before every word-boundary commit (space/punctuation/enter). Replaces the
     * just-typed word in place if [AutocorrectIndex] is confident it's a typo of a much more
     * common word, preserving the original capitalization pattern. No-ops (and clears any stale
     * undo record) otherwise. Deliberately uses the narrower, conservative [AutocorrectIndex.correct]
     * (not [AutocorrectIndex.alternatives]) — this is the *silent* auto-apply path, so it should
     * only ever fire for something that plainly isn't a real word, never a "well" -> "we'll" style
     * variant of something already valid; those stay opt-in, offered on the suggestion strip. */
    private fun maybeAutocorrectBufferedWord(separator: String? = null) {
        val typed = words.bufferedWord
        // ":smil" left without picking an emoji stays exactly as typed.
        if (typed.isNotEmpty() && typed == colonEmojiWord) return
        // The user just backspaced this exact word back to what they actually typed — respect
        // that as a rejection instead of immediately re-correcting it right back on the very next
        // word boundary (Gboard/iOS convention: reverting once "sticks" for that word).
        if (typed.isNotEmpty() && typed == revertedWord) {
            revertedWord = null
            lastAutocorrect = null
            // ...and finishing it unchanged is keeping it: learn it (see PendingLearn).
            keepingRevertedWord = true
            return
        }
        revertedWord = null
        lastAutocorrect = null
        if (typed.isEmpty()) return
        val change = correctionAtBoundary(typed, separator) ?: return
        commitCorrection(change.word) ?: return
        recordAutocorrect(typed, change.word)
        if (change.isFix) countStat { correctionMade() }
    }

    /** [isFix]: a typo fixed, rather than a spelling or capital the word always has. */
    private class BoundaryChange(val word: String, val isFix: Boolean)

    /** What ending [typed], the word being typed, with [separator] turns it into; null when it stays. */
    private fun correctionAtBoundary(typed: String, separator: String?): BoundaryChange? {
        // A web address, an email, a password: changing a word there breaks it. See [AutocorrectPolicy].
        if (!fieldAllowsAutocorrect || words.beforeApostrophe != null) return null
        // Only the tail of a longer run in the text: letters glued after a number ("24hrs" → not
        // "his"), or a word whose start the keyboard lost track of ("asti", delete "i", type "i":
        // not "astI"). Read off the text, since the buffer is exactly what's missing.
        val before = textEditor.textBeforeCursor(typed.length + 1)
        if (dev.omakey.core.input.WordFragment.isTail(before, typed, profile::isWordChar)) return null
        // The end of a hyphenated word taught a moment ago, which was typed as words of their own.
        if (before.length > typed.length && before.first() == dev.omakey.core.input.HyphenatedWords.HYPHEN &&
            textEditor.hyphenatedWhole(typed)?.let(autocorrectIndex::isKnown) == true
        ) return null
        val settings = autocorrectPreferences.settings.value
        // A learned word with a saved spelling ("bibek" → "Bibek", "iphone" → "iPhone") is written
        // that way once finished, before a full stop too. Recorded as an autocorrect, so backspace
        // takes it back. All caps typed is left alone.
        if (settings.autoCapitalizeEnabled || settings.autocorrectEnabled) {
            val spelled = predictionEngine.spellingOf(typed)
                ?.let { WordCasing.forTyped(typed, profile.casing.lower(typed), profile, predictionEngine::spellingOf) }
            if (spelled != null && spelled != typed) return BoundaryChange(spelled, isFix = false)
        }
        // English "i" → "I" (and so "i'm" → "I'm": the apostrophe is what ends the "i"). Recorded
        // as an autocorrect, so backspace and swipe up take it back like any other. Not before a
        // full stop, where "i" is far more often "i.e." than a sentence ending in "I".
        if ((settings.autoCapitalizeEnabled || settings.autocorrectEnabled) && separator != ".") {
            AutoCapitalization.alwaysCapitalized(typed, profile)?.let { return BoundaryChange(it, isFix = false) }
        }
        if (!profile.autoApplyCorrections || !settings.autocorrectEnabled) return null
        // "нью-", "là-": half a word so far, to be judged whole.
        if (separator == "-" && autocorrectIndex.startsHyphenated(typed)) return null
        val correctedLower = autocorrectIndex.correct(typed, correctionContext(), words.taps()) ?: return null
        // Never into a word the user said never to suggest.
        if (blockedWords().isBlocked(locale().id, correctedLower)) return null
        val corrected = WordCasing.forTyped(typed, correctedLower, profile, predictionEngine::spellingOf)
        return if (corrected == typed) null else BoundaryChange(corrected, isFix = true)
    }

    /** The user's list of typing slips, when they keep one and this isn't a password field or incognito. */
    private fun slipsToNote() = typingSlips?.takeIf { it.slips.value.enabled && !incognitoPreferences.incognito.value && !fieldSensitive }

    /** [from] was changed to [to]: see [dev.omakey.core.stats.TypingSlip]. */
    private fun noteSlip(from: String, to: String, kind: String) {
        slipsToNote()?.note(plainCase(from), plainCase(to), kind, locale().id)
    }

    /** Without the capital a sentence start gave it, so "Dai" and "dai" are one slip. */
    private fun plainCase(text: String): String = text.split(' ').joinToString(" ") { word ->
        val lower = profile.casing.lower(word)
        when {
            lower in profile.alwaysCapitalized -> profile.alwaysCapitalized.getValue(lower)
            word.drop(1).any { it.isUpperCase() } -> word
            else -> lower
        }
    }

    private val retypeWatch = dev.omakey.core.stats.RetypeWatch { profile.isWordChar(it) }

    /** Before any deletion that isn't taking back a correction. */
    private fun watchDeletion() {
        if (slipsToNote() != null) retypeWatch.deleting(textEditor.textBeforeCursor(dev.omakey.core.stats.RetypeWatch.WINDOW))
    }

    private fun watchFinishedWord() {
        if (slipsToNote() == null) return
        val (from, to) = retypeWatch.finished(textEditor.textBeforeCursor(dev.omakey.core.stats.RetypeWatch.WINDOW)) ?: return
        noteSlip(from, to, dev.omakey.core.stats.TypingSlip.RETYPED)
    }

    /** Called with [corrected] just put in the text, its separator not typed yet. */
    private fun recordAutocorrect(typed: String, corrected: String) {
        lastAutocorrect = AutocorrectRecord(original = typed, corrected = corrected)
        rememberWord(typed, corrected, separator = "", candidates = listOf(corrected, typed))
    }

    /** Counts toward typing statistics, never while incognito (a password field, or the toggle). */
    private inline fun countStat(event: dev.omakey.core.stats.TypingStatsPreferences.() -> Unit) {
        if (incognitoPreferences.incognito.value) return
        typingStats?.event()
    }

    private fun onDeleteCharacter() {
        lastDeletionAtMs = uptimeMillis()
        spaces.settle()
        if (translit.isComposing && translit.backspace(::translitCandidates)) {
            if (translit.isComposing) showTranslitStrip() else refreshSuggestions()
            return
        }
        // Any backspace at all retracts the staged word — see [pendingLearn] for why this is
        // deliberately broader than "a backspace that touches it".
        discardPendingLearn()
        // A non-empty selection (e.g. after "Select all") always takes priority over the normal
        // one-character-back deletion — deleteSurroundingText is relative to the cursor and
        // doesn't know about an active selection at all, so without this check, backspacing with
        // everything selected would just nibble one character next to the cursor instead of
        // clearing the selection the way every other text editor on the platform does.
        if (textEditor.hasSelection()) {
            forgetCorrectionMemory()
            retypeWatch.reset()
            settleLiveWord()
            undoHistory.breakCoalescing()
            words.clearBuffer()
            // Read before deleting, and recorded as one step for the whole selection however big
            // it is — "backspace over a selection" is one gesture, so it is one undo.
            val deleted = textEditor.selectedText()
            textEditor.deleteSelection()
            if (!deleted.isNullOrEmpty()) pushUndo(TextEdit(removed = deleted))
            refreshSuggestionsAfterSelectionDeleted()
            return
        }
        val record = lastAutocorrect
        if (record != null && words.isBufferEmpty) {
            // First backspace immediately after an autocorrect swap (the buffer was cleared by
            // the boundary commit that triggered it) reverts to what was actually typed — same
            // convention as Gboard/iOS — instead of just deleting one character of the "fixed"
            // word. +1 accounts for the single separator char (space/punctuation/newline) always
            // committed right after the corrected word by whichever boundary triggered this.
            lastAutocorrect = null
            undoHistory.breakCoalescing()
            // The separator is whatever ended the word (a space, punctuation, a newline), not
            // assumed to be one character; and if the text isn't the correction any more, this is
            // an ordinary backspace instead.
            if (textEditor.replaceBefore(record.corrected + words.boundarySeparator, record.original)) {
                revertedWord = record.original
                noteSlip(record.original, record.corrected, dev.omakey.core.stats.TypingSlip.UNDONE)
                words.replaceBuffer(record.original)
                // The fix is on the undo stack: the word typed now takes its place there.
                pendingSelectionReplacement = record.corrected + words.boundarySeparator
                rereadContext()
                forgetWordAt(record.original)
                refreshSuggestions()
                return
            }
        }
        forgetCorrectionMemory()
        watchDeletion()
        if (words.isBufferNotEmpty) {
            // Backspacing within a word still open for editing — absorbed into whichever
            // Inserted undo step that word eventually becomes on its own word boundary; not
            // independently undoable mid-word, same as before.
            words.deleteLastBufferedChar()
            undoHistory.breakCoalescing()
            textEditor.deleteCharacterBackward()
            refreshSuggestionsAfterDeletion()
            return
        }
        // Buffer already empty — this backspace removes a character from already-committed
        // text (the single most common backspace usage: erasing the end of a finished
        // sentence), previously untracked by undo entirely. Read the character before deleting
        // it, then record (and coalesce with any immediately preceding run of the same kind —
        // see [UndoHistory.recordBackspace]) so Ctrl+Z-style undo can restore it.
        settleLiveWord()
        recordPlainCharDelete(textEditor.deleteCharacterBackward())
        refreshSuggestionsAfterDeletion()
    }

    /** Records one plain single-character backspace into already-committed text (the final branch
     * of [onDeleteCharacter]). [UndoHistory.recordBackspace] merges consecutive ones into a single
     * step; every other action that mutates text or moves the cursor calls
     * [UndoHistory.breakCoalescing], so the merge only continues across an unbroken run of exactly
     * this kind of backspace. */
    private fun recordPlainCharDelete(removed: String) {
        if (fieldSensitive || removed.isEmpty()) return // see pushUndo: nothing from a password field is kept
        undoHistory.recordBackspace(removed)
        _uiState.update { it.copy(canUndo = undoHistory.canUndo, canRedo = undoHistory.canRedo) }
    }

    /**
     * Whether a delete right now would remove anything: a selection, a word being
     * transliterated, or text before the cursor. Held Backspace and swipe-and-hold delete check
     * it before each repeat, so they stop (and stop vibrating) once the field is empty instead of
     * buzzing on at nothing — reported on a Galaxy S25 Ultra.
     */
    /** The Backspace slide in progress: the cursor it started from, how far back each step
     * reaches ([TextEditor.wordStepsBackward], or by the letter), and how many are highlighted. Null when none. */
    private class BackspaceSlide(val cursor: Int, val steps: IntArray, var count: Int = 0)
    private var backspaceSlide: BackspaceSlide? = null

    /**
     * Starts a Backspace slide (hold Backspace and slide left; Reddit 2026-12-20):
     * false, and nothing changes, when there is nothing before the cursor to highlight, text is
     * already selected, or a word is being transliterated (its composing text isn't the field's).
     */
    fun beginBackspaceSelect(): Boolean {
        if (translit.isComposing || textEditor.hasSelection() || backspaceSlide != null) return false
        val steps = if (_uiState.value.gestureSettings.backspaceSlideLetters) {
            textEditor.letterStepsBackward(BACKSPACE_SLIDE_MAX_LETTERS)
        } else {
            textEditor.wordStepsBackward(BACKSPACE_SLIDE_MAX_WORDS)
        }
        if (steps.isEmpty()) return false
        backspaceSlide = BackspaceSlide(selectionEndPos, steps)
        return true
    }

    /** Highlights the last [steps] words (or letters, see `backspaceSlideLetters`) before where
     * the slide started (none at 0). True when the highlight changed, for a tick. */
    fun backspaceSelectSteps(steps: Int): Boolean {
        val slide = backspaceSlide ?: return false
        val count = steps.coerceIn(0, slide.steps.size)
        if (count == slide.count) return false
        slide.count = count
        val start = if (count == 0) slide.cursor else slide.cursor - slide.steps[count - 1]
        textEditor.setSelection(start, slide.cursor)
        return true
    }

    /** Ends the slide: deletes the highlighted text as one backspace (one undo step), or with
     * [delete] false, or nothing highlighted, puts the cursor back. True when it deleted. */
    fun endBackspaceSelect(delete: Boolean): Boolean {
        val slide = backspaceSlide ?: return false
        backspaceSlide = null
        if (delete && slide.count > 0) {
            onKeyTap(SpecialKeyCode.BACKSPACE)
            return true
        }
        if (slide.count > 0) textEditor.setSelection(slide.cursor, slide.cursor)
        // The selection changes the slide made were held back from the bar; settle it now.
        refreshSuggestions()
        return false
    }

    fun canDeleteBackward(): Boolean =
        translit.isComposing || textEditor.hasSelection() || textEditor.textBeforeCursor(1).isNotEmpty()

    private fun onDeleteWord() {
        lastDeletionAtMs = uptimeMillis()
        spaces.settle()
        discardPendingLearn()
        forgetCorrectionMemory()
        settleLiveWord()
        undoHistory.breakCoalescing()
        words.clearBuffer()
        watchDeletion()
        // A word being transliterated is composing text the session still owns — see
        // [TransliterationSession.discard] for why deleting around the cursor brought it back.
        if (translit.isComposing) {
            val shown = translit.discard().orEmpty()
            if (shown.isNotEmpty()) pushUndo(TextEdit(removed = shown))
            refreshSuggestionsAfterDeletion()
            return
        }
        // Same selection-takes-priority rule as onDeleteCharacter() — swipe-left with everything
        // selected should clear the selection, not just delete one word next to the cursor.
        if (textEditor.hasSelection()) {
            val deleted = textEditor.selectedText()
            textEditor.deleteSelection()
            if (!deleted.isNullOrEmpty()) pushUndo(TextEdit(removed = deleted))
            refreshSuggestionsAfterSelectionDeleted()
            return
        }
        // Off by default: a space after the word goes in the same swipe as the word, so "hello my
        // name is " and "hello my name is" both become "hello my name ". With "Count space as its
        // own swipe" on, a trailing whitespace character is a swipe of its own first (one per
        // swipe for several), the word the next swipe.
        val spaceIsOwnStep = _uiState.value.gestureSettings.swipeLeftSpaceIsOwnStep
        if (spaceIsOwnStep && textEditor.textBeforeCursor(1).lastOrNull()?.isWhitespace() == true) {
            val deletedChar = textEditor.textBeforeCursor(1)
            textEditor.deleteCharacterBackward()
            pushUndo(TextEdit(removed = deletedChar))
            refreshSuggestionsAfterDeletion()
            return
        }
        // Read before deleting — deleteWordBackward() doesn't report what it removed, and undo
        // needs the *exact* text back (including whatever whitespace deleteWordBackward's own
        // scan consumes with it — a plain wordAtCursor().word would silently drop that on undo,
        // a real bug) to retype it precisely.
        val deletedText = textEditor.wordBackwardDeletionPreview()
        textEditor.deleteWordBackward()
        if (!deletedText.isNullOrEmpty()) pushUndo(TextEdit(removed = deletedText))
        refreshSuggestionsAfterDeletion()
    }

    /** Deleting a word/character can leave the cursor sitting right after a *previously*
     * committed word instead of at an empty/ordinary typing position — e.g. "okay i wont do "
     * with "do" deleted leaves "okay i wont " with nothing in the [WordTracker] buffer. Plain
     * [refreshSuggestions] only reacts to [WordTracker.lastCommitted] (typing-order bookkeeping that a
     * deletion doesn't update) or the still-open buffer, so it would otherwise show nothing for
     * "wont" here — this instead derives the word actually sitting before the cursor straight
     * from the live text (via [TextEditor.wordBeforeCursor], same "don't trust typing-order
     * bookkeeping" approach [onCursorMoved] uses for the analogous tap-into-a-word case) and
     * offers alternatives for it in [CorrectionApplyMode.RETROACTIVE] mode, so swipe-down/up
     * cycling works immediately after a delete, not just after normal typing.
     *
     * A panel's backspace (the emoji panel's) goes through [onDeleteCharacter] like the key does
     * ([extensionHost]), so it gets here too: a raw delete that skipped this once left the last
     * word's suggestions showing, stale, after deleting all text with the panel open. */
    /** The two finished words before the cursor, read again after an edit that wasn't typing: the
     * guesses after an undo or a deleted word followed a word no longer there (2026-12-30). */
    private fun rereadContext() {
        val live = words.bufferedWord
        val before = textEditor.textBeforeCursor(CONTEXT_CHARS)
        if (!before.endsWith(live)) return
        val finished = before.dropLast(live.length)
        val found = dev.omakey.core.input.WordTracker.wordsOf(finished, profile::isWordChar, autocorrectIndex::isKnown)
        words.apostropheOpen = finished.lastOrNull()?.let { it in dev.omakey.core.input.WordTracker.APOSTROPHES } == true &&
            finished.getOrNull(finished.length - 2)?.let(profile::isWordChar) == true
        words.restoreContext(found.lastOrNull(), found.getOrNull(found.size - 2))
    }

    private fun refreshSuggestionsAfterDeletion() {
        // Not every branch below reaches refreshSuggestions: "hi @@" + backspace left the offer for
        // "@@" up over "hi @", and tapping it deleted the wrong text.
        updateSnippetOffer()
        // Deleting the "." of ". " removes the reason for an automatic capital; deleting back to
        // the start of the field adds one.
        reevaluateAutoCapitalize()
        clearWordFix()
        // See tryShowCalculatorResult()'s own doc — backspacing away just the applied result of
        // "12+7=19" leaves the cursor sitting right after "12+7=" again, which should show the
        // calculator suggestion again rather than falling through to plain word logic.
        if (tryShowCalculatorResult()) return
        rereadContext()
        if (words.isBufferNotEmpty) {
            refreshSuggestions()
            return
        }
        // The space after "pack" backspaced away: typing goes on with "pack" (see [resumableWord]).
        resumableWord = textEditor.wordAtCursor()?.takeIf { it.charsAfterCursor == 0 }?.word
        if (textEditor.wordBeforeCursor() == null) {
            refreshSuggestions()
            return
        }
        if (!focusWordBeforeCursor(singleSpaceOnly = false)) refreshPlainPrediction()
    }

    /** [refreshSuggestionsAfterDeletion], unless the selection ended inside a word: what is left
     * before the cursor is then a piece of a word, with no choices of its own. */
    private fun refreshSuggestionsAfterSelectionDeleted() {
        if (cursorInsideWord()) refreshSuggestions() else refreshSuggestionsAfterDeletion()
    }

    /**
     * Puts the word before the cursor in focus with its choices on the bar, for a word the typing
     * bookkeeping isn't tracking (a deletion left the cursor after it, or the app reset its text).
     * Set directly, not via refreshSuggestions(), which goes by words.lastCommitted — exactly what
     * doesn't match here. False, changing nothing, when there's no such word or it has no choices.
     * A word that was corrected comes back as it was then ([focusRememberedWord]).
     *
     * @param singleSpaceOnly only a word right before the cursor or one space before it: a swipe
     *   must not reach back over a line break or punctuation to a word typed long ago.
     */
    private fun focusWordBeforeCursor(singleSpaceOnly: Boolean): Boolean {
        val wordBeforeCursor = textEditor.wordBeforeCursor() ?: return false
        rereadContext()
        if (singleSpaceOnly && wordBeforeCursor.separator !in setOf("", " ")) return false
        if (focusRememberedWord()) return true
        // The "t" of "don't" is not a word with choices of its own.
        if (words.lastCommittedCased?.endsWith("'" + wordBeforeCursor.word) == true) return false
        updateEmojiSuggestions(wordBeforeCursor.word)
        val alternatives = wordAlternatives(wordBeforeCursor.word)
        if (alternatives.isEmpty()) return false
        activeCorrection = ActiveCorrection(
            mode = CorrectionApplyMode.RETROACTIVE,
            originalWord = wordBeforeCursor.word,
            shownText = wordBeforeCursor.word,
            occupiedBefore = wordBeforeCursor.word.length,
            occupiedAfter = 0,
            separator = wordBeforeCursor.separator,
        )
        // Guesses still being looked up would land on the bar as this word's choices.
        refreshJob?.cancel()
        suggestionCycleIndex = -1
        _uiState.update { it.copy(suggestions = alternatives, suggestionsAreCandidates = true, firstSuggestionKind = SuggestionKind.CORRECTION) }
        refreshNextWords()
        return true
    }

    /**
     * Puts the word before the cursor in focus as it was when it was corrected: what was typed for
     * it, the same choices, and the one showing. False when it isn't a word [wordMemory] knows.
     *
     * [lastAutocorrect] stays unset, so the next backspace deletes a character.
     */
    private fun focusRememberedWord(): Boolean {
        val text = textBeforeForMemory()
        val separator = text.takeLastWhile { !profile.isWordChar(it) }
        val remembered = wordMemory.find(text, separator) ?: return false
        if (separator.isEmpty() && cursorInsideWord()) return false
        updateEmojiSuggestions(remembered.shown)
        val active = ActiveCorrection(
            mode = CorrectionApplyMode.RETROACTIVE,
            originalWord = remembered.typed,
            shownText = remembered.shown,
            occupiedBefore = remembered.shown.length,
            occupiedAfter = 0,
            separator = separator,
            cameBackTo = true,
        )
        activeCorrection = active
        refreshJob?.cancel()
        suggestionCycleIndex = remembered.index
        val revert = remembered.typed.takeIf { it != remembered.shown }
        show(SuggestionComposer.Suggestions(remembered.candidates, fromCorrection = true), revert = revert)
        // Typing went on before its choices were looked up: only the correction and the typo are known.
        if (remembered.index == 0 && remembered.candidates.size <= 2) {
            refreshJob = scope.launch {
                val result = suggestionComposer.forAutocorrectedWord(remembered.typed, remembered.shown, words.previousToLastCommitted)
                if (activeCorrection === active && suggestionCycleIndex == 0) {
                    show(result, revert = revert)
                    rememberCorrection(active)
                }
            }
        }
        return true
    }

    private fun textBeforeForMemory(): String = textEditor.textBeforeCursor(WordMemory.READ_CHARS)

    /** Whether a word character follows the cursor: what is before it may be a piece of a word. */
    private fun cursorInsideWord(): Boolean =
        dev.omakey.core.input.WordFragment.touchesWord("", textEditor.textAfterCursor(1), profile::isWordChar)

    /** Whether the word the cursor sits right after is one [focusRememberedWord] has in focus. */
    private fun rememberedWordInFocus(): Boolean {
        val active = activeCorrection ?: return false
        if (active.mode != CorrectionApplyMode.RETROACTIVE || active.separator.isNotEmpty()) return false
        val remembered = wordMemory.find(textBeforeForMemory(), separator = "") ?: return false
        return active.originalWord == remembered.typed && active.shownText == remembered.shown
    }

    /** Remembers the finished word [active] describes, with the choices on the bar. */
    private fun rememberCorrection(active: ActiveCorrection) {
        // The calculator's answer is not a word.
        if (active.appliedAs.isNotEmpty()) return
        rememberWord(active.originalWord, active.shownText, active.separator, _uiState.value.suggestions)
    }

    private fun rememberWord(typed: String, shown: String, separator: String, candidates: List<String>) {
        // As pushUndo: nothing typed in a password field (or omakey's own screens) is kept.
        if (fieldSensitive) return
        wordMemory.remember(textBeforeForMemory(), separator, typed, shown, candidates)
    }

    private fun forgetWordAt(word: String, separator: String = "") =
        wordMemory.forget(textBeforeForMemory(), separator, word)

    /** [focusWordBeforeCursor] for a finished word the dictionary doesn't know, one space back: it
     * wants fixing, where after a known word the bar guesses the next one. "myslef " said "No
     * other spellings" without looking, once the cursor had been on it (developer, 2026-12-27). */
    private fun focusUnknownWordBeforeCursor(): Boolean {
        if (words.isBufferNotEmpty) return false
        val before = textEditor.wordBeforeCursor() ?: return false
        if (before.separator != " " || autocorrectIndex.isKnown(before.word)) return false
        return focusWordBeforeCursor(singleSpaceOnly = true)
    }

    /**
     * Drops everything that describes a word in progress, for an edit that puts text on screen
     * which the typing-order bookkeeping cannot account for — a paste, an extension insertion, an
     * undo. None of it describes the new text, and leaving any of it set makes the next correction
     * act on a word that is no longer where it thinks.
     *
     * Note this deliberately does *not* clear the committed-word history: the text before the
     * insertion point is unchanged, so it is still valid context for prediction. That is the
     * difference between this and [WordTracker.clear], which a new field warrants and this does
     * not.
     */
    private fun resetTypingState() {
        spaces.settle()
        // A caller that changed the text settled the word being typed first.
        pendingSelectionReplacement = null
        words.clearBuffer()
        resumableWord = null
        activeCorrection = null
        forgetCorrectionMemory()
    }

    /** Forgets that an autocorrect just happened, and that one was just reverted — so the next
     * backspace can't undo a swap that is no longer the most recent thing to have occurred, and
     * the next word boundary can't re-apply a correction the user already rejected. Cycling stops
     * too, since the candidate list it indexes into is about to be replaced. */
    private fun forgetCorrectionMemory() {
        lastAutocorrect = null
        revertedWord = null
        suggestionCycleIndex = -1
    }

    /**
     * Text that was selected when the user started typing over it, and so was replaced by the
     * first keystroke. The replacement isn't recorded on its own: it is folded into the undo step of
     * the word typed in its place ([takeSelectionReplacement]), so one undo removes that word and
     * puts the selection back — what every desktop editor does. Real bug, fixed: select all, type,
     * undo only removed the new word and the old text was gone for good.
     */
    private var pendingSelectionReplacement: String? = null

    /** From [onSelectionChanged]; lets a keystroke skip the `getSelectedText` IPC round-trip when
     * nothing is selected, which is nearly always. */
    private var selectionActive = false

    /** The app the field belongs to: which markup, if any, [styleSelection] writes. */
    private var fieldPackage: String? = null

    /**
     * Bold, italic or strikethrough for the selection, or off again when it already has it — in
     * the app's own markup where it has one, Unicode letters elsewhere ([dev.omakey.core.edit.TextStyling]).
     * The result stays selected, so a second style can follow and a second tap undoes the first.
     */
    fun styleSelection(style: dev.omakey.core.edit.TextStyling.Style) {
        if (!selectionActive) return
        val selected = textEditor.selectedText()?.takeIf { it.isNotEmpty() } ?: return
        val styled = dev.omakey.core.edit.TextStyling.apply(selected, style, dev.omakey.core.edit.TextStyling.markupFor(fieldPackage))
        if (styled == selected) return
        textEditor.replaceSelectionKeepingIt(selectionStartPos, styled)
        pushUndo(TextEdit(removed = selected, inserted = styled))
        undoHistory.breakCoalescing()
        _uiState.update { it.copy(canUndo = undoHistory.canUndo, canRedo = undoHistory.canRedo) }
    }

    /** The selection's absolute bounds from [onSelectionChanged] (start <= end). */
    private var selectionStartPos = 0
    private var selectionEndPos = 0

    /** The tab the strip showed before a selection switched it to Tools, or null when the strip
     * wasn't switched (or the user has since picked a tab themselves, which then stays). */
    private var tabBeforeSelection: TopStripTab? = null

    /** The page the bar showed before a colon search turned it to Suggestions, or null when it
     * wasn't turned (or the user has since picked a page, which then stays). */
    private var tabBeforeColonEmoji: TopStripTab? = null

    /** The user picked a page during the colon search on screen: it stays until that search ends. */
    private var pageChosenDuringColonEmoji = false

    /**
     * ":smil" shows its emoji on the Suggestions page, so a colon search turns the bar there from
     * whichever page was open, and its end turns it back: an emoji picked, a space, backspacing
     * past it, the cursor moved, a selection, another field (each refreshes the bar, which calls
     * this). Never written to preferences. Only the colon search turns it: an ordinary word's
     * choices stay on the keys and the bar stays put (6a2cdad). A selection's Tools page comes first.
     */
    private fun syncColonEmojiPage() {
        val state = _uiState.value
        val searching = colonEmojiWord != null && words.bufferedWord == colonEmojiWord && !selectionActive
        if (searching) {
            if (!pageChosenDuringColonEmoji && tabBeforeColonEmoji == null && tabBeforeSelection == null &&
                state.topStripTab != TopStripTab.SUGGESTIONS &&
                TopStripTab.SUGGESTIONS in state.topStripPages && searchField == null
            ) {
                tabBeforeColonEmoji = state.topStripTab
                _uiState.update { it.copy(topStripTab = TopStripTab.SUGGESTIONS) }
            }
        } else {
            pageChosenDuringColonEmoji = false
            val back = tabBeforeColonEmoji ?: return
            tabBeforeColonEmoji = null
            if (_uiState.value.topStripTab == TopStripTab.SUGGESTIONS && back in _uiState.value.topStripPages) {
                _uiState.update { it.copy(topStripTab = back) }
            }
        }
    }

    /** The pending [showToolsWhileSelecting] switch, waiting for the selection to hold. */
    private var selectionToolsJob: Job? = null

    /**
     * While text is selected the strip shows the Tools page — Cut, Copy, Paste are what a selection
     * is for — and goes back to what it showed once the selection ends. Only from Suggestions, and
     * only when the Tools page is switched on; never written to preferences, so the user's own
     * choice of tab is what the next field opens on.
     *
     * Only once the selection (or its end) has held for [SELECTION_SETTLE_MS]: an accessibility
     * service such as Grammarly's selects text and collapses it again many times a second as it
     * reads a field, and switching on each one made the strip flicker between Suggestions and
     * Tools (report with video, 2026-12-17). A selection made by hand lasts far longer.
     * [immediately] is for a new field, where there is nothing to wait for.
     */
    private fun showToolsWhileSelecting(selecting: Boolean, immediately: Boolean = false) {
        selectionToolsJob?.cancel()
        selectionToolsJob = null
        // Nothing would change: no timer, so ordinary typing (a selection change per keystroke)
        // starts none.
        if (selecting == (tabBeforeSelection != null)) return
        if (immediately) {
            applyToolsForSelection(selecting)
            return
        }
        selectionToolsJob = scope.launch {
            delay(SELECTION_SETTLE_MS)
            selectionToolsJob = null
            // Checked again: the field's latest word on it, not the one that started the wait.
            if (selectionActive == selecting) applyToolsForSelection(selecting)
        }
    }

    private fun applyToolsForSelection(selecting: Boolean) {
        val state = _uiState.value
        if (selecting) {
            if (tabBeforeSelection == null && state.topStripTab == TopStripTab.SUGGESTIONS &&
                TopStripTab.TOOLS in state.topStripPages && searchField == null
            ) {
                tabBeforeSelection = state.topStripTab
                _uiState.update { it.copy(topStripTab = TopStripTab.TOOLS) }
            }
        } else {
            val back = tabBeforeSelection ?: return
            tabBeforeSelection = null
            if (_uiState.value.topStripTab == TopStripTab.TOOLS) _uiState.update { it.copy(topStripTab = back) }
        }
    }

    /**
     * Shift with text selected: the selection's case goes lowercase → Title → UPPER
     * ([SelectionCase]) and stays selected, as one undo step. False when there is nothing to do it
     * to, so Shift does what it normally does.
     */
    private fun cycleSelectionCase(): Boolean {
        if (!selectionActive || !profile.hasCase) return false
        val selected = textEditor.selectedText()?.takeIf { it.isNotEmpty() } ?: return false
        val javaLocale = java.util.Locale.forLanguageTag(locale().id.replace('_', '-'))
        val next = SelectionCase.next(selected, javaLocale) ?: return false
        textEditor.replaceSelectionKeepingIt(selectionStartPos, next)
        pushUndo(TextEdit(removed = selected, inserted = next))
        undoHistory.breakCoalescing()
        _uiState.update { it.copy(canUndo = undoHistory.canUndo, canRedo = undoHistory.canRedo) }
        return true
    }

    private fun captureSelectionBeingReplaced() {
        if (!selectionActive) return
        val selection = textEditor.selectedText()?.takeIf { it.isNotEmpty() } ?: return
        settleLiveWord()
        words.clearBuffer()
        pendingSelectionReplacement = selection
        selectionActive = false
    }

    private fun takeSelectionReplacement(): String =
        pendingSelectionReplacement.orEmpty().also { pendingSelectionReplacement = null }

    /**
     * Puts the word being typed on the undo stack as it stands, with whatever it was typed over,
     * before something else changes the text. The steps on the stack must add up to the text
     * exactly: undo takes back a number of characters, and one unrecorded word made it take back
     * the wrong ones (found by the full typing check, 2026-12-30).
     */
    private fun settleLiveWord() {
        val word = if (translit.isComposing) "" else words.bufferedWord
        val removed = pendingSelectionReplacement.orEmpty()
        pendingSelectionReplacement = word.ifEmpty { null }
        if (word != removed) pushUndo(TextEdit(removed = removed, inserted = word))
    }

    private fun pushUndo(event: TextEdit) {
        // Nothing typed in a password field (or omakey's own screens) is kept for undo: the history
        // would otherwise hold the password, character by character. It starts empty for each field.
        if (fieldSensitive) return
        undoHistory.record(event)
        // Every caller except recordPlainCharDelete's own path wants coalescing off; UndoHistory
        // handles that itself, so there is nothing to repeat at each call site.
        _uiState.update { it.copy(canUndo = undoHistory.canUndo, canRedo = undoHistory.canRedo) }
    }

    /** Reverses the most recent tracked text edit — see [TextEdit]'s doc for exactly what's
     * covered. Puts back the *exact* recorded text (which already includes the real
     * separator/whitespace involved), so undo/redo round-trip losslessly instead of the old
     * scheme's hardcoded-space assumption. */
    fun undo() {
        lastDeletionAtMs = uptimeMillis()
        // A word still being typed is not on the undo stack yet: record it first, or undo would
        // skip over it and apply an older step at the wrong place in the text.
        if (translit.isComposing) {
            commitTranslit(separator = "")
        } else if (words.bufferLength > 0) {
            flushWordBuffer()
        } else {
            settleLiveWord()
        }
        val event = undoHistory.undo() ?: return
        collapseSelectionToEnd()
        if (historyIsOutOfDate(event.inserted)) return
        textEditor.replaceBackward(event.inserted.length, event.removed)
        afterUndoOrRedo()
    }

    fun redo() {
        lastDeletionAtMs = uptimeMillis()
        val event = undoHistory.redo() ?: return
        collapseSelectionToEnd()
        if (historyIsOutOfDate(event.removed)) return
        textEditor.replaceBackward(event.removed.length, event.inserted)
        afterUndoOrRedo()
    }

    /**
     * Whether the text before the cursor isn't [expected], what the step about to be undone or
     * redone left there: the cursor moved or the app changed its text. Going on would take away other
     * letters, so the history is dropped instead. An app that can't say, or says less than was
     * asked for (a long paste), is believed as far as it goes.
     */
    private fun historyIsOutOfDate(expected: String): Boolean {
        val there = textEditor.textBeforeCursor(expected.length)
        if (there.isEmpty() || expected.endsWith(there)) return false
        undoHistory.clear()
        afterUndoOrRedo()
        return true
    }

    /** Undo and redo replace the text just before the cursor. With a selection up (Shift just
     * changed its case, and the case change is what's being undone) "before the cursor" would mean
     * before the selection, so the cursor is put at its end first — where that edit ended. */
    private fun collapseSelectionToEnd() {
        if (!selectionActive) return
        textEditor.setSelection(selectionEndPos, selectionEndPos)
        selectionActive = false
    }

    /** Undo and redo land the cursor somewhere the typing-order bookkeeping can no longer describe,
     * so all of it is dropped and suggestions are re-derived from the live text instead. */
    private fun afterUndoOrRedo() {
        discardPendingLearn()
        _uiState.update { it.copy(canUndo = undoHistory.canUndo, canRedo = undoHistory.canRedo) }
        resetTypingState()
        undoHistory.breakCoalescing()
        refreshSuggestionsAfterDeletion()
    }

    /**
     * Ends the word in progress, and lets the personal model learn from it.
     *
     * Implicit learning was previously removed outright, because it used to mark every finished
     * word "known" — including uncaught typos, which then became **immune to correction forever**
     * (confirmed on a device). It is safe again only because [PersonalLanguageModel] separates the
     * two consequences that were conflated: a word picked up here influences *ranking*
     * immediately but earns *correction immunity* only after several separate uses, while an
     * explicit swipe-up save still earns it at once. A typo is a slip, and slips don't reliably
     * repeat.
     *
     * Skipped entirely while incognito (a password field, or the user's own toggle), and skipped
     * for a word autocorrect has just rewritten — [lastAutocorrect] means what is on screen is the
     * engine's guess, not a word the user chose, and learning from it would let the engine
     * reinforce its own corrections.
     *
     * The learn is **deferred**, not performed here — see [pendingLearn].
     */
    private fun flushWordBuffer(separator: String = "") {
        suggestionCycleIndex = -1
        resumableWord = null
        lastWordEndAtMs = uptimeMillis()
        val keptOverCorrection = keepingRevertedWord
        keepingRevertedWord = false
        // The "don" waiting to be learned was only the start of "don't".
        if (words.isBufferNotEmpty && words.beforeApostrophe != null) discardPendingLearn()
        val committed = words.commitBufferedWord()
        if (committed == null) {
            // "we' meet": a space or mark after the apostrophe, so no "we'll" follows it.
            words.apostropheOpen = false
            // No word ends here: the mark or space is a step of its own, with whatever it was typed over.
            pushUndo(TextEdit(removed = takeSelectionReplacement(), inserted = separator))
            return
        }
        val word = committed.word
        watchFinishedWord()
        previousLeftAsTyped = lastLeftAsTyped
        lastLeftAsTyped = word.takeIf { words.lastCommittedCased == word && lastAutocorrect == null && !keptOverCorrection && it != pickedWord && it != colonEmojiWord }
        pickedWord = null
        if (lastAutocorrect?.corrected != word) forgetWordAt(word, separator)
        countStat { wordTyped() }
        // Merged with the selection it was typed over, so one undo puts the old text back.
        pushUndo(TextEdit(removed = takeSelectionReplacement(), inserted = word + separator))
        // Whatever was staged at the previous word boundary has now survived an entire further
        // word without being deleted or corrected, so it counts as deliberate.
        commitPendingLearn()
        // Read whole: "don't" ends as its "t".
        val pairedWith = typedRightAfter(committed.previousWord, words.lastCommitted)
        pendingLearn = if (incognitoPreferences.shouldLearn() && lastAutocorrect == null &&
            profile.isWordOrHyphenated(word) && word != colonEmojiWord
        ) {
            // The word before this one, read before the commit shifted it — see
            // [WordTracker.commitWord] for why that comes back from the call rather than being
            // read off a field afterwards.
            PendingLearn(word = word, previousWord = committed.previousWord, keptOverCorrection = keptOverCorrection, follows = pairedWith, whole = words.lastCommitted)
        } else {
            null
        }
    }

    /**
     * A word that has been committed to the text but not yet offered to the personal model.
     *
     * Learning used to happen the instant a word boundary was crossed, which meant the keyboard
     * recorded words the user visibly rejected a moment later. Type "shoukd", press space, notice
     * it, backspace and retype: "shoukd" had already been learned on the space, and nothing
     * afterwards took it back. Same for fixing it by tapping a suggestion. It never earned
     * correction immunity — [PersonalLanguageModel.IMPLICIT_TRUST_THRESHOLD] takes three uses for
     * that, and that part was working — but it did pick up a ranking boost and it did show up in
     * Settings' "Learned words" list, which is what makes it look like the keyboard is memorising
     * typos. It is.
     *
     * So a word now has to *survive* to be learned. It is staged here at its own word boundary and
     * only handed to the model at the **next** one, by which point the user has typed a whole
     * further word without going back to fix it. Anything that suggests the word was not what they
     * meant — a backspace, a word delete, accepting a suggestion for it, an undo, leaving the
     * field — discards the staged word instead ([discardPendingLearn]).
     *
     * Deliberately conservative: a backspace anywhere discards the staged word, even one nowhere
     * near it. Failing to learn costs nothing (the word is learned the next time it is typed
     * cleanly) while learning a rejected word is the bug being fixed, so the asymmetry is the right
     * way round.
     *
     * This is the same shape as AOSP's `UserHistoryDictionary`, which is permissive about *adding*
     * (`FREQUENCY_FOR_TYPED = 2`) but makes entries prove themselves before they stick, via a
     * forgetting curve and a validity flag that decide whether a given entry is even persisted.
     * Neither Gboard nor iOS publishes its thresholds, so there is no number to copy from them —
     * what is copyable is the principle, which all of them share: one keystroke is not evidence.
     */
    private data class PendingLearn(
        val word: String,
        val previousWord: String?,
        /**
         * Autocorrect replaced this word and the user put it back (backspace or swipe), then
         * finished it unchanged. Learned at once ([PredictionEngine.recordKeptOverCorrection])
         * instead of counting as one of the three uses an ordinary word needs.
         *
         * Without this a word autocorrect gets wrong could never be learned by typing: every use
         * was rewritten, so none counted, and the user had to undo the same correction ("Rohan" →
         * "than") every time until they found the swipe-up save. Still staged like any other
         * word, so a backspace or correction before the next word cancels it.
         */
        val keptOverCorrection: Boolean = false,
        /** The word right before it in the same sentence: the pair is learned too. */
        val follows: String? = null,
        val whole: String? = word,
        /** Picked from the bar: nothing to learn about the word itself, only what it follows. */
        val picked: Boolean = false,
    )

    /**
     * [previous], if the text really reads "previous word" at the cursor, and null for anything
     * else: a full stop or line between them, a cursor that moved, an app that rewrote the text.
     * What isn't certain is not learned.
     */
    private fun typedRightAfter(previous: String?, word: String?): String? {
        if (previous.isNullOrEmpty() || word.isNullOrEmpty() || !incognitoPreferences.shouldLearn()) return null
        val pair = "$previous $word"
        val text = profile.casing.lower(textEditor.textBeforeCursor(pair.length + PAIR_MARGIN).replace('\u2019', '\''))
            .trimEnd { !profile.isWordChar(it) }
        if (!text.endsWith(pair)) return null
        val before = text.getOrNull(text.length - pair.length - 1)
        return previous.takeIf { before == null || !(profile.isWordChar(before) || before.isDigit() || before == '\'') }
    }

    private var pendingLearn: PendingLearn? = null

    private fun commitPendingLearn() {
        val pending = pendingLearn ?: return
        pendingLearn = null
        // Re-checked rather than trusted from staging time: the user may have switched the keyboard
        // into incognito in between, and a word typed before that flag went up is still a word they
        // don't want recorded.
        if (!incognitoPreferences.shouldLearn()) return
        scope.launch {
            if (pending.follows != null && pending.whole != null) predictionEngine.recordWordPair(pending.follows, pending.whole)
            if (pending.picked) return@launch
            if (pending.keptOverCorrection) {
                predictionEngine.recordKeptOverCorrection(pending.word)
            } else {
                predictionEngine.recordAcceptedWord(pending.word, pending.previousWord)
            }
        }
    }

    /** Drops the staged word — the user did something that suggests it wasn't what they meant. See
     * [pendingLearn]. */
    private fun discardPendingLearn() {
        pendingLearn = null
    }

    /** A tap while caps lock is engaged turns it off entirely (back to lowercase) — standard
     * mobile keyboard convention — rather than just toggling the one-shot [KeyboardUiState.shiftOn]
     * underneath it, which would leave caps lock's own flag stuck on. See [enableCapsLock] for how
     * caps lock gets turned on in the first place (long-press, not a tap). */
    private fun toggleShift() {
        val state = _uiState.value
        val now = uptimeMillis()
        val doubleTap = now - lastShiftTapAtMs <= DOUBLE_TAP_SHIFT_MS
        lastShiftTapAtMs = now
        when {
            state.capsLockOn -> releaseShift()
            // Second tap of a double tap: the first turned one-shot shift on, this one latches it —
            // the same gesture iOS and Gboard use, alongside the long-press that already existed.
            state.shiftOn && doubleTap -> engageShift(capsLock = true)
            state.shiftOn -> releaseShift()
            else -> engageShift(capsLock = false)
        }
    }

    private var lastShiftTapAtMs = 0L

    /** Long-press on shift (see the gesture handling in `KeyGrid`) — capitalizes every letter
     * until shift is tapped again, unlike a plain tap's one-shot capitalize-next-letter. */
    fun enableCapsLock() = engageShift(capsLock = true)

    /**
     * Shift on. For a language with letter case that is only a flag — letters are uppercased as
     * they are typed. For one without, it swaps in the layout's shift layer
     * ([KeyboardLayout.shiftLayoutId]), which is what Shift means on a Devanagari keyboard.
     */
    private fun engageShift(capsLock: Boolean) {
        shiftFromAutoCapitalize = false
        val current = _uiState.value.layout
        val shiftLayer = if (profile.hasCase) null else layouts.shiftLayerOf(current)
        _uiState.update {
            it.copy(shiftOn = true, capsLockOn = capsLock, layout = shiftLayer?.let(::display) ?: it.layout)
        }
        if (capsLock) recaseStrip()
    }

    /** What [show] last put in the strip, to tell its strips from ones set elsewhere. */
    private var lastShown: List<String> = emptyList()

    /** Caps lock turned on or off: the strip already showing changes case with it — only one
     * [show] composed; a strip set another way (cursor alternatives) is left as it is. */
    private fun recaseStrip() {
        if (_uiState.value.suggestions != lastShown) return
        val words = casedForCapsLock(lastComposed.words)
        lastShown = words
        _uiState.update { it.copy(suggestions = words) }
    }

    /** Shift and caps lock off, and back from a shift layer to the layer it came from. */
    private fun releaseShift() {
        shiftFromAutoCapitalize = false
        val base = locale().letterLayout
        _uiState.update {
            val onShiftLayer = !profile.hasCase && it.layout.id == base.shiftLayoutId
            it.copy(shiftOn = false, capsLockOn = false, layout = if (onShiftLayer) display(base) else it.layout)
        }
        recaseStrip()
    }

    private fun switchLayout(layout: KeyboardLayout) {
        // Leaving the transliteration layer (to symbols, say) keeps the word as shown.
        if (translit.isComposing && !layout.transliteration) translit.abandon()
        _uiState.update { it.copy(layout = display(layout)) }
    }

    /**
     * A language switch. Anything mid-word belongs to the previous language — its buffer, its
     * pending correction, a word staged for learning — so all of it is dropped rather than carried
     * into a language it was never typed in. Text already committed is left alone.
     */
    private fun applyLocale(locale: KeyboardLocale) {
        // Which letter each long-press digit belongs to on this keyboard, for reading a digit
        // typed inside a word as the slip it usually is (DigitSlips).
        autocorrectIndex.digitLetters = dev.omakey.core.predict.DigitSlips.digitLettersOf(locale.letterLayout)
        translit.abandon()
        discardPendingLearn()
        resetTypingState()
        // Finished words are remembered in the language's own lower case (Turkish i/ı).
        words.casing = locale.profile.casing
        suggestionCycleIndex = -1
        symbolTypedInSymbolsMode = false
        _uiState.update {
            it.copy(
                layout = fieldLayout(locale),
                baseRowCount = locale.letterLayout.rows.size,
                activeLanguageId = locale.id,
                activeLetterLayoutId = locale.letterLayout.id,
                digits = locale.profile.digits,
                casing = locale.profile.casing,
                currency = locale.currency,
                shiftOn = false,
                capsLockOn = false,
                suggestions = emptyList(),
                suggestionsAreCandidates = false,
                nextWords = emptyList(),
                emojiSuggestions = emptyList(),
                firstSuggestionKind = SuggestionKind.PLAIN,
                languagePickerOpen = false,
            )
        }
    }

    fun nextLanguage() = localeController.next()

    /**
     * A swipe on the keys, offered here first: when it started on the spacebar and the "swipe the
     * spacebar to change language" setting is on (with two or more languages), it steps through
     * languages and returns true. Otherwise false, and the swipe does its usual job.
     */
    fun onSpacebarLanguageSwipe(direction: dev.omakey.core.gesture.SwipeDirection, downKeyCode: Int): Boolean {
        val state = _uiState.value
        val step = dev.omakey.core.gesture.SpacebarLanguageSwipe.step(
            direction = direction,
            downKeyCode = downKeyCode,
            enabled = state.gestureSettings.swipeSpacebarForLanguage,
            languageCount = state.languages.switchTargets(),
        ) ?: return false
        when (step) {
            dev.omakey.core.gesture.SpacebarLanguageSwipe.Step.NEXT -> localeController.next()
            dev.omakey.core.gesture.SpacebarLanguageSwipe.Step.PREVIOUS -> localeController.previous()
        }
        return true
    }

    fun selectLanguage(id: String) {
        languagePickerReturnsToQuickAccess = false
        localeController.switchTo(id)
        _uiState.update { it.copy(languagePickerOpen = false, quickAccessOpen = false) }
    }

    fun chooseLayout(layoutId: String) {
        localeController.chooseLayout(locale().id, layoutId)
    }

    /** Quick access "Compact" tile: hides the letter layout's bottom row. See [dev.omakey.core.layout.CompactMode]. */
    fun toggleCompactMode() = layoutPreferences.setCompactMode(!layoutPreferences.settings.value.compactMode)

    /** Quick access "Split" tile, closing the panel so the change is visible at once, as the
     * placement tiles do. See [dev.omakey.core.layout.SplitLayout.toggled]. */
    fun toggleSplit(screenWidthDp: Int) {
        layoutPreferences.toggleSplit(screenWidthDp)
        _uiState.update { it.copy(quickAccessOpen = false) }
    }

    /** Normal ↔ Grid, from quick access — it changes how every key is drawn, which is worth being
     * able to compare in place rather than by leaving for Settings. */
    fun toggleLayoutMode() {
        val next = if (themeRepository.layoutMode.value == dev.omakey.core.theme.LayoutMode.GRID) {
            dev.omakey.core.theme.LayoutMode.NORMAL
        } else {
            dev.omakey.core.theme.LayoutMode.GRID
        }
        themeRepository.setLayoutMode(next)
    }

    /** [fromQuickAccess]: opened from the quick-access Language tile, so closing it (system back)
     * returns there rather than dropping the user back at the keys. */
    fun openLanguagePicker(fromQuickAccess: Boolean = false) {
        languagePickerReturnsToQuickAccess = fromQuickAccess
        _uiState.update { it.copy(languagePickerOpen = true, quickAccessOpen = false) }
    }

    fun closeLanguagePicker() {
        val backToQuickAccess = languagePickerReturnsToQuickAccess
        languagePickerReturnsToQuickAccess = false
        _uiState.update { it.copy(languagePickerOpen = false, quickAccessOpen = backToQuickAccess) }
    }

    private var languagePickerReturnsToQuickAccess = false

    /**
     * The system back key while one of the keyboard's own panels is open: steps back one panel
     * (language → quick access → keys) instead of hiding the whole keyboard. Returns whether it was
     * handled; false lets the system hide the keyboard as usual.
     */
    fun onBackPressed(): Boolean {
        val state = _uiState.value
        return when {
            state.languagePickerOpen -> { closeLanguagePicker(); true }
            state.resizing -> { setResizing(false); true }
            state.quickAccessOpen -> { closeQuickAccess(); true }
            else -> false
        }
    }

    /**
     * What is actually shown for [layout]. While two or more languages are enabled, the active
     * language's letter layers carry its name on the spacebar — what tells the user which language
     * they are typing in — and, if the user swapped the emoji and language buttons, a language key
     * where the emoji key was. Stored layouts never carry either, so a single-language keyboard is
     * exactly as it was.
     */
    /** What a field opens on in [locale]: its number pad, or the letters. */
    private fun fieldLayout(locale: KeyboardLocale): KeyboardLayout =
        fieldNumberPad?.let { NumberPads.build(it, locale.letterLayout, locale.profile.digits) }
            ?: display(locale.letterLayout)

    /** The first symbols page exactly as the ?123 key would show it (Fleksy or classic, the
     * language's digits) — what a held letter peeks at (KeyGrid's symbol peek). */
    fun symbolsPage(): KeyboardLayout = display(Layouts.Symbols1)

    private fun display(layout: KeyboardLayout): KeyboardLayout =
        dev.omakey.core.layout.CurrencySign.localize(displayed(layout), locale().currency)

    private fun displayed(layout: KeyboardLayout): KeyboardLayout {
        val locale = locale()
        val fleksy = layoutPreferences.settings.value.fleksySymbols
        val numberRow = layoutPreferences.settings.value.numberRow
        val digits = locale.profile.digits
        // The symbols page is shared by every language, but its digit row is the language's own.
        val voice = voiceAvailable
        val slot = layoutPreferences.settings.value.symbolsSlot
        val switchTargets = localeController.enabled.value.switchTargets()
        if (layout.id == Layouts.Symbols1.id) {
            return dev.omakey.core.layout.NumberRow.apply(
                (if (fleksy) Layouts.Symbols1 else Layouts.ClassicSymbols1).withDigits(digits).withSymbolsSlot(slot, switchTargets, voice), numberRow, digits,
            )
        }
        // Rebuilt from the bundled page, so re-displaying it (a setting changed) never stacks rows.
        if (layout.id == Layouts.Symbols2.id) return dev.omakey.core.layout.NumberRow.apply(Layouts.Symbols2.withSymbolsSlot(slot, switchTargets, voice), numberRow, digits)
        val letterLayers = setOfNotNull(locale.letterLayout.id, locale.letterLayout.shiftLayoutId)
        if (layout.id !in letterLayers) return layout
        // Shared with Settings' preview, so the two can't disagree about which keys there are.
        // "FR - AZERTY": language and layout together, so the spacebar says exactly what the globe
        // key just switched to. Counted by layouts, not languages, so one language with two layouts
        // on is labelled too.
        return dev.omakey.core.layout.LetterDisplay.apply(
            layout = layouts[layout.id] ?: locale.letterLayout.takeIf { it.id == layout.id } ?: layout,
            settings = layoutPreferences.settings.value,
            switchTargets = switchTargets,
            languageLabel = spacebarLabel(locale),
            digits = digits,
            voiceAvailable = voice,
        )
    }

    private fun spacebarLabel(locale: KeyboardLocale): String =
        "${locale.spacebarName} - ${dev.omakey.core.layout.shortName(locale.letterLayout)}"

    /** Opens the emoji panel by default (matches the 😊 key's icon); tapping again closes it.
     * Once open, the user can switch to other registered extensions via [selectExtension]. */
    /** See [KeyboardUiState.symbolPeekOpen]. */
    fun onSymbolPeekChanged(open: Boolean) {
        if (_uiState.value.symbolPeekOpen != open) _uiState.update { it.copy(symbolPeekOpen = open) }
    }

    /** The key to act on when [heldCode] is held, if it is the key left of the spacebar on the
     * letters; null when the key keeps its own hold. In a search box a hold is a plain press. See
     * [dev.omakey.core.layout.LeftKeyHold]. */
    fun leftKeyHoldTarget(heldCode: Int): Int? {
        val shown = _uiState.value.layout
        val letters = locale().letterLayout
        if (searchField != null || (shown.id != letters.id && shown.id != letters.shiftLayoutId)) return null
        return dev.omakey.core.layout.LeftKeyHold.target(shown, symbolsPage(), heldCode)
    }

    /** The key left of the spacebar and what holding it does, or null when it has no hold of its
     * own right now. For accessible mode, which needs to know before the key is touched. */
    fun leftKeyHold(): Pair<Int, Int>? =
        dev.omakey.core.layout.LeftKeyHold.LEFT_KEYS.firstNotNullOfOrNull { code -> leftKeyHoldTarget(code)?.let { code to it } }

    /** Enter held: the emoji panel, or a plain Enter where emoji make no sense. See
     * [dev.omakey.core.layout.EnterLongPress]. Returns whether the panel opened. */
    fun onEnterLongPress(): Boolean {
        val opens = dev.omakey.core.layout.EnterLongPress.opensEmoji(
            enabled = _uiState.value.gestureSettings.holdEnterForEmoji,
            emojiSearchOpen = searchField != null,
            layoutId = _uiState.value.layout.id,
            emojiAvailable = extensionRegistry.getById(PREFERRED_EXTENSION_ID) != null,
        )
        if (opens) selectExtension(PREFERRED_EXTENSION_ID) else onKeyTap(SpecialKeyCode.ENTER)
        return opens
    }

    private fun toggleExtensionPanel() {
        val preferredId = extensionRegistry.getById(PREFERRED_EXTENSION_ID)?.id
            ?: extensionRegistry.all().firstOrNull()?.id
            ?: return
        _uiState.update {
            it.copy(activeExtensionId = if (it.activeExtensionId != null) null else preferredId)
        }
    }

    /** The bar's own panel button: brings the panel to the front, or closes it when it is what shows. */
    fun toggleExtension(id: String) {
        // The bar stays on screen beside the language list and resizing, which also use the key area.
        languagePickerReturnsToQuickAccess = false
        _uiState.update {
            it.copy(
                activeExtensionId = if (it.panelShowing(id)) null else id,
                quickAccessOpen = false,
                languagePickerOpen = false,
                resizing = false,
            )
        }
    }

    fun selectExtension(id: String) {
        // Closes quick access on the way in: both occupy the key-grid slot, so leaving the flag set
        // would mean the panel reappears the moment the extension closes.
        _uiState.update { it.copy(activeExtensionId = id, quickAccessOpen = false) }
    }

    /** Cheap, synchronous static-table lookup (the language's [LanguageProfile.emojiFor]) — unlike word
     * suggestions/predictions, never worth a background [refreshJob] of its own. */
    /**
     * Emoji chips for [word], the word as it stands in the text (what tapping a chip replaces).
     * [meaning] is the word to find emoji for, when that differs: "happt" being typed reads as the
     * correction space will make of it, "happy", so it gets 😊 before the space, not only after.
     */
    private fun updateEmojiSuggestions(word: String?, meaning: String? = word) {
        // Toned for display as well as insertion, so a chip shows what tapping it produces.
        // onEmojiSuggestionAccepted re-applies the tone to whatever it is handed, which is a no-op
        // for an already-toned chip (apply strips before re-adding) — so the two can't disagree.
        val tone = emojiSkinTone()
        val emoji = dev.omakey.core.emoji.EmojiSupport.drawable(meaning?.let(profile.emojiFor).orEmpty()).map(tone::apply)
        emojiSourceWord = word.takeIf { emoji.isNotEmpty() }
        // Nothing for this word, between words: offer emoji for the sentence so far (research
        // 3.11). Tapping one inserts it; no word is replaced, so emojiSourceWord stays null.
        val fromSentence = if (emoji.isEmpty() && words.isBufferEmpty && !fieldSensitive &&
            predictionPreferences.settings.value.sentenceEmojiEnabled
        ) {
            // No "ends in a space" test: some apps report the text a moment late, without the space
            // just typed, and the sentence was skipped. An empty buffer already means "between words".
            val before = textEditor.textBeforeCursor(SENTENCE_EMOJI_CONTEXT_CHARS)
            dev.omakey.core.emoji.SentenceEmoji.suggest(before, profile::isWordChar) { dev.omakey.core.emoji.EmojiSupport.drawable(profile.emojiFor(it)) }
                .map(tone::apply)
        } else {
            emptyList()
        }
        _uiState.update { it.copy(emojiSuggestions = emoji.ifEmpty { fromSentence }) }
    }

    /** The word, as it appears in the text, that the emoji chips on screen were suggested for. */
    private var emojiSourceWord: String? = null

    /**
     * Tapping an emoji-suggestion chip (see [KeyboardUiState.emojiSuggestions]) **replaces** the
     * word that suggested it: 🔥 for "fire" turns "fire" into "🔥". A word still being typed is
     * finished with a space, as tapping a word suggestion does; a finished word keeps whatever
     * separator followed it. If that word can no longer be found where it was, the emoji is just
     * inserted. One tap, one undo step, which puts the word back.
     */
    fun onEmojiSuggestionAccepted(rawEmoji: String) {
        val emoji = emojiSkinTone().apply(rawEmoji)
        val source = emojiSourceWord
        emojiSourceWord = null
        _uiState.update { it.copy(emojiSuggestions = emptyList()) }
        undoHistory.breakCoalescing()
        val colonWord = colonEmojiWord
        colonEmojiWord = null
        settleLiveWord()
        if (colonWord != null && words.bufferedWord == colonWord && textEditor.replaceBefore(":$colonWord", "$emoji ")) {
            // ":smil" becomes "😊 ", one undo step that puts ":smil" back.
            pushUndo(TextEdit(removed = takeSelectionReplacement() + ":$colonWord", inserted = "$emoji "))
            words.clearBuffer()
            activeCorrection = null
            forgetCorrectionMemory()
            refreshSuggestions()
            return
        }
        if (source != null && words.isBufferNotEmpty && words.bufferedWord == source) {
            discardPendingLearn()
            if (!textEditor.replaceBefore(source, "$emoji ")) {
                textEditor.insertText(emoji)
                pushUndo(TextEdit(inserted = emoji))
                return
            }
            pushUndo(TextEdit(removed = takeSelectionReplacement() + source, inserted = "$emoji "))
            words.clearBuffer()
            activeCorrection = null
            forgetCorrectionMemory()
            refreshSuggestions()
            return
        }
        if (source != null && words.isBufferEmpty) {
            // The word is finished (a space or punctuation already followed it): the emoji goes
            // after it, not over it — "love ❤️ ", not "❤️ ". Only a word still being typed is
            // swapped for its emoji, above. Followed by a space, as the swap is, so typing goes
            // on from a clean break.
            val inserted = "$emoji "
            textEditor.insertText(inserted)
            pushUndo(TextEdit(inserted = inserted))
            activeCorrection = null
            forgetCorrectionMemory()
            return
        }
        textEditor.insertText(emoji)
        // An emoji is often a surrogate pair, so "just backspace it" is not reliably one keypress.
        pushUndo(TextEdit(inserted = emoji))
    }

    private fun refreshSuggestions(checkContextualCorrection: Boolean = false) {
        updateSnippetOffer()
        clearWordFix()
        // Candidates on the keys cycle through more words than fit in the bar.
        suggestionComposer.limit = if (predictionPreferences.settings.value.candidatesOnKeys) {
            dev.omakey.core.predict.CandidatePlacement.ON_KEYS_LIMIT
        } else {
            SUGGESTION_LIMIT
        }
        // Cancels any in-flight query from the previous keystroke first — without this, a slow
        // query for an earlier (now-stale) prefix can resolve after a faster later one and
        // overwrite the suggestion strip with outdated results.
        refreshJob?.cancel()
        finishedWordLookup = null
        swipesWaitingForWord = 0
        colonEmojiQuery()?.let {
            showColonEmoji(it)
            return
        }
        colonEmojiWord = null
        syncColonEmojiPage()
        val prefix = words.bufferedWord
        // Cased as typed, so a chip can find the word in the text to replace it.
        updateEmojiSuggestions(prefix.ifEmpty { words.lastCommittedCased.takeIf { checkContextualCorrection } })

        if (prefix.isNotEmpty()) {
            // Set synchronously — it is only bookkeeping, and cycling/revert need it available
            // before the expensive candidate scan finishes on another thread.
            activeCorrection = ActiveCorrection(
                mode = CorrectionApplyMode.LIVE_BUFFER,
                originalWord = prefix,
                shownText = prefix,
                occupiedBefore = prefix.length,
                occupiedAfter = 0,
                separator = "",
            )
            words.beforeApostrophe?.let { start ->
                refreshJob = scope.launch { showContractions(start, prefix) }
                return
            }
            // Read now: the lookup runs after the next letter may have been typed.
            val taps = words.taps()
            refreshJob = scope.launch {
                show(
                    suggestionComposer.forWordInProgress(
                        prefix = prefix,
                        previousWord = words.lastCommitted,
                        beforePreviousWord = words.previousToLastCommitted,
                        taps = taps,
                    ),
                )
            }
            return
        }

        if (checkContextualCorrection) offerWordFix()
        val target = words.lastCommittedCased.takeIf { checkContextualCorrection }
        val autocorrected = lastAutocorrect?.takeIf { it.corrected == target }
        if (target != null && autocorrected != null) {
            // Set synchronously, with a two-entry strip until the full list arrives. These used to
            // be set only once the background query finished, so a quick swipe up right after the
            // space found no correction in focus and "saved" the autocorrected word instead of
            // bringing back what was typed.
            // originalWord is what was typed — the word swipe-up restores — while what occupies
            // the text right now is the correction.
            activeCorrection = ActiveCorrection(
                mode = CorrectionApplyMode.RETROACTIVE,
                originalWord = autocorrected.original,
                shownText = autocorrected.corrected,
                occupiedBefore = autocorrected.corrected.length,
                occupiedAfter = 0,
                separator = words.boundarySeparator,
            )
            show(SuggestionComposer.Suggestions(listOf(autocorrected.corrected, autocorrected.original), fromCorrection = true), revert = autocorrected.original)
            // The correction is already applied, so cycling starts on it: swipe down goes to the
            // next reading, swipe up goes back to what was typed.
            suggestionCycleIndex = 0
            refreshJob = scope.launch {
                val result = suggestionComposer.forAutocorrectedWord(
                    typed = autocorrected.original,
                    corrected = autocorrected.corrected,
                    beforePreviousWord = words.previousToLastCommitted,
                )
                // Only if nothing moved on meanwhile — a swipe may already have changed the word.
                if (suggestionCycleIndex == 0 && lastAutocorrect === autocorrected) {
                    show(result, revert = autocorrected.original)
                    activeCorrection?.let(::rememberCorrection)
                }
            }
            return
        }
        // A space or mark after a word come back to: still the word that was changed.
        if (target != null && activeCorrection?.cameBackTo == true && focusRememberedWord()) return
        if (target != null) {
            refreshJob = scope.launch {
                val result = suggestionComposer.forFinishedWord(target, words.previousToLastCommitted)
                finishedWordLookup = null
                val waiting = swipesWaitingForWord
                swipesWaitingForWord = 0
                if (result.isEmpty) {
                    // Nothing to change it to: a swipe that waited does nothing, rather than type
                    // a word the user didn't ask for.
                    refreshPlainPrediction()
                    return@launch
                }
                activeCorrection = ActiveCorrection(
                    mode = CorrectionApplyMode.RETROACTIVE,
                    originalWord = target,
                    shownText = target,
                    occupiedBefore = target.length,
                    occupiedAfter = 0,
                    separator = words.boundarySeparator,
                )
                show(result)
                repeat(waiting) { onSwipeDown() }
            }
            finishedWordLookup = refreshJob
            return
        }

        refreshPlainPrediction()
    }

    /** Nothing to correct or vary — plain next-word prediction if enabled, and no active
     * correction, so accepting one of these types a fresh word rather than replacing anything. */
    private fun refreshPlainPrediction() {
        activeCorrection = null
        // Next to or inside a word, a guess would be typed glued into it ("plo|tholws" became
        // "plothetholws"), and it guesses from the wrong place anyway: show nothing.
        if (!predictionPreferences.settings.value.nextWordPredictionEnabled || cursorTouchesWord()) {
            show(SuggestionComposer.Suggestions.None)
            return
        }
        refreshJob = scope.launch {
            show(suggestionComposer.nextWord(words.lastCommitted, words.previousToLastCommitted))
        }
    }

    /** [SuggestionComposer.alternatives] for a word the cursor happens to be sitting on, rather
     * than one being typed — used by the two cursor-driven paths ([onCursorMoved],
     * [refreshSuggestionsAfterDeletion]), which know the word but have no in-progress buffer.
     *
     * The word before it is read from the text. What was typed last is often [word] itself: after
     * "have yo go" with "go" deleted, "yo" was judged as following "yo", which made it so likely
     * that "to" and "go" were dropped and the bar guessed a next word (developer, 2026-12-27). */
    private fun wordAlternatives(word: String): List<String> = suggestionComposer.alternatives(
        word,
        autocorrectIndex.contextOf(textEditor.wordPrecedingWordInFocus(), null),
    )

    /**
     * Left context for correction scoring: the two words before whatever is being corrected.
     *
     * `AutocorrectIndex` ranks candidates by `-channelCost + λ·logP(candidate | context)`, so
     * supplying this is what lets "thus" lose to "this" when the preceding words actually favour
     * it. This replaced a separate `reorderByContext` pass that re-sorted the finished candidate
     * list by bigram count after the fact — which could only ever reorder what frequency had
     * already selected, and could not help a context-appropriate word that never made the list.
     */
    private fun correctionContext(): AutocorrectIndex.Context =
        autocorrectIndex.contextOf(words.lastCommitted, words.previousToLastCommitted)

    /** For "we'l", the words that start with "we'l"; a tap or swipe types the rest of one. */
    private suspend fun showContractions(start: String, typed: String) {
        val whole = "$start'$typed"
        val found = predictionEngine.suggestNext(null, null, whole, suggestionComposer.limit)
            .filter { it.length > whole.length && it.contains('\'') }
            .map { start + it.drop(start.length) }
        activeCorrection = activeCorrection?.copy(appliedAs = found.associateWith { it.drop(start.length + 1) })
        show(SuggestionComposer.Suggestions(found, fromCorrection = false))
    }

    /** The single place suggestions reach the UI, so the strip and [SuggestionKind] can never
     * disagree about whether the first entry replaces a word or appends one. */
    /** The last strip as composed, before caps lock casing, so toggling caps lock can re-case it. */
    private var lastComposed: SuggestionComposer.Suggestions = SuggestionComposer.Suggestions.None

    /** Caps lock on: the strip in capitals, as the letters typed are (and what a tap commits). */
    private fun casedForCapsLock(words: List<String>): List<String> =
        if (_uiState.value.capsLockOn && profile.hasCase) dev.omakey.core.predict.WordCasing.forCapsLock(words, profile.casing) else words

    /** [revert]: the word as typed, when [result] follows an autocorrect (KeyboardUiState.revertWord). */
    private fun show(result: SuggestionComposer.Suggestions, revert: String? = null) {
        lastComposed = result
        val words = casedForCapsLock(result.words)
        lastShown = words
        _uiState.update {
            it.copy(
                suggestions = words,
                wordOnScreen = activeCorrection?.shownText,
                suggestionsAreCandidates = activeCorrection != null && !translit.isComposing,
                revertWord = revert?.takeIf { r -> words.any { w -> locale().profile.casing.sameWord(w, r) } },
                firstSuggestionKind = if (result.fromCorrection) SuggestionKind.CORRECTION else SuggestionKind.PLAIN,
            )
        }
        emojiForActiveCorrection()
        refreshNextWords()
    }

    /**
     * A word being typed that the strip reads as a correction ("happt" → “happy”) gets the
     * correction's emoji when the letters as typed have none: those are the ones the word will
     * have once space applies it. Also after a swipe moves to another candidate.
     */
    private fun emojiForActiveCorrection() {
        val state = _uiState.value
        val active = activeCorrection ?: return
        if (active.mode != CorrectionApplyMode.LIVE_BUFFER || words.isBufferEmpty) return
        val typed = words.bufferedWord
        val candidate = state.suggestions.getOrNull(state.activeSuggestionIndex.coerceAtLeast(0)) ?: return
        val reading = if (state.firstSuggestionKind == SuggestionKind.CORRECTION || state.activeSuggestionIndex >= 0) candidate else typed
        if (locale().profile.casing.sameWord(reading, typed) && state.emojiSuggestions.isNotEmpty()) return
        val before = state.emojiSuggestions
        updateEmojiSuggestions(typed, meaning = reading)
        // Nothing for the candidate either: keep what the typed letters had.
        if (_uiState.value.emojiSuggestions.isEmpty() && before.isNotEmpty()) updateEmojiSuggestions(typed)
    }


    /**
     * The word a next word in the bar comes after, and is typed after.
     *
     * A finished word is in the text already, so it is that word, not the other reading listed first:
     * "enough" guessed what follows "rough" (2026-12-30). For one being typed it is the candidate
     * in the middle, which a tap on a next word types, unless that would change a real word space
     * would keep: with "fan" typed, a tap on a guess after "can" turned "fan" into "can".
     */
    private fun wordBeforeNext(state: KeyboardUiState): String? {
        val active = activeCorrection ?: return null
        if (active.mode != CorrectionApplyMode.LIVE_BUFFER) {
            return words.lastCommittedCased?.takeIf { it.endsWith("'" + active.shownText) } ?: active.shownText
        }
        val candidate = state.suggestions.getOrNull(state.activeSuggestionIndex.coerceAtLeast(0)) ?: return null
        if (state.activeSuggestionIndex >= 0) return candidate
        val typed = words.bufferedWord
        val completes = profile.casing.lower(candidate).startsWith(profile.casing.lower(typed))
        return if (completes || !autocorrectIndex.isKnown(typed) || correctionAtBoundary(typed, " ") != null) candidate else typed
    }

    /**
     * With candidates on the keys, the bar shows what tends to follow the candidate in the middle
     * (the one space would type, or the one a swipe moved to), or the finished word as it stands in
     * the text: "this" → "is", "morning". Asked
     * again whenever that candidate changes. Empty when the bar isn't showing them, so nothing
     * stale is left behind for the next word.
     */
    private fun refreshNextWords() {
        nextWordsJob?.cancel()
        val state = _uiState.value
        val settings = predictionPreferences.settings.value
        val active = activeCorrection
        val candidate = wordBeforeNext(state)
        if (!state.suggestionsAreCandidates || !settings.candidatesOnKeys || !settings.nextWordPredictionEnabled ||
            active == null || candidate == null || candidate.none { it.isLetter() } ||
            // Under the cursor the word sits inside text, and a next word would be typed into it.
            active.mode == CorrectionApplyMode.CURSOR
        ) {
            if (state.nextWords.isNotEmpty()) _uiState.update { it.copy(nextWords = emptyList()) }
            return
        }
        // The word before the candidate: the last finished word while one is being typed, the one
        // before that once the candidate is itself the last finished word.
        val before = if (active.mode == CorrectionApplyMode.LIVE_BUFFER) words.lastCommitted else words.previousToLastCommitted
        val (previous, beforePrevious) = dev.omakey.core.predict.CandidatePlacement.followingContext(profile.casing.lower(candidate), before)
        nextWordsJob = scope.launch {
            val next = suggestionComposer.nextWord(previous, beforePrevious).words
            _uiState.update { it.copy(nextWords = next) }
        }
    }

    /**
     * A next word in the bar was tapped while a candidate shows on the keys: type that candidate,
     * as tapping it in the bar would, then a space and [word]. A finished word's candidate is
     * already in the text, so only [word] is typed after it.
     */
    fun onNextWordAccepted(word: String) {
        val state = _uiState.value
        val active = activeCorrection
        val candidate = wordBeforeNext(state)
        if (active != null && active.mode == CorrectionApplyMode.LIVE_BUFFER && candidate != null) {
            onSuggestionAccepted(candidate)
        } else {
            // The candidate is already in the text: leave it, and type the word fresh after it.
            activeCorrection = null
            suggestionCycleIndex = -1
        }
        // What onSuggestionAccepted's refresh found is for the word just typed; this tap types
        // the next one fresh, as a plain prediction.
        refreshJob?.cancel()
        activeCorrection = null
        onSuggestionAccepted(word)
    }

    private companion object {
        /** Emoji the bar offers for ":smil": what fits a phone-width bar; the fitted bar shows
         * as many of these as fit whole. */
        private const val COLON_EMOJI_LIMIT = 8
        const val PREFERRED_EXTENSION_ID = "builtin.emoji"
        const val CLIPBOARD_EXTENSION_ID = "builtin.clipboard"

        /** How long a selection, or its end, must hold before the strip turns to or from Tools. */
        const val SELECTION_SETTLE_MS = 250L

        /** A line's worth of characters, for [selectHeadOffset]: enough that a line up always
         * outweighs the few characters a slide drifts sideways. */
        const val LINE_WEIGHT = 1000

        /** How the emoji search box describes itself: plain text with no suggestions, which is what
         * turns autocorrect and learning off for it (AutocorrectPolicy, isSensitiveField), and a
         * Done action, which [onKeyTap] turns into "back to the emoji panel". */
        val SEARCH_FIELD_INFO: EditorInfo by lazy {
            EditorInfo().apply {
                inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                imeOptions = EditorInfo.IME_ACTION_DONE
            }
        }
        // Three, not six: the strip now shares its row with the quick-access and language buttons,
        // and more than three words don't fit without scrolling.
        const val SUGGESTION_LIMIT = 3

        /** How many words back a Backspace slide can reach: a long paragraph's worth. */
        const val BACKSPACE_SLIDE_MAX_WORDS = 60
        /** The same by the letter: more than a slide across a phone on its side can reach. */
        const val BACKSPACE_SLIDE_MAX_LETTERS = 100
        /** How much text [dev.omakey.core.emoji.SentenceEmoji] reads back for the sentence. */
        const val SENTENCE_EMOJI_CONTEXT_CHARS = 160

        const val DOUBLE_TAP_SHIFT_MS = 350L
        /** See [lastDeletionAtMs]: long enough for a held backspace's last update to arrive. */
        const val OWN_DELETION_WINDOW_MS = 1000L
        /** How far back [rereadContext] reads: two long words and what sits between them. */
        private const val CONTEXT_CHARS = 96

        /** See [resumableWord]: long enough for the app to report a just-typed space. */
        const val OWN_WORD_END_WINDOW_MS = 500L
        // Enough to see past trailing spaces, a closing quote and the full stop before them.
        const val AUTO_CAP_CONTEXT_CHARS = 16

        /** Room after two words for the space or mark that ended them, and the letter before. */
        const val PAIR_MARGIN = 4
        // Matches the ~500ms window most mainstream keyboards use for double-tap-space-for-period.
        val SYMBOLS_LAYOUT_IDS = setOf(Layouts.Symbols1.id, Layouts.Symbols2.id)
    }
}

/** The languages a text field asks for (`EditorInfo.hintLocales`), as ISO 639 codes, most preferred
 * first. Empty when the field doesn't say. */
private fun hintLanguagesOf(info: EditorInfo?): List<String> {
    val hints = info?.hintLocales ?: return emptyList()
    return (0 until hints.size()).map { hints[it].language }
}

/** What the Light / dark tile and its banner call a [dev.omakey.core.theme.ThemeMode]. */
internal fun themeModeLabel(mode: dev.omakey.core.theme.ThemeMode): String = when (mode) {
    dev.omakey.core.theme.ThemeMode.PHONE -> "Phone"
    dev.omakey.core.theme.ThemeMode.LIGHT -> "Light"
    dev.omakey.core.theme.ThemeMode.DARK -> "Dark"
}
