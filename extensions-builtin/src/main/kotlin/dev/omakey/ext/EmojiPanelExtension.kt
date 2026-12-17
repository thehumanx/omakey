package dev.omakey.ext

import dev.omakey.core.theme.searchBox
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as lazyRowItems
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.omakey.core.icons.PhosphorBackspace
import dev.omakey.core.theme.toComposeColor
import dev.omakey.core.theme.toDp
import dev.omakey.core.theme.gridCellBorder
import dev.omakey.core.theme.LocalOmakeyTheme
import dev.omakey.extapi.ExtensionContext
import dev.omakey.extapi.ExtensionHost
import dev.omakey.extapi.ExtensionIcon
import dev.omakey.extapi.OmakeyExtension


// Same single-draw border model as KeyboardRoot.kt's identically-named/documented GRID_BORDER_WIDTH
// doc comment (see there for the full history) — every cell draws only its own right+bottom edge
// (so adjacent cells never double up).

// includeLeft defaults to false — the standard right+bottom-only model already covers the left
// edge via whichever cell sits before it. Backspace is the one exception: it sits right after a
// *scrollable* LazyRow of category tabs, and got its own explicit left edge below rather than
// trust that the last (possibly partially visible) tab's own right edge lines up reliably (real
// bug, reported as "heart and X look like the same box").

/** Bundled static emoji data, no network. Recently-used emoji are tracked via
 * ExtensionContext.emojiRecents and shown as a synthetic first category. */
class EmojiPanelExtension : OmakeyExtension {
    override val id = "builtin.emoji"
    override val displayName = "Emoji"
    override val icon = ExtensionIcon.Emoji("😊")

    private var extensionContext: ExtensionContext? = null

    override fun onAttach(context: ExtensionContext) {
        extensionContext = context
    }

    override fun onDetach() {
        extensionContext = null
    }

    @OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
    @Composable
    override fun PanelContent(host: ExtensionHost) {
        val recentsRepository = extensionContext?.emojiRecents
        // Read once per opening of the panel and never refreshed while it stays open: a tap
        // records the use, but reordering the grid under the user's finger made the emoji they
        // just tapped jump to the front and every other one shift. The new order shows next time
        // the panel opens (closing it removes this composition, so `remember` reads afresh).
        val recentEmojis = remember { recentsRepository?.recent() ?: emptyList() }
        // Always present as the first category (even when empty) rather than only appearing once
        // something's been used — inserting it into the list later would shift every other
        // category's index out from under `categoryIndex`, which is remembered across recompositions.
        val categories = remember(recentEmojis) {
            listOf(EmojiCategory(icon = "🕒", emoji = recentEmojis)) + EmojiCategories.all
        }
        var categoryIndex by remember { mutableStateOf(0) }
        val category = categories[categoryIndex.coerceIn(0, categories.lastIndex)]
        // Text() with no explicit color falls back to LocalContentColor, which defaults to black
        // outside of a Material theming ancestor — invisible against the dark keyboard background.
        // ExtensionPanelSlot provides LocalOmakeyTheme around every extension's content, so this
        // is always available here.
        val theme = LocalOmakeyTheme.current
        val isGridMode = dev.omakey.core.theme.LocalKeyboardLayoutMode.current == dev.omakey.core.theme.LayoutMode.GRID
        // Picked against the panel's own fill, not assumed from the keys: a custom theme can pair
        // a light key with a dark background, and keyTextColor is only chosen against the key.
        val panelSurface = theme.stripSurface(isGridMode)
        val textColor = theme.labelOn(panelSurface).toComposeColor()
        val pressedTextColor = theme.labelOn(theme.keyBackgroundPressed).toComposeColor()
        // Theme-editable (see OmakeyTheme.gridBorderColor) — same single color every other
        // grid-mode screen uses, not a locally-derived alpha tint.
        val gridBorderColor = theme.gridBorderColor.toComposeColor()
        var dragAccumX by remember { mutableStateOf(0f) }
        // The emoji held for a skin-tone pick (research 5.1), shown as a row over the grid.
        var toneChoices by remember { mutableStateOf<List<String>>(emptyList()) }

        Column(Modifier.fillMaxSize()) {
            // Looks like a search box, but is a button: tapping it hands over to the keyboard's
            // own emoji search (the letter keys type into the search, not the app), since a real
            // text field here would need a keyboard to type into — which is us.
            if (SEARCH_ENTRY == SearchEntry.BOX) {
                val searchSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                val searchPressed by searchSource.collectIsPressedAsState()
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(SEARCH_BOX_HEIGHT_DP.dp)
                        .let { m -> if (isGridMode) m else m.padding(horizontal = 8.dp, vertical = 4.dp) }
                        .searchBox(
                            gridMode = isGridMode,
                            fill = if (searchPressed) theme.keyBackgroundPressed.toComposeColor() else textColor.copy(alpha = SEARCH_BOX_ALPHA),
                            gridFill = if (searchPressed) theme.keyBackgroundPressed.toComposeColor() else theme.keyboardBackground.toComposeColor(),
                            borderColor = gridBorderColor,
                            borderWidth = theme.gridBorderWidth.toDp(),
                        )
                        .clickable(interactionSource = searchSource, indication = null) {
                            host.keyFeedback()
                            host.openEmojiSearch()
                        }
                        .semantics { role = androidx.compose.ui.semantics.Role.Button },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        val hint = if (searchPressed) pressedTextColor else theme.fadedLabelOn(panelSurface, 0.6f, dev.omakey.core.theme.ThemeDerivation.MIN_UI_CONTRAST).toComposeColor()
                        Icon(dev.omakey.core.icons.OmakeyIcons.Search, contentDescription = null, tint = hint, modifier = Modifier.size(16.dp))
                        Text(text = "Search emoji", color = hint, fontSize = 14.sp, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    // No padding in Grid mode — every other grid-mode surface reaches edge-to-edge
                    // (see KeyRowView etc), so this 8dp inset was the one place a bordered grid
                    // still floated away from the panel's true edges instead of matching.
                    .let { m -> if (isGridMode) m else m.padding(8.dp) }
                    // Left/right swipe on the grid itself steps to the previous/next category —
                    // same left="back"/right="forward" convention as the rest of the app's
                    // gesture surface (see GestureStateMachine). Lives on this stable outer Box,
                    // not inside the AnimatedContent below, so the gesture detector doesn't get
                    // torn down and restarted mid-transition. LazyVerticalGrid only scrolls
                    // vertically, so a horizontal drag detector here doesn't fight its own
                    // scrolling.
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragStart = { dragAccumX = 0f },
                            onDragEnd = {
                                if (dragAccumX <= -SWIPE_THRESHOLD_PX) {
                                    categoryIndex = (categoryIndex + 1).coerceAtMost(categories.lastIndex)
                                } else if (dragAccumX >= SWIPE_THRESHOLD_PX) {
                                    categoryIndex = (categoryIndex - 1).coerceAtLeast(0)
                                }
                                dragAccumX = 0f
                            },
                        ) { change, dragAmount ->
                            change.consume()
                            dragAccumX += dragAmount
                        }
                    },
            ) {
                // A short (150ms) slide when the category changes — either by swipe or by tapping
                // a tab below — direction follows the same left="back"/right="forward" convention
                // as the swipe gesture itself, instead of a directionless cross-fade. Kept brief on
                // purpose: this is a keyboard, not a media app, and anything longer would feel
                // laggy mid-typing.
                // Real bug, fixed: LazyVerticalGrid below had no fillMaxSize(), so it sized to
                // its own content (wrap-height) instead of the available slot — a category with
                // few items (especially Recent, which can be nearly empty) reported a much
                // shorter measured height than a full category like Smileys. AnimatedContent's
                // *default* SizeTransform animates the container between those two different
                // sizes, which is what actually produced the "expand/reveal" look switching
                // to/from Recent instead of a clean left/right slide like every other category
                // pair (same root cause as the bottomContentMode stutter documented in
                // KeyboardRoot.kt — different children reporting different measured sizes to an
                // AnimatedContent that never had its size animation disabled). Explicit
                // SizeTransform(clip = true) { snap() } removes it outright, same fix.
                val noSizeAnimation = androidx.compose.animation.SizeTransform(clip = true) { _, _ -> androidx.compose.animation.core.snap() }
                AnimatedContent(
                    targetState = categoryIndex,
                    transitionSpec = {
                        if (targetState > initialState) {
                            (slideInHorizontally(tween(150)) { it } + fadeIn(tween(150))) togetherWith
                                (slideOutHorizontally(tween(150)) { -it } + fadeOut(tween(150)))
                        } else {
                            (slideInHorizontally(tween(150)) { -it } + fadeIn(tween(150))) togetherWith
                                (slideOutHorizontally(tween(150)) { it } + fadeOut(tween(150)))
                        }.using(noSizeAnimation)
                    },
                    label = "emoji-category",
                ) { index ->
                    val animatedCategory = categories[index]
                    val isEmoticons = animatedCategory === EmojiCategories.Emoticons
                    // Kaomoji are multi-character strings, several times wider than a single
                    // unicode emoji glyph — reusing the emoji grid's fixed 8-column layout wraps
                    // them mid-string. Adaptive columns + a smaller font let each kaomoji claim
                    // only the width it actually needs.
                    // Only what this phone's font can draw (EmojiSupport): newer emoji would show
                    // as empty boxes. Kaomoji are plain text and always draw.
                    val shown = remember(animatedCategory) {
                        if (isEmoticons) animatedCategory.emoji else dev.omakey.core.emoji.EmojiSupport.drawable(animatedCategory.emoji)
                    }
                    LazyVerticalGrid(
                        columns = if (isEmoticons) GridCells.Adaptive(72.dp) else GridCells.Fixed(8),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(shown) { rawEmoji ->
                            // Toned for display as well as insertion, so the grid shows what
                            // tapping it will actually produce. Recents are stored toned too (they
                            // come straight from what was inserted), and withSkinTone strips any
                            // existing modifier before applying the current one, so an emoji used
                            // under an old setting re-tones rather than showing stale.
                            val emoji = extensionContext?.withSkinTone(rawEmoji) ?: rawEmoji
                            val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                            val isPressed by interactionSource.collectIsPressedAsState()
                            // Real bug, fixed: this cell used to size itself to the Text's own
                            // measured height, which varies by glyph — plain emoji, "Special"
                            // category symbols (№, ©, ▶) and kaomoji all fall back to different
                            // system fonts with different line-height metrics, so cells in the
                            // same row came out different heights and their borders didn't line
                            // up. Pinning every cell to the same fixed height (independent of
                            // whatever font the glyph happens to render in) keeps the grid even.
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(if (isEmoticons) 48.dp else 44.dp)
                                    .combinedClickable(
                                        interactionSource = interactionSource,
                                        indication = null,
                                        // Hold an emoji that takes a skin tone to pick one for it.
                                        onLongClickLabel = "Pick skin tone",
                                        onLongClick = extensionContext?.skinToneChoices(rawEmoji)?.takeIf { it.isNotEmpty() }?.let { choices ->
                                            { host.typingFeedback(); toneChoices = choices }
                                        },
                                    ) {
                                        host.typingFeedback()
                                        host.insertText(emoji)
                                        recentsRepository?.recordUse(emoji)
                                    }
                                    // Filled with keyboardBackground (Grid mode's single
                                    // "Background" field), solid-filling with keyBackgroundPressed
                                    // while held — same real-bug fix and press-feedback parity as
                                    // every other grid-mode cell (see KeyRowView's own doc).
                                    .let { m ->
                                        if (isGridMode) {
                                            m.background(if (isPressed) theme.keyBackgroundPressed.toComposeColor() else theme.keyboardBackground.toComposeColor())
                                                .gridCellBorder(gridBorderColor, theme.gridBorderWidth.toDp())
                                        } else {
                                            // Same key tap colour as a letter key while held.
                                            m.background(
                                                if (isPressed) theme.keyBackgroundPressed.toComposeColor() else Color.Transparent,
                                                androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                                            )
                                        }
                                    },
                            ) {
                                Text(
                                    text = emoji,
                                    // Real bug, not just the tab row: this Text() had no explicit
                                    // color at all, so every glyph (and the "Special"/#category's
                                    // actual symbols, which — unlike emoji — have no built-in color
                                    // of their own) rendered in the platform default (black),
                                    // invisible against a dark theme.
                                    color = if (isPressed) pressedTextColor else textColor,
                                    fontSize = if (isEmoticons) 14.sp else 26.sp,
                                    maxLines = 1,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
                if (toneChoices.isNotEmpty()) {
                    // The held emoji in every tone; picking one types it and keeps that tone for
                    // this emoji. Tapping outside the row cancels. Solid floatSurface behind it: a
                    // see-through scrim shows a crafted theme's painting through the emoji.
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(theme.floatSurface.toComposeColor())
                            .clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) { toneChoices = emptyList() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            Modifier
                                .background(theme.keyBackground.toComposeColor(), androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                .padding(6.dp),
                        ) {
                            toneChoices.forEach { toned ->
                                Box(
                                    Modifier
                                        .size(48.dp)
                                        .clickable {
                                            host.typingFeedback()
                                            host.insertText(toned)
                                            extensionContext?.rememberSkinTone(toned)
                                            recentsRepository?.recordUse(toned)
                                            toneChoices = emptyList()
                                        },
                                    contentAlignment = Alignment.Center,
                                ) { Text(toned, fontSize = 28.sp) }
                            }
                        }
                    }
                }
            }

            // ABC returns to the normal keyboard, category icons jump between emoji groups,
            // backspace deletes without needing to leave the panel — matches the standard layout
            // convention (Fleksy, Gboard, etc.) instead of only exposing this via the top tab bar.
            val abcInteractionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            val abcIsPressed by abcInteractionSource.collectIsPressedAsState()
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    // The suggestion bar's colour in Normal mode, so the panel's bottom bar matches
                    // the strip above the keys — it was a hardcoded black tint, which looked like a
                    // shadow on light themes and disappeared on dark ones.
                    .background(if (isGridMode) theme.keyboardBackground.toComposeColor() else theme.suggestionBarBackground.toComposeColor())
                    // Plain border() directly on this same Row as its own background — see
                    // KeyboardRoot.kt's GRID_BORDER_WIDTH doc for why a border on an ancestor
                    // (the old gridRegionOuterEdge) kept getting silently covered instead.
                    .let { m -> if (isGridMode) m.border(theme.gridBorderWidth.toDp(), gridBorderColor) else m },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = abcInteractionSource,
                            indication = null,
                        ) { host.closeFeedback(); host.close() }
                        .let { m ->
                            if (isGridMode) {
                                m.background(if (abcIsPressed) theme.keyBackgroundPressed.toComposeColor() else theme.keyboardBackground.toComposeColor())
                                    .gridCellBorder(gridBorderColor, theme.gridBorderWidth.toDp())
                            } else {
                                m.normalModeFill(if (abcIsPressed) theme.keyBackgroundPressed.toComposeColor() else Color.Transparent)
                            }
                        }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = "ABC", color = if (abcIsPressed) pressedTextColor else textColor, fontSize = 14.sp)
                }
                // Scrollable, not weighted — 10 categories (9 Unicode groups + Special
                // characters) no longer fit fixed-width in a single row without squeezing icons
                // down to illegibility on a phone-width keyboard.
                val categoryTabsState = androidx.compose.foundation.lazy.rememberLazyListState()
                // Keeps the active tab scrolled into view when categoryIndex changes via swiping
                // the emoji grid itself, not just tapping a tab directly — real bug, fixed:
                // swiping past whichever categories happened to be off-screen left the indicator
                // row not following along at all.
                androidx.compose.runtime.LaunchedEffect(categoryIndex) {
                    categoryTabsState.animateScrollToItem(categoryIndex.coerceIn(0, categories.lastIndex))
                }
                // The search entry as a tab of its own, first in the bar, when it isn't the
                // box above the grid (see SEARCH_ENTRY).
                if (SEARCH_ENTRY == SearchEntry.TAB) {
                    val searchSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    val searchPressed by searchSource.collectIsPressedAsState()
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(44.dp)
                            .clickable(interactionSource = searchSource, indication = null) {
                                host.keyFeedback()
                                host.openEmojiSearch()
                            }
                            .let { m ->
                                val fill = when {
                                    searchPressed -> theme.keyBackgroundPressed.toComposeColor()
                                    isGridMode -> theme.keyboardBackground.toComposeColor()
                                    else -> Color.Transparent
                                }
                                if (isGridMode) {
                                    m.background(fill).gridCellBorder(gridBorderColor, theme.gridBorderWidth.toDp())
                                } else {
                                    m.padding(horizontal = 2.dp).normalModeFill(fill)
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            dev.omakey.core.icons.OmakeyIcons.Search,
                            contentDescription = "Search emoji",
                            tint = if (searchPressed) pressedTextColor else textColor,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                LazyRow(Modifier.weight(1f).fillMaxHeight(), state = categoryTabsState) {
                    lazyRowItems(categories) { cat ->
                        val isSelected = cat == category
                        val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                        val isPressed by interactionSource.collectIsPressedAsState()
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(44.dp)
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                ) { host.keyFeedback(); categoryIndex = categories.indexOf(cat) }
                                .let { m ->
                                    val fill = when {
                                        // The open category: a faint tint of the bar's own label
                                        // colour, so it reads on light and dark themes alike. The
                                        // theme accent was a solid black or white block.
                                        isSelected -> textColor.copy(alpha = SELECTED_TAB_ALPHA)
                                        isPressed -> theme.keyBackgroundPressed.toComposeColor()
                                        isGridMode -> theme.keyboardBackground.toComposeColor()
                                        else -> Color.Transparent
                                    }
                                    if (isGridMode) {
                                        m.background(fill).gridCellBorder(gridBorderColor, theme.gridBorderWidth.toDp())
                                    } else {
                                        m.padding(horizontal = 2.dp).normalModeFill(fill)
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            // Missing color here made every tab icon (not just "#") default to
                            // black-on-dark and effectively disappear against the panel background.
                            // Line icons, not emoji: a colour emoji ignores the theme, so the
                            // tabs looked pasted on. Kaomoji has no icon and keeps its text.
                            val tint = if (isPressed && !isSelected) pressedTextColor else textColor
                            val glyph = categoryIcon(cat.icon)
                            if (glyph != null) {
                                androidx.compose.material3.Icon(glyph, contentDescription = categoryName(cat.icon), tint = tint, modifier = Modifier.size(20.dp))
                            } else {
                                Text(text = cat.icon, color = tint, fontSize = 12.sp)
                            }
                        }
                    }
                }
                run {
                    // Same icon + dimmed-by-default/lit-on-press treatment as the alphabet
                    // keyboard's own backspace key (KeyRowView in KeyboardRoot.kt) — this used to
                    // be a plain "⌫" glyph, visually inconsistent with the rest of the keyboard.
                    // Deletes on touch down and repeats while held, with the same timing as the main
                    // backspace (KeyGrid): the user's hold time before repeating, then their repeat speed until the
                    // finger lifts or there is nothing left to delete.
                    var isPressed by remember { androidx.compose.runtime.mutableStateOf(false) }
                    val repeatScope = androidx.compose.runtime.rememberCoroutineScope()
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .semantics {
                                role = androidx.compose.ui.semantics.Role.Button
                                onClick { host.deleteBackward(); true }
                            }
                            .pointerInput(host) {
                                awaitEachGesture {
                                    awaitFirstDown()
                                    isPressed = true
                                    host.backspaceFeedback()
                                    var more = host.deleteBackward()
                                    val repeat = repeatScope.launch {
                                        delay(host.backspaceRepeatDelayMs)
                                        var repeats = 0
                                        while (more) {
                                            host.backspaceFeedback(repeat = ++repeats)
                                            more = host.deleteBackward()
                                            delay(host.backspaceRepeatIntervalMs)
                                        }
                                    }
                                    waitForUpOrCancellation()
                                    repeat.cancel()
                                    isPressed = false
                                }
                            }
                            .let { m ->
                                if (isGridMode) {
                                    m.background(if (isPressed) theme.keyBackgroundPressed.toComposeColor() else theme.keyboardBackground.toComposeColor())
                                        .gridCellBorder(gridBorderColor, theme.gridBorderWidth.toDp(), includeLeft = true)
                                } else {
                                    m.normalModeFill(if (isPressed) theme.keyBackgroundPressed.toComposeColor() else Color.Transparent)
                                }
                            }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = PhosphorBackspace,
                            contentDescription = "Backspace",
                            // Dimmed until held, like the main backspace, but held at 3:1 (WCAG
                            // for icons) instead of a flat 50% alpha.
                            tint = if (isPressed) pressedTextColor else theme.fadedLabelOn(panelSurface, 0.5f, dev.omakey.core.theme.ThemeDerivation.MIN_UI_CONTRAST).toComposeColor(),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }

    /** Where the panel offers emoji search: a search box above the grid, or a magnifier tab first
     * in the bottom bar (which leaves the grid its full height). Both open the same search; the
     * developer is comparing the two on the phone, and this picks the one built. */
    private enum class SearchEntry { BOX, TAB }

    private companion object {
        val SEARCH_ENTRY = SearchEntry.TAB
        const val SWIPE_THRESHOLD_PX = 80f
        const val SEARCH_BOX_HEIGHT_DP = 40
        /** The search box's fill: a faint tint of the panel's label colour, like the open tab. */
        const val SEARCH_BOX_ALPHA = 0.10f
    }
}

private data class EmojiCategory(val icon: String, val emoji: List<String>)

private object EmojiCategories {
    val Smileys = EmojiCategory(
        icon = "😀",
        emoji = listOf(
            "😀", "😃", "😄", "😁", "😆", "😅", "🤣", "😂", "🙂", "🙃",
            "🫠", "😉", "😊", "😇", "🥰", "😍", "🤩", "😘", "😗", "☺️",
            "😚", "😙", "🥲", "😋", "😛", "😜", "🤪", "😝", "🤑", "🤗",
            "🤭", "🫢", "🫣", "🤫", "🤔", "🫡", "🤐", "🤨", "😐", "😑",
            "😶", "🫥", "😶‍🌫️", "😏", "😒", "🙄", "😬", "😮‍💨", "🤥", "🫨",
            "🙂‍↔️", "🙂‍↕️", "😌", "😔", "😪", "🤤", "😴", "🫩", "😷", "🤒",
            "🤕", "🤢", "🤮", "🤧", "🥵", "🥶", "🥴", "😵", "😵‍💫", "🤯",
            "🤠", "🥳", "🥸", "😎", "🤓", "🧐", "😕", "🫤", "😟", "🙁",
            "☹️", "😮", "😯", "😲", "😳", "🥺", "🥹", "😦", "😧", "😨",
            "😰", "😥", "😢", "😭", "😱", "😖", "😣", "😞", "😓", "😩",
            "😫", "🥱", "😤", "😡", "😠", "🤬", "😈", "👿", "💀", "☠️",
            "💩", "🤡", "👹", "👺", "👻", "👽", "👾", "🤖", "😺", "😸",
            "😹", "😻", "😼", "😽", "🙀", "😿", "😾", "🙈", "🙉", "🙊",
            "💌", "💘", "💝", "💖", "💗", "💓", "💞", "💕", "💟", "❣️",
            "💔", "❤️‍🔥", "❤️‍🩹", "❤️", "🩷", "🧡", "💛", "💚", "💙", "🩵",
            "💜", "🤎", "🖤", "🩶", "🤍", "💋", "💯", "💢", "💥", "💫",
            "💦", "💨", "🕳️", "💬", "👁️‍🗨️", "🗨️", "🗯️", "💭", "💤",
        ),
    )
    val People = EmojiCategory(
        icon = "👋",
        emoji = listOf(
            "👋", "🤚", "🖐️", "✋", "🖖", "🫱", "🫲", "🫳", "🫴", "🫷",
            "🫸", "👌", "🤌", "🤏", "✌️", "🤞", "🫰", "🤟", "🤘", "🤙",
            "👈", "👉", "👆", "🖕", "👇", "☝️", "🫵", "👍", "👎", "✊",
            "👊", "🤛", "🤜", "👏", "🙌", "🫶", "👐", "🤲", "🤝", "🙏",
            "✍️", "💅", "🤳", "💪", "🦾", "🦿", "🦵", "🦶", "👂", "🦻",
            "👃", "🧠", "🫀", "🫁", "🦷", "🦴", "👀", "👁️", "👅", "👄",
            "🫦", "👶", "🧒", "👦", "👧", "🧑", "👱", "👨", "🧔", "🧔‍♂️",
            "🧔‍♀️", "👨‍🦰", "👨‍🦱", "👨‍🦳", "👨‍🦲", "👩", "👩‍🦰", "🧑‍🦰", "👩‍🦱", "🧑‍🦱",
            "👩‍🦳", "🧑‍🦳", "👩‍🦲", "🧑‍🦲", "👱‍♀️", "👱‍♂️", "🧓", "👴", "👵", "🙍",
            "🙍‍♂️", "🙍‍♀️", "🙎", "🙎‍♂️", "🙎‍♀️", "🙅", "🙅‍♂️", "🙅‍♀️", "🙆", "🙆‍♂️",
            "🙆‍♀️", "💁", "💁‍♂️", "💁‍♀️", "🙋", "🙋‍♂️", "🙋‍♀️", "🧏", "🧏‍♂️", "🧏‍♀️",
            "🙇", "🙇‍♂️", "🙇‍♀️", "🤦", "🤦‍♂️", "🤦‍♀️", "🤷", "🤷‍♂️", "🤷‍♀️", "🧑‍⚕️",
            "👨‍⚕️", "👩‍⚕️", "🧑‍🎓", "👨‍🎓", "👩‍🎓", "🧑‍🏫", "👨‍🏫", "👩‍🏫", "🧑‍⚖️", "👨‍⚖️",
            "👩‍⚖️", "🧑‍🌾", "👨‍🌾", "👩‍🌾", "🧑‍🍳", "👨‍🍳", "👩‍🍳", "🧑‍🔧", "👨‍🔧", "👩‍🔧",
            "🧑‍🏭", "👨‍🏭", "👩‍🏭", "🧑‍💼", "👨‍💼", "👩‍💼", "🧑‍🔬", "👨‍🔬", "👩‍🔬", "🧑‍💻",
            "👨‍💻", "👩‍💻", "🧑‍🎤", "👨‍🎤", "👩‍🎤", "🧑‍🎨", "👨‍🎨", "👩‍🎨", "🧑‍✈️", "👨‍✈️",
            "👩‍✈️", "🧑‍🚀", "👨‍🚀", "👩‍🚀", "🧑‍🚒", "👨‍🚒", "👩‍🚒", "👮", "👮‍♂️", "👮‍♀️",
            "🕵️", "🕵️‍♂️", "🕵️‍♀️", "💂", "💂‍♂️", "💂‍♀️", "🥷", "👷", "👷‍♂️", "👷‍♀️",
            "🫅", "🤴", "👸", "👳", "👳‍♂️", "👳‍♀️", "👲", "🧕", "🤵", "🤵‍♂️",
            "🤵‍♀️", "👰", "👰‍♂️", "👰‍♀️", "🤰", "🫃", "🫄", "🤱", "👩‍🍼", "👨‍🍼",
            "🧑‍🍼", "👼", "🎅", "🤶", "🧑‍🎄", "🦸", "🦸‍♂️", "🦸‍♀️", "🦹", "🦹‍♂️",
            "🦹‍♀️", "🧙", "🧙‍♂️", "🧙‍♀️", "🧚", "🧚‍♂️", "🧚‍♀️", "🧛", "🧛‍♂️", "🧛‍♀️",
            "🧜", "🧜‍♂️", "🧜‍♀️", "🧝", "🧝‍♂️", "🧝‍♀️", "🧞", "🧞‍♂️", "🧞‍♀️", "🧟",
            "🧟‍♂️", "🧟‍♀️", "🧌", "💆", "💆‍♂️", "💆‍♀️", "💇", "💇‍♂️", "💇‍♀️", "🚶",
            "🚶‍♂️", "🚶‍♀️", "🚶‍➡️", "🚶‍♀️‍➡️", "🚶‍♂️‍➡️", "🧍", "🧍‍♂️", "🧍‍♀️", "🧎", "🧎‍♂️",
            "🧎‍♀️", "🧎‍➡️", "🧎‍♀️‍➡️", "🧎‍♂️‍➡️", "🧑‍🦯", "🧑‍🦯‍➡️", "👨‍🦯", "👨‍🦯‍➡️", "👩‍🦯", "👩‍🦯‍➡️",
            "🧑‍🦼", "🧑‍🦼‍➡️", "👨‍🦼", "👨‍🦼‍➡️", "👩‍🦼", "👩‍🦼‍➡️", "🧑‍🦽", "🧑‍🦽‍➡️", "👨‍🦽", "👨‍🦽‍➡️",
            "👩‍🦽", "👩‍🦽‍➡️", "🏃", "🏃‍♂️", "🏃‍♀️", "🏃‍➡️", "🏃‍♀️‍➡️", "🏃‍♂️‍➡️", "💃", "🕺",
            "🕴️", "👯", "👯‍♂️", "👯‍♀️", "🧖", "🧖‍♂️", "🧖‍♀️", "🧗", "🧗‍♂️", "🧗‍♀️",
            "🤺", "🏇", "⛷️", "🏂", "🏌️", "🏌️‍♂️", "🏌️‍♀️", "🏄", "🏄‍♂️", "🏄‍♀️",
            "🚣", "🚣‍♂️", "🚣‍♀️", "🏊", "🏊‍♂️", "🏊‍♀️", "⛹️", "⛹️‍♂️", "⛹️‍♀️", "🏋️",
            "🏋️‍♂️", "🏋️‍♀️", "🚴", "🚴‍♂️", "🚴‍♀️", "🚵", "🚵‍♂️", "🚵‍♀️", "🤸", "🤸‍♂️",
            "🤸‍♀️", "🤼", "🤼‍♂️", "🤼‍♀️", "🤽", "🤽‍♂️", "🤽‍♀️", "🤾", "🤾‍♂️", "🤾‍♀️",
            "🤹", "🤹‍♂️", "🤹‍♀️", "🧘", "🧘‍♂️", "🧘‍♀️", "🛀", "🛌", "🧑‍🤝‍🧑", "👭",
            "👫", "👬", "💏", "👩‍❤️‍💋‍👨", "👨‍❤️‍💋‍👨", "👩‍❤️‍💋‍👩", "💑", "👩‍❤️‍👨", "👨‍❤️‍👨", "👩‍❤️‍👩",
            "👨‍👩‍👦", "👨‍👩‍👧", "👨‍👩‍👧‍👦", "👨‍👩‍👦‍👦", "👨‍👩‍👧‍👧", "👨‍👨‍👦", "👨‍👨‍👧", "👨‍👨‍👧‍👦", "👨‍👨‍👦‍👦", "👨‍👨‍👧‍👧",
            "👩‍👩‍👦", "👩‍👩‍👧", "👩‍👩‍👧‍👦", "👩‍👩‍👦‍👦", "👩‍👩‍👧‍👧", "👨‍👦", "👨‍👦‍👦", "👨‍👧", "👨‍👧‍👦", "👨‍👧‍👧",
            "👩‍👦", "👩‍👦‍👦", "👩‍👧", "👩‍👧‍👦", "👩‍👧‍👧", "🗣️", "👤", "👥", "🫂", "👪",
            "🧑‍🧑‍🧒", "🧑‍🧑‍🧒‍🧒", "🧑‍🧒", "🧑‍🧒‍🧒", "👣", "🫆",
        ),
    )
    val Animals = EmojiCategory(
        icon = "🐶",
        emoji = listOf(
            "🐵", "🐒", "🦍", "🦧", "🐶", "🐕", "🦮", "🐕‍🦺", "🐩", "🐺",
            "🦊", "🦝", "🐱", "🐈", "🐈‍⬛", "🦁", "🐯", "🐅", "🐆", "🐴",
            "🫎", "🫏", "🐎", "🦄", "🦓", "🦌", "🦬", "🐮", "🐂", "🐃",
            "🐄", "🐷", "🐖", "🐗", "🐽", "🐏", "🐑", "🐐", "🐪", "🐫",
            "🦙", "🦒", "🐘", "🦣", "🦏", "🦛", "🐭", "🐁", "🐀", "🐹",
            "🐰", "🐇", "🐿️", "🦫", "🦔", "🦇", "🐻", "🐻‍❄️", "🐨", "🐼",
            "🦥", "🦦", "🦨", "🦘", "🦡", "🐾", "🦃", "🐔", "🐓", "🐣",
            "🐤", "🐥", "🐦", "🐧", "🕊️", "🦅", "🦆", "🦢", "🦉", "🦤",
            "🪶", "🦩", "🦚", "🦜", "🪽", "🐦‍⬛", "🪿", "🐦‍🔥", "🐸", "🐊",
            "🐢", "🦎", "🐍", "🐲", "🐉", "🦕", "🦖", "🐳", "🐋", "🐬",
            "🦭", "🐟", "🐠", "🐡", "🦈", "🐙", "🐚", "🪸", "🪼", "🦀",
            "🦞", "🦐", "🦑", "🦪", "🐌", "🦋", "🐛", "🐜", "🐝", "🪲",
            "🐞", "🦗", "🪳", "🕷️", "🕸️", "🦂", "🦟", "🪰", "🪱", "🦠",
            "💐", "🌸", "💮", "🪷", "🏵️", "🌹", "🥀", "🌺", "🌻", "🌼",
            "🌷", "🪻", "🌱", "🪴", "🌲", "🌳", "🌴", "🌵", "🌾", "🌿",
            "☘️", "🍀", "🍁", "🍂", "🍃", "🪹", "🪺", "🍄", "🪾",
        ),
    )
    val Food = EmojiCategory(
        icon = "🍔",
        emoji = listOf(
            "🍇", "🍈", "🍉", "🍊", "🍋", "🍋‍🟩", "🍌", "🍍", "🥭", "🍎",
            "🍏", "🍐", "🍑", "🍒", "🍓", "🫐", "🥝", "🍅", "🫒", "🥥",
            "🥑", "🍆", "🥔", "🥕", "🌽", "🌶️", "🫑", "🥒", "🥬", "🥦",
            "🧄", "🧅", "🥜", "🫘", "🌰", "🫚", "🫛", "🍄‍🟫", "🫜", "🍞",
            "🥐", "🥖", "🫓", "🥨", "🥯", "🥞", "🧇", "🧀", "🍖", "🍗",
            "🥩", "🥓", "🍔", "🍟", "🍕", "🌭", "🥪", "🌮", "🌯", "🫔",
            "🥙", "🧆", "🥚", "🍳", "🥘", "🍲", "🫕", "🥣", "🥗", "🍿",
            "🧈", "🧂", "🥫", "🍱", "🍘", "🍙", "🍚", "🍛", "🍜", "🍝",
            "🍠", "🍢", "🍣", "🍤", "🍥", "🥮", "🍡", "🥟", "🥠", "🥡",
            "🍦", "🍧", "🍨", "🍩", "🍪", "🎂", "🍰", "🧁", "🥧", "🍫",
            "🍬", "🍭", "🍮", "🍯", "🍼", "🥛", "☕", "🫖", "🍵", "🍶",
            "🍾", "🍷", "🍸", "🍹", "🍺", "🍻", "🥂", "🥃", "🫗", "🥤",
            "🧋", "🧃", "🧉", "🧊", "🥢", "🍽️", "🍴", "🥄", "🔪", "🫙",
            "🏺",
        ),
    )
    val Travel = EmojiCategory(
        icon = "✈️",
        emoji = listOf(
            "🌍", "🌎", "🌏", "🌐", "🗺️", "🗾", "🧭", "🏔️", "⛰️", "🌋",
            "🗻", "🏕️", "🏖️", "🏜️", "🏝️", "🏞️", "🏟️", "🏛️", "🏗️", "🧱",
            "🪨", "🪵", "🛖", "🏘️", "🏚️", "🏠", "🏡", "🏢", "🏣", "🏤",
            "🏥", "🏦", "🏨", "🏩", "🏪", "🏫", "🏬", "🏭", "🏯", "🏰",
            "💒", "🗼", "🗽", "⛪", "🕌", "🛕", "🕍", "⛩️", "🕋", "⛲",
            "⛺", "🌁", "🌃", "🏙️", "🌄", "🌅", "🌆", "🌇", "🌉", "♨️",
            "🎠", "🛝", "🎡", "🎢", "💈", "🎪", "🚂", "🚃", "🚄", "🚅",
            "🚆", "🚇", "🚈", "🚉", "🚊", "🚝", "🚞", "🚋", "🚌", "🚍",
            "🚎", "🚐", "🚑", "🚒", "🚓", "🚔", "🚕", "🚖", "🚗", "🚘",
            "🚙", "🛻", "🚚", "🚛", "🚜", "🏎️", "🏍️", "🛵", "🦽", "🦼",
            "🛺", "🚲", "🛴", "🛹", "🛼", "🚏", "🛣️", "🛤️", "🛢️", "⛽",
            "🛞", "🚨", "🚥", "🚦", "🛑", "🚧", "⚓", "🛟", "⛵", "🛶",
            "🚤", "🛳️", "⛴️", "🛥️", "🚢", "✈️", "🛩️", "🛫", "🛬", "🪂",
            "💺", "🚁", "🚟", "🚠", "🚡", "🛰️", "🚀", "🛸", "🛎️", "🧳",
            "⌛", "⏳", "⌚", "⏰", "⏱️", "⏲️", "🕰️", "🕛", "🕧", "🕐",
            "🕜", "🕑", "🕝", "🕒", "🕞", "🕓", "🕟", "🕔", "🕠", "🕕",
            "🕡", "🕖", "🕢", "🕗", "🕣", "🕘", "🕤", "🕙", "🕥", "🕚",
            "🕦", "🌑", "🌒", "🌓", "🌔", "🌕", "🌖", "🌗", "🌘", "🌙",
            "🌚", "🌛", "🌜", "🌡️", "☀️", "🌝", "🌞", "🪐", "⭐", "🌟",
            "🌠", "🌌", "☁️", "⛅", "⛈️", "🌤️", "🌥️", "🌦️", "🌧️", "🌨️",
            "🌩️", "🌪️", "🌫️", "🌬️", "🌀", "🌈", "🌂", "☂️", "☔", "⛱️",
            "⚡", "❄️", "☃️", "⛄", "☄️", "🔥", "💧", "🌊",
        ),
    )
    val Activities = EmojiCategory(
        icon = "⚽",
        emoji = listOf(
            "🎃", "🎄", "🎆", "🎇", "🧨", "✨", "🎈", "🎉", "🎊", "🎋",
            "🎍", "🎎", "🎏", "🎐", "🎑", "🧧", "🎀", "🎁", "🎗️", "🎟️",
            "🎫", "🎖️", "🏆", "🏅", "🥇", "🥈", "🥉", "⚽", "⚾", "🥎",
            "🏀", "🏐", "🏈", "🏉", "🎾", "🥏", "🎳", "🏏", "🏑", "🏒",
            "🥍", "🏓", "🏸", "🥊", "🥋", "🥅", "⛳", "⛸️", "🎣", "🤿",
            "🎽", "🎿", "🛷", "🥌", "🎯", "🪀", "🪁", "🔫", "🎱", "🔮",
            "🪄", "🎮", "🕹️", "🎰", "🎲", "🧩", "🧸", "🪅", "🪩", "🪆",
            "♠️", "♥️", "♦️", "♣️", "♟️", "🃏", "🀄", "🎴", "🎭", "🖼️",
            "🎨", "🧵", "🪡", "🧶", "🪢",
        ),
    )
    val Objects = EmojiCategory(
        icon = "💡",
        emoji = listOf(
            "👓", "🕶️", "🥽", "🥼", "🦺", "👔", "👕", "👖", "🧣", "🧤",
            "🧥", "🧦", "👗", "👘", "🥻", "🩱", "🩲", "🩳", "👙", "👚",
            "🪭", "👛", "👜", "👝", "🛍️", "🎒", "🩴", "👞", "👟", "🥾",
            "🥿", "👠", "👡", "🩰", "👢", "🪮", "👑", "👒", "🎩", "🎓",
            "🧢", "🪖", "⛑️", "📿", "💄", "💍", "💎", "🔇", "🔈", "🔉",
            "🔊", "📢", "📣", "📯", "🔔", "🔕", "🎼", "🎵", "🎶", "🎙️",
            "🎚️", "🎛️", "🎤", "🎧", "📻", "🎷", "🪗", "🎸", "🎹", "🎺",
            "🎻", "🪕", "🥁", "🪘", "🪇", "🪈", "🪉", "📱", "📲", "☎️",
            "📞", "📟", "📠", "🔋", "🪫", "🔌", "💻", "🖥️", "🖨️", "⌨️",
            "🖱️", "🖲️", "💽", "💾", "💿", "📀", "🧮", "🎥", "🎞️", "📽️",
            "🎬", "📺", "📷", "📸", "📹", "📼", "🔍", "🔎", "🕯️", "💡",
            "🔦", "🏮", "🪔", "📔", "📕", "📖", "📗", "📘", "📙", "📚",
            "📓", "📒", "📃", "📜", "📄", "📰", "🗞️", "📑", "🔖", "🏷️",
            "💰", "🪙", "💴", "💵", "💶", "💷", "💸", "💳", "🧾", "💹",
            "✉️", "📧", "📨", "📩", "📤", "📥", "📦", "📫", "📪", "📬",
            "📭", "📮", "🗳️", "✏️", "✒️", "🖋️", "🖊️", "🖌️", "🖍️", "📝",
            "💼", "📁", "📂", "🗂️", "📅", "📆", "🗒️", "🗓️", "📇", "📈",
            "📉", "📊", "📋", "📌", "📍", "📎", "🖇️", "📏", "📐", "✂️",
            "🗃️", "🗄️", "🗑️", "🔒", "🔓", "🔏", "🔐", "🔑", "🗝️", "🔨",
            "🪓", "⛏️", "⚒️", "🛠️", "🗡️", "⚔️", "💣", "🪃", "🏹", "🛡️",
            "🪚", "🔧", "🪛", "🔩", "⚙️", "🗜️", "⚖️", "🦯", "🔗", "⛓️‍💥",
            "⛓️", "🪝", "🧰", "🧲", "🪜", "🪏", "⚗️", "🧪", "🧫", "🧬",
            "🔬", "🔭", "📡", "💉", "🩸", "💊", "🩹", "🩼", "🩺", "🩻",
            "🚪", "🛗", "🪞", "🪟", "🛏️", "🛋️", "🪑", "🚽", "🪠", "🚿",
            "🛁", "🪤", "🪒", "🧴", "🧷", "🧹", "🧺", "🧻", "🪣", "🧼",
            "🫧", "🪥", "🧽", "🧯", "🛒", "🚬", "⚰️", "🪦", "⚱️", "🧿",
            "🪬", "🗿", "🪧", "🪪",
        ),
    )
    val Symbols = EmojiCategory(
        icon = "❤️",
        emoji = listOf(
            "🏧", "🚮", "🚰", "♿", "🚹", "🚺", "🚻", "🚼", "🚾", "🛂",
            "🛃", "🛄", "🛅", "⚠️", "🚸", "⛔", "🚫", "🚳", "🚭", "🚯",
            "🚱", "🚷", "📵", "🔞", "☢️", "☣️", "⬆️", "↗️", "➡️", "↘️",
            "⬇️", "↙️", "⬅️", "↖️", "↕️", "↔️", "↩️", "↪️", "⤴️", "⤵️",
            "🔃", "🔄", "🔙", "🔚", "🔛", "🔜", "🔝", "🛐", "⚛️", "🕉️",
            "✡️", "☸️", "☯️", "✝️", "☦️", "☪️", "☮️", "🕎", "🔯", "🪯",
            "♈", "♉", "♊", "♋", "♌", "♍", "♎", "♏", "♐", "♑",
            "♒", "♓", "⛎", "🔀", "🔁", "🔂", "▶️", "⏩", "⏭️", "⏯️",
            "◀️", "⏪", "⏮️", "🔼", "⏫", "🔽", "⏬", "⏸️", "⏹️", "⏺️",
            "⏏️", "🎦", "🔅", "🔆", "📶", "🛜", "📳", "📴", "♀️", "♂️",
            "⚧️", "✖️", "➕", "➖", "➗", "🟰", "♾️", "‼️", "⁉️", "❓",
            "❔", "❕", "❗", "〰️", "💱", "💲", "⚕️", "♻️", "⚜️", "🔱",
            "📛", "🔰", "⭕", "✅", "☑️", "✔️", "❌", "❎", "➰", "➿",
            "〽️", "✳️", "✴️", "❇️", "©️", "®️", "™️", "🫟", "#️⃣", "*️⃣",
            "0️⃣", "1️⃣", "2️⃣", "3️⃣", "4️⃣", "5️⃣", "6️⃣", "7️⃣", "8️⃣", "9️⃣",
            "🔟", "🔠", "🔡", "🔢", "🔣", "🔤", "🅰️", "🆎", "🅱️", "🆑",
            "🆒", "🆓", "ℹ️", "🆔", "Ⓜ️", "🆕", "🆖", "🅾️", "🆗", "🅿️",
            "🆘", "🆙", "🆚", "🈁", "🈂️", "🈷️", "🈶", "🈯", "🉐", "🈹",
            "🈚", "🈲", "🉑", "🈸", "🈴", "🈳", "㊗️", "㊙️", "🈺", "🈵",
            "🔴", "🟠", "🟡", "🟢", "🔵", "🟣", "🟤", "⚫", "⚪", "🟥",
            "🟧", "🟨", "🟩", "🟦", "🟪", "🟫", "⬛", "⬜", "◼️", "◻️",
            "◾", "◽", "▪️", "▫️", "🔶", "🔷", "🔸", "🔹", "🔺", "🔻",
            "💠", "🔘", "🔳", "🔲",
        ),
    )
    val Flags = EmojiCategory(
        icon = "🏳️",
        emoji = listOf(
            "🏁", "🚩", "🎌", "🏴", "🏳️", "🏳️‍🌈", "🏳️‍⚧️", "🏴‍☠️", "🇦🇨", "🇦🇩",
            "🇦🇪", "🇦🇫", "🇦🇬", "🇦🇮", "🇦🇱", "🇦🇲", "🇦🇴", "🇦🇶", "🇦🇷", "🇦🇸",
            "🇦🇹", "🇦🇺", "🇦🇼", "🇦🇽", "🇦🇿", "🇧🇦", "🇧🇧", "🇧🇩", "🇧🇪", "🇧🇫",
            "🇧🇬", "🇧🇭", "🇧🇮", "🇧🇯", "🇧🇱", "🇧🇲", "🇧🇳", "🇧🇴", "🇧🇶", "🇧🇷",
            "🇧🇸", "🇧🇹", "🇧🇻", "🇧🇼", "🇧🇾", "🇧🇿", "🇨🇦", "🇨🇨", "🇨🇩", "🇨🇫",
            "🇨🇬", "🇨🇭", "🇨🇮", "🇨🇰", "🇨🇱", "🇨🇲", "🇨🇳", "🇨🇴", "🇨🇵", "🇨🇶",
            "🇨🇷", "🇨🇺", "🇨🇻", "🇨🇼", "🇨🇽", "🇨🇾", "🇨🇿", "🇩🇪", "🇩🇬", "🇩🇯",
            "🇩🇰", "🇩🇲", "🇩🇴", "🇩🇿", "🇪🇦", "🇪🇨", "🇪🇪", "🇪🇬", "🇪🇭", "🇪🇷",
            "🇪🇸", "🇪🇹", "🇪🇺", "🇫🇮", "🇫🇯", "🇫🇰", "🇫🇲", "🇫🇴", "🇫🇷", "🇬🇦",
            "🇬🇧", "🇬🇩", "🇬🇪", "🇬🇫", "🇬🇬", "🇬🇭", "🇬🇮", "🇬🇱", "🇬🇲", "🇬🇳",
            "🇬🇵", "🇬🇶", "🇬🇷", "🇬🇸", "🇬🇹", "🇬🇺", "🇬🇼", "🇬🇾", "🇭🇰", "🇭🇲",
            "🇭🇳", "🇭🇷", "🇭🇹", "🇭🇺", "🇮🇨", "🇮🇩", "🇮🇪", "🇮🇱", "🇮🇲", "🇮🇳",
            "🇮🇴", "🇮🇶", "🇮🇷", "🇮🇸", "🇮🇹", "🇯🇪", "🇯🇲", "🇯🇴", "🇯🇵", "🇰🇪",
            "🇰🇬", "🇰🇭", "🇰🇮", "🇰🇲", "🇰🇳", "🇰🇵", "🇰🇷", "🇰🇼", "🇰🇾", "🇰🇿",
            "🇱🇦", "🇱🇧", "🇱🇨", "🇱🇮", "🇱🇰", "🇱🇷", "🇱🇸", "🇱🇹", "🇱🇺", "🇱🇻",
            "🇱🇾", "🇲🇦", "🇲🇨", "🇲🇩", "🇲🇪", "🇲🇫", "🇲🇬", "🇲🇭", "🇲🇰", "🇲🇱",
            "🇲🇲", "🇲🇳", "🇲🇴", "🇲🇵", "🇲🇶", "🇲🇷", "🇲🇸", "🇲🇹", "🇲🇺", "🇲🇻",
            "🇲🇼", "🇲🇽", "🇲🇾", "🇲🇿", "🇳🇦", "🇳🇨", "🇳🇪", "🇳🇫", "🇳🇬", "🇳🇮",
            "🇳🇱", "🇳🇴", "🇳🇵", "🇳🇷", "🇳🇺", "🇳🇿", "🇴🇲", "🇵🇦", "🇵🇪", "🇵🇫",
            "🇵🇬", "🇵🇭", "🇵🇰", "🇵🇱", "🇵🇲", "🇵🇳", "🇵🇷", "🇵🇸", "🇵🇹", "🇵🇼",
            "🇵🇾", "🇶🇦", "🇷🇪", "🇷🇴", "🇷🇸", "🇷🇺", "🇷🇼", "🇸🇦", "🇸🇧", "🇸🇨",
            "🇸🇩", "🇸🇪", "🇸🇬", "🇸🇭", "🇸🇮", "🇸🇯", "🇸🇰", "🇸🇱", "🇸🇲", "🇸🇳",
            "🇸🇴", "🇸🇷", "🇸🇸", "🇸🇹", "🇸🇻", "🇸🇽", "🇸🇾", "🇸🇿", "🇹🇦", "🇹🇨",
            "🇹🇩", "🇹🇫", "🇹🇬", "🇹🇭", "🇹🇯", "🇹🇰", "🇹🇱", "🇹🇲", "🇹🇳", "🇹🇴",
            "🇹🇷", "🇹🇹", "🇹🇻", "🇹🇼", "🇹🇿", "🇺🇦", "🇺🇬", "🇺🇲", "🇺🇳", "🇺🇸",
            "🇺🇾", "🇺🇿", "🇻🇦", "🇻🇨", "🇻🇪", "🇻🇬", "🇻🇮", "🇻🇳", "🇻🇺", "🇼🇫",
            "🇼🇸", "🇽🇰", "🇾🇪", "🇾🇹", "🇿🇦", "🇿🇲", "🇿🇼", "🏴󠁧󠁢󠁥󠁮󠁧󠁿", "🏴󠁧󠁢󠁳󠁣󠁴󠁿", "🏴󠁧󠁢󠁷󠁬󠁳󠁿",
        ),
    )
    val Special = EmojiCategory(
        icon = "#",
        emoji = listOf(
            "°", "%", "§", "†", "‡", "•", "‣", "∙", "©", "®",
            "™", "℠", "№", "#", "$", "€", "£", "¥", "¢", "₹",
            "₩", "₽", "±", "×", "÷", "=", "≠", "≈", "≤", "≥",
            "∞", "√", "∑", "∏", "Ω", "∆", "π", "µ", "→", "←",
            "↑", "↓", "↔", "¶", "«", "»", "‹", "›", "„", "“",
            "”", "‘", "’", "—", "–", "…", "¦", "¬", "¯", "´",
            "¨", "ˆ", "˜", "¤", "ƒ", "¹", "²", "³", "¼", "½",
            "¾", "α", "β", "γ", "δ",
        ),
    )
    // Plain text "faces," not unicode emoji glyphs — EmojiCategory.emoji is just List<String>,
    // so these slot in via the exact same data model and rendering path as everything else.
    val Emoticons = EmojiCategory(
        icon = "(^_^)",
        emoji = listOf(
            "(^_^)", "(^o^)", "(^_-)", "(-_-)", "(>_<)", "(T_T)", "(;_;)", "(ToT)", "(*_*)", "(o_o)",
            "(O_O)", "(0_0)", "(-_-)zzz", "(¬_¬)", "(¯\\_(ツ)_/¯)", "(╯°□°)╯", "ヽ(´▽`)/", "(づ｡◕‿‿◕｡)づ",
            "(ノಠ益ಠ)ノ", "щ(゚Д゚щ)", "(っ˘̩╭╮˘̩)っ", "ʕ•ᴥ•ʔ", "(◕‿◕)", "(¬‿¬)", "(＾▽＾)", "(≧▽≦)", "(๑˃̵ᴗ˂̵)و",
            "(灬º‿º灬)", "(・∀・)", "(´∀｀)", "(￣ω￣)", "(￣3￣)", "(*≧ω≦*)", "(๑>◡<๑)", "(*^▽^*)", "٩(◕‿◕)۶",
            "(⌒▽⌒)", "＼(≧▽≦)／", "(*¯︶¯*)", "(´｡• ᵕ •｡`)", "(◍•ᴗ•◍)", "( ˘ ³˘)♥", "(｡♥‿♥｡)", "(￣▽￣)ノ",
            "orz", "OTZ", "凸(-_-)凸", "ヽ(`Д´)ﾉ", "(╬ ಠ益ಠ)", "( ˘ ˘)", "(－‸ლ)", "(＃￣ω￣)", "(・_・;)",
            "(・・;)", "٩(๛ ˘ ³˘)۶", "(づ￣ ³￣)づ", "(*^_^*)", "＼(^o^)／", "٩(◕‿◕｡)۶", "(ง'̀-'́)ง", "ヽ(°〇°)ﾉ",
        ),
    )

    val all = listOf(Smileys, People, Animals, Food, Travel, Activities, Objects, Symbols, Flags, Emoticons, Special)
}

/** How strongly the open category's tab is tinted with the bar's label colour. */
private const val SELECTED_TAB_ALPHA = 0.12f

/** A press or selection fill in the panel's bottom bar, Normal mode: a rounded pill inset from
 * the bar's edges, like every other Normal-mode highlight (the emoji cells above, the suggestion
 * bar's buttons). A plain background filled the bar's full height as a square block. Grid mode
 * keeps its square bordered cells. */
private fun Modifier.normalModeFill(color: Color): Modifier =
    padding(vertical = 4.dp).background(color, androidx.compose.foundation.shape.RoundedCornerShape(8.dp))

/** The line icon for a category tab, keyed by the category's own glyph. Null: keep the text. */
private fun categoryIcon(glyph: String): androidx.compose.ui.graphics.vector.ImageVector? = when (glyph) {
    "🕒" -> dev.omakey.core.icons.OmakeyIcons.Clock
    "😀" -> dev.omakey.core.icons.OmakeyIcons.Emoji
    "👋" -> dev.omakey.core.icons.OmakeyIcons.Hand
    "🐶" -> dev.omakey.core.icons.OmakeyIcons.Paw
    "🍔" -> dev.omakey.core.icons.OmakeyIcons.Coffee
    "✈️" -> dev.omakey.core.icons.OmakeyIcons.Plane
    "⚽" -> dev.omakey.core.icons.OmakeyIcons.Ball
    "💡" -> dev.omakey.core.icons.OmakeyIcons.Bulb
    "❤️" -> dev.omakey.core.icons.OmakeyIcons.Heart
    "🏳️" -> dev.omakey.core.icons.OmakeyIcons.Flag
    "#" -> dev.omakey.core.icons.OmakeyIcons.Hash
    else -> null
}

private fun categoryName(glyph: String): String = when (glyph) {
    "🕒" -> "Recent"
    "😀" -> "Smileys"
    "👋" -> "People"
    "🐶" -> "Animals"
    "🍔" -> "Food"
    "✈️" -> "Travel"
    "⚽" -> "Activities"
    "💡" -> "Objects"
    "❤️" -> "Symbols"
    "🏳️" -> "Flags"
    "#" -> "Special characters"
    else -> "Emoticons"
}
