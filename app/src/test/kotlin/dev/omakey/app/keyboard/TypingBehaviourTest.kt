package dev.omakey.app.keyboard

import dev.omakey.app.keyboard.testing.KeyboardHarness
import dev.omakey.core.layout.SpecialKeyCode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins what typing does today, end to end through [KeyboardViewModel]: the text in the field, the
 * cursor (the `|`), and where it matters the suggestions and shift. Written from the keyboard's
 * behaviour on 2026-12-22, before its typing rules move out of the view model; a refactor that
 * changes any of these changed what the user sees.
 *
 * Runs on the shipping English model, so a model or ranking change can move a suggestion here.
 * That is a deliberate change to re-pin, the way GoldenBehaviourTest is, never a reason to loosen.
 */
class TypingBehaviourTest {
    private val open = mutableListOf<KeyboardHarness>()
    private fun keyboard(autocorrect: Boolean = true, configure: KeyboardHarness.Settings.() -> Unit = {}) =
        KeyboardHarness(autocorrect = autocorrect, configure = configure).also { open += it }

    @After fun closeAll() = open.forEach { it.close() }

    // --- capitals ------------------------------------------------------------------------------

    @Test fun `an empty field starts with shift on and capitalises the first word`() = with(keyboard()) {
        assertTrue(shiftOn)
        type("hello")
        assertEquals("Hello|", withCursor)
        assertFalse(shiftOn)
    }

    @Test fun `a sentence end turns shift back on`() = with(keyboard()) {
        type("hi. ")
        assertEquals("Hi. |", withCursor)
        assertTrue(shiftOn)
    }

    @Test fun `lone i becomes I and im becomes I'm`() = with(keyboard()) {
        type("i ")
        assertEquals("I |", withCursor)
        type("im ")
        assertEquals("I I'm |", withCursor)
    }

    // --- autocorrect at the space --------------------------------------------------------------

    @Test fun `a typo is corrected at the space`() = with(keyboard()) {
        type("teh ")
        assertEquals("The |", withCursor)
        assertEquals(listOf("The", "Ten", "Tech", "Try", "They", "Teh"), suggestions)
    }

    @Test fun `with autocorrect off the typo stays and is offered fixes`() = with(keyboard(autocorrect = false)) {
        type("teh ")
        assertEquals("Teh |", withCursor)
        assertEquals("The", suggestions.first())
    }

    @Test fun `backspace right after a correction takes it back, and the next space keeps it`() = with(keyboard()) {
        type("teh ")
        backspace()
        assertEquals("Teh|", withCursor)
        space()
        assertEquals("Teh |", withCursor)
    }

    // --- swipes on the word in focus -----------------------------------------------------------

    @Test fun `swipe down on a word in progress puts in the first choice with a space`() = with(keyboard()) {
        type("helo")
        swipeDown()
        assertEquals("Help |", withCursor)
        swipeDown()
        assertEquals("Hell |", withCursor)
        swipeUp()
        assertEquals("Help |", withCursor)
    }

    @Test fun `swipe down on a finished word cycles its choices in place`() = with(keyboard()) {
        type("helo ")
        assertEquals("Help |", withCursor)
        swipeDown()
        assertEquals("Hell |", withCursor)
    }

    @Test fun `a finished word that splits in two cycles back to what was typed`() = with(keyboard()) {
        type("plotholws ")
        assertEquals("Plotholws |", withCursor)
        swipeDown()
        assertEquals("plot holes |", withCursor)
        swipeDown()
        assertEquals("Plotholws |", withCursor)
    }

    @Test fun `a word in progress that splits in two is finished with its space and keeps cycling`() = with(keyboard()) {
        type("plotholws")
        assertEquals(listOf("plot holes", "Plotholws"), suggestions)
        swipeDown()
        assertEquals("plot holes |", withCursor)
        // The end of the list: no wrap, the swipe changes nothing (CandidatePlacement.nextDifferent).
        swipeDown()
        assertEquals("Plotholws |", withCursor)
    }

    @Test fun `swipe up after a split goes back to what was typed`() = with(keyboard()) {
        type("plotholws")
        swipeDown()
        swipeUp()
        assertEquals("Plotholws |", withCursor)
    }

    @Test fun `a missing space found while typing cycles back too`() = with(keyboard()) {
        type("thisbis")
        swipeDown()
        assertEquals("this is |", withCursor)
        swipeDown()
        assertEquals("Thisbis |", withCursor)
    }

    @Test fun `tapping a split choice in the bar finishes it with its space`() = with(keyboard()) {
        type("plotholws")
        pick("plot holes")
        assertEquals("plot holes |", withCursor)
    }

    @Test fun `swipe down on a correct word offers the next choice, not the word again`() = with(keyboard()) {
        type("you")
        swipeDown()
        assertEquals("Your |", withCursor)
    }

    @Test fun `a typo the cursor has been on still gets its fixes`() = with(keyboard(autocorrect = false)) {
        type("i saw myslef ")
        moveCursor(text.length - 1)
        moveCursor(text.length)
        assertEquals("myself", suggestions.first())
        swipeDown()
        assertEquals("I saw myself |", withCursor)
        assertEquals(emptyList<String>(), banners)
    }

    @Test fun `a typo already in the text is fixed after typing somewhere else`() = with(keyboard(autocorrect = false)) {
        openField("saw myslef ")
        moveCursor(0)
        type("so ")
        moveCursor(text.length)
        swipeDown()
        assertEquals("So saw myself |", withCursor)
    }

    @Test fun `a typo cut back to by a Backspace slide that was cancelled is still fixed`() = with(keyboard(autocorrect = false)) {
        type("i saw myslef ")
        slideFromBackspace(1, cancel = true)
        swipeDown()
        assertEquals("I saw myself |", withCursor)
    }

    @Test fun `a short slip keeps its fixes when the word after it is deleted`() = with(keyboard()) {
        type("i would have yo go")
        swipeLeft()
        assertEquals("I would have yo |", withCursor)
        assertEquals(listOf("to", "you", "go"), suggestions)
        swipeDown()
        assertEquals("I would have to |", withCursor)
    }

    @Test fun `a short slip typed often still gets its fixes`() = with(keyboard()) {
        repeat(4) { type("yo ") }
        type("have yo ")
        assertEquals("to", suggestions.first())
    }

    @Test fun `a word with no other spellings says so, and nothing is typed`() = with(keyboard(autocorrect = false)) {
        type("xqzvkj ")
        swipeDown()
        assertEquals("Xqzvkj |", withCursor)
        assertEquals(listOf("No other spellings for Xqzvkj"), banners)
    }

    @Test fun `newer words are known, so slips in them are fixed`() = with(keyboard()) {
        type("new customer omboarding ")
        assertEquals("New customer onboarding |", withCursor)
    }

    // --- picking from the bar ------------------------------------------------------------------

    @Test fun `a picked word gets its space, and a space typed by habit is swallowed`() = with(keyboard()) {
        type("yo")
        assertEquals("You", suggestions.first())
        pick("You")
        assertEquals("You |", withCursor)
        space()
        assertEquals("You |", withCursor)
    }

    // --- spaces and punctuation ----------------------------------------------------------------

    @Test fun `swipe right is a space`() = with(keyboard()) {
        type("hello")
        swipeRight()
        assertEquals("Hello |", withCursor)
    }

    @Test fun `a comma after a word's space goes against the word (issue 29)`() = with(keyboard()) {
        type("hello")
        swipeRight()
        type(",")
        assertEquals("Hello, |", withCursor)
    }

    @Test fun `a mark after a word's space goes against the word by default`() = with(keyboard()) {
        type("example")
        space()
        type("!")
        type("a")
        assertEquals("example! a|", withCursor.lowercase())
    }

    @Test fun `a closing parenthesis goes against what it follows, as a smile too`() {
        for ((typed, expected) in listOf(
            "thanks )" to "Thanks) |", "thanks )))" to "Thanks))) |", "thanks! )" to "Thanks!) |", "(thanks )" to "(Thanks) |",
            "thanks  )" to "Thanks  )|", "thanks (" to "Thanks (|", "thanks ]" to "Thanks ]|",
        )) with(keyboard(configure = { autocorrect.setDoubleTapSpaceForPeriod(false) })) {
            type(typed)
            assertEquals(typed, expected.lowercase(), withCursor.lowercase())
        }
        with(keyboard(configure = { autocorrect.setPunctuationAgainstWord(false) })) {
            type("thanks )")
            assertEquals("Thanks )|", withCursor)
        }
    }

    @Test fun `a smile after a space is one undo step back`() = with(keyboard()) {
        type("thanks )")
        undo()
        assertEquals("Thanks |", withCursor)
    }

    @Test fun `stronger autocorrect fixes a word with three slips, and Backspace still takes it back`() {
        with(keyboard()) { type("probkwns "); assertEquals("Probkwns |", withCursor) }
        with(keyboard(configure = { autocorrect.setStrongerAutocorrect(true) })) {
            type("probkwns ")
            assertEquals("Problems |", withCursor)
            backspace()
            assertEquals("Probkwns|", withCursor)
        }
        with(keyboard(autocorrect = false, configure = { autocorrect.setStrongerAutocorrect(true) })) {
            type("probkwns ")
            assertEquals("Probkwns |", withCursor)
        }
    }

    @Test fun `with moving punctuation off a mark stays where it was typed`() = with(keyboard(configure = { autocorrect.setPunctuationAgainstWord(false) })) {
        type("example")
        space()
        type("!")
        assertEquals("Example !|", withCursor)
        type("a")
        assertEquals("example !a|", withCursor.lowercase())
    }

    @Test fun `with moving punctuation off a mark stays put after a swiped space too`() = with(keyboard(configure = { autocorrect.setPunctuationAgainstWord(false) })) {
        type("hello")
        swipeRight()
        type(",")
        assertEquals("Hello ,|", withCursor)
    }

    @Test fun `two quick spaces make a full stop and turn shift on`() = with(keyboard()) {
        type("hello")
        space()
        space()
        assertEquals("Hello. |", withCursor)
        assertTrue(shiftOn)
        type("you")
        assertEquals("Hello. You|", withCursor)
    }

    @Test fun `two slow spaces stay two spaces`() = with(keyboard()) {
        type("hello")
        pause(2000)
        space()
        pause(2000)
        space()
        assertEquals("Hello  |", withCursor)
    }

    @Test fun `space after punctuation adds a space when switched on`() = with(keyboard(configure = { autocorrect.setAutoSpaceAfterPunctuation(true) })) {
        type("hi,")
        assertEquals("Hi, |", withCursor)
        type("there")
        assertEquals("Hi, there|", withCursor)
    }

    @Test fun `dashes and arrows work with curly quotes off`() = with(keyboard(configure = { autocorrect.setSmartDashes(true) })) {
        type("\"")
        assertEquals("\"|", withCursor)
        type("--")
        assertEquals("\"—|", withCursor)
    }

    @Test fun `curly quotes work with dashes and arrows off`() = with(keyboard(configure = { autocorrect.setCurlyQuotes(true) })) {
        type("\"")
        assertEquals("“|", withCursor)
        type("--")
        assertEquals("“--|", withCursor)
    }

    @Test fun `someone who had smart punctuation on keeps both, and can turn off just one`() {
        val context = dev.omakey.app.keyboard.testing.TestContext()
        context.getSharedPreferences("omakey_autocorrect_prefs", 0).edit().putBoolean("smart_punctuation", true).commit()
        val preferences = dev.omakey.core.predict.AutocorrectPreferences(context)
        assertTrue(preferences.settings.value.curlyQuotes)
        assertTrue(preferences.settings.value.smartDashes)
        preferences.setCurlyQuotes(false)
        assertEquals(false, preferences.settings.value.curlyQuotes)
        assertTrue(preferences.settings.value.smartDashes)
        preferences.close()
    }

    @Test fun `a closing quote goes before the space added after a mark`() = with(keyboard(configure = { autocorrect.setAutoSpaceAfterPunctuation(true) })) {
        type("\"hello.\"")
        assertEquals("\"Hello.\" |", withCursor)
        space() // typed by habit: the space is already there
        assertEquals("\"Hello.\" |", withCursor)
        type("she")
        assertEquals("\"Hello.\" She|", withCursor)
    }

    @Test fun `an opening quote keeps the space added after a mark`() = with(keyboard(configure = { autocorrect.setAutoSpaceAfterPunctuation(true) })) {
        type("said,\"hi")
        assertEquals("Said, \"hi|", withCursor)
    }

    @Test fun `a closing quote curls the right way after an added space`() = with(
        keyboard(configure = { autocorrect.setAutoSpaceAfterPunctuation(true); autocorrect.setCurlyQuotes(true) }),
    ) {
        type("\"hello.\"")
        assertEquals("“Hello.” |", withCursor)
        type("\"")
        assertEquals("“Hello.” “|", withCursor)
    }

    @Test fun `a closing quote follows a mark that moved against its word`() = with(keyboard()) {
        type("\"hello !\"")
        assertEquals("\"Hello!\" |", withCursor)
    }

    @Test fun `closing quotes and brackets go against a picked word`() {
        for ((open, close) in listOf("\"" to "\"", "(" to ")")) with(keyboard()) {
            type(open + "hel")
            val word = suggestions.first()
            pick(word)
            type(close)
            assertEquals("$open$word$close |", withCursor)
        }
    }

    @Test fun `an opening quote after a picked word keeps the space`() = with(keyboard()) {
        type("hel")
        val word = suggestions.first()
        pick(word)
        type("\"")
        assertEquals("$word \"|", withCursor)
    }

    @Test fun `a space the user typed before a quote stays`() = with(keyboard()) {
        type("\"hello \"")
        assertEquals("\"Hello \"|", withCursor)
    }

    @Test fun `with moving punctuation off a picked word's space stays before a closer`() = with(keyboard(configure = { autocorrect.setPunctuationAgainstWord(false) })) {
        type("(hel")
        val word = suggestions.first()
        pick(word)
        type(")")
        assertEquals("($word )|", withCursor)
    }

    @Test fun `enter types a newline`() = with(keyboard()) {
        type("hello")
        tap(SpecialKeyCode.ENTER)
        assertEquals("Hello\n|", withCursor)
    }

    // --- deleting ------------------------------------------------------------------------------

    @Test fun `backspace deletes characters`() = with(keyboard()) {
        type("hello")
        backspace(2)
        assertEquals("Hel|", withCursor)
    }

    @Test fun `swipe left deletes the word, then the next`() = with(keyboard()) {
        type("one two")
        swipeLeft()
        assertEquals("One |", withCursor)
        swipeLeft()
        assertEquals("|", withCursor)
        assertTrue(shiftOn)
    }

    @Test fun `a slide from Backspace deletes whole words`() = with(keyboard()) {
        type("one two three")
        slideFromBackspace(1, 2)
        assertEquals("One |", withCursor)
    }

    private fun letterSlide() = keyboard { gestures.setBackspaceSlideLetters(true) }

    @Test fun `a slide by letters deletes that many, and one undo brings them back`() = with(letterSlide()) {
        type("one two three")
        space()
        slideFromBackspace(1, 2, 3, 4)
        assertEquals("One two th|", withCursor)
        undo()
        assertEquals("One two three |", withCursor)
    }

    @Test fun `sliding back gives letters back, all the way or cancelled deletes nothing`() = with(letterSlide()) {
        type("one two")
        slideFromBackspace(1, 2, 3, 0)
        assertEquals("One two|", withCursor)
        slideFromBackspace(1, 2, 3, cancel = true)
        assertEquals("One two|", withCursor)
        slideFromBackspace(1, 2, 3, 1)
        assertEquals("One tw|", withCursor)
    }

    @Test fun `a word cut short by a letter slide is carried on as one word`() = with(letterSlide()) {
        type("say helxx")
        slideFromBackspace(1, 2)
        assertEquals("Say hel|", withCursor)
        type("lo")
        assertTrue(suggestions.toString(), suggestions.any { it.equals("hello", ignoreCase = true) })
        space()
        assertEquals("Say hello |", withCursor)
    }

    @Test fun `a letter slide right after a correction deletes the letters, not the correction`() = with(letterSlide()) {
        type("teh ")
        assertEquals("The |", withCursor)
        slideFromBackspace(1, 2)
        assertEquals("Th|", withCursor)
    }

    @Test fun `a finished word can be resumed after backspacing its space`() = with(keyboard()) {
        type("pack")
        space()
        backspace()
        assertEquals("Pack|", withCursor)
        type("age")
        assertEquals("Package|", withCursor)
    }

    // --- words finished earlier ----------------------------------------------------------------

    private val tehChoices = listOf("the", "them", "ten", "tech", "try", "teh")

    private fun KeyboardHarness.assertTehComesBack(shown: String = "I saw the |", restored: String = "I saw teh |") {
        assertEquals(shown, withCursor)
        assertEquals(tehChoices, suggestions)
        assertEquals("teh", vm.uiState.value.revertWord)
        assertEquals(0, vm.uiState.value.activeSuggestionIndex)
        swipeUp()
        assertEquals(restored, withCursor)
        assertEquals(emptyList<String>(), banners)
    }

    private fun KeyboardHarness.assertTheIsOrdinary() {
        assertFalse(suggestions.toString(), "teh" in suggestions)
        val before = withCursor
        swipeUp()
        assertEquals(before, withCursor)
        assertEquals(listOf("the is a common word, kept"), banners)
    }

    @Test fun `a corrected word keeps what was typed after the next word is deleted by a swipe`() = with(keyboard()) {
        type("i saw teh wrld ")
        swipeLeft()
        assertTehComesBack()
    }

    @Test fun `a corrected word keeps what was typed after a word in progress is deleted by a swipe`() = with(keyboard()) {
        type("i saw teh wo")
        swipeLeft()
        assertTehComesBack()
    }

    @Test fun `a corrected word keeps what was typed after a word in progress is backspaced`() = with(keyboard()) {
        type("i saw teh wo")
        backspace(2)
        assertTehComesBack()
    }

    @Test fun `a corrected word keeps what was typed after a finished word is backspaced`() = with(keyboard()) {
        type("i saw teh car ")
        backspace(4)
        assertTehComesBack()
    }

    @Test fun `a corrected word keeps what was typed after two words are deleted`() = with(keyboard()) {
        type("i saw teh wrld car ")
        swipeLeft()
        swipeLeft()
        assertTehComesBack()
    }

    @Test fun `each deleted word brings back the one before it`() = with(keyboard()) {
        type("i saw teh wrld car ")
        swipeLeft()
        assertEquals("I saw the world |", withCursor)
        swipeUp()
        assertEquals("I saw the wrld |", withCursor)
        swipeLeft()
        assertTehComesBack()
    }

    @Test fun `a corrected word keeps what was typed when its space is backspaced too`() = with(keyboard()) {
        type("i saw teh car ")
        backspace(5)
        assertTehComesBack(shown = "I saw the|", restored = "I saw teh|")
    }

    @Test fun `a Backspace slide back to a corrected word brings its choices, not next words`() = with(keyboard()) {
        type("i saw teh car ")
        slideFromBackspace(1)
        assertEquals(tehChoices, suggestions)
        swipeDown()
        assertEquals("I saw them |", withCursor)
        swipeUp()
        assertTehComesBack()
    }

    @Test fun `a swipe left over a selection brings back the word before it`() = with(keyboard()) {
        type("i saw teh car ")
        select(10, 14)
        swipeLeft()
        assertTehComesBack()
    }

    @Test fun `a choice swiped to earlier steps back through its list, and no word is removed`() = with(keyboard()) {
        type("i saw teh ")
        swipeDown()
        assertEquals("I saw them |", withCursor)
        type("car ")
        swipeLeft()
        assertEquals("I saw them |", withCursor)
        assertEquals(tehChoices, suggestions)
        assertEquals(1, vm.uiState.value.activeSuggestionIndex)
        swipeUp()
        assertTehComesBack()
        assertEquals(emptySet<String>(), blockedWords.settings.value.removedOf("en_US"))
    }

    @Test fun `a word finished by a swipe goes back to what was typed`() = with(keyboard()) {
        type("helo")
        swipeDown()
        type("car ")
        swipeLeft()
        assertEquals("Help |", withCursor)
        swipeUp()
        assertEquals("Helo |", withCursor)
        assertEquals(emptyList<String>(), banners)
    }

    @Test fun `a word with an apostrophe or split in two goes back to what was typed`() = with(keyboard()) {
        type("i dont car ")
        assertEquals("I don't car |", withCursor)
        swipeLeft()
        swipeUp()
        assertEquals("I dont |", withCursor)
        openField()
        type("plotholws")
        swipeDown()
        type("car ")
        swipeLeft()
        assertEquals("plot holes |", withCursor)
        swipeUp()
        assertEquals("Plotholws |", withCursor)
        assertEquals(emptyList<String>(), banners)
    }

    @Test fun `bringing back what was typed saves nothing, only a further swipe up does`() = with(keyboard()) {
        type("i saw teh car ")
        swipeLeft()
        swipeUp()
        type("car dog ")
        assertFalse(autocorrectIndex.isUserAdded("teh"))
        assertEquals(null, kotlinx.coroutines.runBlocking { wordDao.findExact("en_US", "teh") })
        swipeLeft()
        swipeLeft()
        assertEquals("I saw teh |", withCursor)
        assertEquals(emptyList<String>(), banners)
        swipeUp()
        assertEquals("I saw teh |", withCursor)
        assertEquals(listOf("teh learned"), banners)
    }

    @Test fun `a mark or space typed after coming back does not make the word ordinary`() {
        for (typedNext in listOf(" ", ")")) with(keyboard()) {
            type("i saw teh ")
            swipeDown()
            type("car ")
            backspace(5)
            assertEquals("I saw them|", withCursor)
            type(typedNext)
            swipeUp()
            assertEquals("I saw the$typedNext|", withCursor)
            swipeUp()
            assertEquals("I saw teh$typedNext|", withCursor)
            assertEquals(emptyList<String>(), banners)
            assertEquals(emptySet<String>(), blockedWords.settings.value.removedOf("en_US"))
        }
    }

    @Test fun `a word split in two while typing is still followed by next words`() = with(keyboard()) {
        type("thisbis ")
        assertEquals("This is |", withCursor)
        assertFalse(suggestions.toString(), suggestions.any { it.equals("this is", ignoreCase = true) })
    }

    @Test fun `a quoted correction offers other fixes, not the typo again`() = with(keyboard(configure = { autocorrect.setCurlyQuotes(true) })) {
        type("say \"teh\" car ")
        swipeLeft()
        assertEquals("Say “the” |", withCursor)
        swipeDown()
        assertFalse(withCursor, "teh" in withCursor || "the”" in withCursor)
        swipeUp()
        swipeUp()
        assertEquals("Say “teh” |", withCursor)
        assertEquals(emptyList<String>(), banners)
    }

    @Test fun `undoing the way back to what was typed keeps both`() = with(keyboard()) {
        type("i saw teh car ")
        swipeLeft()
        swipeUp()
        assertEquals("I saw teh |", withCursor)
        undo()
        assertTehComesBack()
    }

    @Test fun `undoing a deleted correction brings back what was typed with it`() = with(keyboard()) {
        type("i saw teh ")
        swipeLeft()
        assertEquals("I saw |", withCursor)
        undo()
        assertTehComesBack()
    }

    @Test fun `a word retyped by hand is not turned into an earlier typo`() = with(keyboard()) {
        type("i saw teh ")
        swipeLeft()
        type("the car ")
        swipeLeft()
        assertEquals("I saw the |", withCursor)
        assertTheIsOrdinary()
    }

    @Test fun `a word picked from the bar is not turned into an earlier typo`() = with(keyboard()) {
        type("i saw teh ")
        swipeLeft()
        type("th")
        pick("the")
        type("car ")
        swipeLeft()
        assertEquals("I saw the |", withCursor)
        assertTheIsOrdinary()
    }

    @Test fun `of two equal words only the corrected one goes back`() = with(keyboard()) {
        type("i saw teh car the dog ")
        swipeLeft()
        assertEquals("I saw the car the |", withCursor)
        assertFalse(suggestions.toString(), "teh" in suggestions)
        swipeLeft()
        swipeLeft()
        assertTehComesBack()
    }

    @Test fun `another field with the same text knows nothing of the correction`() = with(keyboard()) {
        type("i saw teh car ")
        openField("I saw the car ")
        swipeLeft()
        assertEquals("I saw the |", withCursor)
        assertTheIsOrdinary()
    }

    @Test fun `a message sent by the app takes its corrections with it`() = with(keyboard()) {
        type("i saw teh car ")
        input.setSelection(0, text.length)
        input.commitText("", 1)
        moveCursor(0)
        input.commitText("I saw the car ", 1)
        moveCursor(text.length)
        swipeLeft()
        assertEquals("I saw the |", withCursor)
        assertTheIsOrdinary()
    }

    @Test fun `a password field remembers no words`() = with(keyboard()) {
        openField(inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD)
        type("helo")
        swipeDown()
        val chosen = withCursor
        assertFalse(chosen, chosen.startsWith("helo"))
        type("car ")
        swipeLeft()
        assertEquals(chosen, withCursor)
        swipeUp()
        assertEquals(chosen, withCursor)
    }

    @Test fun `backspace after coming back to a corrected word deletes one character`() = with(keyboard()) {
        type("i saw teh car ")
        swipeLeft()
        backspace()
        assertEquals("I saw the|", withCursor)
        backspace()
        assertEquals("I saw th|", withCursor)
    }

    @Test fun `deleting a selection up to the middle of a word leaves the part before it alone`() = with(keyboard()) {
        type("i saw teh car xqzvkj ")
        select(9, 14)
        backspace()
        assertEquals("I saw the|xqzvkj ", withCursor)
        assertFalse(suggestions.toString(), "teh" in suggestions)
        swipeUp()
        assertEquals("I saw the|xqzvkj ", withCursor)
    }

    // --- the cursor ----------------------------------------------------------------------------

    @Test fun `typing after moving the cursor into a word types there`() = with(keyboard()) {
        type("hello")
        moveCursor(2)
        assertEquals("He|llo", withCursor)
        type("x")
        assertEquals("Hex|llo", withCursor)
    }

    // --- clipboard search ----------------------------------------------------------------------

    @Test fun `the bar offers clipboard search only while there is text to search`() = with(keyboard()) {
        fun clip(id: Long, type: dev.omakey.extapi.ClipboardContentType, content: String) =
            dev.omakey.extapi.ClipboardItem(id = id, content = content, contentType = type, imagePath = null, timestamp = id, pinned = false)
        val image = clip(1, dev.omakey.extapi.ClipboardContentType.IMAGE, "")
        vm.extensionHost.clipboardItemsShown(listOf(image))
        assertFalse(vm.uiState.value.clipboardSearchable)
        vm.openClipboardSearch()
        assertEquals(null, vm.uiState.value.clipboardSearch)

        vm.extensionHost.clipboardItemsShown(listOf(image, clip(2, dev.omakey.extapi.ClipboardContentType.TEXT, "a link")))
        assertTrue(vm.uiState.value.clipboardSearchable)
        vm.openClipboardSearch()
        assertEquals(listOf("a link"), vm.uiState.value.clipboardSearch?.results?.map { it.text })
    }

    // --- another field ------------------------------------------------------------------------
    // The next field already ends in a space: that is when what the last field's word boundary
    // left pending would act on it (it is checked against the text before the cursor).

    @Test fun `a picked word's space doesn't swallow the first space in the next field`() = with(keyboard()) {
        type("yo")
        pick("You")
        openField("abc ")
        space()
        assertEquals("abc  |", withCursor)
    }

    @Test fun `a word's space doesn't pull a comma typed first in the next field`() = with(keyboard()) {
        type("hello")
        space()
        openField("abc ")
        type(",")
        assertEquals("abc ,|", withCursor)
    }

    @Test fun `a space just before switching doesn't make a full stop in the next field`() = with(keyboard()) {
        type("hello")
        space()
        openField("abc ")
        space()
        assertEquals("abc  |", withCursor)
    }

    @Test fun `undo survives a period typed over a word just taken back`() = with(keyboard(autocorrect = false) { autocorrect.setDoubleTapSpaceForPeriod(true) }) {
        type("i think i ")
        backspace(2)
        space()
        assertEquals("I think. |", withCursor)
        repeat(10) { undo() }
        assertEquals("|", withCursor)
    }

    @Test fun `a space after a loose apostrophe starts a new word`() = with(keyboard()) {
        type("we' meet ")
        assertEquals(listOf("We' meet"), listOf(text.trim()))
        assertFalse("$suggestions", suggestions.any { "'" in it })
    }

    @Test fun `a missed letter in a short word is put back`() {
        for ((typed, meant) in listOf("i hve been" to "I have been", "some peple" to "Some people")) {
            with(keyboard()) { type("$typed "); assertEquals(meant, text.trim()) }
        }
    }
}
