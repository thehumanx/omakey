package dev.omakey.app.keyboard

/**
 * Whether the app just emptied its text box: what sending from a chat's own Send button looks like,
 * since that press never reaches the keyboard. Then the next message starts on the letters, as it
 * does after the keyboard's own Send key.
 *
 * Apps empty the box in one of two ways, and both must count: a cursor update to 0 in an empty box
 * ([KeyboardViewModel.onSelectionChanged]), or restarting the box (`onStartInput` with
 * restarting set), which sends no cursor update at all. Not when this keyboard emptied it
 * ([sinceOwnDeletionMs] within [ownDeletionWindowMs]): backspacing a number away stays on the
 * numbers.
 */
internal fun appEmptiedField(
    selectionStart: Int,
    selectionEnd: Int,
    textBefore: String,
    textAfter: String,
    sinceOwnDeletionMs: Long,
    ownDeletionWindowMs: Long,
): Boolean =
    selectionStart == 0 && selectionEnd == 0 &&
        textBefore.isEmpty() && textAfter.isEmpty() &&
        sinceOwnDeletionMs >= ownDeletionWindowMs
