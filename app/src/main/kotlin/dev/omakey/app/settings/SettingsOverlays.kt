package dev.omakey.app.settings

import dev.omakey.core.db.LearnedWordGroups as Groups
import dev.omakey.app.keyboard.ui.craftedBackdrop
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.selectable
import dev.omakey.core.clipboard.ClipboardRetention
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import dev.omakey.app.keyboard.ui.FontCatalog
import dev.omakey.core.theme.toComposeColor
import dev.omakey.core.theme.toDp
import dev.omakey.core.locale.KeyboardLocale
import dev.omakey.core.clipboard.ClipboardHistoryStore
import dev.omakey.core.clipboard.ClipboardPreferences
import dev.omakey.core.db.ClipboardEntity
import dev.omakey.core.db.LearnedWordEdits
import dev.omakey.core.db.WordDao
import dev.omakey.core.db.WordEntity
import dev.omakey.core.layout.LayoutPreferences
import dev.omakey.core.layout.LayoutSettings
import dev.omakey.core.theme.OmakeyTheme
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.imePadding
import dev.omakey.app.design.ButtonKind
import dev.omakey.app.design.ConfirmSheet
import dev.omakey.app.design.EmptyState
import dev.omakey.app.design.IconAction
import dev.omakey.app.design.Omakey
import dev.omakey.app.design.OmakeyButton
import dev.omakey.app.design.OmakeyField
import dev.omakey.app.design.PageHeader
import dev.omakey.app.design.RowTrailing
import dev.omakey.app.design.SettingsCard
import dev.omakey.app.design.SettingsRowLayout
import dev.omakey.core.icons.OmakeyIcons

/*
 * The full-screen overlays Settings pushes over itself: keyboard size/position, clipboard history,
 * learned words, and the keyboard test field.
 *
 * Split out of SettingsActivity.kt, which was 2382 lines. They share a shape rather than just a
 * size: each is a Surface over the whole screen with its own BackHandler, deliberately *not* a
 * separate Activity or a Material Dialog — see TestKeyboardOverlay for why a real Dialog window is
 * the wrong tool when an IME is involved.
 */

/** Combined drag-to-resize + drag-to-position overlay — used to be two separate screens
 * ("Keyboard height" and "Keyboard position"), merged into one since they're both "make the
 * keyboard mock at 1:1 scale and drag part of it" interactions and were confusing to keep
 * separate. Two independent drag affordances on the same live [KeyRowView] preview:
 * - The handle bar above the preview resizes [LayoutSettings.keyboardHeightDp]. Dragging it *up*
 *   makes the keyboard taller (like pulling a window edge outward), dragging it *down* makes it
 *   shorter.
 * - The pill-shaped grip centered *inside* the preview repositions [LayoutSettings.bottomOffsetDp]
 *   — drag up to raise the keyboard off the bottom edge for easier one-handed thumb reach, capped
 *   so it can never be dragged up past the vertical center of the screen.
 * Both act on the same live-updating preview so the effect of one is visible while adjusting the
 * other, instead of needing to bounce between two separate screens to get the combination right. */
@Composable
internal fun KeyboardSizePositionOverlay(
    layoutPreferences: LayoutPreferences,
    theme: OmakeyTheme,
    layoutMode: dev.omakey.core.theme.LayoutMode,
    fontId: String,
    onClose: () -> Unit,
    /** See ThemePreviewMock: for the spacebar label and the key left of the spacebar. */
    switchTargets: Int = 1,
    languageLabel: String = "EN",
    voiceAvailable: Boolean = false,
) {
    BackHandler(onBack = onClose)
    val settings by layoutPreferences.settings.collectAsState()
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val fontFamily = remember(fontId) { FontCatalog.resolve(fontId) }
    var heightDp by remember(settings.keyboardHeightDp) { mutableFloatStateOf(settings.keyboardHeightDp.toFloat()) }
    var offsetDp by remember(settings.bottomOffsetDp) { mutableFloatStateOf(settings.bottomOffsetDp.toFloat()) }

    // Row height comes from the full layout, as on the keyboard; with compact on, the preview
    // draws the rows the keyboard draws (one fewer), so it shows the real height.
    val letterLayout = KeyboardLocale.Default.letterLayout
    // The keys as the keyboard shows them (LetterDisplay), not only the number row.
    val shownLayout = dev.omakey.core.layout.LetterDisplay.apply(
        letterLayout, settings, switchTargets, languageLabel, dev.omakey.core.locale.LanguageProfile.WESTERN_DIGITS, voiceAvailable,
    )
    val rows = dev.omakey.core.layout.CompactMode.rows(shownLayout, settings.compactMode)
    val rowHeightDp = (heightDp.roundToInt() / letterLayout.rows.size)
    val keyboardTotalHeightDp = rowHeightDp * rows.size
    val maxOffsetDp = (configuration.screenHeightDp / 2f - keyboardTotalHeightDp).coerceAtLeast(0f)
    val noOpAncestor: () -> androidx.compose.ui.layout.LayoutCoordinates? = remember { { null } }

    val c = Omakey.colors
    Surface(modifier = Modifier.fillMaxSize(), color = c.ground) {
        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                PageHeader(title = "Size & position", onBack = onClose, modifier = Modifier.padding(start = 4.dp))
                SettingsCard(contentPadding = 16.dp) {
                    SettingsRowLayout(
                        title = "Height",
                        description = "Drag the bar above the keys.",
                        trailing = RowTrailing.Value("${heightDp.roundToInt()} dp"),
                        horizontalPadding = 0.dp,
                    )
                    SettingsRowLayout(
                        title = "Lift",
                        description = "Drag the grip in the middle of the keys.",
                        trailing = RowTrailing.Value(if (offsetDp.roundToInt() == 0) "Docked" else "${offsetDp.roundToInt()} dp"),
                        horizontalPadding = 0.dp,
                    )
                }
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                OmakeyButton("Done", onClose, kind = ButtonKind.Primary, modifier = Modifier.fillMaxWidth())
            }

            // Resize handle, directly above the preview — dragging it up (finger moves toward the
            // top of the screen, negative deltaPx) grows the keyboard, matching the intuitive
            // "pull the edge outward to make it bigger" gesture; dragging down shrinks it.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp)
                    .background(theme.solidBackground.toComposeColor())
                    .draggable(
                        orientation = Orientation.Vertical,
                        state = rememberDraggableState { deltaPx ->
                            heightDp = with(density) { (heightDp.dp - deltaPx.toDp()).value }
                                .coerceIn(LayoutSettings.MIN_HEIGHT_DP.toFloat(), LayoutSettings.MAX_HEIGHT_DP.toFloat())
                        },
                        onDragStopped = { layoutPreferences.setKeyboardHeightDp(heightDp.roundToInt()) },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(width = 44.dp, height = 5.dp)
                        .background(theme.keyTextColor.toComposeColor().copy(alpha = 0.55f), RoundedCornerShape(3.dp)),
                )
            }

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(keyboardTotalHeightDp.dp)
                    .craftedBackdrop(theme),
            ) {
                // Provides the user's actual current layout mode — without this,
                // LocalKeyboardLayoutMode defaults to NORMAL (nothing else in Settings' compose
                // tree provides it), so this preview would always show Normal-mode keys even with
                // Grid mode active, same bug ThemeEditorOverlay's preview had.
                androidx.compose.runtime.CompositionLocalProvider(
                    dev.omakey.core.theme.LocalKeyboardLayoutMode provides layoutMode,
                ) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                        rows.forEachIndexed { index, row ->
                            dev.omakey.app.keyboard.ui.KeyRowView(
                                rowKeys = row.keys,
                                rowHeightDp = rowHeightDp,
                                shiftOn = false,
                                theme = theme,
                                accessibleMode = false,
                                showKeyBackgrounds = settings.showKeyBackgrounds,
                                isHomeRow = settings.showMiddleRowStripe && index == shownLayout.homeRow,
                                onKeyTap = {},
                                ancestorCoordinates = noOpAncestor,
                                onBoundsMeasured = {},
                                fontFamily = fontFamily,
                                alwaysShowUppercaseLetters = settings.alwaysShowUppercaseLetters,
                            )
                        }
                    }
                }
                // Position grip — centered inside the preview, its own draggable so it doesn't
                // fight the resize handle above or accidentally trigger on ordinary key taps
                // elsewhere in the preview (this mock isn't otherwise interactive anyway).
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .size(width = 64.dp, height = 36.dp)
                        .background(c.ink, RoundedCornerShape(dev.omakey.app.design.Radius.control))
                        .draggable(
                            orientation = Orientation.Vertical,
                            state = rememberDraggableState { deltaPx ->
                                // Dragging up (negative deltaPx, since y decreases upward) raises
                                // the keyboard — i.e. increases the offset below it.
                                offsetDp = (offsetDp - with(density) { deltaPx.toDp().value }).coerceIn(0f, maxOffsetDp)
                            },
                            onDragStopped = { layoutPreferences.setBottomOffsetDp(offsetDp.roundToInt()) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(width = 24.dp, height = 4.dp)
                            .background(c.onInk, RoundedCornerShape(2.dp)),
                    )
                }
            }
            if (offsetDp > 0f) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(offsetDp.dp)
                        .background(theme.solidBackground.toComposeColor()),
                )
            }
            Box(Modifier.fillMaxWidth().navigationBarsPadding())
        }
    }
}

private fun learnedGroupNote(source: Int): String = when (source) {
    dev.omakey.core.db.WordSource.ADDED -> "Typed in here with Add."
    dev.omakey.core.db.WordSource.SAVED -> "Swiped up on the keyboard to save."
    else -> "Picked up as you type. Autocorrect leaves a word alone once you've used it " +
        "${dev.omakey.core.db.LearnedWordGroups.USES_TO_LEARN} times."
}

/** The source as one word, for the All tab's rows. */
private fun learnedSourceTag(source: Int): String =
    when (dev.omakey.core.db.WordSource.merged(source, dev.omakey.core.db.WordSource.TYPED)) {
        dev.omakey.core.db.WordSource.ADDED -> "Added"
        dev.omakey.core.db.WordSource.SAVED -> "Saved"
        else -> "Typed"
    }

private fun learnedTabTitle(tab: Groups.Tab): String = when (tab) {
    Groups.Tab.ALL -> "All"
    Groups.Tab.ADDED -> "Added"
    Groups.Tab.SAVED -> "Saved"
    Groups.Tab.TYPED -> "Typed"
    Groups.Tab.BLOCKED -> "Blocked"
}

/** Learned words' tabs: titles with counts, an underline under the chosen one. They share the
 * width evenly and never scroll (developer, 2026-12-12); a title too long for its share is cut
 * with an ellipsis rather than wrapping. */
@Composable
private fun LearnedWordTabRow(tabs: List<Pair<Groups.Tab, Int>>, selected: Groups.Tab, onSelect: (Groups.Tab) -> Unit) {
    val c = Omakey.colors
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            for ((tab, count) in tabs) {
                val on = tab == selected
                Column(
                    Modifier
                        .weight(1f)
                        .selectable(selected = on, role = androidx.compose.ui.semantics.Role.Tab, onClick = { onSelect(tab) }),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "${learnedTabTitle(tab)} $count",
                        style = Omakey.type.label.copy(fontWeight = if (on) androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Normal),
                        color = if (on) c.ink else c.muted,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 2.dp, vertical = 12.dp),
                    )
                    Box(Modifier.height(2.dp).fillMaxWidth().background(if (on) c.ink else androidx.compose.ui.graphics.Color.Transparent))
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.muted.copy(alpha = 0.25f)))
    }
}

/** Under the list: the typed words not yet learned, counted rather than listed, so a backup that
 * holds more words than this screen shows is explained. */
@Composable
private fun StillLearningLine(count: Int) {
    Text(
        if (count == 1) "1 more word is still being learned." else "$count more words are still being learned.",
        style = Omakey.type.caption, color = Omakey.colors.muted,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
    )
}

/** Under the list too: next-word guesses learn which words follow each other. They are not listed one
 * by one, but what is kept is said, and can be deleted even when no word was learned. */
@Composable
private fun WordPairsLine(count: Int, onDelete: (() -> Unit)?) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            if (count == 1) "omakey also remembers 1 pair of words you typed one after another, to guess your next word."
            else "omakey also remembers $count pairs of words you typed one after another, to guess your next word.",
            style = Omakey.type.caption, color = Omakey.colors.muted,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        )
        if (onDelete != null) OmakeyButton("Delete all", onDelete, kind = ButtonKind.Destructive, height = 40.dp)
    }
}

/** Full-screen overlay listing every word the user's own typing has taught the dictionary
 * (`WordEntity.isUserAdded`) — lets a mistakenly-learned typo (see [AutocorrectIndex.learn]: once
 * a word is "known" it's never autocorrected away again, so a typo learned before the dictionary
 * was properly seeded, or just typed too fast to catch, otherwise has no way back) be removed
 * individually or all at once, with a live prefix search since the list can get long. Deleting
 * here only touches Room — an already-running IME's in-memory `AutocorrectIndex` reloads fresh
 * from Room at its own next startup rather than being live-notified, same load-once-at-startup
 * design as the rest of the dictionary (see AGENTS.md §6). */
@Composable
internal fun ClipboardHistoryToggle(clipboardPreferences: ClipboardPreferences) {
    val settings by clipboardPreferences.settings.collectAsState()
    SettingToggle(
        key = SettingKey.SAVE_CLIPBOARD_HISTORY,
        description = "Keep what you copy to paste again. Never passwords.",
        checked = settings.historyEnabled,
        onCheckedChange = clipboardPreferences::setHistoryEnabled,
    )
    val description = when (settings.retention) {
        ClipboardRetention.NEVER -> "Copied items stay until 50 newer ones replace them. Pinned items always stay."
        else -> "Older copied items are deleted. Pinned items always stay."
    }
    SettingBlock(rememberSettingHighlight(SettingKey.CLIPBOARD_KEEP)) {
        SettingText(SettingKey.CLIPBOARD_KEEP.title, description)
        dev.omakey.app.design.Segmented(
            listOf(ClipboardRetention.HOUR to "1 hour", ClipboardRetention.DAY to "1 day", ClipboardRetention.WEEK to "1 week", ClipboardRetention.NEVER to "Always"),
            settings.retention,
            clipboardPreferences::setRetention,
        )
    }
}

/**
 * Everything clipboard history is currently holding, and the means to get rid of it.
 *
 * The keyboard's own clipboard panel can already delete and unpin single entries, so this is not
 * simply a second copy of that. It exists because history is the one thing omakey stores that the
 * user did not type at it, and reviewing or clearing it should not require opening a keyboard over
 * some unrelated app's text field first. "Clear everything" in particular has nowhere else to live.
 */
@Composable
internal fun ClipboardHistoryOverlay(
    clipboardDao: dev.omakey.core.db.ClipboardDao,
    clipboardHistory: ClipboardHistoryStore,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    val scope = rememberCoroutineScope()
    var entries by remember { mutableStateOf<List<ClipboardEntity>>(emptyList()) }
    var showClearAllConfirm by remember { mutableStateOf(false) }
    // Anywhere in the text, any case: a clip is remembered by something in the middle of it (an
    // address, a code) as often as by how it starts.
    var query by remember { mutableStateOf("") }

    suspend fun reload() {
        clipboardHistory.trim()
        entries = clipboardDao.recent()
    }
    LaunchedEffect(Unit) { reload() }

    val c = Omakey.colors
    val shown = dev.omakey.core.clipboard.ClipSearch.filter(entries, query) { entry ->
        if (entry.contentType == ClipboardEntity.TYPE_IMAGE) "Image" else entry.content
    }
    OverlayPage(title = "Clipboard history", onBack = onClose) {
        if (entries.isNotEmpty()) {
            item {
                OmakeyField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = "Search what you copied",
                    leading = { androidx.compose.material3.Icon(OmakeyIcons.Search, null, tint = c.muted, modifier = Modifier.size(20.dp)) },
                )
            }
        }
        if (entries.isEmpty()) {
            item { EmptyState(OmakeyIcons.Clipboard, "What you copy shows up here, so you can paste it again.") }
        } else if (shown.isEmpty()) {
            item { EmptyState(OmakeyIcons.Search, "Nothing you copied matches \"${query.trim()}\".") }
        } else {
            item {
                Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (shown.size == 1) "1 item" else "${shown.size} items",
                        style = Omakey.type.label, color = c.muted, modifier = Modifier.weight(1f),
                    )
                    // Only on the unfiltered list: with a search, "clear all" would be ambiguous.
                    if (query.isBlank()) OmakeyButton("Clear all", { showClearAllConfirm = true }, kind = ButtonKind.Destructive, height = 40.dp)
                }
            }
            items(shown, key = { it.id }) { entry ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(c.surface, RoundedCornerShape(dev.omakey.app.design.Radius.control))
                        .padding(start = 16.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        // An image row stores a placeholder string, not the pixels.
                        text = if (entry.contentType == ClipboardEntity.TYPE_IMAGE) "Image" else entry.content,
                        style = Omakey.type.body,
                        color = c.ink,
                        maxLines = 2,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    // Every row can be pinned here, as in the keyboard's clipboard panel: a pinned
                    // item is kept however old it gets. Full ink when pinned, muted when not.
                    IconAction(OmakeyIcons.Pin, if (entry.pinned) "Unpin" else "Pin", {
                        scope.launch {
                            clipboardDao.setPinned(entry.id, !entry.pinned)
                            reload()
                        }
                    }, tint = if (entry.pinned) c.ink else c.muted)
                    IconAction(OmakeyIcons.Trash, "Remove", {
                        scope.launch {
                            clipboardHistory.delete(entry.id)
                            reload()
                        }
                    }, tint = c.muted)
                }
            }
        }
    }

    if (showClearAllConfirm) {
        ConfirmSheet(
            title = "Clear clipboard history?",
            message = "Removes everything saved, pinned items too. What you copied last stays copied.",
            confirmLabel = "Clear all",
            destructive = true,
            onConfirm = {
                showClearAllConfirm = false
                scope.launch {
                    clipboardHistory.clearAll()
                    reload()
                }
            },
            onDismiss = { showClearAllConfirm = false },
        )
    }
}

@Composable
internal fun LearnedWordsOverlay(
    wordDao: WordDao,
    /** The rules of the language a word was learned in, for checking an edit. */
    profileOf: (localeId: String) -> dev.omakey.core.locale.LanguageProfile,
    /** The languages the user types in (id to name), for Add word; the first is the one a new word
     * goes to unless they pick another. */
    languages: List<Pair<String, String>>,
    /** Words long-pressed away in the suggestion bar, listed here so they can be brought back. */
    blockedWordsPreferences: dev.omakey.core.predict.BlockedWordsPreferences,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    // Tells a running keyboard to reload, so an edit or removal applies right away rather than on
    // its next restart.
    val signal = remember { dev.omakey.core.predict.LearnedWordsSignal(context) }
    androidx.compose.runtime.DisposableEffect(signal) { onDispose { signal.close() } }
    var query by remember { mutableStateOf("") }
    var words by remember { mutableStateOf<List<WordEntity>>(emptyList()) }
    var pairCount by remember { mutableStateOf(0) }
    var showDeleteAllConfirm by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableStateOf(dev.omakey.core.db.LearnedWordGroups.Tab.ALL) }
    var wordBeingEdited by remember { mutableStateOf<WordEntity?>(null) }
    // Non-null while the Add word sheet is open: what its field starts with.
    var wordBeingAdded by remember { mutableStateOf<String?>(null) }

    suspend fun reload() {
        // Every stored word, still-learning ones too, so this count is the one a backup shows.
        words = wordDao.findAllLearned(query = query.trim().lowercase())
        pairCount = wordDao.pairCount()
    }
    LaunchedEffect(query) { reload() }

    val blocked by blockedWordsPreferences.settings.collectAsState()
    val languageNames = languages.toMap()
    val blockedShown = blocked.byLocale
        .flatMap { (localeId, set) -> set.map { localeId to it } }
        .filter { (_, word) -> query.isBlank() || word.startsWith(query.trim().lowercase()) }
        .sortedBy { it.second }
    // Dictionary words taken out with a swipe up; shown under the blocked ones, same tab.
    val removedShown = blocked.removedByLocale
        .flatMap { (localeId, set) -> set.map { localeId to it } }
        .filter { (_, word) -> query.isBlank() || word.startsWith(query.trim().lowercase()) }
        .sortedBy { it.second }
    val hiddenCount = blockedShown.size + removedShown.size
    val severalLanguages = (blocked.byLocale.keys + blocked.removedByLocale.keys).size > 1

    val c = Omakey.colors
    OverlayPage(title = "Learned words", onBack = onClose) {
        item {
            OmakeyField(
                value = query,
                onValueChange = { query = it },
                placeholder = "Search your words",
                leading = { androidx.compose.material3.Icon(OmakeyIcons.Search, null, tint = c.muted, modifier = Modifier.size(20.dp)) },
            )
        }
        // Tabs by where each word came from (developer, 2026-12-12; mock:
        // docs/internal/mocks/learned-words-tabs-mock.html). Only learned words are listed; the
        // typed words still on their way to 3 uses are one line of text under the list.
        val tabs = Groups.tabs(words, hiddenCount)
        val learnedAny = words.any(Groups::isLearned)
        val tab = tabs.firstOrNull { it.first == selectedTab }?.first
            ?: tabs.firstOrNull()?.first
            ?: if (!learnedAny && hiddenCount > 0) Groups.Tab.BLOCKED else Groups.Tab.ALL
        val stillLearning = Groups.stillLearningCount(words)
        if (tabs.isNotEmpty()) {
            item(key = "tabs") { LearnedWordTabRow(tabs, tab, onSelect = { selectedTab = it }) }
        }
        if (!learnedAny && hiddenCount == 0) {
            item {
                EmptyState(
                    OmakeyIcons.Book,
                    if (query.isBlank()) "Names and words you type often appear here, so they stop being corrected." else "No learned word matches \"${query.trim()}\".",
                    action = {
                        OmakeyButton(
                            if (query.isBlank()) "Add a word" else "Add \"${query.trim()}\"",
                            { wordBeingAdded = query.trim() },
                        )
                    },
                )
            }
            if (stillLearning > 0) item(key = "still-learning") { StillLearningLine(stillLearning) }
            if (pairCount > 0 && query.isBlank()) item(key = "pairs") { WordPairsLine(pairCount, onDelete = { showDeleteAllConfirm = true }) }
        } else if (tab == Groups.Tab.BLOCKED) {
            if (blockedShown.isNotEmpty()) item(key = "note/blocked") {
                Text(
                    "Long-pressed away in the suggestion bar. Never suggested until you bring them back.",
                    style = Omakey.type.caption, color = c.muted,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
            // Bringing one back is the only undo for "Never suggest", so they live here.
            items(blockedShown, key = { "blocked/${it.first}/${it.second}" }) { (localeId, word) ->
                HiddenWordRow(word, if (severalLanguages) languageNames[localeId] ?: localeId.substringBefore('_').uppercase() else null, "Suggest $word again") {
                    blockedWordsPreferences.unblock(localeId, word)
                }
            }
            if (removedShown.isNotEmpty()) {
                item(key = "note/removed") {
                    Text(
                        "Removed from the dictionary with a swipe up, so they're corrected like typos. Swipe up on one again, or bring it back here.",
                        style = Omakey.type.caption, color = c.muted,
                        modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = if (blockedShown.isEmpty()) 0.dp else 12.dp),
                    )
                }
                items(removedShown, key = { "removed/${it.first}/${it.second}" }) { (localeId, word) ->
                    HiddenWordRow(word, if (severalLanguages) languageNames[localeId] ?: localeId.substringBefore('_').uppercase() else null, "Put $word back in the dictionary") {
                        blockedWordsPreferences.restore(localeId, word)
                    }
                }
            }
        } else {
            val shown = Groups.wordsFor(tab, words)
            item {
                Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        when (tab) {
                            Groups.Tab.ADDED -> learnedGroupNote(dev.omakey.core.db.WordSource.ADDED)
                            Groups.Tab.SAVED -> learnedGroupNote(dev.omakey.core.db.WordSource.SAVED)
                            Groups.Tab.TYPED -> learnedGroupNote(dev.omakey.core.db.WordSource.TYPED)
                            else -> if (shown.size == 1) "1 word" else "${shown.size} words"
                        },
                        style = Omakey.type.caption, color = c.muted, modifier = Modifier.weight(1f).padding(end = 8.dp),
                    )
                    OmakeyButton("Add", { wordBeingAdded = query.trim() }, kind = ButtonKind.Tonal, height = 40.dp)
                    // Only on the unfiltered list: with a query, "delete all" would be ambiguous
                    // between "all matches" and "everything". It deletes every stored word, still
                    // learning ones too: it's "forget everything".
                    if (query.isBlank()) OmakeyButton("Delete all", { showDeleteAllConfirm = true }, kind = ButtonKind.Destructive, height = 40.dp)
                }
            }
            // Lazy, one card per word: the list can hold hundreds, and every search keystroke
            // reloads it. Keyed by language *and* word: the same spelling can be learned in two
            // languages, and a duplicate key throws.
            val showLanguage = words.distinctBy { it.locale }.size > 1
            items(shown, key = { "${it.locale}/${it.word}" }) { entry ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(c.surface, RoundedCornerShape(dev.omakey.app.design.Radius.control))
                        .clickable(onClickLabel = "Edit") { wordBeingEdited = entry }
                        .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(entry.display ?: entry.word, style = Omakey.type.row, color = c.ink, modifier = Modifier.weight(1f))
                    // On All the header that said where a word came from is gone, so each row says.
                    if (tab == Groups.Tab.ALL) {
                        Text(
                            learnedSourceTag(entry.source),
                            style = Omakey.type.caption, color = c.muted,
                            modifier = Modifier.padding(end = 8.dp),
                        )
                    }
                    if (showLanguage) {
                        Text(
                            entry.locale.substringBefore('_').uppercase(),
                            style = Omakey.type.caption.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
                            color = c.muted,
                            modifier = Modifier.padding(end = 4.dp),
                        )
                    }
                    IconAction(OmakeyIcons.Trash, "Remove ${entry.display ?: entry.word}", {
                        scope.launch {
                            wordDao.forget(entry.locale, entry.word)
                            signal.bump()
                            reload()
                        }
                    }, tint = c.muted)
                }
            }
            if (stillLearning > 0) item(key = "still-learning") { StillLearningLine(stillLearning) }
            // "Delete all" is in the row above the list here.
            if (pairCount > 0 && query.isBlank()) item(key = "pairs") { WordPairsLine(pairCount, onDelete = null) }
        }
    }

    if (showDeleteAllConfirm) {
        ConfirmSheet(
            title = "Delete all learned words?",
            message = "omakey forgets every word it learned from you, and which words you type one after another. Its own dictionary stays.",
            confirmLabel = "Delete all",
            destructive = true,
            onConfirm = {
                showDeleteAllConfirm = false
                scope.launch {
                    wordDao.forgetEverything()
                    signal.bump()
                    reload()
                }
            },
            onDismiss = { showDeleteAllConfirm = false },
        )
    }

    wordBeingAdded?.let { initial ->
        var typed by remember { mutableStateOf(initial) }
        var localeId by remember { mutableStateOf(languages.firstOrNull()?.first ?: WordEntity.DEFAULT_LOCALE) }
        val normalised = LearnedWordEdits.normalise(typed, profileOf(localeId))
        ConfirmSheet(
            title = "Add a word",
            message = "omakey stops correcting it and offers it as you type, like a word you saved with a swipe up.",
            confirmLabel = "Add",
            confirmEnabled = normalised != null,
            onConfirm = {
                val edit = normalised ?: return@ConfirmSheet
                wordBeingAdded = null
                scope.launch {
                    val existing = wordDao.findExact(localeId, edit.word)
                    wordDao.upsert(LearnedWordEdits.added(existing, edit, localeId, System.currentTimeMillis()))
                    signal.bump()
                    // Show the word just added, not a search that hides it.
                    query = ""
                    reload()
                }
            },
            onDismiss = { wordBeingAdded = null },
        ) {
            OmakeyField(
                value = typed,
                onValueChange = { typed = it },
                isError = typed.isNotBlank() && normalised == null,
                supporting = if (typed.isNotBlank() && normalised == null) "One word, letters only" else null,
                placeholder = "A name, a word, a brand",
                modifier = Modifier.padding(top = 8.dp),
            )
            // Each language keeps its own words, so with more than one the word needs a home.
            if (languages.size > 1) {
                Row(
                    Modifier.padding(top = 12.dp).horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                ) {
                    languages.forEach { (id, name) ->
                        dev.omakey.app.design.ToggleChip(name, on = id == localeId, onClick = { localeId = id })
                    }
                }
            }
        }
    }

    wordBeingEdited?.let { entry ->
        var editedWord by remember(entry.word) { mutableStateOf(entry.display ?: entry.word) }
        val normalised = LearnedWordEdits.normalise(editedWord, profileOf(entry.locale))
        // A change in capitals alone ("bibek" → "Bibek") is a change: it used to be lowercased away
        // and Save did nothing (5.8.0 report).
        val changed = normalised != null && (normalised.word != entry.word || normalised.display != entry.display)
        ConfirmSheet(
            title = "Edit word",
            message = null,
            confirmLabel = "Save",
            dismissLabel = "Keep as it was",
            confirmEnabled = normalised != null,
            onConfirm = {
                val edit = normalised ?: return@ConfirmSheet
                wordBeingEdited = null
                if (changed) {
                    scope.launch {
                        // Same key: only the spelling changes (renameOrMerge handles that).
                        wordDao.renameOrMerge(entry.locale, entry.word, edit.word, edit.display)
                        signal.bump()
                        reload()
                    }
                }
            },
            onDismiss = { wordBeingEdited = null },
        ) {
            OmakeyField(
                value = editedWord,
                onValueChange = { editedWord = it },
                isError = normalised == null,
                supporting = if (normalised == null) "One word, letters only" else null,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

/** Full-screen overlay hosting a plain focused text field — focusing it brings up whichever IME
 * is currently the system default, same as focusing any text field in any real app. Only actually
 * exercises omakey if it's the active keyboard, hence the banner below when it isn't. */
@Composable
internal fun TestKeyboardOverlay(onClose: () -> Unit, onSwitchKeyboard: () -> Unit) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val isOmakeyActive = remember { isOmakeyDefaultIme(context) }

    val c = Omakey.colors
    Surface(modifier = Modifier.fillMaxSize(), color = c.ground) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            PageHeader(title = "Try omakey", onBack = onClose, modifier = Modifier.padding(start = 4.dp))
            if (!isOmakeyActive) {
                Row(
                    Modifier.fillMaxWidth().background(c.surface, RoundedCornerShape(dev.omakey.app.design.Radius.card)).padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Another keyboard is on. Switch to omakey to try it here.", style = Omakey.type.body, color = c.ink, modifier = Modifier.weight(1f))
                    OmakeyButton("Switch", onSwitchKeyboard, kind = ButtonKind.Primary, height = 40.dp)
                }
            }
            OmakeyField(
                value = text,
                onValueChange = { text = it },
                singleLine = false,
                minLines = 6,
                placeholder = "Type anything",
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
            )
        }
    }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboardController?.show()
    }
}

/** A full-screen page opened from a Settings page: ground colour, back arrow and title, and a
 * scrolling list of the caller's items. Used by the pages that used to be overlays. */
@Composable
internal fun OverlayPage(title: String, onBack: () -> Unit, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    Surface(modifier = Modifier.fillMaxSize(), color = Omakey.colors.ground) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { PageHeader(title = title, onBack = onBack, modifier = Modifier.padding(start = 4.dp)) }
            content()
        }
    }
}

/** A word kept off the bar or out of the dictionary, with the one action that brings it back. */
@Composable
private fun HiddenWordRow(word: String, language: String?, undoLabel: String, onUndo: () -> Unit) {
    val c = Omakey.colors
    Row(
        Modifier
            .fillMaxWidth()
            .background(c.surface, RoundedCornerShape(dev.omakey.app.design.Radius.control))
            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(word, style = Omakey.type.row, color = c.muted, modifier = Modifier.weight(1f))
        if (language != null) {
            Text(language, style = Omakey.type.caption, color = c.muted, modifier = Modifier.padding(end = 4.dp))
        }
        IconAction(OmakeyIcons.Undo, undoLabel, onUndo, tint = c.muted)
    }
}
