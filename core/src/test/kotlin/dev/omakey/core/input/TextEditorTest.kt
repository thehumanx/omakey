package dev.omakey.core.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TextEditor]'s edit primitives against an in-memory field ([FakeInputConnection]).
 *
 * Focused on [TextEditor.replaceBackward], which undo/redo is now built on, and on the selection
 * semantics paste depends on — the two places where getting the model wrong silently corrupts the
 * user's text rather than failing loudly.
 */
class TextEditorTest {

    private fun editorOver(connection: FakeInputConnection) = TextEditor(connectionProvider = { connection })

    @Test
    fun `replaceBackward swaps the characters before the cursor`() {
        val connection = FakeInputConnection("hello world")
        editorOver(connection).replaceBackward(5, "there")

        assertEquals("hello there", connection.content)
        assertEquals("hello there".length, connection.cursor)
    }

    @Test
    fun `replaceBackward with no replacement is a plain deletion`() {
        val connection = FakeInputConnection("hello world")
        editorOver(connection).replaceBackward(6, "")

        assertEquals("hello", connection.content)
    }

    @Test
    fun `replaceBackward with nothing to delete is a plain insertion`() {
        val connection = FakeInputConnection("hello")
        editorOver(connection).replaceBackward(0, " world")

        assertEquals("hello world", connection.content)
    }

    @Test
    fun `replaceBackward is a single batched edit`() {
        // The point of the primitive. Undo used to loop deleteCharacterBackward() once per
        // character, so undoing a pasted paragraph was hundreds of InputConnection round-trips and
        // visibly unwound character by character in some host apps.
        val connection = FakeInputConnection("a pasted paragraph of some length")
        editorOver(connection).replaceBackward(connection.content.length, "")

        assertTrue("should be wrapped in a batch", connection.maxBatchDepth >= 1)
        assertEquals("should be one delete call, not one per character", 1, connection.editCallCount)
        assertEquals(0, connection.batchDepth)
    }

    @Test
    fun `replaceBackward does nothing when there is nothing to do`() {
        val connection = FakeInputConnection("hello")
        editorOver(connection).replaceBackward(0, "")

        assertEquals("hello", connection.content)
        assertEquals(0, connection.editCallCount)
    }

    // --- the undo/redo round trip ----------------------------------------------------------------

    @Test
    fun `an undo and redo of a multi-word paste restores the text exactly`() {
        // End-to-end over the two pieces together: UndoHistory decides what to reverse,
        // replaceBackward performs it. This is the reported bug's exact scenario.
        val connection = FakeInputConnection("note: ")
        val editor = editorOver(connection)
        val history = UndoHistory()

        val pasted = "the quick brown fox"
        editor.insertText(pasted)
        history.record(TextEdit(inserted = pasted))
        assertEquals("note: the quick brown fox", connection.content)

        val undone = history.undo()!!
        editor.replaceBackward(undone.inserted.length, undone.removed)
        assertEquals("one tap removes the whole paste", "note: ", connection.content)

        val redone = history.redo()!!
        editor.replaceBackward(redone.removed.length, redone.inserted)
        assertEquals("note: the quick brown fox", connection.content)
    }

    @Test
    fun `an undo of a paste over a selection restores what it displaced`() {
        val connection = FakeInputConnection("keep REPLACED tail", selectionStart = 5, selectionEnd = 13)
        val editor = editorOver(connection)
        val history = UndoHistory()

        val replaced = editor.selectedText().orEmpty()
        assertEquals("REPLACED", replaced)

        editor.insertText("new")
        history.record(TextEdit(removed = replaced, inserted = "new"))
        assertEquals("keep new tail", connection.content)

        val undone = history.undo()!!
        editor.replaceBackward(undone.inserted.length, undone.removed)
        assertEquals("keep REPLACED tail", connection.content)
    }

    @Test
    fun `a backspace run undoes in one step with the characters in the right order`() {
        val connection = FakeInputConnection("hello world")
        val editor = editorOver(connection)
        val history = UndoHistory()

        repeat(5) {
            val deleted = editor.textBeforeCursor(1).last()
            editor.deleteCharacterBackward()
            history.recordBackspace(deleted)
        }
        assertEquals("hello ", connection.content)

        val undone = history.undo()!!
        editor.replaceBackward(undone.inserted.length, undone.removed)
        assertEquals("hello world", connection.content)
    }

    // --- selection -------------------------------------------------------------------------------

    @Test
    fun `insertText replaces an active selection`() {
        // What makes a paste over selected text one replacement rather than an insertion.
        val connection = FakeInputConnection("keep THIS tail", selectionStart = 5, selectionEnd = 9)
        editorOver(connection).insertText("that")

        assertEquals("keep that tail", connection.content)
    }

    @Test
    fun `hasSelection and selectedText agree with the field`() {
        val selected = FakeInputConnection("abc def", selectionStart = 0, selectionEnd = 3)
        assertTrue(editorOver(selected).hasSelection())
        assertEquals("abc", editorOver(selected).selectedText())

        val plain = FakeInputConnection("abc def")
        assertEquals(false, editorOver(plain).hasSelection())
    }

    @Test
    fun `swipe delete takes the last word and keeps the space before it`() {
        val connection = FakeInputConnection("hello my name is")
        editorOver(connection).deleteWordBackward()
        assertEquals("hello my name ", connection.content)
    }

    @Test
    fun `swipe delete takes a trailing space together with the word`() {
        val connection = FakeInputConnection("hello my name is ")
        val editor = editorOver(connection)
        assertEquals("is ", editor.wordBackwardDeletionPreview())
        editor.deleteWordBackward()
        assertEquals("hello my name ", connection.content)
    }

    @Test
    fun `swipe delete mid-word takes the whole word`() {
        val connection = FakeInputConnection("my name is", selectionStart = 5, selectionEnd = 5)
        editorOver(connection).deleteWordBackward()
        assertEquals("my  is", connection.content)
    }

    // Emoji ending in a variation selector (❤️ ✌️ ☺️), a keycap or a skin tone: U+FE0F is a
    // non-spacing mark, which counts as a letter for Devanagari's sake, so the word scan used to
    // stop after it and remove only the invisible selector, leaving the emoji on screen.
    @Test
    fun `swipe delete takes an emoji with a variation selector whole`() {
        for (emoji in listOf("❤️", "✌️", "☺️", "1️⃣", "👍🏽", "👩🏽‍💻", "🏳️‍🌈", "🇳🇵")) {
            val connection = FakeInputConnection("hello $emoji")
            editorOver(connection).deleteWordBackward()
            assertEquals("for $emoji", "hello ", connection.content)
        }
    }

    @Test
    fun `swipe delete takes an emoji glued to a word on its own`() {
        val connection = FakeInputConnection("love❤️")
        val editor = editorOver(connection)
        editor.deleteWordBackward()
        assertEquals("love", connection.content)
        editor.deleteWordBackward()
        assertEquals("", connection.content)
    }

    @Test
    fun `swipe delete takes a run of emoji with a space`() {
        val connection = FakeInputConnection("ok ❤️❤️😂 ")
        editorOver(connection).deleteWordBackward()
        assertEquals("ok ", connection.content)
    }

    @Test
    fun `swipe delete mid-emoji-run takes the whole run`() {
        val text = "ok ❤️😂 yes"
        val connection = FakeInputConnection(text, selectionStart = 5, selectionEnd = 5)
        editorOver(connection).deleteWordBackward()
        assertEquals("ok  yes", connection.content)
    }

    @Test
    fun `replaceLastWord swaps a finished word and keeps its separator`() {
        val connection = FakeInputConnection("light the fire ")
        assertEquals(" ", editorOver(connection).replaceLastWord("fire", "🔥"))
        assertEquals("light the 🔥 ", connection.content)
    }

    @Test
    fun `replaceLastWord swaps a word the cursor touches`() {
        val connection = FakeInputConnection("so fire")
        assertEquals("", editorOver(connection).replaceLastWord("fire", "🔥"))
        assertEquals("so 🔥", connection.content)
    }

    @Test
    fun `replaceLastWord keeps punctuation after the word`() {
        val connection = FakeInputConnection("fire! ")
        editorOver(connection).replaceLastWord("fire", "🔥")
        assertEquals("🔥! ", connection.content)
    }

    @Test
    fun `replaceLastWord matches whole words only`() {
        val connection = FakeInputConnection("campfire ")
        assertEquals(null, editorOver(connection).replaceLastWord("fire", "🔥"))
        assertEquals("campfire ", connection.content)
    }

    @Test
    fun `replaceLastWord does nothing when the word is not last`() {
        val connection = FakeInputConnection("fire and ")
        assertEquals(null, editorOver(connection).replaceLastWord("fire", "🔥"))
        assertEquals("fire and ", connection.content)
    }

    @Test
    fun `replaceBefore swaps the word in one batched edit`() {
        val connection = FakeInputConnection("search worfs")
        assertEquals(true, editorOver(connection).replaceBefore("worfs", "words"))
        assertEquals("search words", connection.content)
        assertEquals("delete + commit, nothing per character", 2, connection.editCallCount)
        assertEquals(1, connection.maxBatchDepth)
        assertEquals(0, connection.batchDepth)
    }

    @Test
    fun `replaceBefore leaves a field that is not what the keyboard expects`() {
        // The host app changed the text (here: it dropped part of an earlier edit), so the word the
        // keyboard thinks is there isn't. Deleting by count is what chewed into the wrong letters.
        val connection = FakeInputConnection("wword")
        assertEquals(false, editorOver(connection).replaceBefore("words ", "worfs "))
        assertEquals("wword", connection.content)
        assertEquals(0, connection.editCallCount)
    }

    @Test
    fun `replaceBefore with a matching separator retypes both`() {
        val connection = FakeInputConnection("I typed worfs ")
        assertEquals(true, editorOver(connection).replaceBefore("worfs ", "words "))
        assertEquals("I typed words ", connection.content)
    }

    @Test
    fun `replaceBefore with nothing expected is an insertion`() {
        val connection = FakeInputConnection("abc")
        assertEquals(true, editorOver(connection).replaceBefore("", "d"))
        assertEquals("abcd", connection.content)
    }

    // Backspace slide (Reddit, 2026-12-20): each step highlights what one more swipe left deletes.
    @Test
    fun `word steps back cover what that many swipes left would delete`() {
        val editor = editorOver(FakeInputConnection("hello my name is "))
        assertEquals(listOf(3, 8, 11, 17), editor.wordStepsBackward(10).toList())
        assertEquals(listOf(3, 8), editor.wordStepsBackward(2).toList())
    }

    @Test
    fun `punctuation and emoji glued to a word are steps of their own`() {
        val editor = editorOver(FakeInputConnection("so what?"))
        assertEquals(listOf(1, 5, 8), editor.wordStepsBackward(5).toList())
    }

    @Test
    fun `the word before the one in focus is read from the text`() {
        fun preceding(text: String) = editorOver(FakeInputConnection(text)).wordPrecedingWordInFocus()
        assertEquals("have", preceding("would have yo"))
        assertEquals("have", preceding("would have yo "))
        assertEquals(null, preceding("yo "))
        assertEquals(null, preceding("I have. Yo "))
        assertEquals(null, preceding("have\nyo "))
        assertEquals(null, preceding(""))
    }

    @Test
    fun `letter steps back take one letter, space or whole emoji each`() {
        val editor = editorOver(FakeInputConnection("a b👍🏽c"))
        assertEquals(listOf(1, 5, 6, 7, 8), editor.letterStepsBackward(10).toList())
        assertEquals(listOf(1, 5), editor.letterStepsBackward(2).toList())
    }

    @Test
    fun `letter steps never cut a long row of emoji in half`() {
        val editor = editorOver(FakeInputConnection("👨‍👩‍👧".repeat(40)))
        assertEquals((1..40).map { it * 8 }, editor.letterStepsBackward(100).toList())
    }

    @Test
    fun `no text before the cursor is no steps`() {
        assertEquals(emptyList<Int>(), editorOver(FakeInputConnection("")).wordStepsBackward(3).toList())
        assertEquals(emptyList<Int>(), editorOver(FakeInputConnection("")).letterStepsBackward(3).toList())
    }
}
