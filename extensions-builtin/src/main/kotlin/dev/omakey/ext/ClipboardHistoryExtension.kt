package dev.omakey.ext

import dev.omakey.core.theme.searchBox
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.sp
import dev.omakey.core.theme.toComposeColor
import dev.omakey.core.theme.toDp
import dev.omakey.core.theme.gridCellBorder
import dev.omakey.core.theme.LocalKeyboardLayoutMode
import dev.omakey.core.theme.LocalOmakeyTheme
import dev.omakey.core.theme.LayoutMode
import dev.omakey.extapi.ClipboardContentType
import dev.omakey.extapi.ClipboardItem
import dev.omakey.extapi.ExtensionContext
import dev.omakey.extapi.ExtensionHost
import dev.omakey.extapi.ExtensionIcon
import dev.omakey.extapi.OmakeyExtension
import kotlinx.coroutines.launch
import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext



// Same single-draw border model as KeyboardRoot.kt/EmojiPanelExtension.kt — every cell draws only
// its own right+bottom edge (so adjacent cells never double up).

/**
 * Reads clipboard history while the IME is the active input source. No special runtime permission
 * is required for this on modern Android since foreground-IME clipboard reads are permitted
 * (Android 12+ shows its standard clipboard-read toast, which is expected, not a bug).
 */
class ClipboardHistoryExtension : OmakeyExtension {
    override val id = "builtin.clipboard"
    override val displayName = "Clipboard"
    override val icon = ExtensionIcon.Emoji("📋")

    private var extensionContext: ExtensionContext? = null

    override fun onAttach(context: ExtensionContext) {
        extensionContext = context
    }

    override fun onDetach() {
        extensionContext = null
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    override fun PanelContent(host: ExtensionHost) {
        val scope = rememberCoroutineScope()
        var items by remember { mutableStateOf(emptyList<ClipboardItem>()) }
        // Long-press opens an action sheet rather than going straight to delete: pinning needs
        // an affordance too, and a clipboard row is too small to carry two separate ones.
        var actionsFor by remember { mutableStateOf<ClipboardItem?>(null) }

        // Shown for a moment when an image can't go into this field (most plain text boxes).
        var notice by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(notice) {
            if (notice != null) {
                kotlinx.coroutines.delay(NOTICE_MS)
                notice = null
            }
        }
        fun paste(item: ClipboardItem) {
            host.typingFeedback()
            when (item.contentType) {
                ClipboardContentType.TEXT -> host.insertText(item.content)
                ClipboardContentType.IMAGE -> {
                    val sent = item.imagePath?.let { extensionContext?.textEditor?.insertImage(it) } == true
                    if (!sent) notice = "This field doesn't take images"
                }
            }
        }

        suspend fun reload() {
            items = extensionContext?.clipboardRepository?.recent() ?: emptyList()
        }
        LaunchedEffect(Unit) {
            // Catch up on anything copied while the keyboard wasn't on screen (the common case
            // for images — they're rarely copied from a text field) before reading the list, so
            // it's guaranteed to already be in the DB rather than racing a detached capture.
            extensionContext?.clipboardRepository?.captureCurrentClipboard()
            reload()
        }

        // Same fix as EmojiPanelExtension: Text() with no explicit color defaults to black outside
        // a Material theming ancestor, invisible against the dark keyboard background.
        val theme = LocalOmakeyTheme.current
        val isGridMode = LocalKeyboardLayoutMode.current == LayoutMode.GRID
        // Against the panel's own fill (see EmojiPanelExtension), not assumed from the keys.
        val textColor = theme.labelOn(theme.stripSurface(isGridMode)).toComposeColor()
        val pressedTextColor = theme.labelOn(theme.keyBackgroundPressed).toComposeColor()
        val mutedTextColor = theme.fadedLabelOn(theme.stripSurface(isGridMode), 0.6f).toComposeColor()
        val gridBorderColor = theme.gridBorderColor.toComposeColor()
        val gridBorderWidth = theme.gridBorderWidth.toDp()

        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxWidth().padding(if (isGridMode) 0.dp else 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                // Looks like a search box, but is a button, as in the emoji panel: the letter keys
                // come back and type the search (KeyboardViewModel.openClipboardSearch). Only when
                // there's text to search; images have none.
                if (items.any { it.contentType == ClipboardContentType.TEXT }) {
                    val searchSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    val searchPressed by searchSource.collectIsPressedAsState()
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(CLIP_SEARCH_BOX_HEIGHT_DP.dp)
                            .let { m -> if (isGridMode) m else m.padding(horizontal = 8.dp, vertical = 4.dp) }
                            .searchBox(
                                gridMode = isGridMode,
                                fill = if (searchPressed) theme.keyBackgroundPressed.toComposeColor() else textColor.copy(alpha = 0.10f),
                                gridFill = if (searchPressed) theme.keyBackgroundPressed.toComposeColor() else theme.keyboardBackground.toComposeColor(),
                                borderColor = gridBorderColor,
                                borderWidth = gridBorderWidth,
                            )
                            .clickable(interactionSource = searchSource, indication = null) {
                                host.keyFeedback()
                                host.openClipboardSearch(items)
                            }
                            .semantics { role = androidx.compose.ui.semantics.Role.Button },
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            val hint = if (searchPressed) pressedTextColor else mutedTextColor
                            androidx.compose.material3.Icon(dev.omakey.core.icons.OmakeyIcons.Search, contentDescription = null, tint = hint, modifier = Modifier.size(16.dp))
                            Text(text = "Search clipboard", color = hint, fontSize = 14.sp, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
                if (items.isEmpty()) {
                    // Empty state: an icon tile, what this is for, and how to fill it.
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 24.dp, horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            Modifier.size(40.dp).background(textColor.copy(alpha = 0.08f), RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center,
                        ) { androidx.compose.material3.Icon(dev.omakey.core.icons.OmakeyIcons.Clipboard, null, tint = textColor, modifier = Modifier.size(20.dp)) }
                        Text("What you copy shows up here, to paste again.", color = mutedTextColor, fontSize = 14.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                } else if (isGridMode) {
                    // Real request: a proper multi-column grid in Grid mode, not the same
                    // single-column list Normal mode uses — every other screen of the keyboard is
                    // a bordered grid in this mode, and a clipboard list was the one place that
                    // still looked like a floating card list instead.
                    LazyVerticalGrid(columns = GridCells.Fixed(2), modifier = Modifier.fillMaxSize()) {
                        gridItems(items, key = { it.id }) { item ->
                            ClipboardGridCell(
                                item = item,
                                textColor = textColor,
                                pressedTextColor = pressedTextColor,
                                mutedTextColor = mutedTextColor,
                                gridBorderColor = gridBorderColor,
                                gridBorderWidth = gridBorderWidth,
                                keyBackground = theme.keyboardBackground.toComposeColor(),
                                keyBackgroundPressed = theme.keyBackgroundPressed.toComposeColor(),
                                onClick = { paste(item) },
                                onLongClick = { host.keyFeedback(); actionsFor = item },
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(items, key = { it.id }) { item ->
                            ClipboardListRow(
                                item = item,
                                textColor = textColor,
                                mutedTextColor = mutedTextColor,
                                onClick = { paste(item) },
                                onLongClick = { host.keyFeedback(); actionsFor = item },
                            )
                        }
                    }
                }
            }

            // A plain Material3 AlertDialog used to sit here — a real bug, fixed: AlertDialog
            // creates its own separate Android Dialog window, and the IME's own content is
            // already hosted in an unusual Dialog-backed window of its own (see
            // OmakeyInputMethodService.onCreateInputView's comment on why it has to manually wire
            // ViewTreeLifecycleOwner/etc onto the decorView) — a *second*, system-created Dialog
            // window on top of that never got that same manual wiring, and threw on
            // recomposition once `itemToDelete` went non-null (long-press), which isn't caught by
            // ExtensionPanelSlot's own error boundary (that one only covers instantiation/first
            // composition, not later recomposition — see its own doc) and crashed the whole IME
            // process, reported as "long-press closes the keyboard." Replaced with a plain
            // in-tree overlay instead of a system Dialog — same trick every other popup in this
            // app (AccentDragPopup, SymbolModeOverlay, KeyboardRoot's own banner) already uses.
            notice?.let { text ->
                // Floats over the list, so it needs a solid fill: a crafted theme's key colour is
                // see-through.
                val pill = if (theme.crafted != null) theme.floatSurface else theme.keyBackground
                Text(
                    text,
                    color = theme.labelOn(pill).toComposeColor(),
                    fontSize = 14.sp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 16.dp)
                        .background(pill.toComposeColor(), RoundedCornerShape(50))
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite },
                )
            }
            actionsFor?.let { item ->
                // An in-tree bottom sheet (no system Dialog: the IME window can't host a second
                // one — see the history of the AlertDialog that used to crash the keyboard here).
                val ink = theme.labelOn(theme.keyboardBackground).toComposeColor()
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.4f))
                        .combinedClickable(onClick = { actionsFor = null }, onLongClick = {}),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(theme.floatSurface.takeIf { theme.crafted != null }?.toComposeColor() ?: theme.keyboardBackground.toComposeColor(), RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                            .let { m -> if (isGridMode) m.border(gridBorderWidth, gridBorderColor, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)) else m }
                            .combinedClickable(onClick = {}, onLongClick = {})
                            .padding(vertical = 8.dp),
                    ) {
                        Box(Modifier.align(Alignment.CenterHorizontally).padding(bottom = 6.dp).size(36.dp, 4.dp).background(ink.copy(alpha = 0.2f), RoundedCornerShape(2.dp)))
                        @Composable
                        fun ActionRow(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
                            Row(
                                Modifier.fillMaxWidth().height(52.dp).combinedClickable(onClick = { host.keyFeedback(); onClick() }, onLongClick = null).padding(horizontal = 20.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                androidx.compose.material3.Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(22.dp))
                                Text(label, color = ink, fontSize = 16.sp)
                            }
                        }
                        ActionRow(if (item.pinned) "Unpin" else "Pin", dev.omakey.core.icons.OmakeyIcons.Pin) {
                            actionsFor = null
                            scope.launch {
                                extensionContext?.clipboardRepository?.pin(item.id, !item.pinned)
                                reload()
                            }
                        }
                        if (item.contentType == ClipboardContentType.TEXT) {
                            // A clip worth keeping becomes a snippet: the form opens with it filled in.
                            ActionRow("Save as snippet", dev.omakey.core.icons.OmakeyIcons.Snippet) {
                                actionsFor = null
                                extensionContext?.saveAsSnippet(item.content)
                            }
                        }
                        ActionRow("Remove", dev.omakey.core.icons.OmakeyIcons.Trash) {
                            actionsFor = null
                            scope.launch {
                                extensionContext?.clipboardRepository?.delete(item.id)
                                reload()
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ClipboardListRow(
    item: ClipboardItem,
    textColor: Color,
    mutedTextColor: Color,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    // A tonal card per clip (radius 14), so each reads as one thing to tap.
    val rowModifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .background(textColor.copy(alpha = 0.06f))
        .combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = "More options")
        .padding(horizontal = 14.dp, vertical = 12.dp)
    Row(rowModifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (item.pinned) PinMarker(textColor)
        val imagePath = item.imagePath
        if (item.contentType == ClipboardContentType.IMAGE && imagePath != null) {
            ClipboardImageOrPlaceholder(
                imagePath = imagePath,
                mutedTextColor = mutedTextColor,
                modifier = Modifier
                    .weight(1f)
                    .height(80.dp)
                    .background(textColor.copy(alpha = 0.08f), RoundedCornerShape(8.dp)),
            )
        } else {
            Text(text = item.content, color = textColor, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
    }
}

/** Pinned items already sort to the top, but "top of the list" is indistinguishable from "most
 * recently copied" — which is what the top of the list normally means. The marker is what makes
 * the state readable rather than merely present. */
@Composable
private fun PinMarker(textColor: Color) {
    androidx.compose.material3.Icon(dev.omakey.core.icons.OmakeyIcons.Pin, contentDescription = "Pinned", tint = textColor, modifier = Modifier.size(16.dp))
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ClipboardGridCell(
    item: ClipboardItem,
    textColor: Color,
    pressedTextColor: Color,
    mutedTextColor: Color,
    gridBorderColor: Color,
    gridBorderWidth: androidx.compose.ui.unit.Dp,
    keyBackground: Color,
    keyBackgroundPressed: Color,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    Box(
        Modifier
            .fillMaxWidth()
            .height(96.dp)
            .combinedClickable(interactionSource = interactionSource, indication = null, onClick = onClick, onLongClick = onLongClick)
            .background(if (isPressed) keyBackgroundPressed else keyBackground)
            .gridCellBorder(gridBorderColor, gridBorderWidth)
            .padding(8.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Held cells fill with the tap colour, so their text is picked against that instead.
        val cellText = if (isPressed) pressedTextColor else textColor
        val imagePath = item.imagePath
        if (item.contentType == ClipboardContentType.IMAGE && imagePath != null) {
            ClipboardImageOrPlaceholder(imagePath = imagePath, mutedTextColor = if (isPressed) pressedTextColor else mutedTextColor, modifier = Modifier.fillMaxSize())
        } else {
            Text(text = item.content, color = cellText, maxLines = 4)
        }
        if (item.pinned) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopEnd) { PinMarker(cellText) }
        }
    }
}

/** Always renders *something* for an image entry, even if the file can't be decoded (corrupt,
 * moved, or the copy step silently failed) — real bug, fixed: this used to render nothing at all
 * when `BitmapFactory.decodeFile` returned null, an empty, invisible list item indistinguishable
 * from the image just not being in the list — reported as "copied images don't show up." A
 * decode failure is now a visible, diagnosable placeholder instead of an invisible no-op. */
@Composable
private fun ClipboardImageOrPlaceholder(imagePath: String, mutedTextColor: Color, modifier: Modifier = Modifier) = BoxWithConstraints(modifier) {
    // Decoded no larger than the cell, off the main thread: a copied screenshot at full size is
    // ~10 MB per entry, in the keyboard's process, which the system kills first when memory is low.
    val targetW = if (constraints.hasBoundedWidth) constraints.maxWidth else 0
    val targetH = if (constraints.hasBoundedHeight) constraints.maxHeight else 0
    var load by remember(imagePath, targetW, targetH) { mutableStateOf<ClipImageLoad>(ClipImageLoad.Loading) }
    LaunchedEffect(imagePath, targetW, targetH) {
        val decoded = withContext(Dispatchers.IO) { decodeClipImage(imagePath, targetW, targetH) }
        load = decoded?.let { ClipImageLoad.Ready(it.asImageBitmap()) } ?: ClipImageLoad.Failed
    }
    when (val state = load) {
        ClipImageLoad.Loading -> Unit
        is ClipImageLoad.Ready -> Image(
            bitmap = state.bitmap,
            contentDescription = "Copied image",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
        ClipImageLoad.Failed -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            // Already faded by the caller, down to WCAG's 4.5:1 at most (OmakeyTheme.fadedLabelOn).
            Text(text = "Image unavailable", color = mutedTextColor)
        }
    }
}

private sealed interface ClipImageLoad {
    data object Loading : ClipImageLoad
    data class Ready(val bitmap: ImageBitmap) : ClipImageLoad
    data object Failed : ClipImageLoad
}

/** Halves the decode size while the image still covers [targetW]×[targetH] px (0 = no limit on
 * that side), so it stays sharp at the cell size. Null on any failure, OOM included. */
internal fun decodeClipImage(path: String, targetW: Int, targetH: Int): android.graphics.Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
    BitmapFactory.decodeFile(path, BitmapFactory.Options().apply {
        inSampleSize = clipSampleSize(bounds.outWidth, bounds.outHeight, targetW, targetH)
    })
}.getOrNull()

internal fun clipSampleSize(width: Int, height: Int, targetW: Int, targetH: Int): Int {
    if (targetW <= 0 && targetH <= 0) return 1
    var sample = 1
    while ((targetW <= 0 || width / (sample * 2) >= targetW) && (targetH <= 0 || height / (sample * 2) >= targetH)) sample *= 2
    return sample
}

/** How long the "doesn't take images" note stays up. */
private const val NOTICE_MS = 2_500L

/** The clipboard panel's search box, as tall as the emoji panel's. */
private const val CLIP_SEARCH_BOX_HEIGHT_DP = 40

