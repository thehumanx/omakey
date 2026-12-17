package dev.omakey.core.layout

/**
 * What lifting the finger does in the symbol peek: holding a letter shows the ?123 page over the
 * letters, and the key under the finger at lift acts.
 *
 * Every key on the page acts as a tap on it would, so the page's bottom row (spacebar, enter,
 * settings, the =\< page key, backspace) works too. Compact mode hides the letters' own bottom
 * row, which leaves the peek as the only place those keys are reachable (issue #30: the peek
 * typed "." but the spacebar, enter and settings next to it did nothing).
 *
 * The one exception is ABC: the letters are already what the keyboard shows, so lifting there is
 * the way to back out of the peek without typing anything.
 */
object SymbolPeek {

    sealed interface Lift {
        /** Type this text, as a symbol picked from a popup is typed. */
        data class Type(val text: String) : Lift
        /** Tap this special key. */
        data class Tap(val code: Int) : Lift
        /** Close the peek, typing nothing. */
        data object Cancel : Lift
    }

    fun liftOn(key: KeyDefinition?): Lift = when {
        key == null -> Lift.Cancel
        key.keyType == KeyType.CHARACTER -> Lift.Type(key.committedText)
        key.code == SpecialKeyCode.LETTERS -> Lift.Cancel
        else -> Lift.Tap(key.code)
    }
}
