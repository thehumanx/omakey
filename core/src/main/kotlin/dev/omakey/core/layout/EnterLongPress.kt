package dev.omakey.core.layout

/**
 * Holding Enter opens the emoji panel (issue #29), so emoji stay one gesture away when the
 * emoji key is hidden or swapped for another key.
 *
 * A held Enter is still just Enter when the user turned "Hold Enter for emoji" off, and where
 * emoji make no sense:
 * - in the emoji search box, where Enter is "Done" and the panel is already what it returns to;
 * - on a number pad (numbers, phone, date and time fields);
 * - when there is no emoji panel to open.
 */
object EnterLongPress {
    fun opensEmoji(enabled: Boolean, emojiSearchOpen: Boolean, layoutId: String, emojiAvailable: Boolean): Boolean =
        enabled && emojiAvailable && !emojiSearchOpen && layoutId !in NumberPads.IDS
}
