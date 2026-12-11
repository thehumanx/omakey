package dev.omakey.core.input

import android.view.KeyEvent

/**
 * Whether an arrow key sent to move the cursor (the spacebar trackpad) will be used by the text
 * field. A key the field doesn't use falls through to the app: focus jumps to the next view, the
 * page scrolls, and with Shift held the page's own text gets selected. That happens at the start or
 * end of the text, and for up/down in a single-line field or on its first or last line.
 *
 * So an arrow goes out only when there is text for the moving end of the cursor to move into.
 * [before] and [after] are the text before and after that moving end. Up/down count only real
 * line breaks: a soft-wrapped line can't be seen through an `InputConnection`, so a long wrapped
 * paragraph without breaks doesn't move by line (moving by character still works).
 */
object CaretStep {
    fun allowed(keyCode: Int, before: CharSequence, after: CharSequence): Boolean = when (keyCode) {
        KeyEvent.KEYCODE_DPAD_LEFT -> before.isNotEmpty()
        KeyEvent.KEYCODE_DPAD_RIGHT -> after.isNotEmpty()
        KeyEvent.KEYCODE_DPAD_UP -> before.contains('\n')
        KeyEvent.KEYCODE_DPAD_DOWN -> after.contains('\n')
        else -> false
    }

    /**
     * The text before and after the selection's moving end. [headAfterAnchor]: the selection was
     * grown forward from where it started, so the moving end is its end, not its start.
     */
    fun around(before: String, selected: String, after: String, headAfterAnchor: Boolean): Pair<String, String> =
        if (headAfterAnchor) (before + selected) to after else before to (selected + after)
}
