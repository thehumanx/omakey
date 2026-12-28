package dev.omakey.core.layout

import android.content.Context
import android.content.SharedPreferences
import dev.omakey.core.prefs.PreferenceStore
import kotlinx.coroutines.flow.StateFlow

data class LayoutSettings(
    val keyboardHeightDp: Int = DEFAULT_HEIGHT_DP,
    val showKeyBackgrounds: Boolean = false,
    val showMiddleRowStripe: Boolean = true,
    /** Extra blank space left below the keyboard's own content, raising it off the bottom edge
     * for easier one-handed thumb reach — set via the drag-to-position "placement mode" in
     * Settings, not a plain slider (the right amount depends on the device's screen size and
     * hand, which a number alone doesn't convey). Clamped by the placement UI itself to never
     * push the keyboard's top edge above screen center — this field just stores whatever that UI
     * already validated. */
    val bottomOffsetDp: Int = 0,
    /** True (the shipped default, matching omakey's original look): letter keycaps always show
     * uppercase glyphs regardless of shift state — only [KeyboardUiState.shiftOn]/`capsLockOn`
     * change what's actually *typed*. False switches to the conventional mobile-keyboard
     * behavior instead: keycaps show lowercase normally and switch to uppercase only while shift
     * is engaged (one-shot or locked), matching what almost every other keyboard does and what
     * users coming from one expect. */
    val alwaysShowUppercaseLetters: Boolean = true,
    /** How a tapped letter is shown while the finger is on it: a bubble (classic or slim), the
     * key lifting, or nothing beyond the key's own press state. Distinct from the long-press
     * accent/punctuation popup, `GestureSettings.showKeyPopup`, which is a held-key thing. */
    val tapPreviewStyle: TapPreviewStyle = TapPreviewStyle.DEFAULT,
    /** Blank gutters down the left and right of the keyboard, so the outermost keys (Q/P, shift,
     * backspace) don't sit flush against the screen edge. On a bezel-less phone with curved glass
     * that edge is where a thumb slides off, or where the display itself starts to distort — the
     * same reason Fleksy offered this. Off by default: it costs key width, which on a narrow
     * device is the more common complaint. */
    val edgePadding: Boolean = false,
    /** Docked, floating, or one-handed to either side. See [KeyboardPlacement]. */
    val placement: KeyboardPlacement = KeyboardPlacement.DOCKED,
    /** Size and position of the *floating* keyboard, held separately from [keyboardHeightDp] and
     * full width. That separation is the point: resizing while floating must not silently resize
     * the docked keyboard too, and vice versa — "resize in the current mode" is the whole feature.
     * [floatingYDp] is measured up from the window's bottom edge, see
     * [KeyboardPlacementGeometry.clampFloatingY]. */
    val floatingWidthDp: Int = DEFAULT_FLOATING_WIDTH_DP,
    val floatingHeightDp: Int = DEFAULT_FLOATING_HEIGHT_DP,
    /** -1 means "not positioned yet" — the first switch to floating centres it rather than
     * dropping it in a corner. Any real position, including 0, is honoured. */
    val floatingXDp: Int = UNSET_POSITION,
    val floatingYDp: Int = KeyboardPlacementGeometry.DEFAULT_FLOATING_Y_DP,
    /** Width of the one-handed keyboard; the rest of the row is the gutter holding its side
     * buttons. Independent of the floating size for the same reason as above. */
    val oneHandedWidthDp: Int = DEFAULT_ONE_HANDED_WIDTH_DP,
    /** What the key left of the spacebar is: the emoji key ([EMOJI_SLOT_DEFAULT]), the language key
     * ([EMOJI_SLOT_LANGUAGE], with two or more languages), a key typing one character, or none ([HIDDEN_KEY]). See [withEmojiSlotKey]. */
    val emojiSlotKey: String = EMOJI_SLOT_DEFAULT,
    /** A small secondary character in the corner of each letter key — the digit or symbol its
     * long-press types ([KeyDefinition.secondarySymbol]). Off by default: it is visual noise for
     * anyone who doesn't use long-press. While on, a long-press preselects that symbol so the
     * hint is what a plain hold-and-release types, the way keyboards that show these behave. */
    val showSecondarySymbols: Boolean = false,
    /** Fleksy's first symbols page ([Layouts.Symbols1]), with each letter's long-press symbol
     * following it (`withSymbolsPage`). On by default; off gives omakey's original page
     * ([Layouts.ClassicSymbols1]). */
    val fleksySymbols: Boolean = true,
    /** The user's own long-press symbols ([parsePopupSymbols]); empty, the default, means each
     * key's own. When set, every letter's popup is exactly these ([withPopupSymbols]), the drag-on
     * overflow row is gone, and so are the corner hints — the same symbol on every key is no hint. */
    val popupSymbols: List<String> = emptyList(),
    /** A number pad ([NumberPads]) instead of letters in fields that only take numbers. On by
     * default, with each kind of field switchable on its own below it — an app that tags a text
     * field as a number field is the reason to be able to turn one off. */
    val numberPad: Boolean = true,
    val numberPadNumber: Boolean = true,
    val numberPadPhone: Boolean = true,
    val numberPadDateTime: Boolean = true,
    /** What the key right of the spacebar types: one character, [HIDDEN_KEY] for
     * no key, or [DEFAULT_SPACEBAR_SIDE_KEY] for the language's own ("." / "।"). See [withSpacebarSideKey]. */
    val spacebarSideKey: String = DEFAULT_SPACEBAR_SIDE_KEY,
    /** The key left of the spacebar on the symbols pages, and what holding the one on the letters
     * does. See [withSymbolsSlot] and [LeftKeyHold]. */
    val symbolsSlot: SymbolsSlot = SymbolsSlot.VOICE,
    /** The button at the suggestion bar's right end, the top-right corner. See
     * [SuggestionBarButtons.trailing] for when it shows. */
    val barButton: BarButton = BarButton.LANGUAGE,
    /** What the spacebar says, a [SpacebarLabel] mode. */
    val spacebarLabel: String = SpacebarLabel.LANGUAGE,
    /** Compact mode (quick access "Compact" tile): the letter layout's bottom row is hidden and
     * swipe right types a space. Off by default. See [CompactMode]. */
    val compactMode: Boolean = false,
    /** Split the docked keyboard on wide screens (≥ [SplitLayout.WIDE_SCREEN_DP]: unfolded
     * foldables, tablets, phones in landscape). On by default, like Gboard on a foldable's inner
     * screen. The quick access "Split" tile flips this or [splitOnNarrow], whichever screen class
     * the keyboard is on. See [SplitLayout]. */
    val splitOnWide: Boolean = true,
    /** Split on narrow screens too. Off by default. */
    val splitOnNarrow: Boolean = false,
    /** On a split keyboard, repeat an odd row's middle key (G, V on QWERTY) on both halves, as
     * Gboard does. */
    val splitDuplicateKeys: Boolean = true,
    /** A row of 1–0 on top of the letters ([NumberRow]), making the keyboard one row taller. Off
     * by default. While on, the bar's Numbers page is hidden (`TopStripSettings.pages`). */
    val numberRow: Boolean = false,
    /** Size of the letters on the keys, a [KeyTextSize] step in percent. */
    val keyTextSizePercent: Int = KeyTextSize.DEFAULT,
) {
    /** Whether corner hints are drawn and preselected: see [popupSymbols]. */
    val secondarySymbolsShown: Boolean get() = showSecondarySymbols && popupSymbols.isEmpty()

    companion object {
        const val DEFAULT_HEIGHT_DP = 260
        const val MIN_HEIGHT_DP = 180
        const val MAX_HEIGHT_DP = 360

        /** Width of each gutter when [edgePadding] is on. A fixed dp rather than a percentage:
         * this is compensating for a physical bezel/curve, which doesn't scale with screen width. */
        const val EDGE_PADDING_DP = 10

        const val DEFAULT_FLOATING_WIDTH_DP = 320
        const val DEFAULT_FLOATING_HEIGHT_DP = 240
        const val DEFAULT_ONE_HANDED_WIDTH_DP = 300
        const val UNSET_POSITION = -1
    }
}

/** Persists user-adjustable keyboard layout settings (height, key box style, home-row stripe)
 * via SharedPreferences — same lightweight pattern as [dev.omakey.core.theme.ThemeRepository],
 * reactive via StateFlow so an already-open keyboard picks up changes made from Settings. */
class LayoutPreferences(context: Context) {
    // Cross-instance sync (Settings and the IME each build their own instance) and the weak-
    // reference trap that makes holding the listener mandatory are both handled by PreferenceStore
    // now — see its doc, which is where that reasoning was worth keeping in one place.
    private val store = PreferenceStore(context, PREFS_NAME, ::load)
    val settings: StateFlow<LayoutSettings> = store.settings

    fun setKeyboardHeightDp(heightDp: Int) {
        update { it.copy(keyboardHeightDp = heightDp.coerceIn(LayoutSettings.MIN_HEIGHT_DP, LayoutSettings.MAX_HEIGHT_DP)) }
    }

    fun setShowKeyBackgrounds(show: Boolean) = update { it.copy(showKeyBackgrounds = show) }
    fun setShowMiddleRowStripe(show: Boolean) = update { it.copy(showMiddleRowStripe = show) }
    fun setAlwaysShowUppercaseLetters(show: Boolean) = update { it.copy(alwaysShowUppercaseLetters = show) }
    fun setTapPreviewStyle(style: TapPreviewStyle) = update { it.copy(tapPreviewStyle = style) }
    fun setEdgePadding(enabled: Boolean) = update { it.copy(edgePadding = enabled) }
    fun setCompactMode(enabled: Boolean) = update { it.copy(compactMode = enabled) }
    fun setSplitDuplicateKeys(enabled: Boolean) = update { it.copy(splitDuplicateKeys = enabled) }
    fun setNumberRow(enabled: Boolean) = update { it.copy(numberRow = enabled) }
    fun setKeyTextSize(percent: Int) = update { it.copy(keyTextSizePercent = KeyTextSize.sanitize(percent)) }

    /** The quick access "Split" tile. See [SplitLayout.toggled]. */
    fun toggleSplit(screenWidthDp: Int) = update { SplitLayout.toggled(it, screenWidthDp) }
    fun setEmojiSlotKey(value: String) = update { it.copy(emojiSlotKey = sanitizeEmojiSlotKey(value)) }
    fun setShowSecondarySymbols(show: Boolean) = update { it.copy(showSecondarySymbols = show) }
    fun setFleksySymbols(enabled: Boolean) = update { it.copy(fleksySymbols = enabled) }
    fun setPopupSymbols(input: String) = update { it.copy(popupSymbols = parsePopupSymbols(input)) }
    fun setSpacebarSideKey(value: String) = update { it.copy(spacebarSideKey = sanitizeSpacebarSideKey(value)) }

    fun setSymbolsSlot(value: SymbolsSlot) = update { it.copy(symbolsSlot = value) }
    fun setBarButton(value: BarButton) = update { it.copy(barButton = value) }
    fun setSpacebarLabel(mode: String) = update { it.copy(spacebarLabel = SpacebarLabel.sanitize(mode)) }
    fun setNumberPad(enabled: Boolean) = update { it.copy(numberPad = enabled) }
    fun setNumberPadFor(kind: NumberPadKind, enabled: Boolean) = update {
        when (kind) {
            NumberPadKind.NUMBER -> it.copy(numberPadNumber = enabled)
            NumberPadKind.PHONE -> it.copy(numberPadPhone = enabled)
            NumberPadKind.DATETIME -> it.copy(numberPadDateTime = enabled)
        }
    }

    fun setPlacement(placement: KeyboardPlacement) = update { it.copy(placement = placement) }

    /** [xDp]/[yDp] are expected to already be clamped by the caller, which is the only party that
     * knows the live window size — same contract as [setBottomOffsetDp]. */
    fun setFloatingBounds(widthDp: Int, heightDp: Int, xDp: Int, yDp: Int) = update {
        it.copy(floatingWidthDp = widthDp, floatingHeightDp = heightDp, floatingXDp = xDp, floatingYDp = yDp)
    }

    fun setOneHandedWidthDp(widthDp: Int) = update { it.copy(oneHandedWidthDp = widthDp) }

    /** [offsetDp] is expected to already be clamped by the caller (the placement-mode drag UI,
     * which knows the live screen height) — only a non-negative floor is enforced here. */
    fun setBottomOffsetDp(offsetDp: Int) = update { it.copy(bottomOffsetDp = offsetDp.coerceAtLeast(0)) }

    private fun update(transform: (LayoutSettings) -> LayoutSettings) {
        val next = transform(store.settings.value)
        store.edit {
            putInt(KEY_HEIGHT, next.keyboardHeightDp)
            putBoolean(KEY_KEY_BACKGROUNDS, next.showKeyBackgrounds)
            putBoolean(KEY_MIDDLE_STRIPE, next.showMiddleRowStripe)
            putInt(KEY_BOTTOM_OFFSET, next.bottomOffsetDp)
            putBoolean(KEY_ALWAYS_UPPERCASE, next.alwaysShowUppercaseLetters)
            putString(KEY_TAP_PREVIEW_STYLE, next.tapPreviewStyle.name)
            // Still written, so a downgrade to a build with only the on/off switch keeps the
            // user's on/off choice.
            putBoolean(KEY_SHOW_TAP_PREVIEW, next.tapPreviewStyle != TapPreviewStyle.OFF)
            putBoolean(KEY_EDGE_PADDING, next.edgePadding)
            putString(KEY_PLACEMENT, next.placement.name)
            putInt(KEY_FLOATING_WIDTH, next.floatingWidthDp)
            putInt(KEY_FLOATING_HEIGHT, next.floatingHeightDp)
            putInt(KEY_FLOATING_X, next.floatingXDp)
            putInt(KEY_FLOATING_Y, next.floatingYDp)
            putInt(KEY_ONE_HANDED_WIDTH, next.oneHandedWidthDp)
            putString(KEY_EMOJI_SLOT, next.emojiSlotKey)
            // Still written, so a downgrade to a build with only the swap switch keeps it.
            putBoolean(KEY_SWAP_EMOJI_LANGUAGE, next.emojiSlotKey == EMOJI_SLOT_LANGUAGE)
            putBoolean(KEY_SECONDARY_SYMBOLS, next.showSecondarySymbols)
            putBoolean(KEY_FLEKSY_SYMBOLS, next.fleksySymbols)
            // Stored as typed-back text: parsePopupSymbols splits it into the same symbols again.
            putString(KEY_POPUP_SYMBOLS, next.popupSymbols.joinToString(""))
            putBoolean(KEY_NUMBER_PAD, next.numberPad)
            putBoolean(KEY_NUMBER_PAD_NUMBER, next.numberPadNumber)
            putBoolean(KEY_NUMBER_PAD_PHONE, next.numberPadPhone)
            putBoolean(KEY_NUMBER_PAD_DATETIME, next.numberPadDateTime)
            putString(KEY_SPACEBAR_SIDE_KEY, next.spacebarSideKey)
            putString(KEY_SYMBOLS_SLOT, next.symbolsSlot.name)
            putString(KEY_BAR_BUTTON, next.barButton.name)
            // Still written, so a downgrade to a build with only the voice switch keeps it.
            putBoolean(KEY_VOICE_IN_BAR, next.barButton == BarButton.VOICE)
            putString(KEY_SPACEBAR_LABEL, next.spacebarLabel)
            putBoolean(KEY_COMPACT_MODE, next.compactMode)
            putBoolean(KEY_SPLIT_ON_WIDE, next.splitOnWide)
            putBoolean(KEY_SPLIT_ON_NARROW, next.splitOnNarrow)
            putBoolean(KEY_SPLIT_DUPLICATE_KEYS, next.splitDuplicateKeys)
            putBoolean(KEY_NUMBER_ROW, next.numberRow)
            putInt(KEY_KEY_TEXT_SIZE, next.keyTextSizePercent)
        }
    }

    fun close() = store.close()

    private fun load(prefs: SharedPreferences): LayoutSettings = LayoutSettings(
        keyboardHeightDp = prefs.getInt(KEY_HEIGHT, LayoutSettings.DEFAULT_HEIGHT_DP),
        showKeyBackgrounds = prefs.getBoolean(KEY_KEY_BACKGROUNDS, false),
        showMiddleRowStripe = prefs.getBoolean(KEY_MIDDLE_STRIPE, true),
        bottomOffsetDp = prefs.getInt(KEY_BOTTOM_OFFSET, 0),
        alwaysShowUppercaseLetters = prefs.getBoolean(KEY_ALWAYS_UPPERCASE, true),
        tapPreviewStyle = TapPreviewStyle.fromStored(
            prefs.getString(KEY_TAP_PREVIEW_STYLE, null),
            legacyShown = prefs.getBoolean(KEY_SHOW_TAP_PREVIEW, true),
        ),
        edgePadding = prefs.getBoolean(KEY_EDGE_PADDING, false),
        // Stored by name, and an unrecognised one falls back to DOCKED rather than throwing —
        // a downgrade after this enum ever gains a case must not brick the keyboard.
        placement = runCatching { KeyboardPlacement.valueOf(prefs.getString(KEY_PLACEMENT, null) ?: "") }
            .getOrDefault(KeyboardPlacement.DOCKED),
        floatingWidthDp = prefs.getInt(KEY_FLOATING_WIDTH, LayoutSettings.DEFAULT_FLOATING_WIDTH_DP),
        floatingHeightDp = prefs.getInt(KEY_FLOATING_HEIGHT, LayoutSettings.DEFAULT_FLOATING_HEIGHT_DP),
        floatingXDp = prefs.getInt(KEY_FLOATING_X, LayoutSettings.UNSET_POSITION),
        floatingYDp = prefs.getInt(KEY_FLOATING_Y, KeyboardPlacementGeometry.DEFAULT_FLOATING_Y_DP),
        oneHandedWidthDp = prefs.getInt(KEY_ONE_HANDED_WIDTH, LayoutSettings.DEFAULT_ONE_HANDED_WIDTH_DP),
        emojiSlotKey = emojiSlotKeyFromStored(
            prefs.getString(KEY_EMOJI_SLOT, null),
            legacySwap = prefs.getBoolean(KEY_SWAP_EMOJI_LANGUAGE, false),
        ),
        showSecondarySymbols = prefs.getBoolean(KEY_SECONDARY_SYMBOLS, false),
        fleksySymbols = prefs.getBoolean(KEY_FLEKSY_SYMBOLS, true),
        popupSymbols = parsePopupSymbols(prefs.getString(KEY_POPUP_SYMBOLS, null).orEmpty()),
        numberPad = prefs.getBoolean(KEY_NUMBER_PAD, true),
        numberPadNumber = prefs.getBoolean(KEY_NUMBER_PAD_NUMBER, true),
        numberPadPhone = prefs.getBoolean(KEY_NUMBER_PAD_PHONE, true),
        numberPadDateTime = prefs.getBoolean(KEY_NUMBER_PAD_DATETIME, true),
        spacebarSideKey = sanitizeSpacebarSideKey(prefs.getString(KEY_SPACEBAR_SIDE_KEY, null)),
        symbolsSlot = SymbolsSlot.fromStored(prefs.getString(KEY_SYMBOLS_SLOT, null)),
        barButton = BarButton.fromStored(
            prefs.getString(KEY_BAR_BUTTON, null),
            legacyVoiceInBar = prefs.getBoolean(KEY_VOICE_IN_BAR, false),
        ),
        spacebarLabel = SpacebarLabel.sanitize(prefs.getString(KEY_SPACEBAR_LABEL, null)),
        compactMode = prefs.getBoolean(KEY_COMPACT_MODE, false),
        splitOnWide = prefs.getBoolean(KEY_SPLIT_ON_WIDE, true),
        splitOnNarrow = prefs.getBoolean(KEY_SPLIT_ON_NARROW, false),
        splitDuplicateKeys = prefs.getBoolean(KEY_SPLIT_DUPLICATE_KEYS, true),
        numberRow = prefs.getBoolean(KEY_NUMBER_ROW, false),
        keyTextSizePercent = KeyTextSize.sanitize(prefs.getInt(KEY_KEY_TEXT_SIZE, KeyTextSize.DEFAULT)),
    )

    internal companion object {
        const val PREFS_NAME = "omakey_layout_prefs"
        const val KEY_SWAP_EMOJI_LANGUAGE = "swap_emoji_and_language"
        const val KEY_EMOJI_SLOT = "emoji_slot_key"
        const val KEY_SECONDARY_SYMBOLS = "show_secondary_symbols"
        const val KEY_FLEKSY_SYMBOLS = "fleksy_symbols"
        const val KEY_POPUP_SYMBOLS = "popup_symbols"
        const val KEY_NUMBER_PAD = "number_pad"
        const val KEY_NUMBER_PAD_NUMBER = "number_pad_number"
        const val KEY_NUMBER_PAD_PHONE = "number_pad_phone"
        const val KEY_NUMBER_PAD_DATETIME = "number_pad_datetime"
        const val KEY_SPACEBAR_SIDE_KEY = "spacebar_side_key"
        const val KEY_SYMBOLS_SLOT = "symbols_slot_key"
        const val KEY_BAR_BUTTON = "bar_button"
        const val KEY_VOICE_IN_BAR = "voice_in_bar"
        const val KEY_SPACEBAR_LABEL = "spacebar_label"
        const val KEY_COMPACT_MODE = "compact_mode"
        const val KEY_SPLIT_ON_WIDE = "split_on_wide"
        const val KEY_SPLIT_ON_NARROW = "split_on_narrow"
        const val KEY_SPLIT_DUPLICATE_KEYS = "split_duplicate_keys"
        const val KEY_NUMBER_ROW = "number_row"
        const val KEY_KEY_TEXT_SIZE = "key_text_size_percent"
        const val KEY_HEIGHT = "keyboard_height_dp"
        const val KEY_KEY_BACKGROUNDS = "show_key_backgrounds"
        const val KEY_MIDDLE_STRIPE = "show_middle_row_stripe"
        const val KEY_BOTTOM_OFFSET = "keyboard_bottom_offset_dp"
        const val KEY_ALWAYS_UPPERCASE = "always_show_uppercase_letters"
        const val KEY_SHOW_TAP_PREVIEW = "show_tap_preview"
        const val KEY_TAP_PREVIEW_STYLE = "tap_preview_style"
        const val KEY_EDGE_PADDING = "edge_padding"
        const val KEY_PLACEMENT = "placement"
        const val KEY_FLOATING_WIDTH = "floating_width_dp"
        const val KEY_FLOATING_HEIGHT = "floating_height_dp"
        const val KEY_FLOATING_X = "floating_x_dp"
        const val KEY_FLOATING_Y = "floating_y_dp"
        const val KEY_ONE_HANDED_WIDTH = "one_handed_width_dp"
    }
}
