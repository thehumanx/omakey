package dev.omakey.app.keyboard

import dev.omakey.app.keyboard.testing.KeyboardHarness
import dev.omakey.core.predict.AutocorrectIndex
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.random.Random

/** Real sentences typed the way people type: letters off their key, missed, doubled, swapped, and
 * spaces that don't land. Deterministic by seed. */
internal object Slips {
    enum class Kind { NEIGHBOUR, MISSED_LETTER, EXTRA_LETTER, SWAPPED, MISSED_SPACE, SPACE_AS_LETTER }

    private val rows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
    private fun neighbours(c: Char): List<Char> {
        val row = rows.indexOfFirst { c in it }
        if (row < 0) return emptyList()
        val x = rows[row].indexOf(c) + row * 0.5
        return rows.flatMapIndexed { r, keys -> keys.filterIndexed { i, k -> k != c && kotlin.math.abs(r - row) <= 1 && kotlin.math.abs(i + r * 0.5 - x) <= 1.0 }.toList() }
    }

    /** [word] with one slip of [kind], or null when it can't have one. */
    fun apply(word: String, kind: Kind, random: Random): String? {
        if (word.length < 2 || word.any { it !in 'a'..'z' }) return null
        val i = random.nextInt(word.length)
        val slipped = when (kind) {
            Kind.NEIGHBOUR -> word.replaceRange(i, i + 1, neighbours(word[i]).random(random).toString())
            Kind.MISSED_LETTER -> if (word.length < 3) return null else word.removeRange(i, i + 1)
            Kind.EXTRA_LETTER -> word.substring(0, i) + (if (random.nextBoolean()) word[i] else neighbours(word[i]).random(random)) + word.substring(i)
            Kind.SWAPPED -> if (i == 0) return null else word.substring(0, i - 1) + word[i] + word[i - 1] + word.substring(i + 1)
            Kind.MISSED_SPACE, Kind.SPACE_AS_LETTER -> return null
        }
        return slipped.takeIf { it != word }
    }

    private val CONTRACTIONS = listOf(
        "don't", "can't", "won't", "didn't", "doesn't", "isn't", "i'm", "i've", "that's", "it's", "you're", "they're", "let's", "what's", "wasn't",
    ).associateBy { it.replace("'", "") } + mapOf("its" to "it's", "will" to "we'll")

    fun sentences(): List<List<String>> {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "core/src/test/resources/eval/sentences.txt").isFile }
        return File(root, "core/src/test/resources/eval/sentences.txt").readLines().filter { it.isNotBlank() }
            // The corpus has no apostrophes at all, so nothing saw what "don't" did.
            .map { line -> line.trim().split(' ').map { CONTRACTIONS[it] ?: it } }
    }
}

/**
 * Types through the whole keyboard with every gesture mixed in, checking after each one what must
 * always hold. The engine has its own evaluation; this is for what the keyboard does with its answers,
 * where a wrong context went unseen for 74 % of words (2026-12-30).
 */
internal class FullTypingCheck(private val seed: Int, private val configure: KeyboardHarness.Settings.() -> Unit, autocorrect: Boolean = true) {
    class Broken(val rule: String, val detail: String)

    private val board = KeyboardHarness(autocorrect = autocorrect, configure = configure)
    private val random = Random(seed)
    val broken = mutableListOf<Broken>()
    var actions = 0
        private set
    private val trail = ArrayDeque<String>()

    private val ui get() = board.vm.uiState.value
    private val text get() = board.text
    private val index: AutocorrectIndex get() = board.autocorrectIndex

    private fun step(name: String, block: () -> Unit) {
        trail.addLast("$name⟶")
        if (trail.size > 6) trail.removeFirst()
        block()
        actions++
        trail.addLast(trail.removeLast() + "[" + board.withCursor.takeLast(40) + "]")
        always()
    }

    private fun rule(holds: Boolean, name: String, detail: () -> String) {
        if (!holds) broken += Broken(name, "${detail()}   after ${trail.joinToString(" ")}")
    }

    private fun wordChar(c: Char) = c.isLetter() || c == '\''
    private fun lastWord(of: String) = of.trimEnd { !it.isLetter() }.takeLastWhile(::wordChar)

    /** [of] without its last word and what follows it: what an edit to that word must not touch. */
    private fun beforeLastWord(of: String) = of.trimEnd { !wordChar(it) }.dropLastWhile(::wordChar)

    private fun always() {
        val before = text.substring(0, board.input.cursor)
        if (ui.suggestionsAreCandidates) {
            val shown = ui.wordOnScreen
            rule(shown != null && before.trimEnd { !wordChar(it) }.endsWith(shown), "choices are for the word at the cursor") { "choices ${ui.suggestions} for $shown" }
        }
        val afterSpace = before.endsWith(' ') && before.dropLast(1).lastOrNull()?.let(::wordChar) == true
        if (!afterSpace) return
        val word = lastWord(before)
        val guesses = if (ui.suggestionsAreCandidates) ui.nextWords else ui.suggestions
        if (guesses.isEmpty()) return
        // The guesses must be ones the engine gives after this word, whatever came before it.
        val previous = lastWord(beforeLastWord(before)).ifEmpty { null }
        val asked = runBlocking {
            (board.engine.suggestNext(previous, word, "", 12) + board.engine.suggestNext(null, word, "", 12)).map { it.lowercase() }
        }
        rule(guesses.all { it.lowercase() in asked }, "guesses follow the word in the text") { "after '$word' got $guesses" }
    }

    fun run(sentences: List<List<String>>) {
        for (sentence in sentences) {
            board.openField("")
            trail.clear()
            for ((i, word) in sentence.withIndex()) {
                typeWord(word)
                if (i % 8 == 7 || i == sentence.lastIndex) undoEverything()
            }
        }
        board.close()
    }

    private fun typeWord(word: String) {
        val typed = if (random.nextInt(100) < 25) Slips.apply(word, Slips.Kind.entries[random.nextInt(4)], random) ?: word else word
        val stop = if (random.nextInt(100) < 15) random.nextInt(1, typed.length + 1) else typed.length
        for (c in typed.take(stop)) letter(c)
        when (random.nextInt(100)) {
            in 0..54 -> space()
            in 55..62 -> pickChoice()
            in 63..69 -> nextWord()
            in 70..77 -> { swipeDownAndBack(); space() }
            in 78..82 -> mark(".,?!".random(random))
            in 83..86 -> { space(); emoji() }
            in 87..90 -> { space(); deleteWord() }
            in 91..94 -> { space(); repeat(random.nextInt(1, 4)) { backspace() }; space() }
            else -> { space(); undoRedo() }
        }
        if (ui.wordFix != null && random.nextBoolean()) wordFix()
        if (random.nextInt(100) < 5) undoRedo()
        if (random.nextInt(100) < 5) swipeDownAndBack()
        if (text.isNotEmpty() && !text.endsWith(' ')) space()
    }

    private fun letter(c: Char) {
        val was = text
        step("$c") { board.type("$c") }
        // The apostrophe of "i'm" is what makes the i a capital.
        if (c == '\'') return rule(text.startsWith(beforeLastWord(was)) && text.endsWith(c), "a mark changes only the word it ends") { "'$was' → '$text'" }
        rule(text.dropLast(1) == was && text.last().lowercaseChar() == c, "a letter only adds itself") { "'$was' + $c = '$text'" }
    }

    private fun space() {
        val was = text
        step("space") { board.space() }
        rule(text.startsWith(beforeLastWord(was)), "space changes only the word it ends") { "'$was' → '$text'" }
    }

    private fun mark(c: Char) {
        val was = text
        step("$c") { board.type("$c") }
        rule(text.startsWith(beforeLastWord(was)), "a mark changes only the word it ends") { "'$was' → '$text'" }
    }

    private fun pickChoice() {
        val choice = ui.suggestions.take(3).randomOrNull(random) ?: return space()
        if (ui.suggestionsAreCandidates && ui.wordOnScreen == null) return space()
        val was = text
        step("pick '$choice'") { board.pick(choice) }
        rule(text.startsWith(beforeLastWord(was)) && text.trimEnd().endsWith(choice), "a pick replaces only its word") { "'$was' → '$text'" }
    }

    private fun nextWord() {
        if (!ui.suggestionsAreCandidates) return space()
        val guess = ui.nextWords.take(4).randomOrNull(random) ?: return space()
        val was = text
        val word = lastWord(was)
        val live = was.lastOrNull()?.let(::wordChar) == true
        val completed = ui.suggestions.firstOrNull()
        step("next '$guess'") { board.vm.onNextWordAccepted(guess); board.pause(1) }
        rule(text.startsWith(beforeLastWord(was)) && text.trimEnd().endsWith(" $guess"), "a next word is added at the end") { "'$was' → '$text'" }
        val kept = beforeLastWord(text.trimEnd()).trimEnd()
        if (!live) rule(kept == was.trimEnd(), "a next word leaves a finished word alone") { "'$was' → '$text'" }
        else if (index.isKnown(word) && completed?.lowercase()?.startsWith(word.lowercase()) != true) {
            rule(kept.endsWith(word) || index.correct(word, index.contextOf(lastWord(beforeLastWord(was)), null)) != null, "a next word keeps a real word") { "'$was' → '$text'" }
        }
    }

    private fun swipeDownAndBack() {
        val was = text
        // On a mark, a swipe changes the mark instead.
        if (!ui.suggestionsAreCandidates || ui.activeSuggestionIndex >= 0 || was.trimEnd(' ').lastOrNull()?.let(::wordChar) != true) return
        val typed = ui.wordOnScreen ?: return
        step("swipe down") { board.swipeDown() }
        rule(text.startsWith(beforeLastWord(was)), "a swipe changes only its word") { "'$was' → '$text'" }
        if (text == was) return
        repeat(8) { if (ui.activeSuggestionIndex >= 0) step("swipe up") { board.swipeUp() } }
        rule(text.trimEnd() == was.trimEnd(), "swiping back restores the word") { "'$typed': '$was' → '$text'" }
    }

    private fun emoji() {
        val was = text
        step("emoji") { board.vm.extensionHost.insertText("🥸"); board.pause(1) }
        rule(text == "$was🥸", "an emoji only adds itself") { "'$was' → '$text'" }
        undoRestores(was, "emoji")
    }

    private fun deleteWord() {
        val was = text
        step("swipe left") { board.swipeLeft() }
        rule(was.startsWith(text) && text.length < was.length, "deleting a word only removes it") { "'$was' → '$text'" }
        undoRestores(was, "delete word")
    }

    private fun backspace() {
        val was = text
        if (was.isEmpty()) return
        step("backspace") { board.backspace() }
        val removedOne = text == was.dropLast(1) || text == was.dropLast(2)
        rule(removedOne || text.startsWith(beforeLastWord(was)), "backspace removes one or takes back a fix") { "'$was' → '$text'" }
    }

    private fun wordFix() {
        val fix = ui.wordFix ?: return
        val was = text
        step("fix ${fix.typed}→${fix.fix}") { board.vm.acceptWordFix(); board.pause(1) }
        rule(was.endsWith(fix.through) && text == was.dropLast(fix.through.length) + fix.fix + fix.through.removePrefix(fix.typed), "a word fix changes only that word") { "'$was' → '$text'" }
        undoRestores(was, "word fix")
    }

    private fun undoRestores(was: String, what: String) {
        if (random.nextBoolean()) return
        step("undo") { board.undo() }
        rule(text == was, "undo restores the text ($what)") { "wanted '$was' got '$text'" }
    }

    /** Every step back and forth again: the steps must add up to the text, to the letter. */
    private fun undoEverything() {
        val was = text
        var steps = 0
        while (ui.canUndo && steps < 60) { board.undo(); steps++ }
        // Only the last 50 steps are kept.
        if (steps < 45) rule(text == undoFloor, "undoing everything gives the text it started from") { "'$was' → '$text' in $steps, wanted '$undoFloor'" }
        repeat(steps) { board.vm.redo(); board.pause(1) }
        rule(text == was, "redoing everything brings it back") { "'$was' → '$text' in $steps" }
    }

    private val undoFloor = ""

    private fun undoRedo() {
        if (!ui.canUndo) return
        val was = text
        step("undo") { board.undo() }
        val undone = text
        rule(undone != was, "undo does something") { "'$was'" }
        if (!ui.canRedo) return
        step("redo") { board.vm.redo(); board.pause(1) }
        rule(text == was, "redo brings back what undo took") { "'$was' → '$undone' → '$text'" }
    }
}
