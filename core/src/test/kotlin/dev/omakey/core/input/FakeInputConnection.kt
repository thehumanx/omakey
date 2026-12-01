package dev.omakey.core.input

/**
 * A minimal in-memory text field behind the `InputConnection` interface, so [TextEditor] can be
 * exercised in a plain JVM test. The field itself is [BufferInputConnection] — the same class the
 * emoji search box types into — so the tests drive the shipped implementation, not a copy.
 */
class FakeInputConnection(initialText: String = "", selectionStart: Int = -1, selectionEnd: Int = -1) :
    BufferInputConnection(initialText, selectionStart, selectionEnd)
