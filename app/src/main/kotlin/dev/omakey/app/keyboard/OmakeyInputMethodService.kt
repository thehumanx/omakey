package dev.omakey.app.keyboard

import android.content.ClipboardManager
import android.content.Context
import android.inputmethodservice.InputMethodService
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import dev.omakey.app.keyboard.ui.KeyboardRoot
import dev.omakey.core.clipboard.ClipboardHistoryStore
import dev.omakey.core.clipboard.ClipboardPreferences
import dev.omakey.core.db.ClipboardEntity
import dev.omakey.core.db.OmakeyDatabase
import dev.omakey.core.emoji.EmojiRecentsPreferences
import dev.omakey.core.emoji.EmojiSkinTonePreferences
import dev.omakey.core.feedback.HapticSoundPreferences
import dev.omakey.core.gesture.GesturePreferences
import dev.omakey.core.input.InlineAutofill
import dev.omakey.core.input.InlineChipCollector
import dev.omakey.core.input.TextEditor
import dev.omakey.core.layout.KeyboardPlacement
import dev.omakey.core.locale.LocalePreferences
import dev.omakey.core.locale.LocaleRegistry
import dev.omakey.core.layout.LayoutPreferences
import dev.omakey.core.predict.AutocorrectIndex
import dev.omakey.core.predict.AutocorrectPreferences
import dev.omakey.core.predict.DeferredPredictionEngine
import dev.omakey.core.predict.IncognitoPreferences
import dev.omakey.core.predict.PredictionPreferences
import dev.omakey.core.theme.AccessibilityPreferences
import dev.omakey.core.theme.FontPreferences
import dev.omakey.core.theme.LocalOmakeyTheme
import dev.omakey.core.theme.OmakeyTheme
import dev.omakey.core.theme.ThemeRepository
import dev.omakey.extapi.ClipboardItem
import dev.omakey.extapi.ClipboardRepository
import dev.omakey.extapi.ExtensionContext
import dev.omakey.extapi.TextEditorFacade
import dev.omakey.ext.ClipboardHistoryExtension
import dev.omakey.ext.EmojiPanelExtension
import dev.omakey.ext.LazyExtensionRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * IME entry point. onCreate builds long-lived singletons only (database, prediction engine,
 * extension registry) — layout/gesture/view objects are deferred to onCreateInputView so the
 * service's resident memory stays minimal until a keyboard view actually exists.
 */
class OmakeyInputMethodService :
    InputMethodService(),
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore = ViewModelStore()
    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    override val savedStateRegistry: SavedStateRegistry get() = savedStateRegistryController.savedStateRegistry

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var database: OmakeyDatabase
    private val predictionEngine = DeferredPredictionEngine()
    private lateinit var localeRegistry: LocaleRegistry
    private lateinit var localePreferences: LocalePreferences
    private lateinit var localeManager: LocaleManager
    private lateinit var incognitoPreferences: IncognitoPreferences
    private lateinit var autocorrectIndex: AutocorrectIndex
    private lateinit var autocorrectPreferences: AutocorrectPreferences
    private lateinit var predictionPreferences: PredictionPreferences
    private lateinit var extensionRegistry: LazyExtensionRegistry
    private lateinit var textEditor: TextEditor
    private lateinit var themeRepository: ThemeRepository
    private lateinit var customThemePreferences: dev.omakey.core.theme.CustomThemePreferences
    private lateinit var learnedWordsSignal: dev.omakey.core.predict.LearnedWordsSignal
    private lateinit var subtypeSync: SubtypeSync
    private lateinit var accessibilityPreferences: AccessibilityPreferences
    private lateinit var layoutPreferences: LayoutPreferences
    private lateinit var fontPreferences: FontPreferences
    private lateinit var gesturePreferences: GesturePreferences
    private lateinit var topStripTabPreferences: TopStripTabPreferences
    private lateinit var hapticSoundPreferences: HapticSoundPreferences
    private lateinit var emojiRecentsPreferences: EmojiRecentsPreferences
    private lateinit var emojiSkinTonePreferences: EmojiSkinTonePreferences
    private lateinit var typingStats: dev.omakey.core.stats.TypingStatsPreferences
    private lateinit var typingSlips: dev.omakey.core.stats.TypingSlipsPreferences
    private lateinit var perAppPreferences: dev.omakey.core.apps.PerAppPreferences
    private lateinit var keyboardFeedback: KeyboardFeedback
    private var keyboardViewModel: KeyboardViewModel? = null

    private lateinit var clipboardManager: ClipboardManager
    private lateinit var clipboardPreferences: ClipboardPreferences
    private lateinit var blockedWordsPreferences: dev.omakey.core.predict.BlockedWordsPreferences
    private lateinit var clipboardHistory: ClipboardHistoryStore
    private var lastCapturedClipText: String? = null
    private var lastCapturedClipUri: String? = null
    // Set right before omakey's own Copy/Cut buttons trigger a system clipboard change (see
    // onClipboardCopy below). Reading ClipboardManager.primaryClip is what triggers Android 12+'s
    // "app read your clipboard" toast — skipping that read entirely for a change omakey itself
    // just caused (the text is already known, no read needed) is what avoids firing a second,
    // redundant toast on top of the OS's own unavoidable "Copied to clipboard" one.
    //
    // A deadline rather than a flag, because a flag can go stale: if omakey's Copy produced no
    // change callback (nothing selected, the same text already on the clipboard, a host that
    // ignores the copy action), the flag stayed set and silently swallowed the user's *next real
    // copy* — one of the reasons copies went missing from the history.
    private var suppressClipboardReadUntilMs = 0L
    /** `ClipDescription.getTimestamp()` of the clip last captured, so the catch-up read on every
     * keyboard appearance doesn't re-record a clip it already has. */
    private var lastCapturedClipTimestamp = 0L
    // Real bug, fixed: this used to insert the raw, untrimmed `selectedText()` (e.g. "Select all"
    // on a multi-line field very often selects a trailing newline/whitespace the user never
    // meant to copy), while captureCurrentClipboardIfNew() below trims before comparing/inserting.
    // If the own-copy suppression ever failed to suppress the listener for this same copy (e.g.
    // ClipboardManager delivering more than one change callback for a single setPrimaryClip, a
    // known platform quirk on some OEM builds) the two paths' `lastCapturedClipText` values
    // wouldn't match — trimmed vs untrimmed — so the fallback path's own dedupe check silently
    // failed too, and the same copy landed in the DB twice. Trimming both the same way closes
    // that gap: even if the listener double-fires, the fallback path's dedupe now actually dedupes.
    private val onClipboardCopy: (String) -> Unit = { rawText ->
        val text = rawText.trim()
        if (text.isNotEmpty()) {
            // Set even when the copy won't be recorded: suppression exists to stop the listener
            // re-reading primaryClip for a change omakey itself caused (which fires the OS's "read
            // your clipboard" toast). That read is pointless whether or not we go on to store the
            // text, and skipping the flag while incognito would trade a privacy fix for a spurious
            // toast every time the user copies out of a password field.
            suppressClipboardReadUntilMs = android.os.SystemClock.uptimeMillis() + OWN_COPY_SUPPRESS_MS
            lastCapturedClipText = text
            lastCapturedClipUri = null
            if (clipboardPreferences.settings.value.historyEnabled && !incognitoPreferences.incognito.value) {
                serviceScope.launch { clipboardHistory.recordText(text) }
            }
        }
    }
    private val clipboardListener = ClipboardManager.OnPrimaryClipChangedListener {
        if (android.os.SystemClock.uptimeMillis() < suppressClipboardReadUntilMs) {
            suppressClipboardReadUntilMs = 0L
        } else {
            serviceScope.launch { captureCurrentClipboardIfNew() }
        }
    }

    /**
     * The clipboard's current text, for [KeyboardViewModel]'s Paste button — which commits it
     * itself instead of delegating to the host app, so that the paste can be recorded as a single
     * undo step. Null for an image clip, an empty clip, or a clipboard that can't be read.
     *
     * Unlike [captureCurrentClipboardIfNew], this runs only in direct response to the user tapping
     * Paste on omakey's own toolbar, so omakey is unambiguously the focused IME — which
     * `ClipboardService.showAccessNotificationLocked` exempts from the "pasted from your clipboard"
     * toast. Deliberately *not* trimmed: unlike clipboard-history capture, a paste must reproduce
     * the clip exactly, and the recorded undo step has to match what was actually inserted.
     */
    private fun currentClipboardText(): CharSequence? {
        val clip = clipboardManager.primaryClip?.takeIf { it.itemCount > 0 } ?: return null
        if (clip.description?.hasMimeType("image/*") == true) return null
        return clipText(clip.getItemAt(0))?.takeIf { it.isNotEmpty() }
    }

    /** Shared by [clipboardListener] (fires on every clipboard *change* while the keyboard is on
     * screen) and `ClipboardRepository.captureCurrentClipboard` below (a one-shot catch-up read —
     * see its call site's doc for why that's needed at all). Both just want "look at whatever's
     * on the clipboard right now and capture it if it's new"; the only difference is *when* and
     * *from what coroutine* they're called — this is `suspend` (does the image-copy/DB-insert
     * work directly, no nested `launch`) specifically so the panel-open caller can `await` it
     * finishing before reloading its own list, instead of racing a detached coroutine. */
    private suspend fun captureCurrentClipboardIfNew() {
        val clip = clipboardManager.primaryClip?.takeIf { it.itemCount > 0 } ?: return
        if (!shouldCaptureClip(clip.description)) return
        val clipTimestamp = clip.description?.timestamp ?: 0L
        if (clipTimestamp != 0L && clipTimestamp == lastCapturedClipTimestamp) return
        lastCapturedClipTimestamp = clipTimestamp
        val item = clip.getItemAt(0)
        val imageUri = item.uri?.takeIf { clip.description?.hasMimeType("image/*") == true }
        if (imageUri != null) {
            if (imageUri.toString() == lastCapturedClipUri) return
            lastCapturedClipUri = imageUri.toString()
            lastCapturedClipText = null
            // The clip's content:// URI grant is only guaranteed valid for the moment of capture,
            // not whenever the user later opens the clipboard panel — so the bytes are copied
            // into app-private storage right now, not just the URI referenced.
            val path = copyClipboardImage(imageUri) ?: return
            database.clipboardDao().insert(
                ClipboardEntity(
                    content = "Image",
                    timestamp = System.currentTimeMillis(),
                    contentType = ClipboardEntity.TYPE_IMAGE,
                    imagePath = path,
                ),
            )
            clipboardHistory.trim()
            return
        }
        val text = clipText(item)?.toString()?.trim()
        if (text.isNullOrEmpty() || text == lastCapturedClipText) return
        lastCapturedClipText = text
        lastCapturedClipUri = null
        clipboardHistory.recordText(text)
        // Same gate as the record above (shouldCaptureClip), so the chip never offers a clip
        // history would have refused. The copy time comes from the clip when the system gives it.
        keyboardViewModel?.offerRecentClip(text, if (clipTimestamp != 0L) clipTimestamp else System.currentTimeMillis())
    }

    /**
     * Whether a clip may be written to clipboard history at all. History is a convenience; a
     * plaintext on-device copy of a secret is not a tradeoff a keyboard gets to make on the user's
     * behalf, so both gates here fail closed.
     *
     * Two independent reasons to refuse:
     *
     *  - **The clip is marked sensitive.** Password managers and any app that has thought about it
     *    set `ClipDescription.EXTRA_IS_SENSITIVE` (API 33+) precisely so that keyboards and
     *    clipboard managers don't retain the value. It is a compile-time String constant, so
     *    naming it here is safe on older releases — the extra simply won't be present.
     *  - **Incognito is engaged.** Either the user asked for it, or the focused field is a password
     *    / no-personalised-learning field (`KeyboardViewModel.resetForNewField`).
     *
     * The second gate closes an asymmetry that was live until now and that nobody had decided on:
     * `isSensitiveField()` kept typed passwords out of the *dictionary*, but the clipboard listener
     * ran ungated for the whole time the keyboard was on screen. Typing a password was protected;
     * copying one was not, and it landed in plaintext SQLite retained ~50 entries deep.
     */
    // InlinedApi: EXTRA_IS_SENSITIVE is a `static final String`, so the compiler inlines its value
    // and nothing looks the field up at runtime. On pre-33 devices the lookup simply misses and the
    // clip is treated as non-sensitive — which is the only thing it could be, since no pre-33 app
    // can set the extra in the first place.
    @Suppress("InlinedApi")
    private fun shouldCaptureClip(description: android.content.ClipDescription?): Boolean {
        if (!clipboardPreferences.settings.value.historyEnabled) return false
        if (incognitoPreferences.incognito.value) return false
        val sensitive = description?.extras?.getBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE) == true
        return !sensitive
    }

    /** A content URI for a saved clipboard image, shared through [CLIP_IMAGE_AUTHORITY] (see
     * res/xml/clip_image_paths.xml). Only files inside the clipboard image folder: the provider
     * would refuse anything else anyway, and checking here keeps a bad path from throwing. */
    private fun clipImageUri(imagePath: String): android.net.Uri? {
        val dir = java.io.File(filesDir, dev.omakey.core.clipboard.ClipboardHistoryStore.IMAGES_DIR).canonicalFile
        val file = java.io.File(imagePath).canonicalFile
        if (file.parentFile != dir || !file.isFile) return null
        return runCatching {
            androidx.core.content.FileProvider.getUriForFile(this, packageName + CLIP_IMAGE_AUTHORITY, file)
        }.getOrNull()
    }

    /** The image's real type, read from its header: images are saved as `.png` whatever they were
     * copied as, and a field that only takes PNG or GIF must be told the truth. */
    private fun imageMimeType(imagePath: String): String? {
        val options = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(imagePath, options)
        return options.outMimeType
    }

    private fun copyClipboardImage(uri: android.net.Uri): String? =
        clipboardHistory.saveImage { contentResolver.openInputStream(uri) }

    /** The clip as text. A clip can be a link into another app, read through that app, so reading it
     * can fail in whatever way that app does. */
    private fun clipText(item: android.content.ClipData.Item): CharSequence? =
        runCatching { item.coerceToText(this) }.getOrNull()

    override fun onCreate() {
        super.onCreate()
        // Before any preference is read: fresh installs get the new defaults, updates keep theirs.
        dev.omakey.core.settings.InstallDefaults.apply(applicationContext)
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)

        database = OmakeyDatabase.getInstance(applicationContext)
        // Both are protected system broadcasts, so NOT_EXPORTED still receives them and no other
        // app can send them to us.
        androidx.core.content.ContextCompat.registerReceiver(
            this,
            userPresentReceiver,
            android.content.IntentFilter(android.content.Intent.ACTION_USER_PRESENT).apply {
                addAction(android.content.Intent.ACTION_SCREEN_OFF)
            },
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        incognitoPreferences = IncognitoPreferences(applicationContext)
        autocorrectIndex = AutocorrectIndex()
        autocorrectPreferences = AutocorrectPreferences(applicationContext)
        predictionPreferences = PredictionPreferences(applicationContext)
        textEditor = TextEditor(
            // The emoji search box while it is open (see KeyboardViewModel.searchConnection),
            // otherwise the app's field.
            connectionProvider = { keyboardViewModel?.searchConnection ?: currentInputConnection },
            // Read per call; the manager is created a few lines below, before any input arrives.
            profile = { localeManager.active.value.profile },
        )
        themeRepository = ThemeRepository(applicationContext)
        customThemePreferences = dev.omakey.core.theme.CustomThemePreferences(applicationContext)
        accessibilityPreferences = AccessibilityPreferences(applicationContext)
        layoutPreferences = LayoutPreferences(applicationContext)
        fontPreferences = FontPreferences(applicationContext)
        gesturePreferences = GesturePreferences(applicationContext)
        topStripTabPreferences = TopStripTabPreferences(applicationContext)
        hapticSoundPreferences = HapticSoundPreferences(applicationContext)
        emojiRecentsPreferences = EmojiRecentsPreferences(applicationContext)
        emojiSkinTonePreferences = EmojiSkinTonePreferences(applicationContext)
        typingStats = dev.omakey.core.stats.TypingStatsPreferences(applicationContext)
        typingSlips = dev.omakey.core.stats.TypingSlipsPreferences(applicationContext)
        perAppPreferences = dev.omakey.core.apps.PerAppPreferences(applicationContext)
        keyboardFeedback = VibratorKeyboardFeedback(applicationContext, hapticSoundPreferences)

        // Idempotent (WorkManager's own ExistingPeriodicWorkPolicy.KEEP) — safe to call on every
        // keyboard process start rather than needing its own "already scheduled" bookkeeping. This
        // is what keeps the 12h check running across reboots without a dedicated boot receiver:
        // the IME process restarts the moment the keyboard is used again.
        // Closed immediately: this instance exists only to answer one question at startup, and
        // nothing else in the service holds it. Left open it would sit registered as a change
        // listener on a preference it will never read again.
        val updatePreferences = dev.omakey.core.update.UpdatePreferences(applicationContext)
        if (dev.omakey.app.BuildConfig.SELF_UPDATE && updatePreferences.settings.value.autoCheckEnabled) {
            dev.omakey.app.update.UpdateWorkScheduler.schedule(applicationContext)
        }
        updatePreferences.close()

        // Loads the active language's model, personal vocabulary and key geometry off the main
        // thread, so onCreateInputView is never blocked — the keyboard is typeable immediately and
        // suggestions populate the moment loading finishes. Reloads on every language switch.
        // Shared with Settings, so a pack installed there shows up here without a restart.
        localeRegistry = dev.omakey.app.languages.LanguagePacks.get(applicationContext).registry
        localePreferences = LocalePreferences(applicationContext)
        learnedWordsSignal = dev.omakey.core.predict.LearnedWordsSignal(applicationContext)
        localeManager = LocaleManager(
            context = applicationContext,
            registry = localeRegistry,
            preferences = localePreferences,
            wordDao = database.wordDao(),
            autocorrectIndex = autocorrectIndex,
            predictionEngine = predictionEngine,
            scope = serviceScope,
            learnedWordsChanges = learnedWordsSignal.changes,
            perApp = perAppPreferences,
        )
        subtypeSync = SubtypeSync(this, localeManager, serviceScope).also { it.start() }
        serviceScope.launch {
            // The old dictionary importer tracked its progress here. Left-over state is meaningless
            // now and would otherwise sit in the app's data directory forever.
            applicationContext.getSharedPreferences("omakey_seed_state", Context.MODE_PRIVATE)
                .edit().clear().apply()
        }

        extensionRegistry = LazyExtensionRegistry(contextProvider = ::buildExtensionContext)
        extensionRegistry.registerFactory(ClipboardHistoryExtension().id) { ClipboardHistoryExtension() }
        extensionRegistry.registerFactory(EmojiPanelExtension().id) { EmojiPanelExtension() }

        // NOT registered here — see onStartInputView()/onFinishInputView() below. Registering for
        // the whole service lifetime meant this listener (and the Android 12+ "app read your
        // clipboard" toast it triggers) fired every time *any* app on the device copied anything,
        // even while omakey wasn't visible — surprising and needlessly clipboard-hungry for a
        // keyboard that isn't currently in front of the user.
        clipboardManager = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboardPreferences = ClipboardPreferences(applicationContext)
        blockedWordsPreferences = dev.omakey.core.predict.BlockedWordsPreferences(applicationContext)
        clipboardHistory = ClipboardHistoryStore(applicationContext, database.clipboardDao()) { clipboardPreferences.settings.value.retention }
    }

    private fun buildExtensionContext(): ExtensionContext = object : ExtensionContext {
        // Read per call, not captured: the user can change the tone in Settings while the panel is
        // open, and EmojiSkinTonePreferences' own listener keeps this instance's flow current.
        override fun withSkinTone(emoji: String): String = emojiSkinTonePreferences.tones.apply(emoji)
        override fun skinToneChoices(emoji: String): List<String> = emojiSkinTonePreferences.tones.choices(emoji)
        override fun rememberSkinTone(toned: String) = emojiSkinTonePreferences.rememberToneOf(toned)

        override fun saveAsSnippet(text: String) {
            val intent = android.content.Intent(this@OmakeyInputMethodService, dev.omakey.app.settings.SnippetsActivity::class.java)
                .putExtra(dev.omakey.app.settings.SnippetsActivity.EXTRA_SNIPPET_ID, dev.omakey.app.settings.SnippetsActivity.NEW_SNIPPET)
                .putExtra(
                    dev.omakey.app.settings.SnippetsActivity.EXTRA_PREFILL_TEXT,
                    // Capped here, before the Intent: a multi-megabyte clip overflowed the binder
                    // and crashed the keyboard.
                    text.take(dev.omakey.core.snippets.SnippetRules.MAX_TEXT),
                )
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
            startActivity(intent)
        }

        override val textEditor: TextEditorFacade = object : TextEditorFacade {
            override fun insertImage(imagePath: String): Boolean {
                val uri = clipImageUri(imagePath) ?: return false
                val mime = imageMimeType(imagePath) ?: return false
                val sent = this@OmakeyInputMethodService.textEditor.commitContent(uri, mime, "Copied image", currentInputEditorInfo)
                if (sent) keyboardViewModel?.onContentInserted()
                return sent
            }
        }
        override val clipboardRepository: ClipboardRepository = object : ClipboardRepository {
            override suspend fun recent(limit: Int): List<ClipboardItem> =
                // Expired clips go before the panel lists them, not only at the next copy.
                clipboardHistory.trim().let { database.clipboardDao().recent(limit) }.map {
                    ClipboardItem(
                        id = it.id,
                        content = it.content,
                        timestamp = it.timestamp,
                        pinned = it.pinned,
                        contentType = if (it.contentType == ClipboardEntity.TYPE_IMAGE) {
                            dev.omakey.extapi.ClipboardContentType.IMAGE
                        } else {
                            dev.omakey.extapi.ClipboardContentType.TEXT
                        },
                        imagePath = it.imagePath,
                    )
                }
            override suspend fun pin(id: Long, pinned: Boolean) {
                database.clipboardDao().setPinned(id, pinned)
            }
            override suspend fun delete(id: Long) = clipboardHistory.delete(id)
            override suspend fun captureCurrentClipboard() = captureCurrentClipboardIfNew()
        }
        override val emojiRecents: dev.omakey.extapi.EmojiRecentsRepository = object : dev.omakey.extapi.EmojiRecentsRepository {
            override fun recent(): List<String> = emojiRecentsPreferences.recents.value
            override fun recordUse(emoji: String) = emojiRecentsPreferences.recordUse(emoji)
        }
        override fun requestPanelClose() {
            keyboardViewModel?.extensionHost?.close()
        }
    }

    /** The theme the keyboard last drew with, after Follow-system and system-accent resolution —
     * which only Compose can do — so a password manager's chips can be asked for in the same
     * colours. Written from the composition. */
    @Volatile private var drawnTheme: OmakeyTheme? = null

    /** One for the service's life, like its window: it remembers the look to put back. */
    private val keyboardNavBar by lazy { window?.window?.let(::KeyboardNavBar) }

    /** Gathers each autofill response's chips as they inflate; see [InlineChipCollector]. */
    private val inlineChips = InlineChipCollector<View> { chips -> keyboardViewModel?.setInlineChips(chips) }

    override fun onCreateInputView(): View {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)

        // Compose's WindowRecomposer resolves tree owners from the window's root DecorView, not
        // from the ComposeView itself, so the owners must be attached there too — InputMethodService
        // hosts its content in a separate Dialog-backed window, which has no owners by default.
        window?.window?.decorView?.let { decorView ->
            decorView.setViewTreeLifecycleOwner(this)
            decorView.setViewTreeViewModelStoreOwner(this)
            decorView.setViewTreeSavedStateRegistryOwner(this)
        }

        val viewModel = KeyboardViewModel(
            textEditor = textEditor,
            predictionEngine = predictionEngine,
            predictionReady = predictionEngine.ready,
            autocorrectIndex = autocorrectIndex,
            autocorrectPreferences = autocorrectPreferences,
            predictionPreferences = predictionPreferences,
            incognitoPreferences = incognitoPreferences,
            extensionRegistry = extensionRegistry,
            themeRepository = themeRepository,
            customThemes = { customThemePreferences.themes.value },
            layoutPreferences = layoutPreferences,
            fontPreferences = fontPreferences,
            gesturePreferences = gesturePreferences,
            topStripTabPreferences = topStripTabPreferences,
            scope = serviceScope,
            onClipboardCopy = onClipboardCopy,
            clipboardText = ::currentClipboardText,
            blockedWords = { blockedWordsPreferences.settings.value },
            blockWord = { localeId, word -> blockedWordsPreferences.block(localeId, word) },
            removeWord = { localeId, word -> blockedWordsPreferences.remove(localeId, word) },
            restoreWord = { localeId, word -> blockedWordsPreferences.restore(localeId, word) },
            emojiSkinTone = { emojiSkinTonePreferences.tones },
            typingStats = typingStats,
            typingSlips = typingSlips,
            appRule = { pkg -> perAppPreferences.settings.value.rule(pkg) },
            onAppSeen = ::recordAppSeen,
            localeController = localeManager,
            layouts = localeRegistry.layouts,
            transliterator = { localeManager.transliterator.value },
            snippetRepository = dev.omakey.core.snippets.SnippetRepository(
                database.snippetDao(),
                dev.omakey.core.snippets.KeystoreSecretCipher(),
                wipeFreedSpace = { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { database.checkpointAndTruncate() } } },
            ),
            openSnippetEditor = ::openSnippetEditor,
            isDeviceLockedNow = ::isDeviceLocked,
            ownPackage = packageName,
            loadEmojiSearch = { dev.omakey.core.emoji.EmojiSearch.load(applicationContext, localeManager.active.value.emojiKeywordsFile) },
            recordEmojiUse = { emojiRecentsPreferences.recordUse(it) },
        )
        keyboardViewModel = viewModel
        viewModel.hideKeyboard = { requestHideSelf(0) }
        viewModel.voiceInputAvailable = { VoiceTyping.find(this) != null }
        viewModel.startVoiceInput = { VoiceTyping.switchTo(this) }
        viewModel.openSettings = ::openSettings
        viewModel.setDeviceLocked(isDeviceLocked())

        val composeView = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                val uiState by viewModel.uiState.collectAsState()
                val effectiveTheme = resolveEffectiveTheme(uiState.storedTheme, uiState.useSystemAccent, uiState.themeMode)
                androidx.compose.runtime.SideEffect { drawnTheme = effectiveTheme }
                val navBar = navBarStyle(effectiveTheme, uiState.layoutSettings.placement)
                androidx.compose.runtime.LaunchedEffect(navBar) { keyboardNavBar?.apply(navBar) }
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalOmakeyTheme provides effectiveTheme,
                    dev.omakey.core.theme.LocalKeyboardLayoutMode provides uiState.layoutMode,
                ) {
                    KeyboardRoot(
                        viewModel,
                        accessibilityPreferences,
                        onOpenSettings = ::openSettings,
                        onOpenSetting = ::openSetting,
                        feedback = keyboardFeedback,
                        onKeyboardBoundsChanged = ::onKeyboardBoundsChanged,
                    )
                }
            }
        }
        composeView.setViewTreeLifecycleOwner(this)
        composeView.setViewTreeViewModelStoreOwner(this)
        composeView.setViewTreeSavedStateRegistryOwner(this)
        return composeView
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        keyboardViewModel?.resetForNewField(info, restarting)
        // Re-read on every open: the keyboard can come up over the lock screen (a reply from a
        // notification), where secret snippets must not be offered.
        keyboardViewModel?.setDeviceLocked(isDeviceLocked())
        // One chip at a time: a pack's waits while one for the app itself is due.
        if (!restarting && !offerStoreUpdate()) offerPackUpdate()
        if (::subtypeSync.isInitialized) subtypeSync.onInputViewStarted()
        // Only listens for clipboard changes while the keyboard is actually on screen — see the
        // comment in onCreate() for why this isn't registered for the whole service lifetime.
        // onStartInputView can fire again without a matching onFinishInputView in between (e.g.
        // switching fields within the same app calls this again with restarting = true) —
        // removing any previous registration first keeps exactly one active at a time. Without
        // this, a duplicate registration meant every clipboard change fired the listener twice:
        // the first invocation consumed the copy-suppression flag below and skipped the read,
        // but the second (extra, un-removed) registration didn't see the flag anymore and read
        // primaryClip for real — silently firing the "read your clipboard" toast a second time.
        clipboardManager.removePrimaryClipChangedListener(clipboardListener)
        clipboardManager.addPrimaryClipChangedListener(clipboardListener)
        // Catch up on a copy made while the keyboard was hidden — "Select all" and Copy on a web
        // page, where no text field (so no keyboard, so no listener) is involved. Only the latest
        // clip can be recovered, but that is the one the user just made. Runs while omakey is the
        // keyboard on screen, the same situation the listener reads in, and after
        // resetForNewField so a password field's incognito gate already applies.
        serviceScope.launch { captureCurrentClipboardIfNew() }
    }

    /**
     * Asks for a password manager's login chips (Android 11+ inline autofill), unless the setting
     * is off or the Suggestions page — their only home — is hidden. Returning null is what lets the
     * manager fall back to its own popup.
     */
    @androidx.annotation.RequiresApi(android.os.Build.VERSION_CODES.R)
    override fun onCreateInlineSuggestionsRequest(uiExtras: android.os.Bundle): android.view.inputmethod.InlineSuggestionsRequest? {
        val strip = topStripTabPreferences.settings.value
        val ask = InlineAutofill.shouldRequest(
            android.os.Build.VERSION.SDK_INT,
            enabled = strip.autofillSuggestions,
            suggestionsPageShown = TopStripTab.SUGGESTIONS in strip.pages(layoutPreferences.settings.value.numberRow),
        )
        if (!ask) return null
        // Before the keyboard has drawn once there is no resolved theme yet, so resolve the user's
        // choice here the same way the keyboard will. This used to fall back to plain Light/Dark
        // by system mode, which styled the chips for the wrong theme whenever the user had picked
        // a fixed preset against the system (Dark on a light phone), Accent, or a custom theme.
        val theme = drawnTheme ?: resolveTheme(
            context = this,
            stored = themeRepository.currentTheme.value,
            useSystemAccent = themeRepository.useSystemAccent.value,
            systemDark = isNightMode(),
            mode = themeRepository.themeMode.value,
        )
        // The same rule the suggestion bar draws its buttons by (SuggestionBarButtons), so the
        // chips get exactly the room the buttons leave.
        val state = keyboardViewModel?.uiState?.value
        val buttons = dev.omakey.core.layout.SuggestionBarButtons.count(
            languageCount = state?.languages?.switchTargets() ?: 0,
            emojiSlotKey = state?.layoutSettings?.emojiSlotKey ?: dev.omakey.core.layout.EMOJI_SLOT_DEFAULT,
            swipeSpacebarForLanguage = state?.gestureSettings?.swipeSpacebarForLanguage ?: false,
            // Same test KeyboardRoot uses for accessible mode, where swipes are off.
            gesturesActive = !accessibilityPreferences.forceAccessibleMode.value &&
                getSystemService(android.view.accessibility.AccessibilityManager::class.java)?.isTouchExplorationEnabled != true,
            choice = state?.layoutSettings?.barButton ?: dev.omakey.core.layout.BarButton.LANGUAGE,
            voiceAvailable = state?.voiceAvailable ?: false,
        )
        return InlineAutofillStyle.request(
            this, theme, stripWidthPx(), buttons,
            gridMode = state?.layoutMode == dev.omakey.core.theme.LayoutMode.GRID,
        )
    }

    /** The chips for the focused field, inflated in the response's order with pinned ones last.
     * An empty response clears them. */
    @androidx.annotation.RequiresApi(android.os.Build.VERSION_CODES.R)
    override fun onInlineSuggestionsResponse(response: android.view.inputmethod.InlineSuggestionsResponse): Boolean {
        val suggestions = InlineAutofill.pinnedLast(response.inlineSuggestions) { it.info.isPinned }
        val batch = inlineChips.start(suggestions.size)
        val size = InlineAutofillStyle.chipSize(this)
        suggestions.forEachIndexed { index, suggestion ->
            try {
                suggestion.inflate(this, size, mainExecutor) { view -> batch.deliver(index, view) }
            } catch (e: IllegalArgumentException) {
                // A size the service's spec doesn't allow: that chip is left out, not the rest.
                batch.deliver(index, null)
            }
        }
        return true
    }

    /** How wide the suggestion strip is, in px on this phone: the keyboard as last laid out
     * (floating and one-handed are narrower than the screen), less the edge gutters when those are
     * on. Never wider than the screen is now: right after a rotation to portrait the last layout
     * can still be the landscape one. Before the first layout, the screen width. */
    private fun stripWidthPx(): Int {
        val screen = resources.displayMetrics.widthPixels
        val width = keyboardBounds?.width()?.takeIf { it > 0 }?.coerceAtMost(screen) ?: screen
        val gutters = if (layoutPreferences.settings.value.edgePadding) {
            (2 * dev.omakey.core.layout.LayoutSettings.EDGE_PADDING_DP * resources.displayMetrics.density).toInt()
        } else {
            0
        }
        return width - gutters
    }

    private fun isNightMode(): Boolean =
        (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES

    /** Remembers the app a field opened in, with its name as this keyboard can read it now
     * (Settings may not be able to: Android 11 package visibility). Skipped when it's already the
     * most recent, so moving between fields of one app costs nothing. */
    private fun recordAppSeen(packageName: String) {
        if (perAppPreferences.settings.value.seen.firstOrNull()?.packageName == packageName) return
        val label = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString()
        }.getOrDefault("")
        perAppPreferences.recordSeen(packageName, label)
    }

    override fun onFinishInput() {
        super.onFinishInput()
        // The chips belonged to the field being left; a new field gets its own response.
        inlineChips.clear()
        // Typing statistics are batched in memory; leaving a field writes them.
        if (::typingStats.isInitialized) typingStats.flush()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        keyboardViewModel?.dismissUpdate()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        clipboardManager.removePrimaryClipChangedListener(clipboardListener)
    }

    // Fires for every selection/cursor change regardless of cause — our own commits, a tap
    // elsewhere in the text, arrow-key navigation, autofill. KeyboardViewModel.onCursorMoved()
    // cheaply no-ops for the ordinary "cursor is right where our own typing left it" case, so
    // this doesn't need to filter out our own edits before forwarding.
    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        keyboardViewModel?.onSelectionChanged(newSelStart, newSelEnd, candidatesEnd)
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onCurrentInputMethodSubtypeChanged(newSubtype: android.view.inputmethod.InputMethodSubtype?) {
        super.onCurrentInputMethodSubtypeChanged(newSubtype)
        if (::subtypeSync.isInitialized) subtypeSync.onSystemSubtypeChanged(newSubtype)
    }

    /**
     * Where the keyboard itself is, in window coordinates — reported by `KeyboardRoot` on every
     * layout pass. Only consulted while floating.
     *
     * A plain field, read by [onComputeInsets] whenever the framework next recomputes insets rather
     * than pushed at it. There is no public "insets are stale, recompute now" call; the framework
     * recomputes on its own layout/draw pass, which a Compose layout change triggers anyway. The
     * cost is that a drag can be one frame ahead of the touchable region — invisible in practice,
     * and far better than trying to force a recomputation from inside a layout pass, which is how
     * layout loops start.
     */
    @Volatile private var keyboardBounds: android.graphics.Rect? = null

    private fun onKeyboardBoundsChanged(bounds: androidx.compose.ui.geometry.Rect) {
        val left = bounds.left.toInt()
        val top = bounds.top.toInt()
        val right = bounds.right.toInt()
        val bottom = bounds.bottom.toInt()
        // Called from onGloballyPositioned, so it fires on every layout pass — which during a drag
        // is every frame. Comparing before allocating keeps a moved keyboard from producing a new
        // Rect sixty times a second for the garbage collector, and makes the common case (a layout
        // pass that didn't move anything) free.
        val current = keyboardBounds
        if (current != null && current.left == left && current.top == top &&
            current.right == right && current.bottom == bottom
        ) {
            return
        }
        keyboardBounds = android.graphics.Rect(left, top, right, bottom)
        // onComputeInsets only runs on a window layout pass, and moving the keyboard inside Compose
        // doesn't trigger one — so after a drag the touchable region stayed where the keyboard used
        // to be, and taps at its new position fell through to the app. One layout request, posted
        // and coalesced, once the bounds stop changing; not one per frame of the drag.
        insetsHandler.removeCallbacks(requestInsetsUpdate)
        insetsHandler.postDelayed(requestInsetsUpdate, INSETS_SETTLE_MS)
    }

    private val insetsHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val requestInsetsUpdate = Runnable { window?.window?.decorView?.requestLayout() }

    /**
     * Makes floating mode possible, and does nothing in any other placement.
     *
     * Two separate things have to be arranged, and they are easy to confuse:
     *
     *  - **The app must not be pushed up.** `contentTopInsets`/`visibleTopInsets` are what the host
     *    app resizes around. Setting both to the input view's full height says "the IME occupies no
     *    space at the bottom", so the app lays out as if no keyboard were showing — which is the
     *    point of floating, since the keyboard may be nowhere near the bottom.
     *  - **Touches outside the keyboard must reach the app.** By default the whole IME window
     *    swallows them, which for a floating keyboard means a large invisible dead zone.
     *    `TOUCHABLE_INSETS_REGION` plus a `touchableRegion` of exactly the keyboard's own rectangle
     *    limits us to what we actually draw.
     *
     * Falls back to the default behaviour whenever bounds haven't been reported yet — a floating
     * keyboard that is briefly fully touchable is recoverable; one that is briefly *untouchable* is
     * a keyboard the user cannot type on.
     *
     * Known limitation: a host app that ignores `contentTopInsets` will still resize around us.
     * There is nothing an IME can do about that, and every floating keyboard has the same gap.
     */
    override fun onComputeInsets(outInsets: Insets) {
        super.onComputeInsets(outInsets)
        val bounds = keyboardBounds ?: return
        val decor = window?.window?.decorView ?: return
        val viewHeight = decor.height
        if (layoutPreferences.settings.value.placement != KeyboardPlacement.FLOATING) {
            // Docked and one-handed: the window has clear space above the keys for popups
            // (POPUP_HEADROOM_DP). The app is told the keyboard starts at the keys, and only the
            // keyboard's full-width band takes touches, so that space never covers or blocks it.
            val top = bounds.top.coerceIn(0, viewHeight)
            outInsets.contentTopInsets = top
            outInsets.visibleTopInsets = top
            outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_REGION
            outInsets.touchableRegion.set(0, top, decor.width, viewHeight)
            return
        }
        outInsets.contentTopInsets = viewHeight
        outInsets.visibleTopInsets = viewHeight
        outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_REGION
        outInsets.touchableRegion.set(bounds)
    }

    private fun isDeviceLocked(): Boolean =
        (getSystemService(android.content.Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager)?.isDeviceLocked ?: false

    /**
     * Lock state while the keyboard may stay up across it (an app shown over the lock screen keeps
     * its input session through the power button, so onStartInputView doesn't run again). Screen
     * off: hide secrets. Unlocked: offer them again.
     */
    private val userPresentReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: android.content.Intent?) {
            when (intent?.action) {
                android.content.Intent.ACTION_SCREEN_OFF -> keyboardViewModel?.setDeviceLocked(true)
                android.content.Intent.ACTION_USER_PRESENT -> keyboardViewModel?.setDeviceLocked(isDeviceLocked())
            }
        }
    }

    /** A snippet's edit form ([id] null: a new one), in omakey's own non-exported screen. */
    private fun openSnippetEditor(id: Long?) {
        val intent = android.content.Intent(this, dev.omakey.app.settings.SnippetsActivity::class.java)
            .putExtra(dev.omakey.app.settings.SnippetsActivity.EXTRA_SNIPPET_ID, id ?: dev.omakey.app.settings.SnippetsActivity.NEW_SNIPPET)
            // CLEAR_TASK: a form left open (Home pressed) is replaced rather than piling up in
            // hidden tasks each time a chip is long-pressed.
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
        startActivity(intent)
    }

    /** Play build only: the sideload build checks GitHub instead. */
    private val storeUpdatePreferences by lazy(LazyThreadSafetyMode.NONE) {
        if (dev.omakey.app.BuildConfig.SELF_UPDATE) null else dev.omakey.core.update.StoreUpdatePreferences(applicationContext)
    }
    private var storeUpdateCheck: kotlinx.coroutines.Job? = null

    /**
     * The keyboard opened: shows the update chip if one is due, and asks Play once a day. An answer
     * is used the next time the keyboard opens, so the chip never pops in while someone is typing.
     * Returns whether the chip was due.
     */
    private fun offerStoreUpdate(): Boolean {
        val stored = storeUpdatePreferences ?: return false
        val installed = dev.omakey.app.BuildConfig.VERSION_CODE
        val now = System.currentTimeMillis()
        val due = dev.omakey.core.update.StoreUpdateNotice.shouldOffer(stored.state.value, installed, now)
        if (due) {
            keyboardViewModel?.offerUpdate(UpdateOffer.APP) { visibleMs, tapped ->
                stored.save(
                    dev.omakey.core.update.StoreUpdateNotice.afterShown(stored.state.value, visibleMs, tapped, System.currentTimeMillis()),
                )
                if (tapped) dev.omakey.app.settings.openPlayListing(this)
            }
        }
        if (storeUpdateCheck?.isActive == true || !dev.omakey.core.update.StoreUpdateNotice.checkDue(stored.state.value, now)) return due
        storeUpdateCheck = serviceScope.launch {
            val found = dev.omakey.app.update.StoreUpdate.check(applicationContext)
            stored.save(
                dev.omakey.core.update.StoreUpdateNotice.afterCheck(stored.state.value, installed, found, System.currentTimeMillis()),
            )
        }
        return due
    }

    private val packUpdatePreferences by lazy(LazyThreadSafetyMode.NONE) { dev.omakey.core.pack.PackUpdatePreferences(applicationContext) }

    /** The keyboard opened: says so if a language in use has a newer pack ([dev.omakey.core.pack.PackUpdates]). */
    private fun offerPackUpdate() {
        val enabled = localePreferences.settings.value.enabledIds
        val updates = dev.omakey.app.languages.LanguagePacks.get(this).updates.value.filter { it.id in enabled }
        if (!dev.omakey.core.pack.PackUpdateNotice.shouldOffer(packUpdatePreferences.state.value, updates)) return
        keyboardViewModel?.offerUpdate(UpdateOffer.LANGUAGE_PACK) { visibleMs, tapped ->
            packUpdatePreferences.save(
                dev.omakey.core.pack.PackUpdateNotice.afterShown(packUpdatePreferences.state.value, updates, visibleMs, tapped),
            )
            if (tapped) openSetting("page:LANGUAGES")
        }
    }

    private fun openSettings() {
        val intent = android.content.Intent(this, dev.omakey.app.settings.SettingsActivity::class.java)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(intent)
    }

    /** Settings opened at one setting ([target]: `key:…` or `page:…`). CLEAR_TASK so it opens
     * there even when Settings was left open on another page. */
    private fun openSetting(target: String) {
        val intent = android.content.Intent(this, dev.omakey.app.settings.SettingsActivity::class.java)
            .putExtra(dev.omakey.app.settings.SettingsActivity.EXTRA_OPEN, target)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
        startActivity(intent)
    }

    /**
     * Back steps out of the keyboard's own panels (language → quick access → keys) before it hides
     * the keyboard. Consuming the down event is enough: the framework only hides the IME on a back
     * key-up whose down it was tracking, and nothing starts tracking when this returns true.
     */
    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent): Boolean {
        if (keyCode == android.view.KeyEvent.KEYCODE_BACK && isInputViewShown &&
            keyboardViewModel?.onBackPressed() == true
        ) {
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    // A crafted theme's paintings are the keyboard's largest allocations: give them back when the
    // system asks, which also lets one that failed to decode for lack of memory be tried again.
    @Suppress("DEPRECATION") // ComponentCallbacks2.onTrimMemory(Int) is the API on every supported version.
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        dev.omakey.app.keyboard.ui.BackdropImages.onTrimMemory()
    }

    override fun onDestroy() {
        insetsHandler.removeCallbacks(requestInsetsUpdate)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        clipboardManager.removePrimaryClipChangedListener(clipboardListener)
        runCatching { unregisterReceiver(userPresentReceiver) }
        (keyboardFeedback as? VibratorKeyboardFeedback)?.release()
        // Symmetry with the registrations in onCreate. Not strictly required — SharedPreferences
        // holds listeners weakly, which is why nothing broke while nothing anywhere unregistered —
        // but "we rely on an implementation detail nobody chose to rely on" is a worse position
        // than releasing what we took, and the service has a definite end of life to do it at.
        incognitoPreferences.close()
        localePreferences.close()
        clipboardPreferences.close()
        blockedWordsPreferences.close()
        autocorrectPreferences.close()
        predictionPreferences.close()
        themeRepository.close()
        customThemePreferences.close()
        learnedWordsSignal.close()
        accessibilityPreferences.close()
        layoutPreferences.close()
        fontPreferences.close()
        gesturePreferences.close()
        topStripTabPreferences.close()
        hapticSoundPreferences.close()
        emojiRecentsPreferences.close()
        emojiSkinTonePreferences.close()
        if (::typingStats.isInitialized) { typingStats.flush(); typingStats.close() }
        if (::typingSlips.isInitialized) typingSlips.close()
        if (::perAppPreferences.isInitialized) perAppPreferences.close()
        storeUpdatePreferences?.close()
        packUpdatePreferences.close()
        serviceScope.cancel()
        super.onDestroy()
    }

    private companion object {
        /** Long enough for the system to deliver the change callback for omakey's own Copy/Cut,
         * short enough that it can never swallow a copy the user makes afterwards. */
        const val OWN_COPY_SUPPRESS_MS = 1_000L
        const val INSETS_SETTLE_MS = 60L
        /** Appended to the package name; must match the provider in AndroidManifest.xml. */
        const val CLIP_IMAGE_AUTHORITY = ".clipimages"
        /** Ceiling on a single copied clipboard image. Generous enough for any screenshot or photo
         * a user would plausibly paste, small enough that 50 of them is a bounded amount of
         * app-private storage rather than an open-ended one. */
        const val MAX_CLIPBOARD_IMAGE_BYTES = 8L * 1024 * 1024
    }
}

