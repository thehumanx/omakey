package dev.omakey.app.keyboard.testing

import android.view.inputmethod.EditorInfo
import dev.omakey.app.keyboard.KeyboardViewModel
import dev.omakey.app.keyboard.TopStripTabPreferences
import dev.omakey.core.db.WordDao
import dev.omakey.core.db.WordEntity
import dev.omakey.core.gesture.GesturePreferences
import dev.omakey.core.input.BufferInputConnection
import dev.omakey.core.input.TextEditor
import dev.omakey.core.layout.LayoutPreferences
import dev.omakey.core.layout.SpecialKeyCode
import dev.omakey.core.predict.AutocorrectIndex
import dev.omakey.core.predict.AutocorrectPreferences
import dev.omakey.core.predict.IncognitoPreferences
import dev.omakey.core.predict.NgramPredictionEngine
import dev.omakey.core.predict.PersonalLanguageModel
import dev.omakey.core.predict.PredictionPreferences
import dev.omakey.core.predict.lm.LanguageModel
import dev.omakey.core.theme.FontPreferences
import dev.omakey.core.theme.ThemeRepository
import dev.omakey.extapi.ExtensionRegistry
import dev.omakey.extapi.OmakeyExtension
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import java.io.File
import java.nio.channels.FileChannel

/**
 * A real [KeyboardViewModel] in a plain JVM test: the shipping English model and autocorrect
 * index, a [TextEditor] over an in-memory input, in-memory settings, and virtual time.
 *
 * Every action is followed by what the phone does after it: background work runs to completion
 * (one test scheduler for the keyboard's scope and its background scans), then the input reports
 * its new selection to the keyboard, as `onUpdateSelection` does, and that is settled too. Time
 * moves [stepMs] per action, like quick but human typing; [pause] waits longer.
 *
 * What this cannot show: anything a real app does differently from this input (late or batched
 * selection reports, restarts), the key grid's own touch handling, and anything drawn.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class KeyboardHarness(
    initialText: String = "",
    autocorrect: Boolean = true,
    /** The language typed in: English (US), or [russian]. */
    private val locale: dev.omakey.core.locale.KeyboardLocale = dev.omakey.core.locale.KeyboardLocale.Default,
    configure: Settings.() -> Unit = {},
) {
    class Settings(
        val autocorrect: AutocorrectPreferences,
        val prediction: PredictionPreferences,
        val layout: LayoutPreferences,
        val gestures: GesturePreferences,
    )

    private val scheduler = TestCoroutineScheduler()
    private val dispatcher = StandardTestDispatcher(scheduler)
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)

    var input = BufferInputConnection(initialText)
        private set

    /** Milliseconds each action takes; the keyboard's clocks read [nowMs]. */
    var stepMs = 120L
    var nowMs = 1_000_000L
        private set

    private val context = TestContext()
    val autocorrectPreferences = AutocorrectPreferences(context)
    val predictionPreferences = PredictionPreferences(context)
    val layoutPreferences = LayoutPreferences(context)
    val gesturePreferences = GesturePreferences(context)
    val wordDao = InMemoryWordDao()
    val blockedWords = dev.omakey.core.predict.BlockedWordsPreferences(context)
    val typingSlips = dev.omakey.core.stats.TypingSlipsPreferences(context) { nowMs }
    val barPreferences = TopStripTabPreferences(context)
    private val personal = PersonalLanguageModel(clock = { nowMs })
    private val model = (locale.languageModel as? dev.omakey.core.locale.ModelSource.File)?.let { LanguageModel.load(File(it.path)) } ?: englishModel
    val autocorrectIndex = AutocorrectIndex().apply {
        if (model === englishModel) load(model, personal) else load(
            model, personal, locale.profile,
            dev.omakey.core.predict.spatial.KeyboardGeometry.from(locale.letterLayout, locale.profile::isWordChar, locale.profile.casing),
        )
    }
    val engine = NgramPredictionEngine(model, wordDao, personal, locale.id, locale.profile)

    val vm: KeyboardViewModel

    init {
        autocorrectPreferences.setAutocorrectEnabled(autocorrect)
        // On, though installs default to off: the lists these tests pin were written with it.
        predictionPreferences.setCandidatesOnKeys(true)
        Settings(autocorrectPreferences, predictionPreferences, layoutPreferences, gesturePreferences).configure()
        vm = KeyboardViewModel(
            textEditor = TextEditor({ input }),
            predictionEngine = engine,
            autocorrectIndex = autocorrectIndex,
            autocorrectPreferences = autocorrectPreferences,
            predictionPreferences = predictionPreferences,
            incognitoPreferences = IncognitoPreferences(context),
            extensionRegistry = NoExtensions,
            themeRepository = ThemeRepository(context),
            layoutPreferences = layoutPreferences,
            fontPreferences = FontPreferences(context),
            gesturePreferences = gesturePreferences,
            topStripTabPreferences = barPreferences,
            scope = scope,
            blockedWords = { blockedWords.settings.value },
            blockWord = { localeId, word -> blockedWords.block(localeId, word) },
            removeWord = { localeId, word -> blockedWords.remove(localeId, word) },
            restoreWord = { localeId, word -> blockedWords.restore(localeId, word) },
            typingSlips = typingSlips,
            localeController = dev.omakey.core.locale.FixedLocaleController(locale),
            uptimeMillis = { nowMs },
            wallClockMillis = { nowMs },
            backgroundDispatcher = dispatcher,
        )
        scope.launch { vm.uiState.collect { state -> state.bannerMessage?.let { if (banners.lastOrNull() != it) banners += it } } }
        settle()
        openField(initialText)
    }

    /** Focus moves to a new plain-text input holding [text], cursor at its end. */
    fun openField(text: String = "", inputType: Int = android.text.InputType.TYPE_CLASS_TEXT) {
        input = BufferInputConnection(text)
        val info = EditorInfo().apply {
            this.inputType = inputType
            packageName = "com.example.notes"
            fieldId = text.hashCode()
            initialSelStart = text.length
            initialSelEnd = text.length
        }
        act { vm.resetForNewField(info, restarting = false) }
    }

    // --- actions -------------------------------------------------------------------------------

    /** Taps each character of [chars] ("hello world" taps the spacebar for the space). */
    fun type(chars: String) {
        for (c in chars) tap(if (c == ' ') SpecialKeyCode.SPACE else c.code)
    }

    /** A tap on [c], [dx] and [dy] key widths and heights from the key's middle. */
    fun tapAt(c: Char, dx: Float, dy: Float) = act { vm.onKeyTap(c.code, dx, dy) }

    fun tap(code: Int) = act { vm.onKeyTap(code) }
    fun space() = tap(SpecialKeyCode.SPACE)
    fun backspace(times: Int = 1) = repeat(times) { tap(SpecialKeyCode.BACKSPACE) }

    /** Press Backspace and slide left through each of [steps] highlighted steps, then lift
     * ([cancel]: the touch is taken away instead). */
    fun slideFromBackspace(vararg steps: Int, cancel: Boolean = false) {
        act { vm.beginBackspaceSelect() }
        steps.forEach { act { vm.backspaceSelectSteps(it) } }
        act { vm.endBackspaceSelect(delete = !cancel) }
    }

    fun undo() = act { vm.undo() }
    fun swipeUp() = act { vm.onSwipeUp() }
    fun swipeDown() = act { vm.onSwipeDown() }
    fun swipeLeft() = act { vm.onSwipeLeft() }
    fun swipeRight() = act { vm.onSwipeRight() }
    fun pick(word: String) = act { vm.onSuggestionAccepted(word) }
    /** A tap on a next-word guess in the bar, while the word before shows its choices on the keys. */
    fun pickNext(word: String) = act { vm.onNextWordAccepted(word) }
    fun pickEmoji(emoji: String) = act { vm.onEmojiSuggestionAccepted(emoji) }

    /** The user turns the bar to [page] themselves. */
    fun openBarPage(page: dev.omakey.app.keyboard.TopStripTab) = act { vm.selectTopStripTab(page) }

    /** The user puts the cursor at [position] (tapping in the text). */
    fun moveCursor(position: Int) = act { input.setSelection(position, position) }

    /** The user selects [start] to [end] (dragging the handles). */
    fun select(start: Int, end: Int) = act { input.setSelection(start, end) }

    fun pause(ms: Long) { nowMs += ms; settle() }

    // --- what the user sees --------------------------------------------------------------------

    val text: String get() = input.content
    val suggestions: List<String> get() = vm.uiState.value.suggestions
    val shiftOn: Boolean get() = vm.uiState.value.shiftOn
    val barPage: dev.omakey.app.keyboard.TopStripTab get() = vm.uiState.value.topStripTab
    /** Every banner shown so far, in order (each clears itself after a moment). */
    val banners = mutableListOf<String>()

    /** [text] with a | at the cursor, for readable assertions. */
    val withCursor: String get() = text.substring(0, input.cursor) + "|" + text.substring(input.cursor)

    fun close() = scope.cancel()

    // --- plumbing ------------------------------------------------------------------------------

    fun act(block: () -> Unit) {
        nowMs += stepMs
        block()
        settle()
        // What a host app sends after each edit (OmakeyInputMethodService.onUpdateSelection).
        vm.onSelectionChanged(input.cursor, input.cursor + (input.getSelectedText(0)?.length ?: 0), input.composingEnd)
        settle()
    }

    private fun settle() = scheduler.advanceUntilIdle()

    private object NoExtensions : ExtensionRegistry {
        override fun register(extension: OmakeyExtension) = Unit
        override fun unregister(id: String) = Unit
        override fun all(): List<OmakeyExtension> = emptyList()
        override fun getById(id: String): OmakeyExtension? = null
    }

    companion object {
        /** Russian as its pack sets it up, with core's small test model (tiny_russian.bin). */
        val russian: dev.omakey.core.locale.KeyboardLocale by lazy {
            val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "languages/ru_RU").isDirectory }
            val pack = java.nio.file.Files.createTempDirectory("ru_RU").toFile().also { it.deleteOnExit() }
            File(root, "languages/ru_RU").copyRecursively(pack, overwrite = true)
            File(root, "core/src/test/resources/lm/tiny_russian.bin").copyTo(File(pack, "lm.bin"), overwrite = true)
            dev.omakey.core.pack.PackLoader.load(pack)
        }

        /** The shipping English model, mapped once per test JVM, as core's TestLanguageModel does. */
        private val englishModel: LanguageModel by lazy {
            var dir: File? = File("").absoluteFile
            var file: File? = null
            while (dir != null && file == null) {
                file = File(dir, "core/src/main/assets/lm_en_us.bin").takeIf { it.isFile }
                dir = dir.parentFile
            }
            requireNotNull(file) { "core/src/main/assets/lm_en_us.bin not found" }
            LanguageModel.from(FileChannel.open(file.toPath()).use { it.map(FileChannel.MapMode.READ_ONLY, 0, file.length()) })
        }
    }
}

/** core's eval `InMemoryWordDao`, which app tests can't see; same filters as the `@Query`s. */
class InMemoryWordDao : WordDao {
    private val byWord = LinkedHashMap<Pair<String, String>, WordEntity>()
    val pairs = LinkedHashMap<Triple<String, String, String>, dev.omakey.core.db.WordPairEntity>()
    override suspend fun pairs(locale: String) = pairs.values.filter { it.locale == locale }
    override suspend fun pairCount() = pairs.size
    override suspend fun upsertPair(pair: dev.omakey.core.db.WordPairEntity) { pairs[Triple(pair.locale, pair.previous, pair.word)] = pair }
    override suspend fun deletePair(locale: String, previous: String, word: String) { pairs.remove(Triple(locale, previous, word)) }
    override suspend fun deletePairsWith(locale: String, word: String) { pairs.values.removeIf { it.locale == locale && (it.previous == word || it.word == word) } }
    override suspend fun deleteAllPairs() = pairs.clear()
    override suspend fun findExact(locale: String, word: String): WordEntity? = byWord[locale to word]
    override suspend fun upsert(word: WordEntity) { byWord[word.locale to word.word] = word }
    override suspend fun all(): List<WordEntity> = byWord.values.toList()
    override suspend fun count(): Int = byWord.size
    override suspend fun deleteAll() = byWord.clear()
    override suspend fun insertAll(words: List<WordEntity>) = words.forEach { byWord[it.locale to it.word] = it }
    override suspend fun allUserAdded(locale: String): List<WordEntity> = byWord.values.filter { it.isUserAdded && it.locale == locale }
    override suspend fun findAllLearned(query: String, limit: Int): List<WordEntity> =
        byWord.values.filter { it.isUserAdded && it.word.startsWith(query) }.sortedByDescending { it.lastUsedTimestamp }.take(limit)
    override suspend fun delete(locale: String, word: String) { byWord.remove(locale to word) }
    override suspend fun deleteAllUserAdded() { byWord.values.removeIf { it.isUserAdded } }
    override suspend fun setDisplay(locale: String, word: String, display: String?) {
        byWord[locale to word]?.let { byWord[locale to word] = it.copy(display = display) }
    }
    override suspend fun rename(locale: String, oldWord: String, newWord: String) {
        byWord.remove(locale to oldWord)?.let { byWord[locale to newWord] = it.copy(word = newWord) }
    }
}
