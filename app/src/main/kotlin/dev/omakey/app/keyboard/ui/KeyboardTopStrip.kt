package dev.omakey.app.keyboard.ui

import androidx.compose.foundation.background
import dev.omakey.app.keyboard.switchTargets
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import dev.omakey.core.layout.KeyDefinition
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.omakey.app.keyboard.KeyboardFeedback
import dev.omakey.core.input.InlineAutofill
import dev.omakey.app.keyboard.KeyboardViewModel
import dev.omakey.core.theme.toComposeColor
import dev.omakey.core.theme.toDp
import dev.omakey.core.theme.gridCellBorder
import dev.omakey.core.icons.PhosphorClipboardHistory
import dev.omakey.core.icons.PhosphorCopy
import dev.omakey.core.icons.PhosphorCut
import dev.omakey.core.icons.PhosphorGlobe
import dev.omakey.core.icons.PhosphorSmiley
import dev.omakey.core.icons.PhosphorPaste
import dev.omakey.core.icons.PhosphorQuickAccess
import dev.omakey.core.icons.PhosphorRedo
import dev.omakey.core.icons.PhosphorSelectAll
import dev.omakey.core.icons.PhosphorUndo
import dev.omakey.core.layout.LayoutSettings
import dev.omakey.core.layout.Layouts
import dev.omakey.core.layout.withDigits
import dev.omakey.core.theme.OmakeyTheme
import kotlinx.coroutines.isActive

/*
 * The strip above the keys: the suggestions / numbers / tools pager and everything drawn inside it.
 * Split out of KeyboardRoot.kt.
 */

/** The pager index showing [tab] among [pages]; the first page when [tab] is turned off. */
private fun tabToPage(pages: List<dev.omakey.app.keyboard.TopStripTab>, tab: dev.omakey.app.keyboard.TopStripTab): Int =
    pages.indexOf(tab).coerceAtLeast(0)

/**
 * The strip above the key grid — one shared slot with three horizontally swipeable pages
 * (Fleksy-style, not tap-driven tabs):
 *  1. **Suggestion bar** — quick access on the left, suggested words and emoji in the middle, and
 *     the language button (or the emoji button, if the user swapped the two) on the right.
 *  2. **Numbers.**
 *  3. **Text tools** — undo/redo, select/copy/cut/paste, clipboard.
 *
 * The quick-access and language buttons live on the suggestion page only, not pinned across all
 * three: the numbers and tools pages need the full width, and the suggestion page is the one the
 * keyboard sits on by default.
 *
 * Any of the three can be turned off in Settings (GitHub issue #10); the pager holds only the
 * pages left on (`uiState.topStripPages`). Clipboard mode always has the tools page, since that
 * is what it locks the strip to.
 */
@Composable
internal fun TopStrip(
    viewModel: KeyboardViewModel,
    uiState: dev.omakey.app.keyboard.KeyboardUiState,
    theme: OmakeyTheme,
    fontFamily: androidx.compose.ui.text.font.FontFamily?,
    feedback: KeyboardFeedback,
    clipboardModeActive: Boolean = false,
    quickAccessOpen: Boolean = false,
    /** False in accessible mode, where swipes are off (see SuggestionBarButtons). */
    gesturesActive: Boolean = true,
) {
    val pages = if (clipboardModeActive && dev.omakey.app.keyboard.TopStripTab.TOOLS !in uiState.topStripPages) {
        uiState.topStripPages + dev.omakey.app.keyboard.TopStripTab.TOOLS
    } else {
        uiState.topStripPages
    }
    val toolsPage = pages.indexOf(dev.omakey.app.keyboard.TopStripTab.TOOLS)
    val pagerState = androidx.compose.foundation.pager.rememberPagerState(
        initialPage = if (clipboardModeActive) toolsPage else tabToPage(pages, uiState.topStripTab),
    ) { pages.size }

    // Two-way sync with the ViewModel: a swipe here updates topStripTab (persisted, so the strip
    // reopens on the page it was left on), and an external change scrolls the pager to match.
    // Suppressed in clipboard mode, where the pager is locked to the tools page.
    if (!clipboardModeActive) {
        // Turning a page off shifts the indices of those after it. Only a page change the user
        // made is written back (keyed on currentPage alone, reading the latest pages); the effect
        // below, keyed on the pages, scrolls back to the page that was showing.
        val currentPages by androidx.compose.runtime.rememberUpdatedState(pages)
        androidx.compose.runtime.LaunchedEffect(pagerState.currentPage) {
            currentPages.getOrNull(pagerState.currentPage)?.let(viewModel::selectTopStripTab)
        }
        // A soft detent when the user's swipe lands on a new page. Only after a drag: the strip
        // also turns pages by itself (a new field snaps back to suggestions), silently.
        val dragged by pagerState.interactionSource.collectIsDraggedAsState()
        val userTurned = androidx.compose.runtime.remember { booleanArrayOf(false) }
        if (dragged) userTurned[0] = true
        androidx.compose.runtime.LaunchedEffect(pagerState.settledPage) {
            if (userTurned[0]) feedback.play(dev.omakey.core.feedback.FeedbackEvent.PAGE_SWIPE)
            userTurned[0] = false
        }
        androidx.compose.runtime.LaunchedEffect(uiState.topStripTab, pages) {
            val target = tabToPage(pages, uiState.topStripTab)
            if (pagerState.currentPage != target) pagerState.scrollToPage(target)
        }
    } else {
        androidx.compose.runtime.LaunchedEffect(pages) {
            if (pagerState.currentPage != toolsPage) pagerState.scrollToPage(toolsPage)
        }
    }

    val isGridMode = dev.omakey.core.theme.LocalKeyboardLayoutMode.current == dev.omakey.core.theme.LayoutMode.GRID
    Box(
        Modifier
            .fillMaxWidth()
            .height(44.dp)
            // Grid mode fills with keyboardBackground (the single "Background" field every grid
            // cell uses), not suggestionBarBackground, so an empty strip reads the same as a full one.
            // Drawn past this Box's own sides by the "Add padding" gutters, so the bar's band runs
            // edge to edge like the keyboard while its buttons and words keep the padding.
            .let { m ->
                val fill = if (isGridMode) theme.keyboardBackground.toComposeColor() else theme.suggestionBarBackground.toComposeColor()
                val bleed = if (uiState.layoutSettings.edgePadding && uiState.layoutSettings.placement == dev.omakey.core.layout.KeyboardPlacement.DOCKED) {
                    dev.omakey.core.layout.LayoutSettings.EDGE_PADDING_DP.dp
                } else {
                    0.dp
                }
                m.drawBehind {
                    val b = bleed.toPx()
                    drawRect(fill, topLeft = androidx.compose.ui.geometry.Offset(-b, 0f), size = androidx.compose.ui.geometry.Size(size.width + 2 * b, size.height))
                }
            }
            // Skips the bottom edge: KeyGrid sits flush below and already borders its own top, and
            // drawing both doubled the seam (real bug: "the border above QWERTY is thicker").
            .let { m -> if (isGridMode) m.gridBorderExceptBottom(theme.gridBorderColor.toComposeColor(), theme.gridBorderWidth.toDp()) else m },
    ) {
        androidx.compose.foundation.pager.HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            userScrollEnabled = !clipboardModeActive && pages.size > 1,
            // The default 0.5 threshold needed a near-full-width flick ("not seamless").
            flingBehavior = androidx.compose.foundation.pager.PagerDefaults.flingBehavior(
                state = pagerState,
                snapPositionalThreshold = 0.2f,
            ),
        ) { page ->
            // Same "Show key backgrounds" toggle the letter grid uses, so the strip's controls stay
            // legible on a theme whose suggestion-bar and text colours are close.
            val showKeyBackgrounds = uiState.layoutSettings.showKeyBackgrounds
            when (pages[page]) {
                dev.omakey.app.keyboard.TopStripTab.SUGGESTIONS -> SuggestionBar(viewModel, uiState, theme, fontFamily, feedback, quickAccessOpen, showKeyBackgrounds, gesturesActive)
                dev.omakey.app.keyboard.TopStripTab.SNIPPETS -> SnippetsTabContent(theme, fontFamily, viewModel, feedback, showKeyBackgrounds)
                dev.omakey.app.keyboard.TopStripTab.NUMBERS -> NumbersTabContent(theme, fontFamily, viewModel, feedback, uiState.layout.id, uiState.digits, showKeyBackgrounds)
                dev.omakey.app.keyboard.TopStripTab.TOOLS -> ToolsTabContent(
                    theme, fontFamily, viewModel, feedback, uiState.canUndo, uiState.canRedo,
                    clipboardModeActive = clipboardModeActive,
                    showKeyBackgrounds = showKeyBackgrounds,
                )
            }
        }
    }
}

/**
 * A password manager's inline autofill chips (Android 11+). Each is a view the autofill service
 * draws and handles — tapping one fills the login — so omakey only gives it a place: it never reads
 * one.
 *
 * Only whole chips are ever on screen, a page at a time ([InlineAutofill.chipPages]); swiping the
 * row or tapping its "›" button moves to the next page. A chip is the service's own surface above
 * the keyboard window — that is what makes it tappable — and nothing of omakey's can clip it, so a
 * chip half outside the row covered the quick-access or language button. Four builds tried to crop
 * it (`setClipBounds`, applied on some later frame or not at all) or draw it beneath the window
 * (clipped, but no longer tappable). A chip that isn't on the current page isn't composed at all,
 * so it isn't attached and draws nowhere; widths are known before that, from the layout params the
 * framework sets to the chip's real size.
 */
@Composable
private fun InlineAutofillChips(
    chips: List<android.view.View>,
    edgeInset: androidx.compose.ui.unit.Dp,
    theme: OmakeyTheme,
    feedback: KeyboardFeedback,
) {
    var page by androidx.compose.runtime.remember(chips) { androidx.compose.runtime.mutableIntStateOf(0) }
    // Inset by the grid border the middle box draws on its own edge, so the chips stop short of it
    // rather than covering the language key's border (phone test).
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = edgeInset)) {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val gap = with(density) { INLINE_CHIP_GAP_DP.dp.roundToPx() }
        val padding = with(density) { INLINE_CHIP_ROW_PADDING_DP.dp.roundToPx() }
        val pagerButton = with(density) { STRIP_BUTTON_WIDTH_DP.dp.roundToPx() }
        val pages = InlineAutofill.chipPages(
            widths = chips.map { chip -> chip.layoutParams?.width?.takeIf { it > 0 } ?: chip.width },
            available = constraints.maxWidth - 2 * padding,
            gap = gap,
            pagerButton = pagerButton,
        )
        if (pages.isEmpty()) return@BoxWithConstraints
        val current = page.coerceIn(pages.indices)
        val turnPage = { to: Int ->
            if (to in pages.indices && to != current) {
                feedback.play(dev.omakey.core.feedback.FeedbackEvent.PAGE_SWIPE)
                page = to
            }
        }
        Row(
            Modifier
                .fillMaxSize()
                .pointerInput(pages.size, current) {
                    // A sideways swipe turns the page. Taken on the way in, before the strip's own
                    // pager (which would swipe to the number row), once past touch slop; a drag that
                    // starts on a chip arrives here too, handed back by the chip once it moves.
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        var dragged = 0f
                        var swiping = false
                        while (true) {
                            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            dragged += change.position.x - change.previousPosition.x
                            if (!swiping) swiping = kotlin.math.abs(dragged) > viewConfiguration.touchSlop
                            if (swiping) change.consume()
                        }
                        if (swiping) turnPage(if (dragged < 0) current + 1 else current - 1)
                    }
                }
                .padding(horizontal = INLINE_CHIP_ROW_PADDING_DP.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(INLINE_CHIP_GAP_DP.dp),
        ) {
            for (index in pages[current]) {
                val chip = chips[index]
                androidx.compose.runtime.key(chip) {
                    androidx.compose.ui.viewinterop.AndroidView(
                        factory = {
                            // A page turn or the Suggestions page coming back rebuilds this row, and a
                            // view can only have one parent.
                            (chip.parent as? android.view.ViewGroup)?.removeView(chip)
                            chip
                        },
                        modifier = Modifier.height(INLINE_CHIP_HEIGHT_DP.dp),
                    )
                }
            }
            if (pages.size > 1) {
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                val last = current == pages.lastIndex
                StripButton(
                    theme = theme,
                    active = false,
                    // The last page's button goes back to the first, so every chip is one tap away.
                    description = if (last) "First autofill suggestions" else "More autofill suggestions",
                    onClick = { turnPage(if (last) 0 else current + 1) },
                ) { tint -> Icon(if (last) dev.omakey.core.icons.OmakeyIcons.Back else dev.omakey.core.icons.OmakeyIcons.ChevronRight, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp)) }
            }
        }
    }
}

/** Page one of the strip: quick access, then suggestions, then the language (or emoji) button. */
@Composable
private fun SuggestionBar(
    viewModel: KeyboardViewModel,
    uiState: dev.omakey.app.keyboard.KeyboardUiState,
    theme: OmakeyTheme,
    fontFamily: androidx.compose.ui.text.font.FontFamily?,
    feedback: KeyboardFeedback,
    quickAccessOpen: Boolean,
    showKeyBackgrounds: Boolean,
    gesturesActive: Boolean,
) {
    val trailing = dev.omakey.core.layout.SuggestionBarButtons.trailing(
        languageCount = uiState.languages.switchTargets(),
        emojiSlotKey = uiState.layoutSettings.emojiSlotKey,
        swipeSpacebarForLanguage = uiState.gestureSettings.swipeSpacebarForLanguage,
        gesturesActive = gesturesActive,
    )
    val hasTrailing = trailing.isNotEmpty()
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        StripButton(
            theme = theme,
            active = quickAccessOpen,
            description = if (quickAccessOpen) "Close quick access" else "Quick access",
            onClick = { feedback.play(if (quickAccessOpen) dev.omakey.core.feedback.FeedbackEvent.PANEL_CLOSE else dev.omakey.core.feedback.FeedbackEvent.PANEL_OPEN); viewModel.toggleQuickAccess() },
        ) { tint -> Icon(PhosphorQuickAccess, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp)) }
        // In Grid mode the suggestion area draws its own right edge. The suggestion cells draw theirs
        // too, but with no suggestions (or only emoji, which don't fill the width) nothing did, and
        // the button on the right lost its left border (real bug). Both edges fall on the same
        // pixels when cells are present, so it doesn't thicken.
        val isGridMode = dev.omakey.core.theme.LocalKeyboardLayoutMode.current == dev.omakey.core.theme.LayoutMode.GRID
        Box(
            Modifier.weight(1f).fillMaxHeight().let { m ->
                if (isGridMode && hasTrailing) {
                    m.gridCellBorder(theme.gridBorderColor.toComposeColor(), theme.gridBorderWidth.toDp(), includeBottom = false)
                } else {
                    m
                }
            },
        ) {
            val autofillChips by viewModel.inlineChips.collectAsState()
            // A login field's password-manager chips take the word suggestions' place while they
            // are there; the buttons either side stay.
            if (autofillChips.isNotEmpty()) {
                InlineAutofillChips(
                    autofillChips,
                    edgeInset = if (isGridMode) theme.gridBorderWidth.toDp() else 0.dp,
                    theme = theme,
                    feedback = feedback,
                )
            } else SuggestionsTabContent(
                suggestions = uiState.suggestions,
                emojiSuggestions = uiState.emojiSuggestions,
                loading = uiState.suggestionsLoading,
                firstSuggestionKind = uiState.firstSuggestionKind,
                activeSuggestionIndex = uiState.activeSuggestionIndex,
                revertWord = uiState.revertWord,
                theme = theme,
                fontFamily = fontFamily,
                showKeyBackgrounds = showKeyBackgrounds,
                onAccept = viewModel::onSuggestionAccepted,
                onAcceptEmoji = viewModel::onEmojiSuggestionAccepted,
                snippetOffer = uiState.snippetOffer,
                onAcceptSnippet = viewModel::acceptSnippetOffer,
                clipOffer = uiState.clipOffer,
                onAcceptClip = viewModel::acceptClipOffer,
                suggestionToBlock = uiState.suggestionToBlock,
                onLongPressSuggestion = viewModel::onSuggestionLongPress,
                onConfirmBlock = viewModel::confirmBlockSuggestion,
                onCancelBlock = viewModel::cancelBlockSuggestion,
            )
        }
        // Which button (if any) goes here is SuggestionBarButtons' rule, shared with the autofill
        // request so its chips are sized to the room left.
        for (button in trailing) when (button) {
            dev.omakey.core.layout.SuggestionBarButtons.Trailing.LANGUAGE -> StripButton(
                theme = theme,
                active = uiState.languagePickerOpen,
                description = "Switch language",
                onClick = { feedback.play(dev.omakey.core.feedback.FeedbackEvent.ACTION); viewModel.nextLanguage() },
                onLongClick = { feedback.play(dev.omakey.core.feedback.FeedbackEvent.PANEL_OPEN); viewModel.openLanguagePicker() },
            ) { tint -> Icon(PhosphorGlobe, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp)) }
            dev.omakey.core.layout.SuggestionBarButtons.Trailing.EMOJI -> StripButton(
                theme = theme,
                active = uiState.activeExtensionId != null,
                description = "Emoji and extensions",
                onClick = { feedback.play(if (uiState.activeExtensionId != null) dev.omakey.core.feedback.FeedbackEvent.PANEL_CLOSE else dev.omakey.core.feedback.FeedbackEvent.PANEL_OPEN); viewModel.onKeyTap(dev.omakey.core.layout.SpecialKeyCode.EXTENSIONS) },
            ) { tint -> Icon(PhosphorSmiley, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp)) }
        }
    }
}

/**
 * A square icon button at either end of the suggestion bar. Filled with the theme's accent while
 * [active] (its panel is open), so it reads as a toggle — tapping it again closes the panel.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun StripButton(
    theme: OmakeyTheme,
    active: Boolean,
    description: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    content: @Composable (tint: androidx.compose.ui.graphics.Color) -> Unit,
) {
    val isGridMode = dev.omakey.core.theme.LocalKeyboardLayoutMode.current == dev.omakey.core.theme.LayoutMode.GRID
    val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val background = when {
        active -> theme.accent
        isPressed -> theme.keyBackgroundPressed
        isGridMode -> theme.keyboardBackground
        else -> null
    }
    val tint = when {
        active -> theme.onAccent
        else -> theme.labelOn(background ?: theme.stripSurface(isGridMode))
    }.toComposeColor()
    Box(
        Modifier
            .fillMaxHeight()
            .width(STRIP_BUTTON_WIDTH_DP.dp)
            .padding(if (isGridMode) 0.dp else 6.dp)
            .let { m ->
                when {
                    isGridMode -> m.background(background!!.toComposeColor())
                        .gridCellBorder(theme.gridBorderColor.toComposeColor(), theme.gridBorderWidth.toDp(), includeBottom = false)
                    background != null -> m.background(background.toComposeColor(), androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                    else -> m
                }
            }
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { content(tint) }
}

// internal (not private) so the theme editor's live preview (SettingsActivity's ThemePreviewMock)
// can render a real extension-bar sample with the exact same chip styling — see that call site's
// own doc for why a static sample beats trying to host a full KeyboardViewModel/TopStrip in
// Settings.
// combinedClickable: the long-press on a suggestion (Never suggest).
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun SuggestionsTabContent(
    suggestions: List<String>,
    emojiSuggestions: List<String>,
    /** Model still loading — see [dev.omakey.app.keyboard.KeyboardUiState.suggestionsLoading]. */
    loading: Boolean,
    firstSuggestionKind: dev.omakey.app.keyboard.SuggestionKind,
    activeSuggestionIndex: Int,
    /** See [dev.omakey.app.keyboard.KeyboardUiState.revertWord]. */
    revertWord: String? = null,
    theme: OmakeyTheme,
    fontFamily: androidx.compose.ui.text.font.FontFamily?,
    showKeyBackgrounds: Boolean,
    onAccept: (String) -> Unit,
    onAcceptEmoji: (String) -> Unit,
    /** A typed short code's snippet, offered first (see KeyboardViewModel.acceptSnippetOffer). */
    snippetOffer: dev.omakey.app.keyboard.SnippetOffer? = null,
    onAcceptSnippet: () -> Unit = {},
    /** Text copied a moment ago, offered as a paste chip (see KeyboardViewModel.offerRecentClip). */
    clipOffer: dev.omakey.app.keyboard.ClipOffer? = null,
    onAcceptClip: () -> Unit = {},
    /** A long-pressed suggestion the strip is asking about; see KeyboardViewModel.onSuggestionLongPress. */
    suggestionToBlock: String? = null,
    onLongPressSuggestion: (String) -> Unit = {},
    onConfirmBlock: () -> Unit = {},
    onCancelBlock: () -> Unit = {},
) {
    val isGridMode = dev.omakey.core.theme.LocalKeyboardLayoutMode.current == dev.omakey.core.theme.LayoutMode.GRID
    // -1 means nothing's been cycled yet (via swipe up/down) — treat index 0 as active, same as
    // before cycling existed. Once cycling starts, KeyboardViewModel.applySuggestion() never
    // reorders this list — it only tracks *which* index is currently applied — so the highlighted
    // item must follow that index, not always sit at position 0 (real bug, fixed: swiping to,
    // say, "these" left "this" looking highlighted/quoted the whole time).
    val activeIndex = if (activeSuggestionIndex in suggestions.indices) activeSuggestionIndex else 0

    // Only while there is genuinely nothing to show. A cold start that already has suggestions
    // (because the word was typed after loading finished) must not flash a placeholder over them.
    if (loading && suggestions.isEmpty() && emojiSuggestions.isEmpty() && clipOffer == null) {
        Box(
            Modifier.fillMaxWidth().fillMaxHeight().padding(horizontal = if (isGridMode) 0.dp else 8.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = "Loading suggestions…",
                // Faded to the same degree as an inactive candidate: this is a status note, not
                // something to read or tap, and it occupies a row the eye is trained to scan.
                color = theme.fadedLabelOn(theme.stripSurface(isGridMode), SUGGESTION_FADED_ALPHA).toComposeColor(),
                fontFamily = fontFamily,
                maxLines = 1,
            )
        }
        return
    }

    // A suggestion was long-pressed: the strip becomes the question, in place of the words, until
    // it is answered or the user types on.
    if (suggestionToBlock != null) {
        val stripSurface = theme.stripSurface(isGridMode)
        val ink = theme.labelOn(stripSurface).toComposeColor()
        val onInk = (if (theme.crafted != null) theme.onInk else stripSurface).toComposeColor()
        Row(
            Modifier.fillMaxWidth().fillMaxHeight().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "“$suggestionToBlock”",
                color = ink,
                fontFamily = fontFamily,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "Cancel",
                color = theme.fadedLabelOn(stripSurface, SUGGESTION_FADED_ALPHA).toComposeColor(),
                fontFamily = fontFamily,
                maxLines = 1,
                modifier = Modifier
                    .clickable(onClickLabel = "Keep suggesting it") { onCancelBlock() }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            )
            Text(
                text = "Never suggest",
                color = onInk,
                fontFamily = fontFamily,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                maxLines = 1,
                modifier = Modifier
                    .padding(vertical = 6.dp)
                    .background(ink, androidx.compose.foundation.shape.RoundedCornerShape(if (isGridMode) 0.dp else 10.dp))
                    .clickable(onClickLabel = "Never suggest $suggestionToBlock") { onConfirmBlock() }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
        return
    }

    // A plain Row with the words sharing the width equally, not a scrolling list: at most three
    // words (SUGGESTION_LIMIT) fit, and fixed slots put each candidate in the same place every time.
    Row(
        Modifier.fillMaxWidth().fillMaxHeight().padding(horizontal = if (isGridMode) 0.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // An ink chip for an action rather than a word: the theme's label colour as the fill, so
        // it reads as an action on any theme without borrowing the accent (that's for caps lock
        // and the active key), its content in the strip colour (on a crafted theme: onInk).
        @Composable
        fun androidx.compose.foundation.layout.RowScope.ActionChip(
            icon: androidx.compose.ui.graphics.vector.ImageVector,
            label: String,
            clickLabel: String,
            onClick: () -> Unit,
        ) {
            val stripSurface = theme.stripSurface(isGridMode)
            val inkFill = theme.labelOn(stripSurface).toComposeColor()
            val onInk = (if (theme.crafted != null) theme.onInk else stripSurface).toComposeColor()
            Row(
                Modifier
                    .weight(1f)
                    .padding(horizontal = 3.dp, vertical = 6.dp)
                    .background(inkFill, androidx.compose.foundation.shape.RoundedCornerShape(if (isGridMode) 0.dp else 10.dp))
                    .clickable(onClickLabel = clickLabel) { onClick() }
                    .padding(horizontal = 8.dp)
                    .fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            ) {
                Icon(icon, contentDescription = null, tint = onInk, modifier = Modifier.size(18.dp))
                Text(
                    text = label,
                    color = onInk,
                    fontFamily = fontFamily,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
        }
        // A short code was typed: its snippet takes the first slot. Tapping replaces the code;
        // space never does. Otherwise a clip copied a moment ago takes it: tapping pastes it.
        val offerShown = when {
            snippetOffer != null -> {
                ActionChip(dev.omakey.core.icons.OmakeyIcons.Snippet, snippetOffer.label, "Type snippet", onAcceptSnippet)
                true
            }
            clipOffer != null -> {
                ActionChip(dev.omakey.core.icons.OmakeyIcons.Clipboard, clipOffer.label, "Paste what you copied", onAcceptClip)
                true
            }
            else -> false
        }
        suggestions.take(if (offerShown) 2 else suggestions.size).forEachIndexed { index, suggestion ->
            val isActive = index == activeIndex
            // Quoted, same as Gboard/Fleksy's convention for "this slot is a typo fix," not just
            // another word choice — lets the user tell at a glance that swiping/tapping it
            // corrects a word rather than merely completing or predicting one. Both correction
            // kinds (the word being typed right now, or the one just finished) render the same
            // way here — the difference is only in which text gets edited when accepted. Follows
            // whichever candidate is currently active (see activeIndex above), not always index 0.
            val isCorrection = isActive && firstSuggestionKind != dev.omakey.app.keyboard.SuggestionKind.PLAIN
            // The currently active candidate — the one swipe-up/down cycling moved to and space
            // would actually commit — renders at full opacity while the rest fade, letting the
            // user see at a glance what's about to be typed as they cycle instead of every
            // candidate looking equally "selected."
            // Tracked so a tap fills the whole cell solid (keyBackgroundPressed), same as tapping
            // a letter key in the main grid — real user feedback: without this, tapping a
            // suggestion/tool/tab cell showed no press feedback at all next to keys that do.
            val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            val isPressed by interactionSource.collectIsPressedAsState()
            // Picked against the cell's real fill and faded only as far as WCAG's 4.5:1 allows —
            // a flat 45% alpha left the other candidates at about 2.9:1 on Light.
            val cellSurface = theme.stripCellSurface(isGridMode, showKeyBackgrounds, isPressed)
            val itemColor = (if (isActive) theme.labelOn(cellSurface) else theme.fadedLabelOn(cellSurface, SUGGESTION_FADED_ALPHA)).toComposeColor()
            Box(
                Modifier
                    .weight(1f)
                    .let { m -> if (isGridMode) m.fillMaxHeight() else m.padding(horizontal = 2.dp) }
                    .combinedClickable(
                        interactionSource = interactionSource,
                        // Grid mode's own solid press-fill (below) already gives clear feedback —
                        // a ripple on top of that reads as a redundant second effect.
                        indication = null,
                        onLongClickLabel = "Never suggest",
                        onLongClick = { onLongPressSuggestion(suggestion) },
                    ) { onAccept(suggestion) }
                    .let { m ->
                        // Same grid-cell treatment as KeyRowView: edge-to-edge, square, bordered,
                        // AND filled with keyboardBackground (Grid mode's single "Background"
                        // field — see KeyRowView) — matches the boxed look of the key rows
                        // underneath instead of floating pill-like chips. Real bug, fixed: this had
                        // a border but no background fill of its own, so it stayed transparent and
                        // showed TopStrip's own suggestionBarBackground through instead — on a
                        // custom theme where that differs, every suggestion chip looked like it
                        // was ignoring the theme entirely, while the Numbers row (which reuses
                        // KeyRowView, always filling per cell) looked correct right next to it.
                        if (isGridMode) {
                            m.background(if (isPressed) theme.keyBackgroundPressed.toComposeColor() else theme.keyboardBackground.toComposeColor())
                                // No bottom edge — this chip is the only row inside TopStrip,
                                // which sits flush above KeyGrid; KeyGrid's own top self-border
                                // already owns that seam (see gridCellBorder's includeBottom doc).
                                .gridCellBorder(theme.gridBorderColor.toComposeColor(), theme.gridBorderWidth.toDp(), includeBottom = false)
                                .padding(horizontal = 4.dp, vertical = 6.dp)
                        } else if (showKeyBackgrounds) {
                            // Same "Show key backgrounds" toggle the main key grid uses —
                            // keySpecialBackground (not keyBackground) since a suggestion chip is
                            // a control, not a literal character key, matching how backspace/
                            // shift/etc. render when this toggle is on.
                            m.background(
                                if (isPressed) theme.keyBackgroundPressed.toComposeColor() else theme.keySpecialBackground.toComposeColor(),
                                androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                            ).padding(horizontal = 4.dp, vertical = 6.dp)
                        } else {
                            // Borderless, but still fills with the key tap colour while held.
                            m.background(if (isPressed) theme.keyBackgroundPressed.toComposeColor() else androidx.compose.ui.graphics.Color.Transparent, androidx.compose.foundation.shape.RoundedCornerShape(10.dp)).padding(horizontal = 4.dp, vertical = 6.dp)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.foundation.layout.Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        // The word as typed, after an autocorrect: an undo arrow says a tap puts it back.
                        text = when {
                            isCorrection -> "“$suggestion”"
                            !isActive && revertWord != null && suggestion.equals(revertWord, ignoreCase = true) -> "↩ $suggestion"
                            else -> suggestion
                        },
                        color = itemColor,
                        fontFamily = fontFamily,
                        fontSize = 16.sp,
                        fontWeight = if (isActive) androidx.compose.ui.text.font.FontWeight.Medium else androidx.compose.ui.text.font.FontWeight.Normal,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                    // The word space will type: a short underline, so the active slot reads without
                    // relying on contrast alone. Only when there's a choice to make.
                    if (isActive && suggestions.size > 1) {
                        Box(Modifier.padding(top = 3.dp).size(width = 16.dp, height = 2.dp).background(itemColor, androidx.compose.foundation.shape.CircleShape))
                    }
                }
            }
        }
        // Independent of the word suggestions above — see KeyboardUiState.emojiSuggestions's own
        // doc — a plain, un-highlighted row of emoji chips that ride along at the end, tapping one
        // just inserts it rather than replacing/cycling anything.
        emojiSuggestions.forEach { emoji ->
            val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            val isPressed by interactionSource.collectIsPressedAsState()
            Box(
                Modifier
                    .let { m -> if (isGridMode) m.fillMaxHeight() else m.padding(horizontal = 4.dp) }
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                    ) { onAcceptEmoji(emoji) }
                    .let { m ->
                        if (isGridMode) {
                            m.background(if (isPressed) theme.keyBackgroundPressed.toComposeColor() else theme.keyboardBackground.toComposeColor())
                                .gridCellBorder(theme.gridBorderColor.toComposeColor(), theme.gridBorderWidth.toDp(), includeBottom = false)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        } else if (showKeyBackgrounds) {
                            m.background(
                                if (isPressed) theme.keyBackgroundPressed.toComposeColor() else theme.keySpecialBackground.toComposeColor(),
                                androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                            ).padding(horizontal = 8.dp, vertical = 6.dp)
                        } else {
                            // Borderless, but still fills with the key tap colour while held.
                            m.background(if (isPressed) theme.keyBackgroundPressed.toComposeColor() else androidx.compose.ui.graphics.Color.Transparent, androidx.compose.foundation.shape.RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 6.dp)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(text = emoji, fontSize = 20.sp)
            }
        }
    }
}

@Composable
private fun ToolsTabContent(
    theme: OmakeyTheme,
    fontFamily: androidx.compose.ui.text.font.FontFamily?,
    viewModel: KeyboardViewModel,
    feedback: KeyboardFeedback,
    canUndo: Boolean,
    canRedo: Boolean,
    // Non-null while the clipboard panel is open — every icon except Clipboard itself renders
    // dimmed and non-interactive, and Clipboard becomes a toggle-back-to-keys button instead of
    // an open action (see item 7: clipboard-mode top bar redesign).
    clipboardModeActive: Boolean = false,
    showKeyBackgrounds: Boolean = false,
) {
    val editTools = remember(viewModel) {
        listOf(
            Triple("Select all", PhosphorSelectAll, viewModel::onSelectAll),
            Triple("Copy", PhosphorCopy, viewModel::onCopy),
            Triple("Cut", PhosphorCut, viewModel::onCut),
            Triple("Paste", PhosphorPaste, viewModel::onPaste),
        )
    }
    val isGridMode = dev.omakey.core.theme.LocalKeyboardLayoutMode.current == dev.omakey.core.theme.LayoutMode.GRID
    if (isGridMode) {
        // Fixed, non-scrolling Row with every tool given equal weight — fills the whole strip
        // width edge-to-edge like every other bordered grid row, instead of a left-aligned
        // scrollable LazyRow leaving empty space on the right when there's fewer tools than fit
        // (real user feedback: this specifically only happened in Grid mode, since Normal mode's
        // floating chips never needed to visually "fill" anything). No group dividers here —
        // ToolGroupDivider already no-ops in Grid mode, so there'd be nothing to fit a slot for
        // anyway.
        data class ToolAction(val description: String, val icon: ImageVector, val enabled: Boolean, val onClick: () -> Unit)
        val actions = buildList {
            add(ToolAction("Undo", PhosphorUndo, canUndo && !clipboardModeActive) { feedback.play(dev.omakey.core.feedback.FeedbackEvent.ACTION); viewModel.undo() })
            add(ToolAction("Redo", PhosphorRedo, canRedo && !clipboardModeActive) { feedback.play(dev.omakey.core.feedback.FeedbackEvent.ACTION); viewModel.redo() })
            editTools.forEach { (description, icon, action) ->
                add(ToolAction(description, icon, !clipboardModeActive) { feedback.play(dev.omakey.core.feedback.FeedbackEvent.ACTION); action() })
            }
            add(
                ToolAction(
                    if (clipboardModeActive) "Close clipboard" else "Clipboard",
                    PhosphorClipboardHistory,
                    true,
                ) {
                    feedback.play(if (clipboardModeActive) dev.omakey.core.feedback.FeedbackEvent.PANEL_CLOSE else dev.omakey.core.feedback.FeedbackEvent.PANEL_OPEN)
                    if (clipboardModeActive) viewModel.extensionHost.close() else viewModel.selectExtension("builtin.clipboard")
                },
            )
        }
        Row(Modifier.fillMaxWidth().fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
            actions.forEach { action ->
                ToolButton(
                    description = action.description,
                    icon = action.icon,
                    enabled = action.enabled,
                    theme = theme,
                    onClick = action.onClick,
                    modifier = Modifier.weight(1f),
                    showKeyBackgrounds = showKeyBackgrounds,
                )
            }
        }
        return
    }
    // Every tool shares the strip's width, so all seven are always on screen. It was a scrolling
    // row of fixed-size buttons, about 400dp wide, so on most phones the first or last tool sat
    // just off the edge and the strip had to be nudged to reach it (real user report).
    @Composable
    fun androidx.compose.foundation.layout.RowScope.Tool(description: String, icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
            ToolButton(
                description = description,
                icon = icon,
                enabled = enabled,
                theme = theme,
                onClick = onClick,
                showKeyBackgrounds = showKeyBackgrounds,
                compact = true,
            )
        }
    }
    Row(
        Modifier.fillMaxWidth().fillMaxHeight().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Group 1: Undo / Redo.
        Tool("Undo", PhosphorUndo, canUndo && !clipboardModeActive) { feedback.play(dev.omakey.core.feedback.FeedbackEvent.ACTION); viewModel.undo() }
        Tool("Redo", PhosphorRedo, canRedo && !clipboardModeActive) { feedback.play(dev.omakey.core.feedback.FeedbackEvent.ACTION); viewModel.redo() }
        ToolGroupDivider(theme)
        // Group 2: Select all / Copy / Cut / Paste.
        editTools.forEach { (description, icon, action) ->
            Tool(description, icon, !clipboardModeActive) { feedback.play(dev.omakey.core.feedback.FeedbackEvent.ACTION); action() }
        }
        ToolGroupDivider(theme)
        // Group 3: Clipboard — always enabled, since it's also how clipboard mode is exited.
        Tool(if (clipboardModeActive) "Close clipboard" else "Clipboard", PhosphorClipboardHistory, true) {
            feedback.play(if (clipboardModeActive) dev.omakey.core.feedback.FeedbackEvent.PANEL_CLOSE else dev.omakey.core.feedback.FeedbackEvent.PANEL_OPEN)
            if (clipboardModeActive) viewModel.extensionHost.close() else viewModel.selectExtension("builtin.clipboard")
        }
    }
}

@Composable
private fun ToolGroupDivider(theme: OmakeyTheme) {
    // A free-floating line sitting inside an already-bordered grid cell reads as a stray mark,
    // not an intentional grouping divider — Grid mode's own per-button borders already separate
    // every tool, including across these group boundaries, so this is redundant there.
    if (dev.omakey.core.theme.LocalKeyboardLayoutMode.current == dev.omakey.core.theme.LayoutMode.GRID) return
    Box(
        Modifier
            .padding(horizontal = 4.dp)
            .width(1.dp)
            .fillMaxHeight(0.5f)
            .background(theme.middleRowStripeColor.toComposeColor()),
    )
}

@Composable
private fun ToolButton(
    description: String,
    icon: ImageVector,
    enabled: Boolean,
    theme: OmakeyTheme,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showKeyBackgrounds: Boolean = false,
    /** Narrower side padding, for a strip whose buttons share its width (Normal mode's tools). */
    compact: Boolean = false,
) {
    val isGridMode = dev.omakey.core.theme.LocalKeyboardLayoutMode.current == dev.omakey.core.theme.LayoutMode.GRID
    val pillPadding = if (compact) 10.dp else 12.dp
    val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    Box(
        modifier
            .let { m -> if (isGridMode) m.fillMaxHeight() else m.padding(horizontal = if (compact) 0.dp else 4.dp) }
            .let { m ->
                if (enabled) {
                    m.clickable(
                        interactionSource = interactionSource,
                        // Grid mode's own solid press-fill (below) already gives clear feedback —
                        // a ripple on top of that reads as a redundant second effect.
                        indication = null,
                        onClick = onClick,
                    )
                } else {
                    m
                }
            }
            .let { m ->
                // Filled with keyboardBackground (Grid mode's single "Background" field), same
                // real-bug fix as SuggestionsTabContent's chips — this used to have only a
                // border, staying transparent over ToolsTabContent's own (potentially very
                // different, on a custom theme) background color. Also fills solid with
                // keyBackgroundPressed while held, matching the main key grid's own press
                // feedback (real user feedback: tapping these showed nothing next to keys that
                // visibly fill on press).
                if (isGridMode) {
                    m.background(if (isPressed) theme.keyBackgroundPressed.toComposeColor() else theme.keyboardBackground.toComposeColor())
                        // Same includeBottom = false reasoning as SuggestionsTabContent's chips —
                        // this button is the only row inside TopStrip.
                        .gridCellBorder(theme.gridBorderColor.toComposeColor(), theme.gridBorderWidth.toDp(), includeBottom = false)
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                } else if (showKeyBackgrounds) {
                    // Same "Show key backgrounds" toggle SuggestionsTabContent's chips use —
                    // keySpecialBackground, matching how this is a control icon, not a letter key.
                    m.background(
                        if (isPressed) theme.keyBackgroundPressed.toComposeColor() else theme.keySpecialBackground.toComposeColor(),
                        androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                    ).padding(horizontal = pillPadding, vertical = 8.dp)
                } else {
                    // Borderless, but still fills with the key tap colour while held.
                    m.background(if (isPressed) theme.keyBackgroundPressed.toComposeColor() else androidx.compose.ui.graphics.Color.Transparent, androidx.compose.foundation.shape.RoundedCornerShape(10.dp)).padding(horizontal = pillPadding, vertical = 8.dp)
                }
            }
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        // Disabled icons are exempt from WCAG's contrast minimum and stay deliberately faint.
        val surface = theme.stripCellSurface(isGridMode, showKeyBackgrounds, isPressed)
        val tint = theme.labelOn(surface).toComposeColor().let { if (enabled) it else it.copy(alpha = 0.35f) }
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
    }
}

// Reuses KeyRowView (the exact same composable the main key grid renders) instead of a bespoke
// Box+Text row, so number keys get pixel-identical sizing/font/padding — and the same Fleksy
// dim/press-brighten treatment — as every other key, rather than the smaller mismatched look a
// hand-rolled version drifted into. `accessibleMode = true` is what makes each key directly
// `.clickable` here (KeyRowView normally leaves hit-testing to the main key grid's own gesture
// loop, which this standalone strip isn't part of — see KeyRowView's own doc comment).
@Composable
internal fun NumbersTabContent(
    theme: OmakeyTheme,
    fontFamily: androidx.compose.ui.text.font.FontFamily?,
    viewModel: KeyboardViewModel,
    feedback: KeyboardFeedback,
    currentLayoutId: String,
    digits: String,
    showKeyBackgrounds: Boolean = false,
) {
    val noOpAncestor: () -> androidx.compose.ui.layout.LayoutCoordinates? = remember { { null } }
    // Digits are already the Symbols grid's own first row, so repeating them here while a Symbols
    // layout is active is redundant — extra special characters are more useful in that slot,
    // reverting to plain digits the instant the user switches back to letters.
    // The number pad has its digits too, so it gets the same extra symbols.
    val rowKeys = if (currentLayoutId == Layouts.Symbols1.id || currentLayoutId == Layouts.Symbols2.id ||
        currentLayoutId in dev.omakey.core.layout.NumberPads.IDS
    ) {
        Layouts.SymbolsExtraRow.keys
    } else {
        remember(digits) { Layouts.NumberRow.withDigits(digits).keys }
    }
    val isGridMode = dev.omakey.core.theme.LocalKeyboardLayoutMode.current == dev.omakey.core.theme.LayoutMode.GRID
    // The same popup as the letters, floating above the bar (Fleksy shows one for the number row
    // too). Bounds are measured against the keys area every bubble is positioned in; a finger
    // down finds its key here, without taking the touch from the key's own click.
    val host = LocalTapPreviewHost.current
    val bounds = remember { mutableMapOf<Int, Pair<KeyDefinition, androidx.compose.ui.geometry.Rect>>() }
    var rowCoordinates by remember { androidx.compose.runtime.mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }
    val ancestor = host?.ancestor ?: noOpAncestor
    Box(
        Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .let { m -> if (isGridMode) m else m.padding(horizontal = 4.dp) }
            .onGloballyPositioned { rowCoordinates = it }
            .pointerInput(host) {
                if (host == null) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                    if (host.enabled()) {
                        val area = host.ancestor()
                        val row = rowCoordinates
                        val at = if (area != null && row != null) area.localPositionOf(row, down.position) else null
                        val hit = at?.let { p -> bounds.values.firstOrNull { (_, r) -> r.contains(p) } }
                            ?.takeIf { (key, _) -> key.keyType == dev.omakey.core.layout.KeyType.CHARACTER }
                        if (hit != null) host.state.hold(hit)
                    }
                    do {
                        val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                    } while (event.changes.any { it.pressed })
                    host.state.release(host.scope)
                }
            },
    ) {
        KeyRowView(
            rowKeys = rowKeys,
            rowHeightDp = 44,
            shiftOn = false,
            theme = theme,
            accessibleMode = true,
            // Real bug, fixed: this was hardcoded false regardless of the actual "Show key
            // backgrounds" setting — the Numbers tab's own keys never picked up the toggle,
            // unlike the main letter grid.
            showKeyBackgrounds = showKeyBackgrounds,
            isHomeRow = false,
            onKeyTap = { code -> feedback.onKeyDown(code, isCharacter = code > 0); viewModel.onKeyTap(code) },
            ancestorCoordinates = ancestor,
            onBoundsMeasured = { measured ->
                bounds.clear()
                measured.forEach { (index, key, rect) -> bounds[index] = key to rect }
            },
            fontFamily = fontFamily,
            // This row sits directly above KeyGrid inside TopStrip — see gridCellBottomBorder's
            // own doc on KeyRowView.
            gridCellBottomBorder = false,
        )
    }
}
