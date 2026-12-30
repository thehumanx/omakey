package dev.omakey.core.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

/**
 * The `words` table now holds **only** words the user taught the keyboard. The bundled 60k
 * dictionary and 120k bigram corpus used to be seeded into SQLite row by row on first run and then
 * queried on every keystroke; both now live in the memory-mapped `assets/lm_en_us.bin` read by
 * [dev.omakey.core.predict.lm.LanguageModel], which needs no import step and no query.
 *
 * What remains here is the part Room is actually good at: a small mutable set of user data that
 * has to survive a reinstall of the process, and which the Settings "Learned words" screen edits.
 */
@Dao
interface WordDao {
    @Query("SELECT * FROM words WHERE locale = :locale AND word = :word LIMIT 1")
    suspend fun findExact(locale: String, word: String): WordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(word: WordEntity)

    /** Loaded into [dev.omakey.core.predict.PersonalLanguageModel] for the active language. */
    /** Every row, every language: for backups (core/backup). */
    @Query("SELECT * FROM words")
    suspend fun all(): List<WordEntity>

    @Query("SELECT COUNT(*) FROM words")
    suspend fun count(): Int

    @Query("DELETE FROM words")
    suspend fun deleteAll()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(words: List<WordEntity>)

    @Query("SELECT * FROM words WHERE isUserAdded = 1 AND locale = :locale")
    suspend fun allUserAdded(locale: String): List<WordEntity>

    /**
     * Backs the Settings "Learned words" screen: **every** word the keyboard has stored for the
     * user, newest-used first, optionally filtered — including typed words not yet used enough to
     * be trusted, which the screen marks as still learning. It used to list only trusted words
     * (saved, or typed [dev.omakey.core.predict.PersonalLanguageModel.IMPLICIT_TRUST_THRESHOLD]
     * times), which made it say 0 while a backup counted 37: the rest are real stored data the
     * user should be able to see and remove (developer, 2026-12-10). Provisional words are still
     * stored because the count has to survive restarts; [allUserAdded] reloads them.
     */
    @Query(
        "SELECT * FROM words WHERE isUserAdded = 1 AND word LIKE :query || '%' " +
            "ORDER BY lastUsedTimestamp DESC LIMIT :limit",
    )
    suspend fun findAllLearned(query: String = "", limit: Int = 1000): List<WordEntity>

    /** Settings "Learned words" screen's delete action. Only affects Room — a running IME's
     * in-memory `PersonalLanguageModel` isn't live-notified, so a forgotten word stops being protected
     * from autocorrect the next time the keyboard process starts, not necessarily instantly. */
    @Query("DELETE FROM words WHERE locale = :locale AND word = :word")
    suspend fun delete(locale: String, word: String)

    /** "Delete all" on the same screen — every language. */
    @Query("DELETE FROM words WHERE isUserAdded = 1")
    suspend fun deleteAllUserAdded()

    // --- which word follows which (WordPairEntity) ---

    @Query("SELECT * FROM word_pairs WHERE locale = :locale")
    suspend fun pairs(locale: String): List<WordPairEntity>

    @Query("SELECT COUNT(*) FROM word_pairs")
    suspend fun pairCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPair(pair: WordPairEntity)

    @Query("DELETE FROM word_pairs WHERE locale = :locale AND previous = :previous AND word = :word")
    suspend fun deletePair(locale: String, previous: String, word: String)

    @Query("DELETE FROM word_pairs WHERE locale = :locale AND (previous = :word OR word = :word)")
    suspend fun deletePairsWith(locale: String, word: String)

    @Query("DELETE FROM word_pairs")
    suspend fun deleteAllPairs()

    /** Removes a learned word for good: the word, and every pair it is in. */
    @Transaction
    suspend fun forget(locale: String, word: String) {
        delete(locale, word)
        deletePairsWith(locale, word)
    }

    /** Removes everything learned from typing, in every language. */
    @Transaction
    suspend fun forgetEverything() {
        deleteAllUserAdded()
        deleteAllPairs()
    }

    /** Same screen's "Edit" action — a plain rename, preferred over delete+upsert since it
     * preserves the row's existing frequency/lastUsedTimestamp instead of resetting them. */
    @Query("UPDATE words SET word = :newWord WHERE locale = :locale AND word = :oldWord")
    suspend fun rename(locale: String, oldWord: String, newWord: String)

    /** Settings' "Edit" when only the capitals changed: the word stays, its spelling changes
     * ([WordEntity.display]; null clears it). */
    @Query("UPDATE words SET display = :display WHERE locale = :locale AND word = :word")
    suspend fun setDisplay(locale: String, word: String, display: String?)

    /**
     * Settings' "Edit": renames [oldWord] to [newWord] (spelled [display]), merging into [newWord]'s row when that word
     * is already learned ([LearnedWordEdits.merge]) instead of hitting the (locale, word) primary
     * key — which is what used to crash the screen. One transaction, so a crash midway can't lose
     * the word.
     */
    @Transaction
    suspend fun renameOrMerge(locale: String, oldWord: String, newWord: String, display: String?) {
        if (oldWord == newWord) {
            setDisplay(locale, oldWord, display)
            return
        }
        val old = findExact(locale, oldWord) ?: return
        val existing = findExact(locale, newWord)
        forget(locale, oldWord)
        upsert(LearnedWordEdits.merge(old, existing, newWord, display))
    }
}

@Dao
interface ClipboardDao {
    @Query("SELECT * FROM clipboard_history ORDER BY pinned DESC, timestamp DESC LIMIT :limit")
    suspend fun recent(limit: Int = 50): List<ClipboardEntity>

    /** Every row, oldest first: for backups (core/backup). */
    @Query("SELECT * FROM clipboard_history ORDER BY timestamp")
    suspend fun all(): List<ClipboardEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(entries: List<ClipboardEntity>)

    @Query("SELECT * FROM clipboard_history WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): ClipboardEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entry: ClipboardEntity)

    /** Moves text already in the history to the top instead of storing it twice; returns how many
     * rows matched (0 = not there yet, insert it). */
    @Query("UPDATE clipboard_history SET timestamp = :timestamp WHERE contentType = 'text' AND content = :content")
    suspend fun touchText(content: String, timestamp: Long): Int

    /** Pinning an item exempts it from [trimUnpinned] and floats it to the top of [recent]. */
    @Query("UPDATE clipboard_history SET pinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean)

    /**
     * Keeps the [keep] newest **unpinned** entries and deletes the rest; pinned entries are never
     * deleted and don't count against the cap.
     *
     * The inner query filters on `pinned = 0` too. Without that, pinned items occupied slots in the
     * keep-window, so pinning enough of them would start evicting unpinned history immediately —
     * unnoticeable while nothing could set the flag, and wrong the moment something could.
     */
    @Query("DELETE FROM clipboard_history WHERE pinned = 0 AND id NOT IN " +
        "(SELECT id FROM clipboard_history WHERE pinned = 0 ORDER BY timestamp DESC LIMIT :keep)")
    suspend fun trimUnpinned(keep: Int = 50)

    /** Deletes unpinned entries copied before [cutoff] (epoch ms): the "keep copied items for"
     * setting. Pinned entries stay, as with [trimUnpinned]. */
    @Query("DELETE FROM clipboard_history WHERE pinned = 0 AND timestamp < :cutoff")
    suspend fun deleteUnpinnedOlderThan(cutoff: Long)

    /** Long-press-to-delete on a single clipboard item. Deliberately doesn't also delete the
     * backing image file for [ClipboardEntity.imagePath] here — the caller (which already has to
     * look the entry up to know whether it's an image before showing the delete confirmation)
     * handles that, so this DAO method stays a plain row delete. */
    @Query("DELETE FROM clipboard_history WHERE id = :id")
    suspend fun delete(id: Long)

    /** Backs the explicit "Clear clipboard history" action in Settings. Pinned rows included:
     * exempting them would leave history non-empty right after the user was told it was cleared.
     * Always go through [dev.omakey.core.clipboard.ClipboardHistoryStore.clearAll], which also
     * removes the image files these rows point at. */
    @Query("DELETE FROM clipboard_history")
    suspend fun deleteAll()

    /** Every image file still referenced by a surviving row. Used to reconcile the image directory
     * against the table after a trim: [trimUnpinned] is raw SQL and cannot delete files, so
     * without this every image aged out of the history window would leak its PNG forever. */
    @Query("SELECT imagePath FROM clipboard_history WHERE imagePath IS NOT NULL")
    suspend fun referencedImagePaths(): List<String>
}

/** The `snippets` table, in the user's order. See [SnippetEntity]. */
@Dao
interface SnippetDao {
    @Query("SELECT * FROM snippets ORDER BY position")
    fun observeAll(): kotlinx.coroutines.flow.Flow<List<SnippetEntity>>

    @Query("SELECT * FROM snippets ORDER BY position")
    suspend fun all(): List<SnippetEntity>

    @Query("SELECT * FROM snippets WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): SnippetEntity?

    @Insert
    suspend fun insert(e: SnippetEntity): Long

    /** One transaction (Room runs a list insert as one): an import lands whole or not at all. */
    @Insert
    suspend fun insertAll(list: List<SnippetEntity>)

    @androidx.room.Update
    suspend fun update(e: SnippetEntity)

    @Query("DELETE FROM snippets")
    suspend fun deleteAll()

    @Query("DELETE FROM snippets WHERE id = :id")
    suspend fun delete(id: Long)

    @androidx.room.Update
    suspend fun updateAll(list: List<SnippetEntity>)
}
