package dev.omakey.core.input

import android.view.KeyEvent
import android.view.inputmethod.InputConnection
import dev.omakey.core.locale.LanguageProfile

/**
 * The sole InputConnection access point. Both gesture actions and key taps must route through
 * this, never touch InputConnection directly, so the gesture engine stays framework-agnostic
 * and testable, and multi-step edits are consistently batched.
 *
 * **Composing text is used for transliteration only.** Ordinary typing commits every character
 * outright with `commitText`: the in-progress word gets no platform underline, but it stays out of a
 * large class of host-app compatibility bugs (composing regions surviving cursor moves, fighting host
 * spell-checkers and autofill), and omakey's own correction model already replaces committed words
 * in place.
 *
 * Transliteration (AGENTS.md §66 Phase 9) is the concrete reason that decision said to wait for:
 * what's on screen while typing "namaste" must be नमस्ते, not the Latin letters, and it must change
 * with every keystroke without those changes each becoming a committed edit. So [setComposing] shows
 * the current candidate, [commitComposing] settles it, and [cancelComposing] drops it — used by
 * `TransliterationSession` and nothing else.
 */
class TextEditor(
    private val connectionProvider: () -> InputConnection?,
    /** The active language's rules, read per call — the language can change while the keyboard is
     * open (AGENTS.md §66 Phase 5). Decides what [wordAtCursor], [wordBeforeCursor] and word
     * deletion treat as a word; see [LanguageProfile.isWordChar] for why that isn't `isLetter()`. */
    private val profile: () -> LanguageProfile = { LanguageProfile.English },
) {

    private val ic: InputConnection? get() = connectionProvider()

    private fun isWordChar(c: Char): Boolean = profile().isWordChar(c)

    /** Whether words joined by a hyphen are one word ("кто-то"), which the vocabulary knows. Set by
     * the keyboard; see [HyphenatedWords]. */
    var isHyphenatedWord: (String) -> Boolean = { false }

    /** Word deletion groups digits with letters ("abc123" is one swipe), as it always has. */
    private fun isWordOrDigit(c: Char): Boolean = isWordChar(c) || c.isDigit()

    /** [isWordOrDigit] for a code point. Outside the BMP nothing is a word character here, as
     * before: each half of a surrogate pair was never a letter. */
    private fun isWordOrDigit(cp: Int): Boolean = Character.isBmpCodePoint(cp) && isWordOrDigit(cp.toChar())

    /** Characters with no kind of their own, joined to whatever they follow: emoji variation
     * selectors, the zero-width joiner, the keycap mark, skin tones and flag tag characters. */
    private fun isAttached(cp: Int): Boolean =
        cp == 0xFE0E || cp == 0xFE0F || cp == 0x200D || cp == 0x20E3 ||
            cp in 0x1F3FB..0x1F3FF || cp in 0xE0020..0xE007F

    fun commitCharacter(char: Char) {
        ic?.commitText(char.toString(), 1)
    }

    /** Shows [text] as the provisional composing region, replacing any earlier one. */
    fun setComposing(text: String) {
        ic?.setComposingText(text, 1)
    }

    /** Replaces the composing region with [text] (plus anything after it, such as a separator) and
     * ends composing. `commitText` replaces the composing region by definition. */
    fun commitComposing(text: String) {
        ic?.commitText(text, 1)
    }

    /** Leaves whatever is composing on screen as committed text and ends composing — for when the
     * user moves the cursor away mid-word. */
    fun finishComposing() {
        ic?.finishComposingText()
    }

    /** Removes the composing region entirely. */
    fun cancelComposing() {
        val connection = ic ?: return
        connection.setComposingText("", 1)
        connection.finishComposingText()
    }

    fun insertSpace() {
        ic?.commitText(" ", 1)
    }

    fun insertNewline() {
        ic?.commitText("\n", 1)
    }

    /** Inserts [text] as a single batch, e.g. for undo/redo retyping a multi-character run —
     * one `commitText` call rather than looping [commitCharacter], so the host app sees one
     * edit instead of N. */
    fun insertText(text: String) {
        if (text.isEmpty()) return
        ic?.commitText(text, 1)
    }

    /**
     * Replaces the [charactersBefore] characters immediately before the cursor with [text], as one
     * batched edit.
     *
     * This is what undo/redo needs: both directions are "take back what is there now, put back what
     * was there before", and doing it in one batch means the host app sees a single edit. Undo used
     * to loop [deleteCharacterBackward] once per character, which for a pasted paragraph is
     * hundreds of separate `InputConnection` round-trips — slow, and visible as the text unwinding
     * character by character in some apps.
     */
    fun replaceBackward(charactersBefore: Int, text: String) {
        val connection = ic ?: return
        if (charactersBefore <= 0 && text.isEmpty()) return
        connection.beginBatchEdit()
        if (charactersBefore > 0) connection.deleteSurroundingText(charactersBefore, 0)
        if (text.isNotEmpty()) connection.commitText(text, 1)
        connection.endBatchEdit()
    }

    /**
     * Replaces [expected] — which must be exactly the text right before the cursor — with
     * [replacement], as one batched edit. Returns false, changing nothing, when the text there is
     * not [expected].
     *
     * Every correction, suggestion, revert and punctuation swap goes through this. They used to
     * delete one character per call and retype one character per call — "worfs" → "words" was ten
     * separate edits — and a host app that dropped one of them corrupted the word: the Google
     * search box turned "worfs" into "wwords", and accepting "words" from the strip after that into
     * "wwowords" (real report). One edit can't be half-applied, and checking first means a field
     * that changed underneath the keyboard is left alone instead of being chewed into.
     */
    fun replaceBefore(expected: String, replacement: String): Boolean {
        val connection = ic ?: return false
        if (expected.isNotEmpty()) {
            val actual = connection.getTextBeforeCursor(expected.length, 0)?.toString() ?: return false
            if (actual != expected) return false
        }
        if (expected.isEmpty() && replacement.isEmpty()) return true
        connection.beginBatchEdit()
        if (expected.isNotEmpty()) connection.deleteSurroundingText(expected.length, 0)
        if (replacement.isNotEmpty()) connection.commitText(replacement, 1)
        connection.endBatchEdit()
        return true
    }

    fun sendEditorAction(actionId: Int) {
        ic?.performEditorAction(actionId)
    }

    /** Exactly what [deleteWordBackward] would remove — the trailing-whitespace run, the
     * word/emoji/punctuation run before the cursor, and (if the cursor sits mid-word rather than
     * at its end) the rest of that same run after the cursor too — without actually deleting it.
     * Exposed so callers that need to record the deletion (undo/redo) capture the literal text,
     * not just the letters-only word from [wordAtCursor], which would silently drop whatever
     * whitespace came with it. */
    fun wordBackwardDeletionPreview(): String? {
        val (before, after) = wordBackwardDeletionParts() ?: return null
        return (before + after).takeIf { it.isNotEmpty() }
    }

    /** Deletes the whole word touching the cursor, including trailing whitespace, via a manual
     * boundary scan + deleteSurroundingText rather than KEYCODE_DEL spam, since "delete word"
     * isn't a single Android editor primitive and this behaves more reliably across third-party
     * InputConnection implementations. Shares its boundary scan with [wordBackwardDeletionPreview]
     * so callers recording the deletion for undo see exactly what this removes. */
    fun deleteWordBackward() {
        val connection = ic ?: return
        val (before, after) = wordBackwardDeletionParts() ?: return
        if (before.isEmpty() && after.isEmpty()) return

        connection.beginBatchEdit()
        connection.deleteSurroundingText(before.length, after.length)
        connection.endBatchEdit()
    }

    /**
     * Where each of the next [maxSteps] swipe-left word steps back from the cursor would start, as
     * a count of characters before the cursor: element `i` covers `i + 1` steps. The same unit as
     * [deleteWordBackward] (whitespace, then one run), so the backspace slide highlights exactly
     * what that many swipes would delete. Shorter than [maxSteps] when the text runs out.
     */
    fun wordStepsBackward(maxSteps: Int): IntArray {
        val textBefore = ic?.getTextBeforeCursor(MAX_CURSOR_CONTEXT_CHARS, 0)?.toString().orEmpty()
        val steps = ArrayList<Int>()
        var end = textBefore.length
        while (steps.size < maxSteps && end > 0) {
            end = runStartBefore(textBefore, end).first
            steps += textBefore.length - end
        }
        return steps.toIntArray()
    }

    /**
     * [wordStepsBackward] by the letter: each step is what one tap of backspace deletes (see
     * [BackspaceCluster]), so a whole emoji is one step.
     */
    fun letterStepsBackward(maxSteps: Int): IntArray {
        val textBefore = ic?.getTextBeforeCursor(MAX_LETTER_STEP_CHARS, 0)?.toString().orEmpty()
        val steps = ArrayList<Int>()
        var end = textBefore.length
        while (steps.size < maxSteps && end > 0) {
            end -= BackspaceCluster.length(textBefore.subSequence(maxOf(0, end - BACKSPACE_LOOKBEHIND), end))
            steps += textBefore.length - end
        }
        return steps.toIntArray()
    }

    /** One word step back from [end] in [textBefore]: whitespace, then one run of one kind. The
     * start of that step, and whether its run is a word (null when it was all whitespace). */
    private fun runStartBefore(textBefore: String, end: Int): Pair<Int, Boolean?> {
        var index = end
        while (index > 0 && textBefore[index - 1].isWhitespace()) index--
        var runIsWord: Boolean? = null
        while (index > 0) {
            val cp = Character.codePointBefore(textBefore, index)
            if (Character.isWhitespace(cp)) break
            if (!isAttached(cp)) {
                val isWord = isWordOrDigit(cp)
                if (runIsWord == null) runIsWord = isWord else if (isWord != runIsWord) break
            }
            index -= Character.charCount(cp)
        }
        return index to runIsWord
    }

    private fun wordBackwardDeletionParts(): Pair<String, String>? {
        val textBefore = ic?.getTextBeforeCursor(MAX_CURSOR_CONTEXT_CHARS, 0)?.toString() ?: return null
        if (textBefore.isEmpty()) return null

        val end = textBefore.length
        var index = end
        // Skip trailing whitespace.
        while (index > 0 && textBefore[index - 1].isWhitespace()) index--
        val trimmedTrailingWhitespace = index != end
        // Skip one contiguous run of a single character category (letters/digits, or everything
        // else non-whitespace) rather than every non-whitespace char regardless of kind. Without
        // this, a word glued directly to a trailing emoji or punctuation mark with no space in
        // between (e.g. "hahaha😂", "what?") deleted both together in a single swipe — this way an
        // emoji/punctuation run right up against the cursor is its own swipe, and the word itself
        // is a separate swipe after that, matching how those two "things" read as distinct even
        // though there's no whitespace separating them.
        //
        // Scanned by code point, with emoji joiners and modifiers ([isAttached]) belonging to the
        // run they sit in. Real bug, fixed: U+FE0F (the variation selector ending ❤️ ✌️ ☺️ and
        // every keycap) is a non-spacing mark, which counts as a letter so Devanagari vowel signs
        // stay in their word — so the scan saw "❤️" as a one-letter word, removed only the
        // invisible selector, and the heart stayed on screen. A ZWJ, a word character in
        // Devanagari, split 👩‍💻 the same way.
        val (runStart, scannedIsWord) = runStartBefore(textBefore, end)
        index = runStart
        var runIsWord = scannedIsWord
        val before = textBefore.substring(index, end)

        // Real bug, fixed: this scan only ever looked backward, so a swipe-left with the cursor
        // sitting in the *middle* of a word (moved there by a tap or arrow keys, not just typed
        // up to) only deleted the half behind the caret, leaving the other half sitting there.
        // If the cursor is touching this run with nothing (no whitespace) between them, the run
        // continues forward past the cursor too, and the whole word should go in one swipe —
        // matching [wordAtCursor]'s "touching the cursor on both sides" definition of a word.
        var after = ""
        if (!trimmedTrailingWhitespace && before.isNotEmpty()) {
            val textAfter = ic?.getTextAfterCursor(MAX_CURSOR_CONTEXT_CHARS, 0)?.toString() ?: ""
            var afterEnd = 0
            while (afterEnd < textAfter.length) {
                val cp = Character.codePointAt(textAfter, afterEnd)
                if (Character.isWhitespace(cp)) break
                if (!isAttached(cp)) {
                    val isWord = isWordOrDigit(cp)
                    // A run of only joiners before the cursor takes its kind from what follows.
                    if (runIsWord == null) runIsWord = isWord else if (isWord != runIsWord) break
                }
                afterEnd += Character.charCount(cp)
            }
            after = textAfter.substring(0, afterEnd)
        }

        return before to after
    }

    /** One backspace: one visible character before the cursor. That is a whole emoji however many
     * code points it is made of (see [BackspaceCluster]), never half a surrogate pair, which every
     * renderer shows as a "?" box. Returns what was removed, empty if there was nothing, so undo can
     * restore the same thing. */
    fun deleteCharacterBackward(): String {
        val connection = ic ?: return ""
        val before = connection.getTextBeforeCursor(BACKSPACE_LOOKBEHIND, 0)
        if (before.isNullOrEmpty()) {
            // The host gave no text (or there is none): still ask for one unit, as before.
            connection.deleteSurroundingText(1, 0)
            return ""
        }
        val count = BackspaceCluster.length(before)
        connection.deleteSurroundingText(count, 0)
        return before.subSequence(before.length - count, before.length).toString()
    }

    /** Whether the field described by [info] says it accepts content of [mimeType] (an app opts in
     * with `EditorInfo.contentMimeTypes`, e.g. any image type in a chat box). */
    fun acceptsContent(info: android.view.inputmethod.EditorInfo?, mimeType: String): Boolean {
        if (info == null) return false
        return androidx.core.view.inputmethod.EditorInfoCompat.getContentMimeTypes(info)
            .any { android.content.ClipDescription.compareMimeTypes(mimeType, it) }
    }

    /** Hands [uri] (content of [mimeType]) to the field through the content-commit API, granting
     * it read access for this one URI. False when the field doesn't accept that type or refuses
     * it; the field is left as it was then. */
    fun commitContent(uri: android.net.Uri, mimeType: String, label: String, info: android.view.inputmethod.EditorInfo?): Boolean {
        val connection = ic ?: return false
        if (info == null || !acceptsContent(info, mimeType)) return false
        val content = androidx.core.view.inputmethod.InputContentInfoCompat(
            uri,
            android.content.ClipDescription(label, arrayOf(mimeType)),
            null,
        )
        return androidx.core.view.inputmethod.InputConnectionCompat.commitContent(
            connection, info, content,
            androidx.core.view.inputmethod.InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION,
            null,
        )
    }

    /** Plain text immediately before the cursor, up to [maxChars] — the same
     * `getTextBeforeCursor` [wordAtCursor]/[deleteWordBackward] already use internally, exposed
     * publicly for callers (e.g. the inline calculator) that need to inspect a run of characters
     * `wordAtCursor`'s letters-only definition doesn't cover, like digits and operators. */
    fun textBeforeCursor(maxChars: Int): String = ic?.getTextBeforeCursor(maxChars, 0)?.toString() ?: ""

    /** Plain text immediately after the cursor, up to [maxChars]. Empty at the end of the field,
     * and also when the host can't say — callers treat both as "nothing follows". */
    fun textAfterCursor(maxChars: Int): String = ic?.getTextAfterCursor(maxChars, 0)?.toString() ?: ""

    /** True if there's currently a non-empty text selection (e.g. after "Select all", or a
     * host-app text-selection drag) — [getSelectedText] is a standard `InputConnection` method,
     * not a heuristic. Used to make delete-word/delete-character remove the *whole* selection
     * instead of just nibbling at whatever sits immediately before the cursor, which is what
     * `deleteSurroundingText`-based deletion does by default (it's relative to the cursor, not
     * selection-aware). */
    fun hasSelection(): Boolean = !ic?.getSelectedText(0).isNullOrEmpty()

    /** The currently selected text, if any — read before triggering a copy/cut so the caller
     * already knows what's about to land on the clipboard, without needing to read it back from
     * [android.content.ClipboardManager] afterwards (which is exactly the kind of clipboard read
     * that triggers Android 12+'s privacy toast). */
    fun selectedText(): String? = ic?.getSelectedText(0)?.toString()

    /** Replaces the active selection with nothing, i.e. deletes it — a plain empty `commitText`
     * replaces whatever's currently selected, same as typing over a selection replaces it. */
    fun deleteSelection() {
        ic?.commitText("", 1)
    }

    /** The contiguous run of letters touching the cursor on both sides, e.g. the cursor sitting
     * anywhere inside/at the edges of "thys" — whether it landed there by typing, a tap, or arrow-
     * key navigation — resolves to the whole word "thys", not just whichever half happens to be
     * adjacent. Null if the cursor isn't touching a word at all (sitting in whitespace, at the
     * very start/end of the field, etc). */
    fun wordAtCursor(): WordAtCursor? {
        val connection = ic ?: return null
        val before = connection.getTextBeforeCursor(MAX_CURSOR_CONTEXT_CHARS, 0)?.toString() ?: ""
        val after = connection.getTextAfterCursor(MAX_CURSOR_CONTEXT_CHARS, 0)?.toString() ?: ""
        val around = HyphenatedWords.around(before + after, before.length, ::isWordChar, isHyphenatedWord) ?: return null
        val beforePart = before.substring(around.first)
        val afterPart = after.substring(0, around.last + 1 - before.length)
        return WordAtCursor(word = beforePart + afterPart, charsBeforeCursor = beforePart.length, charsAfterCursor = afterPart.length)
    }

    /** The hyphenated word [word] is a part of, known or not; see [HyphenatedWords.wholeOf]. */
    fun hyphenatedWhole(word: String): String? {
        val connection = ic ?: return null
        val before = connection.getTextBeforeCursor(MAX_CURSOR_CONTEXT_CHARS, 0)?.toString() ?: return null
        val after = connection.getTextAfterCursor(MAX_CURSOR_CONTEXT_CHARS, 0)?.toString() ?: ""
        return HyphenatedWords.wholeOf(word, before, after, ::isWordChar) { head -> profile().splitClitic("$head'x") != null }
    }

    /** Replaces [word] (as previously returned by [wordAtCursor]) with [replacement], regardless
     * of where within the word the cursor was sitting — deletes both the before- and after-cursor
     * portions in one batched edit and leaves the cursor right after the replacement, matching how
     * tapping a correction for a word you've navigated into behaves on mainstream keyboards. */
    fun replaceWordAtCursor(word: WordAtCursor, replacement: String) {
        val connection = ic ?: return
        connection.beginBatchEdit()
        connection.deleteSurroundingText(word.charsBeforeCursor, word.charsAfterCursor)
        connection.commitText(replacement, 1)
        connection.endBatchEdit()
    }

    data class WordAtCursor(val word: String, val charsBeforeCursor: Int, val charsAfterCursor: Int)

    /** The nearest run of letters before the cursor, plus whatever non-letter separator (if any)
     * sits between it and the cursor — e.g. cursor at the end of "wont " (a trailing space with
     * nothing typed after it) resolves to word="wont", separator=" ". Unlike [wordAtCursor], this
     * doesn't require the word to be touching the cursor, which is exactly the case right after a
     * word/character delete leaves the cursor sitting just past a separator instead of a letter.
     * Null if there's no letter run within [MAX_CURSOR_CONTEXT_CHARS] before the cursor. */
    fun wordBeforeCursor(): WordBeforeCursor? {
        val connection = ic ?: return null
        val textBefore = connection.getTextBeforeCursor(MAX_CURSOR_CONTEXT_CHARS, 0)?.toString() ?: return null
        if (textBefore.isEmpty()) return null
        var end = textBefore.length
        var index = end
        while (index > 0 && !isWordChar(textBefore[index - 1])) index--
        val separator = textBefore.substring(index, end)
        end = index
        index = HyphenatedWords.startOf(textBefore, end, ::isWordChar, isHyphenatedWord)
        val word = textBefore.substring(index, end)
        if (word.isEmpty()) return null
        return WordBeforeCursor(word, separator)
    }

    data class WordBeforeCursor(val word: String, val separator: String)

    /** The word in front of the one the cursor is in or after ([wordAtCursor], or else
     * [wordBeforeCursor]): "have" for "have yo|", "have y|o" and "have yo |". Null when only
     * punctuation or a line break leads up to the word, so it starts afresh. */
    fun wordPrecedingWordInFocus(): String? {
        val before = ic?.getTextBeforeCursor(MAX_CURSOR_CONTEXT_CHARS, 0)?.toString().orEmpty()
        val upToWord = before.dropLastWhile { !isWordChar(it) }
        val focused = upToWord.take(HyphenatedWords.startOf(upToWord, upToWord.length, ::isWordChar, isHyphenatedWord))
        val previous = focused.trimEnd(' ')
        if (previous.length == focused.length) return null
        return previous.substring(HyphenatedWords.startOf(previous, previous.length, ::isWordChar, isHyphenatedWord)).ifEmpty { null }
    }

    /**
     * Replaces [word] with [replacement] when it is the last word before the cursor — touching it,
     * or followed only by a separator (spaces, punctuation), which stays where it is. Returns that
     * separator, or null (and changes nothing) when [word] isn't there.
     *
     * For an emoji suggestion: tapping 🔥 offered for "fire" turns "fire " into "🔥 ". The word is
     * matched whole, so "campfire " is left alone when the suggestion came from "fire".
     */
    fun replaceLastWord(word: String, replacement: String): String? {
        val connection = ic ?: return null
        if (word.isEmpty()) return null
        val textBefore = connection.getTextBeforeCursor(word.length + MAX_SEPARATOR_CHARS, 0)?.toString() ?: return null
        val separator = textBefore.takeLastWhile { !isWordOrDigit(it) && it != '\n' }.take(MAX_SEPARATOR_CHARS)
        val beforeSeparator = textBefore.dropLast(separator.length)
        if (!beforeSeparator.endsWith(word)) return null
        val wordStart = beforeSeparator.length - word.length
        if (wordStart > 0 && isWordOrDigit(beforeSeparator[wordStart - 1])) return null
        replaceBackward(word.length + separator.length, replacement + separator)
        return separator
    }

    /**
     * Moves the cursor one step with an arrow key, or with [select] extends the selection, but only
     * when the field will use the key ([CaretStep]): an unused arrow moves focus out of the field,
     * scrolls the page or selects the page's text. [headAfterAnchor] says which end of a selection
     * moves (see [CaretStep.around]). Returns whether the key was sent.
     */
    fun stepCaret(keyCode: Int, select: Boolean, headAfterAnchor: Boolean): Boolean {
        val connection = ic ?: return false
        val selected = connection.getSelectedText(0)?.toString().orEmpty()
        // Without Shift, left/right on a selection collapse it, which every field handles.
        if (!select && selected.isNotEmpty() &&
            (keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT)
        ) {
            sendKeyEvent(keyCode)
            return true
        }
        val before = connection.getTextBeforeCursor(MAX_CURSOR_CONTEXT_CHARS, 0)?.toString().orEmpty()
        val after = connection.getTextAfterCursor(MAX_CURSOR_CONTEXT_CHARS, 0)?.toString().orEmpty()
        val (headBefore, headAfter) = CaretStep.around(before, if (select) selected else "", after, headAfterAnchor)
        if (!CaretStep.allowed(keyCode, headBefore, headAfter)) return false
        if (select) sendShiftedKeyEvent(keyCode) else sendKeyEvent(keyCode)
        return true
    }

    fun sendKeyEvent(keyCode: Int) {
        val connection = ic ?: return
        connection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        connection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }

    /**
     * An arrow key with Shift held, which every text field treats as "extend the selection" — the
     * spacebar trackpad's select mode. Done with key events rather than `setSelection` for the same
     * reason the plain moves are: the field keeps its own anchor, and nothing here needs to know
     * absolute positions or the field's length.
     */
    fun sendShiftedKeyEvent(keyCode: Int) {
        val connection = ic ?: return
        val now = android.os.SystemClock.uptimeMillis()
        val meta = KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON
        connection.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SHIFT_LEFT, 0, meta))
        connection.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, meta))
        connection.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0, meta))
        connection.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_SHIFT_LEFT, 0, 0))
    }

    // Routed through the same performContextMenuAction ids the system text-selection toolbar
    // uses, rather than hand-rolling selection/clipboard logic — every InputConnection
    // implementation already has to support these for the OS long-press menu to work.
    /** Puts the cursor (or a selection, when [start] != [end]) at those absolute positions. */
    fun setSelection(start: Int, end: Int) {
        ic?.setSelection(start, end)
    }

    /**
     * Replaces the selection, which starts at absolute [selectionStart], with [text] and selects the
     * result, as one batched edit — so Shift can change the case of a selection again and again.
     */
    fun replaceSelectionKeepingIt(selectionStart: Int, text: String) {
        val connection = ic ?: return
        connection.beginBatchEdit()
        connection.commitText(text, 1)
        connection.setSelection(selectionStart, selectionStart + text.length)
        connection.endBatchEdit()
    }

    fun selectAll() {
        ic?.performContextMenuAction(android.R.id.selectAll)
    }

    fun copySelection() {
        ic?.performContextMenuAction(android.R.id.copy)
    }

    fun cutSelection() {
        ic?.performContextMenuAction(android.R.id.cut)
    }

    /**
     * Delegates the paste to the host app, which reads the clipboard itself.
     *
     * Used only when the clipboard's text isn't available to omakey (an image, an empty clip, a
     * `ClipboardManager` read that came back null). It is the more compatible path, but the
     * inserted text is unknowable from here, so a paste made this way cannot be recorded as an undo
     * step — see `KeyboardViewModel.onPaste`, which prefers [insertText] with the known clip text
     * precisely so that undo can treat the paste as one atomic edit.
     */
    fun pasteFromClipboard() {
        ic?.performContextMenuAction(android.R.id.paste)
    }

    companion object {
        private const val MAX_CURSOR_CONTEXT_CHARS = 128
        /** How much separator [replaceLastWord] looks past: a space, or ". " and a stray space. */
        private const val MAX_SEPARATOR_CHARS = 4
        /** Enough text before the cursor to see the longest emoji sequence in use. */
        private const val BACKSPACE_LOOKBEHIND = 64

        /** Read back for [letterStepsBackward]: room for a slide across the screen over emoji
         * made of many units each. */
        private const val MAX_LETTER_STEP_CHARS = 1024
    }
}
