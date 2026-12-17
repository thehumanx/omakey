package dev.omakey.app.keyboard.ui

import dev.omakey.core.theme.searchBox
import dev.omakey.core.theme.gridCellBorder
import dev.omakey.core.theme.toDp

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.omakey.app.keyboard.KeyboardFeedback
import dev.omakey.app.keyboard.KeyboardViewModel
import dev.omakey.core.icons.OmakeyIcons
import dev.omakey.core.theme.OmakeyTheme
import dev.omakey.core.theme.toComposeColor
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import dev.omakey.app.keyboard.ClipboardSearchUi

/**
 * Takes the top strip's place while clipboard search is open, over the ordinary letter keys
 * (developer's pick "B", docs/internal/mocks/clipboard-search-mock.html):
 * - the search bar: close (back to the keys), then the query as typed, the full width;
 * - under it, the matching clips as chips, pinned first, swiped sideways for more. A tap pastes
 *   the clip and closes the search.
 *
 * Two rows rather than one like emoji search: a clip is text, and sharing a row with a query
 * that grows as it is typed left each clip a few letters. The keyboard is one bar taller while
 * searching.
 */
@Composable
internal fun ClipboardSearchBar(
    viewModel: KeyboardViewModel,
    search: ClipboardSearchUi,
    theme: OmakeyTheme,
    fontFamily: androidx.compose.ui.text.font.FontFamily?,
    feedback: KeyboardFeedback,
) {
    val isGridMode = dev.omakey.core.theme.LocalKeyboardLayoutMode.current == dev.omakey.core.theme.LayoutMode.GRID
    val surface = theme.stripSurface(isGridMode)
    val textColor = theme.labelOn(surface).toComposeColor()
    val faded = theme.fadedLabelOn(surface, 0.6f, dev.omakey.core.theme.ThemeDerivation.MIN_UI_CONTRAST).toComposeColor()
    val pressedFill = theme.keyBackgroundPressed.toComposeColor()
    val pressedText = theme.labelOn(theme.keyBackgroundPressed).toComposeColor()
    val background = if (isGridMode) theme.keyboardBackground.toComposeColor() else theme.suggestionBarBackground.toComposeColor()
    val corner = if (isGridMode) 0.dp else 10.dp

    Column(Modifier.fillMaxWidth().background(background)) {
        Row(
            Modifier.fillMaxWidth().height(SUGGESTION_STRIP_HEIGHT_DP.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val closeSource = remember { MutableInteractionSource() }
            val closePressed by closeSource.collectIsPressedAsState()
            Box(
                Modifier
                    .fillMaxHeight()
                    .width(44.dp)
                    .clickable(interactionSource = closeSource, indication = null) {
                        feedback.play(dev.omakey.core.feedback.FeedbackEvent.PANEL_CLOSE)
                        viewModel.closeEmojiSearch(backToPanel = false)
                    }
                    .let { m ->
                        // Grid mode: a bordered cell of its own, like the keys under it.
                        if (isGridMode) {
                            m.background(if (closePressed) pressedFill else theme.keyboardBackground.toComposeColor())
                                .gridCellBorder(theme.gridBorderColor.toComposeColor(), theme.gridBorderWidth.toDp(), includeBottom = true)
                        } else {
                            m.padding(vertical = 4.dp, horizontal = 2.dp)
                                .background(if (closePressed) pressedFill else Color.Transparent, RoundedCornerShape(8.dp))
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    OmakeyIcons.Close,
                    contentDescription = "Close clipboard search",
                    tint = if (closePressed) pressedText else textColor,
                    modifier = Modifier.size(20.dp),
                )
            }
            // The query in a pill as wide as the bar, with a thin bar for the cursor, as emoji
            // search draws it.
            Row(
                Modifier
                    .weight(1f)
                    .let { m -> if (isGridMode) m.fillMaxHeight() else m.padding(top = 6.dp, bottom = 6.dp, end = 8.dp) }
                    .searchBox(
                        gridMode = isGridMode,
                        fill = textColor.copy(alpha = 0.10f),
                        gridFill = theme.keyboardBackground.toComposeColor(),
                        borderColor = theme.gridBorderColor.toComposeColor(),
                        borderWidth = theme.gridBorderWidth.toDp(),
                    )
                    .padding(horizontal = 10.dp)
                    .fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(OmakeyIcons.Search, contentDescription = null, tint = faded, modifier = Modifier.size(16.dp))
                val cursor = @Composable { Box(Modifier.width(1.5.dp).height(16.dp).background(textColor)) }
                if (search.query.isEmpty()) {
                    Box(Modifier.padding(start = 6.dp)) { cursor() }
                    Text("Search clipboard", color = faded, fontSize = 14.sp, fontFamily = fontFamily, maxLines = 1, overflow = TextOverflow.Clip, modifier = Modifier.padding(start = 1.dp))
                } else {
                    Text(
                        // A long query keeps its end, which is what is being typed.
                        text = search.query.takeLast(MAX_CLIP_QUERY_CHARS_SHOWN),
                        color = textColor, fontSize = 14.sp, fontFamily = fontFamily, maxLines = 1, overflow = TextOverflow.Clip,
                        modifier = Modifier.padding(start = 6.dp).weight(1f, fill = false),
                    )
                    Box(Modifier.padding(start = 1.dp)) { cursor() }
                }
            }
        }

        val listState = rememberLazyListState()
        LaunchedEffect(search.results) { listState.scrollToItem(0) }
        Box(Modifier.fillMaxWidth().height(SUGGESTION_STRIP_HEIGHT_DP.dp), contentAlignment = Alignment.CenterStart) {
            if (search.results.isEmpty()) {
                Text(
                    text = if (search.query.isBlank()) "Nothing copied yet" else "Nothing you copied matches",
                    color = faded, fontSize = 13.sp, fontFamily = fontFamily, maxLines = 1,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            } else {
                LazyRow(
                    Modifier.fillMaxWidth().fillMaxHeight(),
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items(search.results, key = { it.id }) { clip ->
                        val source = remember { MutableInteractionSource() }
                        val pressed by source.collectIsPressedAsState()
                        val chipFill = if (pressed) pressedFill else textColor.copy(alpha = 0.08f)
                        val ink = if (pressed) pressedText else textColor
                        Row(
                            Modifier
                                .widthIn(max = CLIP_CHIP_MAX_WIDTH_DP.dp)
                                .padding(vertical = 5.dp)
                                .fillMaxHeight()
                                .background(chipFill, RoundedCornerShape(corner))
                                .clickable(interactionSource = source, indication = null, onClickLabel = "Paste") {
                                    feedback.play(dev.omakey.core.feedback.FeedbackEvent.LETTER)
                                    viewModel.onClipboardSearchResult(clip.text)
                                }
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (clip.pinned) {
                                Icon(OmakeyIcons.Pin, contentDescription = "Pinned", tint = faded, modifier = Modifier.padding(end = 4.dp).size(12.dp))
                            }
                            Text(
                                text = highlighted(dev.omakey.core.clipboard.ClipSearch.preview(clip.text, search.query), search.query, ink),
                                color = ink, fontSize = 14.sp, fontFamily = fontFamily,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** [text] with the first match of [query] in bold. */
private fun highlighted(text: String, query: String, ink: Color) = buildAnnotatedString {
    val needle = query.trim()
    val at = if (needle.isEmpty()) -1 else text.indexOf(needle, ignoreCase = true)
    if (at < 0) {
        append(text)
        return@buildAnnotatedString
    }
    append(text.substring(0, at))
    withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = ink, background = ink.copy(alpha = 0.14f))) {
        append(text.substring(at, at + needle.length))
    }
    append(text.substring(at + needle.length))
}

private const val MAX_CLIP_QUERY_CHARS_SHOWN = 32
private const val CLIP_CHIP_MAX_WIDTH_DP = 220
