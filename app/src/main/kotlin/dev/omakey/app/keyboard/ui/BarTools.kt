package dev.omakey.app.keyboard.ui

import dev.omakey.core.edit.TextStyling

/** A button on the bar's Tools page. */
internal enum class BarTool(val style: TextStyling.Style? = null) {
    UNDO, REDO, SELECT_ALL, COPY, CUT, PASTE, CLIPBOARD,
    BOLD(TextStyling.Style.BOLD), ITALIC(TextStyling.Style.ITALIC), STRIKETHROUGH(TextStyling.Style.STRIKETHROUGH),
}

/**
 * The Tools page's buttons in order, in the groups the dividers separate.
 *
 * While text is selected ([styling]) bold, italic and strikethrough stand in for Undo, Redo and
 * Select all. Three for three, with as many dividers before them, so Copy, Cut, Paste and Clipboard
 * stay exactly where they were: someone typing fast aims at Copy before the bar has changed, and
 * when it moved one place they hit strikethrough instead (user report).
 */
internal fun barTools(styling: Boolean): List<List<BarTool>> = listOf(
    if (styling) listOf(BarTool.BOLD, BarTool.ITALIC, BarTool.STRIKETHROUGH) else listOf(BarTool.UNDO, BarTool.REDO),
    listOfNotNull(BarTool.SELECT_ALL.takeUnless { styling }, BarTool.COPY, BarTool.CUT, BarTool.PASTE),
    listOf(BarTool.CLIPBOARD),
)
