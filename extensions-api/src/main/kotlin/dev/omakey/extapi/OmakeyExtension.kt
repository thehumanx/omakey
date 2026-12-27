package dev.omakey.extapi

import androidx.compose.runtime.Composable

/** [Emoji] is the only variant because it is the only one anything uses. A `VectorResource(resId)`
 * case existed here unused, which both claimed a capability the host had no code to render and
 * coupled this module to Android resource ids for no caller's benefit. */
sealed interface ExtensionIcon {
    data class Emoji(val glyph: String) : ExtensionIcon
}

/**
 * A restricted subset of TextEditor exposed to extensions. Extensions never get raw
 * InputConnection or the full TextEditor, which enforces least-privilege: an extension can put
 * text in and take text out, and cannot inspect the field, read surrounding text, or move the
 * cursor.
 *
 * This interface was described as "the natural seed of an eventual IPC boundary if third-party
 * extension APKs are supported later". It is not, and saying so was setting up a future that the
 * API's own shape rules out — see [OmakeyExtension.PanelContent]. The least-privilege argument
 * stands entirely on its own and is the real reason this exists.
 */
interface TextEditorFacade {
    // Text goes through [ExtensionHost.insertText] and [ExtensionHost.deleteBackward], which keep
    // undo and the suggestion strip right. The facade had its own raw insertText/deleteBackward
    // too; nothing used them, and a second way in was one that skipped both.

    /** Hands the image saved at [imagePath] (a [ClipboardItem.imagePath]) to the field, the way a
     * chat app receives a sticker. False when the field doesn't take images or the file is gone;
     * nothing is inserted then. */
    fun insertImage(imagePath: String): Boolean = false
}

interface ClipboardRepository {
    suspend fun recent(limit: Int = 50): List<ClipboardItem>
    suspend fun pin(id: Long, pinned: Boolean)
    suspend fun delete(id: Long)

    /** One-shot catch-up read of whatever's on the system clipboard right now, capturing it if
     * it's new. Call before [recent] when opening the clipboard panel, so content copied while
     * the keyboard wasn't on screen (the common case for images) is guaranteed present. */
    suspend fun captureCurrentClipboard()
}

enum class ClipboardContentType { TEXT, IMAGE }

data class ClipboardItem(
    val id: Long,
    val content: String,
    val timestamp: Long,
    val pinned: Boolean,
    val contentType: ClipboardContentType = ClipboardContentType.TEXT,
    /** Set only when [contentType] is [ClipboardContentType.IMAGE] — an app-private file path
     * (never a `content://` URI; those aren't guaranteed readable after the moment of capture). */
    val imagePath: String? = null,
)

interface EmojiRecentsRepository {
    /** Most-recently-used emoji first. */
    fun recent(): List<String>
    fun recordUse(emoji: String)
}

interface ExtensionContext {
    val textEditor: TextEditorFacade
    val clipboardRepository: ClipboardRepository
    val emojiRecents: EmojiRecentsRepository

    /** Opens omakey's new-snippet form with [text] filled in (clipboard "Save as snippet"). A
     * no-op by default, so a context without snippets needs nothing. */
    fun saveAsSnippet(text: String) {}

    /**
     * [emoji] rendered in whatever skin tone the user picked in Settings, or unchanged if it
     * doesn't support tone selection.
     *
     * A function rather than the tone value itself, so the Unicode rules (which modifiers exist,
     * which emoji accept one, stripping before re-applying) live in one place instead of being
     * copied into every extension that shows an emoji.
     *
     * This used to be justified as preserving a "depends on nothing but the Kotlin stdlib"
     * boundary. That boundary does not exist — this module pulls in the Compose BOM and
     * `androidx.compose.ui`, in this very file. The design is still right, for the plainer reason
     * above: exposing the enum would mean either depending on `core` (which would drag Room and
     * kotlinx-serialization in behind it) or duplicating the tone rules per extension.
     *
     * Call it for display *and* for insertion, so what the user taps is what they get.
     */
    fun withSkinTone(emoji: String): String

    /** [emoji] in each skin tone (default first), for a hold-to-pick row; empty when it takes
     * none. Defaults to none, so an extension host that doesn't support it shows no picker. */
    fun skinToneChoices(emoji: String): List<String> = emptyList()

    /** The user picked [toned] from [skinToneChoices]: use that tone for this emoji from now on. */
    fun rememberSkinTone(toned: String) {}

    fun requestPanelClose()
}

interface ExtensionHost {
    fun insertText(text: String)
    fun close()

    /** One press of the keyboard's own backspace: a selection goes whole, an emoji goes whole, and
     * undo can bring it back. Returns whether there is still something to delete, so a held
     * backspace knows when to stop. */
    fun deleteBackward(): Boolean = false

    /** The keyboard's key-press vibration and sound, as the user set them. Call it on every tap a
     * panel handles, so a panel feels like the keys around it. */
    fun keyFeedback() {}

    /** Feedback for a tap that types (an emoji, a clipboard paste): sounds like a key. */
    fun typingFeedback() = keyFeedback()

    /** Feedback for a backspace the panel handles. [repeat] counts held repeats (1, 2, …), which
     * get lighter and quieter so a hold never builds into a buzz. */
    fun backspaceFeedback(repeat: Int = 0) = keyFeedback()

    /** How long a held backspace waits before repeating, and the time between repeats after
     * that, in milliseconds — the user's own settings, so a panel's backspace matches the keys'. */
    val backspaceRepeatDelayMs: Long get() = 400L
    val backspaceRepeatIntervalMs: Long get() = 60L

    /** Feedback for a panel closing. Call it instead of [keyFeedback] right before [close], so a
     * close is one sound, not a tap and a close. */
    fun closeFeedback() = keyFeedback()

    /** Swaps the panel for the letter keys with an emoji search bar above them: what is typed
     * goes into the search, not the app, until the search is closed. The emoji panel's search box
     * calls it. A no-op by default. */
    fun openEmojiSearch() {}

    /** The clipboard panel's list, each time it changes: what the search button in the bar above the
     * panel looks through. The button shows only while there is text in it. Default: nothing. */
    fun clipboardItemsShown(items: List<ClipboardItem>) {}
}

/**
 * Contract for a keyboard extension (clipboard history, emoji panel, etc). Rendered into a fixed
 * panel slot above the key rows, never an arbitrary overlay, so touch regions stay predictable and
 * don't fight the gesture engine.
 *
 * ### This module is an internal seam, not a plugin SDK
 *
 * Worth stating plainly, because the opposite was previously written down here and in AGENTS.md.
 * [PanelContent] is a `@Composable`, and a composable cannot cross a process boundary — so
 * third-party extension APKs are not reachable from this design at all, however the rest of the
 * API is shaped. Supporting them would mean replacing this function with something serialisable
 * (`RemoteViews`, a declarative description, or a hosted surface), which is a redesign of the
 * central interface rather than an extension of it.
 *
 * The module still earns its place: it keeps the built-in extensions from reaching into
 * `KeyboardViewModel` or `TextEditor` directly, and that constraint is what [TextEditorFacade] and
 * [ClipboardRepository] enforce. Judge it as that, and do not add API surface whose only
 * justification is a future IPC boundary.
 */
interface OmakeyExtension {
    val id: String
    val displayName: String
    val icon: ExtensionIcon

    fun onAttach(context: ExtensionContext)
    fun onDetach()

    @Composable
    fun PanelContent(host: ExtensionHost)
}

interface ExtensionRegistry {
    fun register(extension: OmakeyExtension)
    fun unregister(id: String)
    fun all(): List<OmakeyExtension>
    fun getById(id: String): OmakeyExtension?
}
