package dev.omakey.core.layout

/**
 * The stored choice that leaves out the key left of the spacebar ([LayoutSettings.emojiSlotKey]) or
 * right of it ([LayoutSettings.spacebarSideKey]), for people who keep hitting it by accident (user
 * request). A word, never a single character, so it can't collide with a typed choice; an older
 * build reads it as no choice and shows the default key.
 */
const val HIDDEN_KEY = "hidden"

/** This row without the key at [index]; the spacebar takes its width, so no other key moves. */
internal fun KeyRow.withKeyGivenToSpace(index: Int): KeyRow {
    val gone = keys[index]
    return KeyRow(
        keys.mapIndexedNotNull { i, key ->
            when {
                i == index -> null
                key.code == SpecialKeyCode.SPACE -> key.copy(widthWeight = key.widthWeight + gone.widthWeight)
                else -> key
            }
        },
    )
}
