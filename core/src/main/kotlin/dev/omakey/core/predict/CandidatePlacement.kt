package dev.omakey.core.predict

import dev.omakey.core.layout.NumberPads

/**
 * Where the candidates for the word in focus are drawn: in small text over the top of the first
 * letter row ("on the keys", Fleksy-style), or in the suggestion bar as before.
 *
 * On the keys, each candidate gets a third of the keyboard's width with nothing beside it, so a
 * phone with large text no longer cuts look-alikes ("Okay", "Okayy", "Okays") to the same "Oka…".
 * The candidates there are only a label: taps still type letters and swipes pick a candidate.
 * Places that need a candidate to be tappable keep the bar:
 * - accessible mode, because TalkBack can't reach a label drawn over keys;
 * - transliteration, whose strip is its own kind of list;
 * - number pads and emoji search, where there is no first letter row to sit on.
 */
object CandidatePlacement {
    /** At most this many candidates in the list cycled on the keys; three show at a time. */
    const val ON_KEYS_LIMIT = 6

    /** At most this many in the bar, where each takes a third of it. */
    const val IN_BAR_LIMIT = 3

    fun onKeys(
        settingOn: Boolean,
        accessibleMode: Boolean,
        wordInFocus: Boolean,
        translitComposing: Boolean,
        layoutId: String,
        emojiSearchOpen: Boolean,
    ): Boolean = settingOn && !accessibleMode && wordInFocus && !translitComposing &&
        layoutId !in NumberPads.IDS && !emojiSearchOpen

    /**
     * The two words a next-word guess follows when [candidate] is typed after [lastCommitted]:
     * (previousWord, beforePreviousWord). A split candidate ("this is") is two words already, so
     * its second word is what comes next after.
     */
    fun followingContext(candidate: String, lastCommitted: String?): Pair<String, String?> {
        val split = splitCorrection(candidate) ?: return candidate to lastCommitted
        return split.second to split.first
    }

    /**
     * Where a swipe down goes from [cycleIndex] (-1: no swipe yet): the next of [candidates] that
     * differs from [onScreen], the word as it stands in the text. Null when none does, and the
     * swipe changes nothing. A swipe down always changes the word: with "you" typed, the list
     * starts with "you" itself, and the first swipe used to land there, so "your" took two
     * (developer report, 2026-12-21).
     */
    fun nextDifferent(candidates: List<String>, cycleIndex: Int, onScreen: String?): Int? =
        (cycleIndex + 1 until candidates.size).firstOrNull { candidates[it] != onScreen }

    /**
     * Whether the middle of the line on the keys is left blank: no swipe yet ([cycleIndex] -1)
     * and the [active] candidate is just [onScreen], the word as typed, which space keeps. Showing
     * it again said nothing ("you" over "you"); blank, the next choice sits beside it for a swipe.
     */
    fun blankActive(cycleIndex: Int, active: String?, onScreen: String?): Boolean =
        cycleIndex < 0 && active != null && active == onScreen
}
