package dev.omakey.app.keyboard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.sp
import dev.omakey.app.keyboard.KeyboardFeedback
import dev.omakey.app.keyboard.KeyboardViewModel
import dev.omakey.core.theme.LocalOmakeyTheme
import dev.omakey.core.theme.toComposeColor
import dev.omakey.core.theme.toDp
import dev.omakey.core.icons.PhosphorArrowLeft
import dev.omakey.core.icons.PhosphorExpand
import dev.omakey.core.icons.PhosphorFloating
import dev.omakey.core.icons.PhosphorGear
import dev.omakey.core.icons.PhosphorGlobe
import dev.omakey.core.icons.PhosphorOneHanded
import dev.omakey.core.icons.PhosphorPalette
import dev.omakey.core.icons.PhosphorResize
import dev.omakey.core.icons.PhosphorSwitchSide
import kotlin.math.roundToInt
import dev.omakey.core.layout.KeyboardPlacement
import dev.omakey.core.layout.KeyboardPlacementGeometry
import dev.omakey.core.layout.LayoutSettings
import dev.omakey.core.theme.OmakeyTheme
import dev.omakey.core.icons.PhosphorIncognito
import dev.omakey.core.icons.PhosphorGrid
import dev.omakey.core.icons.PhosphorRows
import dev.omakey.core.icons.PhosphorSplit
import dev.omakey.core.icons.PhosphorKeyboard

/*
 * Placement: the live drag state every mode shares, the quick-access panel, the one-handed gutter,
 * the floating move handle and the resize overlay. Split out of KeyboardRoot.kt.
 *
 * These belong in one file because they all mutate the same PlacementState and have to agree about
 * the keyboard's geometry — see FLOATING_HANDLE_HEIGHT_DP, which must be accounted for in three
 * places at once or the overlay's handles land off the keyboard's real edges.
 */

/**
 * Live size/position for the current placement, seeded from preferences and mutated by resize
 * drags.
 *
 * Local state rather than reading [LayoutSettings] directly, because a drag updates this on every
 * frame and preferences are a SharedPreferences write plus a StateFlow emission plus a
 * recomposition of everything that observes them — fine once per gesture ([commit]), not sixty
 * times a second. Same split Settings' own `KeyboardSizePositionOverlay` already uses.
 *
 * Every setter clamps through [KeyboardPlacementGeometry], so there is no path by which a drag can
 * leave the keyboard off screen or too small to type on, whatever order the user drags in.
 */
@androidx.compose.runtime.Stable
internal class PlacementState(
    private val settings: LayoutSettings,
    private val screenWidthDp: Int,
    private val screenHeightDp: Int,
    private val onCommit: (width: Int, height: Int, x: Int, y: Int, bottomOffset: Int) -> Unit,
) {
    private val placement = settings.placement

    var widthDp by androidx.compose.runtime.mutableFloatStateOf(
        when {
            placement == KeyboardPlacement.FLOATING ->
                KeyboardPlacementGeometry.clampFloatingWidth(settings.floatingWidthDp, screenWidthDp).toFloat()
            placement.isOneHanded ->
                KeyboardPlacementGeometry.clampOneHandedWidth(settings.oneHandedWidthDp, screenWidthDp).toFloat()
            else -> screenWidthDp.toFloat()
        },
    )
        private set

    var keyboardHeightDpFloat by androidx.compose.runtime.mutableFloatStateOf(
        if (placement == KeyboardPlacement.FLOATING) {
            KeyboardPlacementGeometry.clampFloatingHeight(settings.floatingHeightDp, screenHeightDp).toFloat()
        } else {
            settings.keyboardHeightDp.toFloat()
        },
    )
        private set

    /** Left edge, from the window's left. Only meaningful while floating. */
    // Clamped to *this* screen, not taken as stored. The stored position was clamped against
    // whatever screen it was dragged on, so a keyboard parked at the right of a landscape screen
    // came back in portrait hundreds of dp past the right edge — invisible, with no way to reach it
    // (real bug). The state is rebuilt on rotation (rememberPlacementState is keyed on the screen
    // size), so this runs for every new screen size.
    var floatingXDpFloat by androidx.compose.runtime.mutableFloatStateOf(
        KeyboardPlacementGeometry.clampFloatingX(
        (
            settings.floatingXDp.takeIf { it != LayoutSettings.UNSET_POSITION }
                // Never positioned before — centre it rather than dropping it in a corner the user
                // then has to drag it out of.
                ?: KeyboardPlacementGeometry.defaultFloatingX(
                    KeyboardPlacementGeometry.clampFloatingWidth(settings.floatingWidthDp, screenWidthDp),
                    screenWidthDp,
                )
            ).toFloat(),
            widthDp,
            screenWidthDp,
        ),
    )
        private set

    /**
     * How far a docked keyboard is raised off the bottom edge.
     *
     * Lives here, alongside floating position and size, because the quick-access overlay now
     * repositions as well as resizes — matching what Settings' "Keyboard size & position" screen
     * has always done. Before this it was reachable only from Settings, which meant the overlay
     * called "Resize" could change a docked keyboard's height but not where it sat.
     */
    var bottomOffsetDpFloat by androidx.compose.runtime.mutableFloatStateOf(settings.bottomOffsetDp.toFloat())
        private set

    /** Bottom edge, measured *up* from the window's bottom. See clampFloatingY's doc for why up. */
    var floatingBottomDpFloat by androidx.compose.runtime.mutableFloatStateOf(
        // Same as floatingXDpFloat: a landscape position can be above the top of a portrait screen.
        KeyboardPlacementGeometry.clampFloatingY(
            settings.floatingYDp.toFloat(),
            keyboardHeightDpFloat + SUGGESTION_STRIP_HEIGHT_DP + FLOATING_HANDLE_HEIGHT_DP,
            screenHeightDp,
        ),
    )
        private set

    val keyboardHeightDp: Int get() = keyboardHeightDpFloat.roundToInt()
    val floatingXDp: Int get() = floatingXDpFloat.roundToInt()
    val floatingBottomDp: Int get() = floatingBottomDpFloat.roundToInt()
    val bottomOffsetDp: Int get() = bottomOffsetDpFloat.roundToInt()

    /** What [move]'s vertical clamp measures against, so it has to match what is actually on
     * screen: a floating keyboard also carries [FloatingMoveHandle] above the strip, and omitting
     * it here would let the top of the keyboard be dragged that far past the top edge. */
    private val totalHeightDp: Float
        get() = keyboardHeightDpFloat + SUGGESTION_STRIP_HEIGHT_DP +
            if (placement == KeyboardPlacement.FLOATING) FLOATING_HANDLE_HEIGHT_DP else 0

    fun resizeWidth(deltaDp: Float) {
        widthDp = when {
            placement == KeyboardPlacement.FLOATING ->
                KeyboardPlacementGeometry.clampFloatingWidth((widthDp + deltaDp).roundToInt(), screenWidthDp).toFloat()
            placement.isOneHanded ->
                KeyboardPlacementGeometry.clampOneHandedWidth((widthDp + deltaDp).roundToInt(), screenWidthDp).toFloat()
            else -> widthDp // docked is always full width; nothing to drag
        }
    }

    fun resizeHeight(deltaDp: Float) {
        val next = keyboardHeightDpFloat + deltaDp
        keyboardHeightDpFloat = if (placement == KeyboardPlacement.FLOATING) {
            KeyboardPlacementGeometry.clampFloatingHeight(next.roundToInt(), screenHeightDp).toFloat()
        } else {
            next.coerceIn(LayoutSettings.MIN_HEIGHT_DP.toFloat(), LayoutSettings.MAX_HEIGHT_DP.toFloat())
        }
    }

    /**
     * Accumulates a drag delta. Stays in float throughout — see
     * [KeyboardPlacementGeometry.clampFloatingX]`(Float, Float, Int)`: rounding the running total
     * each frame discards the fraction, so a slow drag moved the keyboard nowhere at all and a
     * faster one advanced in visible one-dp steps. Rounding happens once, in [commit].
     */
    fun move(deltaXDp: Float, deltaYDp: Float) {
        if (placement != KeyboardPlacement.FLOATING) return
        floatingXDpFloat = KeyboardPlacementGeometry
            .clampFloatingX(floatingXDpFloat + deltaXDp, widthDp, screenWidthDp)
        // Dragging the finger *down* (positive y) lowers the keyboard, which decreases a value
        // measured upward from the bottom — hence the subtraction.
        floatingBottomDpFloat = KeyboardPlacementGeometry
            .clampFloatingY(floatingBottomDpFloat - deltaYDp, totalHeightDp, screenHeightDp)
    }

    /**
     * Raises or lowers a **docked or one-handed** keyboard. The floating equivalent is [move];
     * these are separate because they mean different things — floating has a free x/y position,
     * while a docked keyboard only ever sits at some distance above the bottom edge.
     *
     * Dragging up (negative delta, since y decreases upward) raises the keyboard, so the sign is
     * inverted here exactly as it is in [move].
     */
    fun raise(deltaYDp: Float) {
        if (placement == KeyboardPlacement.FLOATING) return
        bottomOffsetDpFloat = KeyboardPlacementGeometry
            .clampBottomOffset(bottomOffsetDpFloat - deltaYDp, totalHeightDp, screenHeightDp)
    }

    fun commit() =
        onCommit(widthDp.roundToInt(), keyboardHeightDp, floatingXDp, floatingBottomDp, bottomOffsetDp)
}

/** Keyed on the settings that seed it, so an external change (Settings, or switching placement)
 * re-seeds rather than leaving stale local values on screen. */
@Composable
internal fun rememberPlacementState(
    viewModel: KeyboardViewModel,
    settings: LayoutSettings,
    screenWidthDp: Int,
    screenHeightDp: Int,
): PlacementState = remember(
    viewModel,
    settings.placement,
    settings.floatingWidthDp,
    settings.floatingHeightDp,
    settings.floatingXDp,
    settings.floatingYDp,
    settings.oneHandedWidthDp,
    settings.keyboardHeightDp,
    screenWidthDp,
    screenHeightDp,
) {
    PlacementState(settings, screenWidthDp, screenHeightDp, viewModel::commitPlacementBounds)
}

/** One quick-access tile: icon over label, in a 4-column grid. */
private data class QuickTile(
    val label: String,
    val icon: ImageVector,
    val active: Boolean,
    /** A language's code (EN, NE), drawn in place of [icon]: languages differ by code, not globe. */
    val badge: String? = null,
    /** On/off modes (incognito, floating…) are read out with their state; actions aren't. */
    val toggle: Boolean = true,
    /** What a cycling tile is on now (Theme: "Aurora"; Light / dark: "Dark"), under its name. */
    val detail: String? = null,
    /** Long-press: the tile's own setting in Settings, if it has one. */
    val onLongClick: (() -> Unit)? = null,
    val onClick: () -> Unit,
)

/**
 * The panel behind the quick-access button — the keyboard's own home for decisions about *where it
 * sits*, which are made while looking at the app being typed into and so have no business being in
 * Settings.
 *
 * Occupies the key-grid slot (same one the extension panels use) rather than floating over the
 * keys: these tiles change the keyboard's size and position, and a panel overlapping the thing it
 * is about would hide the result of every tap.
 *
 * A tile for the mode you are already in is highlighted and switches back to docked, so each is its
 * own off switch — no separate "back to normal" control to find.
 */
@Composable
internal fun QuickAccessPanel(
    viewModel: KeyboardViewModel,
    theme: OmakeyTheme,
    fontFamily: androidx.compose.ui.text.font.FontFamily?,
    feedback: KeyboardFeedback,
    placement: KeyboardPlacement,
    heightDp: Int,
    /** Enabled languages; the Language tile only appears when there is a choice to make. */
    languageCount: Int,
    incognito: Boolean,
    layoutMode: dev.omakey.core.theme.LayoutMode,
    /** Compact mode is on; the Compact tile is highlighted and turns it off. */
    compact: Boolean,
    /** The keyboard is split right now; the Split tile is highlighted. See SplitLayout. */
    split: Boolean,
    /** Which screen class (wide or narrow) the Split tile's choice is remembered for. */
    screenWidthDp: Int,
    onOpenSettings: () -> Unit,
    /** Opens Settings at one setting (`key:…` / `page:…`, see quickTileSetting). */
    onOpenSetting: (String) -> Unit = {},
) {
    val isGrid = layoutMode == dev.omakey.core.theme.LayoutMode.GRID
    // Which tiles, in what order: the user's choice (Settings → Quick access).
    val context = androidx.compose.ui.platform.LocalContext.current
    val tilePrefs = remember { dev.omakey.core.layout.QuickAccessPreferences(context) }
    androidx.compose.runtime.DisposableEffect(tilePrefs) { onDispose { tilePrefs.close() } }
    val chosen by tilePrefs.tiles.collectAsState()
    val autocorrectOn by viewModel.autocorrectOn.collectAsState()
    val numberRowOn by viewModel.numberRowOn.collectAsState()
    val ui by viewModel.uiState.collectAsState()
    fun tileFor(id: dev.omakey.core.layout.QuickTileId): QuickTile? = when (id) {
        // Here rather than in the text tools: it is a mode, like one-handed or floating, and the
        // moment you want it is while typing — leaving the field to find it in Settings defeats it.
        dev.omakey.core.layout.QuickTileId.INCOGNITO -> QuickTile(if (incognito) "Incognito on" else "Incognito", PhosphorIncognito, incognito) {
            feedback.play(if (incognito) dev.omakey.core.feedback.FeedbackEvent.TOGGLE_OFF else dev.omakey.core.feedback.FeedbackEvent.TOGGLE_ON); viewModel.toggleIncognito()
        }
        dev.omakey.core.layout.QuickTileId.ONE_HANDED -> QuickTile("One-handed", PhosphorOneHanded, placement.isOneHanded) {
            feedback.play(if (placement.isOneHanded) dev.omakey.core.feedback.FeedbackEvent.TOGGLE_OFF else dev.omakey.core.feedback.FeedbackEvent.TOGGLE_ON); viewModel.toggleOneHanded()
        }
        dev.omakey.core.layout.QuickTileId.FLOATING -> QuickTile("Floating", PhosphorFloating, placement == KeyboardPlacement.FLOATING) {
            feedback.play(dev.omakey.core.feedback.FeedbackEvent.TOGGLE_ON); viewModel.setPlacement(KeyboardPlacement.FLOATING)
        }
        dev.omakey.core.layout.QuickTileId.RESIZE -> QuickTile("Resize", PhosphorResize, false, toggle = false) {
            feedback.play(dev.omakey.core.feedback.FeedbackEvent.PANEL_OPEN); viewModel.setResizing(true)
        }
        // Highlighted while Grid is on; tapping flips between the two layout styles.
        dev.omakey.core.layout.QuickTileId.GRID -> QuickTile("Grid layout", PhosphorGrid, isGrid) {
            feedback.play(if (isGrid) dev.omakey.core.feedback.FeedbackEvent.TOGGLE_OFF else dev.omakey.core.feedback.FeedbackEvent.TOGGLE_ON); viewModel.toggleLayoutMode()
        }
        // Hides the spacebar row; highlighted while on, tapping again brings it back.
        dev.omakey.core.layout.QuickTileId.COMPACT -> QuickTile("Compact", PhosphorRows, compact) {
            feedback.play(if (compact) dev.omakey.core.feedback.FeedbackEvent.TOGGLE_OFF else dev.omakey.core.feedback.FeedbackEvent.TOGGLE_ON); viewModel.toggleCompactMode()
        }
        // Flips split for this screen size (wide or narrow); from floating or one-handed it docks
        // the keyboard and splits it.
        dev.omakey.core.layout.QuickTileId.SPLIT -> QuickTile("Split", PhosphorSplit, split) {
            feedback.play(if (split) dev.omakey.core.feedback.FeedbackEvent.TOGGLE_OFF else dev.omakey.core.feedback.FeedbackEvent.TOGGLE_ON); viewModel.toggleSplit(screenWidthDp)
        }
        dev.omakey.core.layout.QuickTileId.THEME -> QuickTile("Theme", PhosphorPalette, false, toggle = false, detail = ui.themeName) {
            feedback.play(dev.omakey.core.feedback.FeedbackEvent.ACTION); viewModel.cycleTheme()
        }
        dev.omakey.core.layout.QuickTileId.LIGHT_DARK -> QuickTile(
            "Light / dark",
            when (ui.themeMode) {
                dev.omakey.core.theme.ThemeMode.PHONE -> dev.omakey.core.icons.OmakeyIcons.Phone
                dev.omakey.core.theme.ThemeMode.LIGHT -> dev.omakey.core.icons.OmakeyIcons.Sun
                dev.omakey.core.theme.ThemeMode.DARK -> dev.omakey.core.icons.OmakeyIcons.Moon
            },
            false,
            toggle = false,
            detail = dev.omakey.app.keyboard.themeModeLabel(ui.themeMode),
        ) {
            feedback.play(dev.omakey.core.feedback.FeedbackEvent.ACTION); viewModel.cycleThemeMode()
        }
        dev.omakey.core.layout.QuickTileId.SETTINGS -> QuickTile("Settings", PhosphorGear, false, toggle = false) {
            feedback.play(dev.omakey.core.feedback.FeedbackEvent.ACTION); viewModel.closeQuickAccess(); onOpenSettings()
        }
        // Only with a choice to make.
        dev.omakey.core.layout.QuickTileId.LANGUAGE -> if (languageCount > 1) {
            QuickTile("Language", PhosphorGlobe, false, toggle = false) { feedback.play(dev.omakey.core.feedback.FeedbackEvent.PANEL_OPEN); viewModel.openLanguagePicker(fromQuickAccess = true) }
        } else null
        dev.omakey.core.layout.QuickTileId.AUTOCORRECT -> QuickTile("Autocorrect", dev.omakey.core.icons.OmakeyIcons.Check, autocorrectOn) {
            feedback.play(if (autocorrectOn) dev.omakey.core.feedback.FeedbackEvent.TOGGLE_OFF else dev.omakey.core.feedback.FeedbackEvent.TOGGLE_ON); viewModel.toggleAutocorrect()
        }
        dev.omakey.core.layout.QuickTileId.CLIPBOARD -> QuickTile("Clipboard", dev.omakey.core.icons.OmakeyIcons.Clipboard, false, toggle = false) {
            feedback.play(dev.omakey.core.feedback.FeedbackEvent.PANEL_OPEN); viewModel.selectExtension("builtin.clipboard")
        }
        dev.omakey.core.layout.QuickTileId.EMOJI -> QuickTile("Emoji", dev.omakey.core.icons.OmakeyIcons.Emoji, false, toggle = false) {
            feedback.play(dev.omakey.core.feedback.FeedbackEvent.PANEL_OPEN); viewModel.selectExtension("builtin.emoji")
        }
        // Only where the phone has a voice typing keyboard to hand over to.
        dev.omakey.core.layout.QuickTileId.VOICE -> if (ui.voiceAvailable) {
            QuickTile("Voice typing", dev.omakey.core.icons.OmakeyIcons.Mic, false, toggle = false) {
                feedback.play(dev.omakey.core.feedback.FeedbackEvent.ACTION); viewModel.closeQuickAccess(); viewModel.startVoiceTyping()
            }
        } else null
        dev.omakey.core.layout.QuickTileId.WORD_CHOICES -> QuickTile("Word choices", dev.omakey.core.icons.OmakeyIcons.Type, ui.candidatesOnKeysSetting) {
            feedback.play(if (ui.candidatesOnKeysSetting) dev.omakey.core.feedback.FeedbackEvent.TOGGLE_OFF else dev.omakey.core.feedback.FeedbackEvent.TOGGLE_ON); viewModel.toggleCandidatesOnKeys()
        }
        dev.omakey.core.layout.QuickTileId.NUMBER_ROW -> QuickTile("Number row", dev.omakey.core.icons.OmakeyIcons.Hash, numberRowOn) {
            feedback.play(if (numberRowOn) dev.omakey.core.feedback.FeedbackEvent.TOGGLE_OFF else dev.omakey.core.feedback.FeedbackEvent.TOGGLE_ON); viewModel.toggleNumberRow()
        }
    }
    // Long-press any tile with a setting behind it to go straight there.
    val tiles = chosen.shown.mapNotNull { id ->
        tileFor(id)?.let { tile ->
            val target = dev.omakey.app.keyboard.quickTileSetting(id) ?: return@let tile
            tile.copy(onLongClick = {
                feedback.play(dev.omakey.core.feedback.FeedbackEvent.ACTION)
                viewModel.closeQuickAccess()
                onOpenSetting(target)
            })
        }
    }

    TilePanel(
        title = "Quick access",
        closeDescription = "Close quick access",
        showHeader = false,
        onClose = { viewModel.closeQuickAccess() },
        tiles = tiles,
        theme = theme,
        fontFamily = fontFamily,
        feedback = feedback,
        heightDp = heightDp,
    )
}

/**
 * The language picker: every enabled language as a tile, the active one highlighted, plus a way
 * into Settings to add more. Opened by long-pressing the language key or from quick access, and
 * shown in the key-grid slot for the same reason quick access is.
 */
@Composable
internal fun LanguagePickerPanel(
    viewModel: KeyboardViewModel,
    languages: List<dev.omakey.app.keyboard.LanguageOption>,
    activeLanguageId: String,
    activeLayoutId: String,
    theme: OmakeyTheme,
    fontFamily: androidx.compose.ui.text.font.FontFamily?,
    feedback: KeyboardFeedback,
    heightDp: Int,
    onOpenSettings: () -> Unit,
    onOpenSetting: (String) -> Unit = {},
) {
    // Long-press a language or layout: its settings, in Languages.
    val toLanguages = {
        feedback.play(dev.omakey.core.feedback.FeedbackEvent.ACTION)
        viewModel.closeLanguagePicker()
        onOpenSetting("key:LANGUAGES")
    }
    val languageTiles = languages.map { language ->
        QuickTile(language.nativeName, PhosphorGlobe, language.id == activeLanguageId, badge = dev.omakey.core.locale.flagEmoji(language.id) ?: language.id.substringBefore('_').take(2).uppercase(), onLongClick = toLanguages) {
            feedback.play(dev.omakey.core.feedback.FeedbackEvent.ACTION); viewModel.selectLanguage(language.id)
        }
    }
    // The active language's layouts, when it has a choice — French AZERTY/QWERTY, Nepali
    // Romanized/Devanagari — so switching layout doesn't mean a trip to Settings.
    val layoutTiles = languages.firstOrNull { it.id == activeLanguageId }?.layouts.orEmpty().map { (id, name) ->
        QuickTile(name, PhosphorKeyboard, id == activeLayoutId, onLongClick = toLanguages) {
            feedback.play(dev.omakey.core.feedback.FeedbackEvent.ACTION); viewModel.chooseLayout(id)
        }
    }
    val tiles = languageTiles + layoutTiles + QuickTile("Add languages", PhosphorGear, false, toggle = false) {
        feedback.play(dev.omakey.core.feedback.FeedbackEvent.ACTION); viewModel.closeLanguagePicker(); onOpenSettings()
    }
    TilePanel(
        title = "Language",
        closeDescription = "Close language picker",
        onClose = { viewModel.closeLanguagePicker() },
        tiles = tiles,
        theme = theme,
        fontFamily = fontFamily,
        feedback = feedback,
        heightDp = heightDp,
    )
}

/** A back arrow and title over a 4-column grid of [tiles] — quick access and the language picker. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class) // combinedClickable with an interactionSource
@Composable
private fun TilePanel(
    title: String,
    closeDescription: String,
    /** Quick access has no header (developer: it took space from the tiles); the Quick access
     * button in the bar opens and closes it. The language picker keeps its title. */
    showHeader: Boolean = true,
    onClose: () -> Unit,
    tiles: List<QuickTile>,
    theme: OmakeyTheme,
    fontFamily: androidx.compose.ui.text.font.FontFamily?,
    feedback: KeyboardFeedback,
    heightDp: Int,
) {
    val isGridMode = dev.omakey.core.theme.LocalKeyboardLayoutMode.current == dev.omakey.core.theme.LayoutMode.GRID
    Column(
        Modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .background(theme.keyboardBackground.toComposeColor())
            // Same outer border KeyGrid draws in Grid mode. The strip above leaves its bottom edge
            // to whatever sits below it, so without this the seam under the strip went missing
            // whenever a panel replaced the keys (real bug).
            .let { m -> if (isGridMode) m.border(theme.gridBorderWidth.toDp(), theme.gridBorderColor.toComposeColor()) else m },
    ) {
        if (showHeader) {
        Row(
            Modifier.fillMaxWidth().height(44.dp).padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                color = theme.fadedLabelOn(theme.keyboardBackground, 0.8f).toComposeColor(),
                fontFamily = fontFamily ?: dev.omakey.app.design.Figtree,
                fontSize = 13.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Box(
                Modifier
                    .size(44.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .clickable(onClickLabel = closeDescription) { feedback.play(dev.omakey.core.feedback.FeedbackEvent.PANEL_CLOSE); onClose() }
                    .semantics { contentDescription = closeDescription },
                contentAlignment = Alignment.Center,
            ) {
                Icon(dev.omakey.core.icons.OmakeyIcons.Close, contentDescription = null, tint = theme.labelOn(theme.keyboardBackground).toComposeColor(), modifier = Modifier.size(20.dp))
            }
        }
        } else {
            androidx.compose.foundation.layout.Spacer(Modifier.height(6.dp))
        }
        androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
            columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(4),
            modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 8.dp),
        ) {
            gridItems(tiles) { tile ->
                val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                val isPressed by interactionSource.collectIsPressedAsState()
                // An active tile is ink — the theme's label colour as fill — with an accent dot,
                // so "on" reads the same on every theme. The rest sit on the key colour.
                val ink = theme.labelOn(theme.keyboardBackground)
                val background = when {
                    tile.active -> ink
                    isPressed -> theme.keyBackgroundPressed
                    isGridMode -> theme.keyboardBackground
                    else -> theme.keyBackground
                }
                val foreground = if (tile.active) theme.onInk else theme.labelOn(background)
                val shape = androidx.compose.foundation.shape.RoundedCornerShape(if (isGridMode) 0.dp else 14.dp)
                Box(
                    modifier = Modifier
                        .padding(4.dp)
                        .fillMaxWidth()
                        .height(76.dp)
                        .background(background.toComposeColor(), shape)
                        .let { m ->
                            if (isGridMode) m.border(theme.gridBorderWidth.toDp(), theme.gridBorderColor.toComposeColor()) else m
                        }
                        .combinedClickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onLongClickLabel = if (tile.onLongClick != null) "Open its settings" else null,
                            onLongClick = tile.onLongClick,
                            onClick = tile.onClick,
                        )
                        .semantics {
                            contentDescription = tile.label
                            if (tile.toggle) stateDescription = if (tile.active) "On" else "Off" else role = androidx.compose.ui.semantics.Role.Button
                        },
                ) {
                    if (tile.active) {
                        Box(
                            Modifier.align(Alignment.TopEnd).padding(9.dp).size(6.dp)
                                .background(theme.accent.toComposeColor(), androidx.compose.foundation.shape.CircleShape),
                        )
                    }
                    Column(
                        Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                    ) {
                        if (tile.badge != null && tile.badge.length > 2) {
                            // A flag (an emoji, not two Latin letters): drawn as itself.
                            Text(text = tile.badge, fontSize = 22.sp)
                        } else if (tile.badge != null) {
                            Text(
                                text = tile.badge,
                                color = foreground.toComposeColor(),
                                fontFamily = dev.omakey.app.design.Figtree,
                                fontSize = 11.sp,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                modifier = Modifier
                                    .border(1.5.dp, foreground.toComposeColor(), androidx.compose.foundation.shape.RoundedCornerShape(5.dp))
                                    .padding(horizontal = 4.dp, vertical = 1.dp),
                            )
                        } else {
                            Icon(
                                imageVector = tile.icon,
                                contentDescription = null,
                                tint = foreground.toComposeColor(),
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Text(
                            text = tile.label,
                            color = foreground.toComposeColor(),
                            fontFamily = fontFamily ?: dev.omakey.app.design.Figtree,
                            fontSize = 12.sp,
                            fontWeight = if (tile.active) androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Medium,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp),
                        )
                        if (tile.detail != null) {
                            Text(
                                text = tile.detail,
                                color = theme.fadedLabelOn(background, 0.4f).toComposeColor(),
                                fontFamily = fontFamily ?: dev.omakey.app.design.Figtree,
                                fontSize = 10.5.sp,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                modifier = Modifier.padding(start = 4.dp, end = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * The narrow column of buttons filling the space a one-handed keyboard leaves behind — switch
 * side, expand back to full width, resize. Same three Gboard puts there, and for the same reason:
 * the gutter is dead space that the hand not holding the phone can't reach anyway, so the controls
 * for getting *out* of one-handed mode belong in it.
 */
@Composable
internal fun OneHandedGutter(
    viewModel: KeyboardViewModel,
    theme: OmakeyTheme,
    placement: KeyboardPlacement,
    heightDp: Int,
    feedback: KeyboardFeedback,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.height(heightDp.dp).width(KeyboardPlacementGeometry.ONE_HANDED_GUTTER_DP.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // The switch-side arrow points where the keyboard is *going*, so it mirrors with the
        // current side — an arrow pointing left while the keyboard is already on the left reads as
        // a broken button. Mirroring the one glyph beats shipping a second, near-identical icon.
        val switchSideMirrored = placement == KeyboardPlacement.ONE_HANDED_LEFT
        val buttons = listOf(
            Triple("Switch side", PhosphorSwitchSide) { viewModel.switchOneHandedSide() },
            Triple("Full width", PhosphorExpand) { viewModel.setPlacement(KeyboardPlacement.DOCKED) },
            Triple("Size & position", PhosphorResize) { viewModel.setResizing(true) },
        )
        buttons.forEach { (description, icon, action) ->
            val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            val isPressed by interactionSource.collectIsPressedAsState()
            // A 48 dp touch target, like every other control, around the 40 dp tile that is drawn.
            Box(
                Modifier
                    .padding(vertical = 2.dp)
                    .size(48.dp)
                    .clickable(interactionSource = interactionSource, indication = null) { feedback.play(dev.omakey.core.feedback.FeedbackEvent.ACTION); action() }
                    .semantics { contentDescription = description }
                    .padding(4.dp)
                    .background(
                        if (isPressed) theme.keyBackgroundPressed.toComposeColor() else theme.keyBackground.toComposeColor(),
                        androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = theme.labelOn(if (isPressed) theme.keyBackgroundPressed else theme.keyBackground).toComposeColor(),
                    modifier = Modifier
                        .size(20.dp)
                        .then(
                            if (icon == PhosphorSwitchSide && switchSideMirrored) {
                                Modifier.graphicsLayer(scaleX = -1f)
                            } else {
                                Modifier
                            },
                        ),
                )
            }
        }
    }
}

/**
 * Drag-to-resize, drawn over the keyboard in whatever placement it is currently in.
 *
 * Which edges are draggable follows from the placement, because that is what "resize in the current
 * mode" means — a docked keyboard has no width to change, a floating one has both dimensions and a
 * position, a one-handed one has a width worth changing and a height shared with docked:
 *
 * | placement   | draggable                                |
 * |-------------|------------------------------------------|
 * | docked      | top edge → height                        |
 * | one-handed  | inner edge → width; top edge → height    |
 * | floating    | corner → width + height; body → position |
 *
 * Corner brackets rather than a full outline: they mark the grab targets, which an outline does
 * not, and they leave the keys underneath readable while dragging.
 *
 * Everything is live — the keyboard behind this really is resizing as the finger moves, rather than
 * showing a ghost that snaps into place on release. The value is written to preferences once, on
 * release (see [PlacementState.commit]).
 */
/**
 * The grab bar along the top of a floating keyboard.
 *
 * Drags move the keyboard live and write the new position once on release, the same contract
 * [ResizeOverlay] uses — [PlacementState] already owns the clamping and the single commit, so this
 * adds an affordance rather than a second source of truth for where the keyboard is.
 *
 * A dedicated strip rather than making the whole keyboard draggable: every other pixel of a
 * keyboard is a key, and a drag that starts on a key has to stay a swipe gesture. This is the only
 * surface that can afford to mean "move me".
 *
 * `consume()` on each change matters more here than it looks — without it the drag would also reach
 * the key grid's own pointer loop underneath and be read as a surface swipe.
 */
@Composable
internal fun FloatingMoveHandle(theme: OmakeyTheme, place: PlacementState) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    Box(
        Modifier
            .fillMaxWidth()
            .height(FLOATING_HANDLE_HEIGHT_DP.dp)
            // Keyed on `place`, not Unit. Each drag ends in commit(), which writes the preferences,
            // and PlacementState is rebuilt from them — so a handler keyed on Unit kept feeding the
            // *first* instance. Every drag after the first moved an object nothing reads anymore:
            // no live movement, then a jump on release (real bug: "only the first drag is smooth").
            // The same applies to every drag handler in this file.
            .pointerInput(place) {
                detectDragGestures(onDragEnd = { place.commit() }) { change, dragAmount ->
                    change.consume()
                    with(density) { place.move(dragAmount.x.toDp().value, dragAmount.y.toDp().value) }
                }
            }
            .semantics { contentDescription = "Move keyboard" },
        contentAlignment = Alignment.Center,
    ) {
        // The label colour for the keyboard background, faded but held at WCAG's 3:1 for UI —
        // not keyBackgroundPressed, which is designed to contrast with *keyBackground* and a
        // custom theme is free to set equal to keyboardBackground, which is what this sits on.
        // Raw keyTextColor was the next attempt, but it is chosen against the keys, and a custom
        // theme can pair a light key with a dark background; fadedLabelOn checks the real surface.
        Box(
            Modifier
                .size(width = 40.dp, height = 5.dp)
                .background(
                    theme.fadedLabelOn(theme.keyboardBackground, 0.4f, dev.omakey.core.theme.ThemeDerivation.MIN_UI_CONTRAST).toComposeColor(),
                    androidx.compose.foundation.shape.RoundedCornerShape(2.5.dp),
                ),
        )
    }
}

/**
 * Drag up to raise a docked or one-handed keyboard off the bottom edge, for thumb reach.
 *
 * The floating equivalent is the whole keyboard body (there is nothing else it could usefully do
 * while floating). Here the body is full of keys the user may want to see, so this is a discrete
 * grip in the middle — the same affordance, in the same place, as Settings' "Keyboard size &
 * position" screen, so the two do not teach different gestures for the same adjustment.
 *
 * Vertical-only: a docked keyboard has no horizontal position to change.
 */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.RaiseHandle(
    place: PlacementState,
    density: androidx.compose.ui.unit.Density,
) {
    val theme = LocalOmakeyTheme.current
    // Styled as Settings' Size & position grip (an ink pill), so the two places to set the lift
    // look and work alike. Ink is the same colour as Done's.
    val ink = theme.labelOn(theme.keyboardBackground)
    Box(
        Modifier
            // Below the centre, not on it: "Done" owns the centre of this overlay and is drawn
            // after everything in the `when`, so a grip sharing that spot would be covered by it
            // and simply not receive the drag.
            .align(Alignment.Center)
            .offset(y = 44.dp)
            .size(width = 64.dp, height = 36.dp)
            .background(ink.toComposeColor(), androidx.compose.foundation.shape.RoundedCornerShape(dev.omakey.app.design.Radius.control))
            .pointerInput(place) {
                detectDragGestures(onDragEnd = { place.commit() }) { change, dragAmount ->
                    change.consume()
                    with(density) { place.raise(dragAmount.y.toDp().value) }
                }
            }
            .semantics { contentDescription = "Raise or lower keyboard" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(width = 24.dp, height = 4.dp)
                .background(theme.onInk.toComposeColor(), androidx.compose.foundation.shape.RoundedCornerShape(2.dp)),
        )
    }
}

/** The height bar across the top of a docked keyboard: Settings' Size & position handle, the same
 * 36 dp band and pill. Dragging it up makes the keyboard taller. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.HeightBar(
    place: PlacementState,
    density: androidx.compose.ui.unit.Density,
    drawnRows: Int,
    baseRows: Int,
) {
    val theme = LocalOmakeyTheme.current
    Box(
        Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .height(36.dp)
            .background(theme.solidBackground.toComposeColor())
            .pointerInput(place, drawnRows, baseRows) {
                detectDragGestures(onDragEnd = { place.commit() }) { change, dragAmount ->
                    change.consume()
                    with(density) {
                        place.resizeHeight(dev.omakey.core.layout.SwipeDistance.fullHeightDelta(-dragAmount.y.toDp().value, drawnRows, baseRows))
                    }
                }
            }
            .semantics { contentDescription = "Resize keyboard height" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(width = 44.dp, height = 5.dp)
                .background(theme.keyTextColor.toComposeColor().copy(alpha = 0.55f), androidx.compose.foundation.shape.RoundedCornerShape(3.dp)),
        )
    }
}

@Composable
internal fun androidx.compose.foundation.layout.BoxScope.ResizeOverlay(
    viewModel: KeyboardViewModel,
    theme: OmakeyTheme,
    placement: KeyboardPlacement,
    place: PlacementState,
    totalHeightDp: Int,
    /** Matches the keyboard's own edge gutters so the brackets land on the keys' real edge rather
     * than the window's — only docked keyboards have them (see the root Column's own padding). */
    edgePaddingDp: Int,
    /** Rows drawn, and the rows the keyboard's height is divided into. Compact draws one fewer,
     * so a drag is scaled up for the visible edge to follow the finger (see SwipeDistance). */
    drawnRows: Int = 1,
    baseRows: Int = 1,
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    // Drawn over the keyboard, so lifted to 3:1 against it if the accent is too close.
    val accent = theme.accentOn(theme.keyboardBackground).toComposeColor()
    // Bracket arms, drawn at the four corners of the keyboard's own rectangle.
    val bracket = 18.dp
    val stroke = 3.dp

    Box(
        Modifier
            .align(
                when {
                    placement == KeyboardPlacement.FLOATING -> Alignment.BottomStart
                    placement == KeyboardPlacement.ONE_HANDED_RIGHT -> Alignment.TopEnd
                    else -> Alignment.TopStart
                },
            )
            .then(
                if (placement == KeyboardPlacement.FLOATING) {
                    // Same lambda overload as the keyboard container it has to stay aligned
                    // with — if these two used different rounding the brackets would drift off the
                    // keyboard's real edges mid-drag.
                    Modifier.offset {
                        IntOffset(
                            x = place.floatingXDpFloat.dp.roundToPx(),
                            y = -place.floatingBottomDpFloat.dp.roundToPx(),
                        )
                    }
                } else {
                    Modifier
                },
            )
            .padding(horizontal = edgePaddingDp.dp)
            .width((place.widthDp - edgePaddingDp * 2).dp)
            .height(totalHeightDp.dp)
            // Dims the keys 40 %, so the handles and Done read as the thing to touch now.
            .background(theme.solidBackground.toComposeColor().copy(alpha = 0.4f)),
    ) {
        @Composable
        fun Corner(alignment: Alignment, horizontalSign: Int, verticalSign: Int, description: String) {
            Box(
                Modifier
                    .align(alignment)
                    .size(bracket * 2)
                    .pointerInput(place, drawnRows, baseRows) {
                        detectDragGestures(
                            onDragEnd = { place.commit() },
                        ) { change, dragAmount ->
                            change.consume()
                            with(density) {
                                // Sign per corner: dragging the right edge right grows the
                                // keyboard, dragging the left edge right shrinks it. Same for
                                // vertical. Without this, two of the four corners would resize
                                // backwards.
                                place.resizeWidth(dragAmount.x.toDp().value * horizontalSign)
                                place.resizeHeight(
                                    dev.omakey.core.layout.SwipeDistance.fullHeightDelta(dragAmount.y.toDp().value * verticalSign, drawnRows, baseRows),
                                )
                            }
                        }
                    }
                    .semantics { contentDescription = description },
            ) {
                // Two arms meeting at the corner.
                Box(
                    Modifier
                        .align(alignment)
                        .size(width = bracket, height = stroke)
                        .background(accent, androidx.compose.foundation.shape.RoundedCornerShape(2.dp)),
                )
                Box(
                    Modifier
                        .align(alignment)
                        .size(width = stroke, height = bracket)
                        .background(accent, androidx.compose.foundation.shape.RoundedCornerShape(2.dp)),
                )
            }
        }

        when {
            placement == KeyboardPlacement.FLOATING -> {
                Corner(Alignment.TopStart, horizontalSign = -1, verticalSign = -1, description = "Resize from top left")
                Corner(Alignment.TopEnd, horizontalSign = 1, verticalSign = -1, description = "Resize from top right")
                Corner(Alignment.BottomStart, horizontalSign = -1, verticalSign = 1, description = "Resize from bottom left")
                Corner(Alignment.BottomEnd, horizontalSign = 1, verticalSign = 1, description = "Resize from bottom right")
                // The whole body drags the keyboard around — while resizing there is nothing else
                // the body could usefully do, and a dedicated grab handle would be one more small
                // target on an already busy overlay.
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(bracket * 2)
                        .pointerInput(place) {
                            detectDragGestures(
                                onDragEnd = { place.commit() },
                            ) { change, dragAmount ->
                                change.consume()
                                with(density) { place.move(dragAmount.x.toDp().value, dragAmount.y.toDp().value) }
                            }
                        }
                        .semantics { contentDescription = "Move keyboard" },
                )
            }
            placement.isOneHanded -> {
                val inner = if (placement == KeyboardPlacement.ONE_HANDED_LEFT) Alignment.TopEnd else Alignment.TopStart
                val sign = if (placement == KeyboardPlacement.ONE_HANDED_LEFT) 1 else -1
                Corner(inner, horizontalSign = sign, verticalSign = -1, description = "Resize keyboard")
                Corner(
                    if (placement == KeyboardPlacement.ONE_HANDED_LEFT) Alignment.BottomEnd else Alignment.BottomStart,
                    horizontalSign = sign,
                    verticalSign = 1,
                    description = "Resize keyboard",
                )
                RaiseHandle(place, density)
            }
            else -> {
                // Docked: as Settings' Size & position page draws it — a height bar across the
                // top, and the grip in the middle for the lift.
                HeightBar(place, density, drawnRows, baseRows)
                RaiseHandle(place, density)
            }
        }

        // Done sits inside the keyboard's own rectangle, not below it: while floating there is no
        // "below" that belongs to us, and a button outside the touchable region would not receive
        // the tap at all.
        val ink = theme.labelOn(theme.keyboardBackground)
        Box(
            Modifier
                .align(Alignment.Center)
                .height(44.dp)
                .background(ink.toComposeColor(), androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                .clickable { place.commit(); viewModel.setResizing(false) }
                .padding(horizontal = 24.dp)
                .semantics { contentDescription = "Done resizing" },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Done",
                color = theme.onInk.toComposeColor(),
                fontFamily = dev.omakey.app.design.Figtree,
                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                fontSize = 15.sp,
            )
        }
    }
}
