package dev.omakey.core.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A word the user taught the keyboard. Since the bundled vocabulary moved to the memory-mapped
 * language model asset, every row here is user data — [isUserAdded] is retained because rows
 * written by older versions (which seeded 60,000 dictionary words into this same table) are
 * deleted by migration 2→3 on the strength of that flag.
 *
 * [frequency] counts the user's own uses and is meaningful only relative to other rows in this
 * table. It is deliberately never compared against the bundled model's probabilities: the previous
 * design did exactly that, in a column where seeded values ran to 60,000, so a word the user saved
 * arrived with a count of 1 and could never outrank one they had never typed.
 */
@Entity(tableName = "words", primaryKeys = ["locale", "word"])
data class WordEntity(
    val word: String,
    /** Decayed use count, scaled by [COUNT_SCALE] so a fractional count survives an `Int` column. */
    val frequency: Int,
    val isUserAdded: Boolean,
    val lastUsedTimestamp: Long,
    /** True when the user saved this deliberately (the swipe-up gesture), false when it was picked
     * up from ordinary typing. Decides whether autocorrect may treat the word as real on sight —
     * see [dev.omakey.core.predict.PersonalLanguageModel], where knowing a word and trusting it are
     * deliberately different things. */
    val explicit: Boolean = true,
    /** Language the word was learned in (a `KeyboardLocale.id`). Part of the key, so "casa"
     * learned in Spanish and the same string typed in English are separate entries and neither
     * language's suggestions are taught by the other (AGENTS.md §66 Phase 4). */
    val locale: String = DEFAULT_LOCALE,
    /** The word as the user saved it ("iPhone", "Bibek"), or null when it has no fixed spelling and
     * follows whatever was typed. [word] stays the lowercase lookup key; this is only how it is
     * written. Set by an explicit save (Settings edit, swipe-up), never by ordinary typing. v6. */
    val display: String? = null,
    /** Where the word came from, a [WordSource]: what groups it on the Learned words screen. Kept
     * next to [explicit] rather than replacing it (dropping a column means rebuilding the table);
     * [explicit] stays true exactly when this is [WordSource.SAVED] or [WordSource.ADDED]. v8. */
    @ColumnInfo(defaultValue = "0")
    val source: Int = if (explicit) WordSource.SAVED else WordSource.TYPED,
) {
    companion object {
        /** Every row that predates per-language data was English; migration 4→5 tags it so. */
        const val DEFAULT_LOCALE = "en_US"

        /** Fixed-point scale for [frequency]. Counts decay continuously, and rounding a count of 1
         * to an integer on every write would quantise the decay away entirely. */
        const val COUNT_SCALE = 100f
    }
}

/** How often the user typed [word] right after [previous], for next-word guesses. See
 * [dev.omakey.core.predict.PersonalPairs]. v10. */
@Entity(tableName = "word_pairs", primaryKeys = ["locale", "previous", "word"])
data class WordPairEntity(
    val locale: String,
    val previous: String,
    val word: String,
    /** Decayed use count, scaled by [WordEntity.COUNT_SCALE]. */
    val frequency: Int,
    val lastUsedTimestamp: Long,
)

@Entity(tableName = "clipboard_history")
data class ClipboardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    // For an image entry, this holds a short human-readable placeholder (e.g. "Image"), not the
    // pixel data — the actual bytes live on disk (see [imagePath]), never in the database.
    val content: String,
    val timestamp: Long,
    val pinned: Boolean = false,
    val contentType: String = TYPE_TEXT,
    // Set only when contentType == TYPE_IMAGE — an app-private file path the image bytes were
    // copied to immediately on capture (see OmakeyInputMethodService's clipboardListener for why:
    // the clipboard's own content:// URI grant isn't guaranteed to still be readable later).
    val imagePath: String? = null,
) {
    companion object {
        const val TYPE_TEXT = "text"
        const val TYPE_IMAGE = "image"
    }
}

/**
 * A snippet the user saved (see [dev.omakey.core.snippets.Snippet]). A secret snippet keeps only
 * [secretCipher] and [secretIv], sealed with a key in the Android Keystore; its [text] is null and
 * its plain text is never written here. [shortcut] is for step 2's short codes, unused before that.
 *
 * User data that can't be regenerated, like the `words` table: changes need a migration.
 */
@Entity(tableName = "snippets")
data class SnippetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String = "",
    val text: String?,
    val secretCipher: ByteArray?,
    val secretIv: ByteArray?,
    val shortcut: String? = null,
    val position: Int,
    val createdAt: Long,
    val updatedAt: Long,
    /** Space expands [shortcut] instead of only offering it (v9; research 3.9). */
    @androidx.room.ColumnInfo(defaultValue = "0") val expandOnSpace: Boolean = false,
) {
    override fun equals(other: Any?): Boolean =
        other is SnippetEntity && id == other.id && name == other.name && text == other.text &&
            secretCipher.contentEqualsOrNull(other.secretCipher) && secretIv.contentEqualsOrNull(other.secretIv) &&
            shortcut == other.shortcut && position == other.position &&
            createdAt == other.createdAt && updatedAt == other.updatedAt && expandOnSpace == other.expandOnSpace

    override fun hashCode(): Int =
        listOf(id, name, text, secretCipher?.contentHashCode(), secretIv?.contentHashCode(), shortcut, position, createdAt, updatedAt, expandOnSpace).hashCode()

    /** No content: a row that ends up in a log must not carry what it holds. */
    override fun toString(): String =
        "SnippetEntity(id=$id, name=$name, secret=${secretCipher != null}, position=$position)"
}

private fun ByteArray?.contentEqualsOrNull(other: ByteArray?): Boolean =
    if (this == null || other == null) this === other else contentEquals(other)
