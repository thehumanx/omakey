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
import dev.omakey.app.keyboard.EmojiSearchUi
import dev.omakey.app.keyboard.KeyboardFeedback
import dev.omakey.app.keyboard.KeyboardViewModel
import dev.omakey.core.icons.OmakeyIcons
import dev.omakey.core.theme.OmakeyTheme
import dev.omakey.core.theme.toComposeColor

/**
 * Takes the top strip's place while emoji search is open, over the ordinary letter keys:
 * a close button (out of emoji altogether, back to the letter keys — a cross rather than a back
 * arrow, so it doesn't read as "back to the panel"), the query as typed, then the matching emoji.
 *
 * The query is drawn here, not typed into a real text field: the keys below type into
 * KeyboardViewModel's in-keyboard search box, and this only shows its text. Same 44dp as the
 * strip it replaces, so the keyboard doesn't change height on the way in.
 */
@Composable
internal fun EmojiSearchBar(
    viewModel: KeyboardViewModel,
    search: EmojiSearchUi,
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

    Row(
        Modifier
            .fillMaxWidth()
            .height(SUGGESTION_STRIP_HEIGHT_DP.dp)
            .background(if (isGridMode) theme.keyboardBackground.toComposeColor() else theme.suggestionBarBackground.toComposeColor()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val backSource = remember { MutableInteractionSource() }
        val backPressed by backSource.collectIsPressedAsState()
        Box(
            Modifier
                .fillMaxHeight()
                .width(44.dp)
                .clickable(interactionSource = backSource, indication = null) {
                    feedback.play(dev.omakey.core.feedback.FeedbackEvent.PANEL_CLOSE)
                    viewModel.closeEmojiSearch(backToPanel = false)
                }
                .let { m ->
                    // Grid mode: a bordered cell of its own, like the keys under it.
                    if (isGridMode) {
                        m.background(if (backPressed) pressedFill else theme.keyboardBackground.toComposeColor())
                            .gridCellBorder(theme.gridBorderColor.toComposeColor(), theme.gridBorderWidth.toDp(), includeBottom = false)
                    } else {
                        m.padding(vertical = 4.dp, horizontal = 2.dp)
                            .background(if (backPressed) pressedFill else Color.Transparent, RoundedCornerShape(8.dp))
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                OmakeyIcons.Close,
                contentDescription = "Close emoji search",
                tint = if (backPressed) pressedText else textColor,
                modifier = Modifier.size(20.dp),
            )
        }

        // The query, in a pill that reads as a search box. A thin bar stands in for the cursor, so
        // it's clear the keys below are typing here: after the query, or — while nothing is typed —
        // before the "Search emoji" placeholder, as a real empty field draws it.
        Row(
            Modifier
                .widthIn(min = 96.dp, max = 160.dp)
                .let { m -> if (isGridMode) m.fillMaxHeight() else m.padding(vertical = 6.dp) }
                .searchBox(
                    gridMode = isGridMode,
                    fill = textColor.copy(alpha = 0.10f),
                    gridFill = theme.keyboardBackground.toComposeColor(),
                    borderColor = theme.gridBorderColor.toComposeColor(),
                    borderWidth = theme.gridBorderWidth.toDp(),
                    includeBottom = false,
                )
                .padding(horizontal = 10.dp)
                .fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(OmakeyIcons.Search, contentDescription = null, tint = faded, modifier = Modifier.size(16.dp))
            val cursor = @Composable { Box(Modifier.width(1.5.dp).height(16.dp).background(textColor)) }
            if (search.query.isEmpty()) {
                Box(Modifier.padding(start = 6.dp)) { cursor() }
                Text(
                    text = "Search emoji",
                    color = faded,
                    fontSize = 14.sp,
                    fontFamily = fontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier.padding(start = 1.dp).weight(1f, fill = false),
                )
            } else {
                Text(
                    // Only the tail of a long query: its end is what's being typed, and a single
                    // line clips from the right.
                    text = search.query.takeLast(MAX_QUERY_CHARS_SHOWN),
                    color = textColor,
                    fontSize = 14.sp,
                    fontFamily = fontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier.padding(start = 6.dp).weight(1f, fill = false),
                )
                Box(Modifier.padding(start = 1.dp)) { cursor() }
            }
        }

        val listState = rememberLazyListState()
        // A new query's best match belongs at the start, not wherever the last list was scrolled.
        LaunchedEffect(search.results) { listState.scrollToItem(0) }
        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
            if (search.results.isEmpty()) {
                if (search.query.isNotBlank()) {
                    Text(
                        text = "No emoji found",
                        color = faded,
                        fontSize = 13.sp,
                        fontFamily = fontFamily,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
            } else {
                LazyRow(Modifier.fillMaxWidth().fillMaxHeight(), state = listState) {
                    items(search.results) { emoji ->
                        val source = remember { MutableInteractionSource() }
                        val pressed by source.collectIsPressedAsState()
                        Box(
                            Modifier
                                .fillMaxHeight()
                                .width(44.dp)
                                .clickable(interactionSource = source, indication = null) {
                                    feedback.play(dev.omakey.core.feedback.FeedbackEvent.LETTER)
                                    viewModel.onEmojiSearchResult(emoji)
                                }
                                .padding(vertical = 4.dp, horizontal = 2.dp)
                                .background(if (pressed) pressedFill else Color.Transparent, RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(text = emoji, fontSize = 24.sp, color = textColor, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

private const val MAX_QUERY_CHARS_SHOWN = 16
