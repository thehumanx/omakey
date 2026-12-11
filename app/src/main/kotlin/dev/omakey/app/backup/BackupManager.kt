package dev.omakey.app.backup

import android.content.Context
import androidx.room.withTransaction
import dev.omakey.app.BuildConfig
import dev.omakey.app.languages.LanguagePacks
import dev.omakey.core.backup.BackupArchive
import dev.omakey.core.backup.BackupClip
import dev.omakey.core.backup.BackupContents
import dev.omakey.core.backup.BackupData
import dev.omakey.core.backup.BackupManifest
import dev.omakey.core.backup.BackupPack
import dev.omakey.core.backup.BackupPart
import dev.omakey.core.backup.BackupPrefs
import dev.omakey.core.backup.BackupReadResult
import dev.omakey.core.backup.BackupSnippet
import dev.omakey.core.backup.BackupWord
import dev.omakey.core.backup.PrefValue
import dev.omakey.core.backup.RestorePlan
import dev.omakey.core.backup.RestorePlanner
import dev.omakey.core.clipboard.ClipboardHistoryStore
import dev.omakey.core.db.ClipboardEntity
import dev.omakey.core.db.OmakeyDatabase
import dev.omakey.core.db.SnippetEntity
import dev.omakey.core.db.WordEntity
import dev.omakey.core.locale.LocalePreferences
import dev.omakey.core.pack.InvalidPackException
import dev.omakey.core.predict.LearnedWordsSignal
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What a restore couldn't do completely: the Settings sheet shows these afterwards. */
data class RestoreOutcome(val packsSkipped: List<String>, val secretsToReenter: List<String>)

/**
 * Gathers the keyboard into a `.omakey` file and puts a file's parts back
 * (docs/superpowers/specs/2026-12-10-backup-restore-design.md). The file format and the decisions
 * about what a restore does live in core/backup and are unit-tested; this is the Android glue.
 *
 * Preferences are written through the same `SharedPreferences` objects every `*Preferences` class
 * holds (one per name per process), so the open keyboard's listeners see a restore at once.
 */
class BackupManager(
    private val context: Context,
    private val database: OmakeyDatabase,
    private val packs: LanguagePacks,
    private val locales: LocalePreferences,
) {
    private val packRoot = File(context.filesDir, "languages")
    private val imagesDir = File(context.filesDir, ClipboardHistoryStore.IMAGES_DIR)
    private val restoreDir = File(context.cacheDir, "backup-restore")
    private val workDir = File(context.cacheDir, "backup-save")

    /** Detail per part for the backup sheet, counted from this keyboard; null = nothing to save. */
    suspend fun available(): Map<BackupPart, String?> = withContext(Dispatchers.IO) {
        val words = database.wordDao().count()
        val blocked = blockedCount(prefsOf("omakey_blocked_words"))
        val snippets = database.snippetDao().all()
        val clips = database.clipboardDao().all()
        val packIds = installedPacks()
        mapOf(
            BackupPart.SETTINGS to RestorePlanner.settingsDetail(),
            BackupPart.THEMES to RestorePlanner.themesDetail(customThemes()),
            BackupPart.WORDS to if (words + blocked == 0) null else RestorePlanner.wordsDetail(words, blocked),
            BackupPart.SNIPPETS to if (snippets.isEmpty()) null else snippetsDetail(snippets),
            BackupPart.CLIPBOARD to if (clips.isEmpty()) null else RestorePlanner.clipboardDetail(clips.size, clips.count { it.pinned }),
            BackupPart.LANGUAGES to RestorePlanner.languagesDetail(
                packIds.map { displayName(it) },
                packIds.sumOf { id -> File(packRoot, id).walkTopDown().filter { it.isFile }.sumOf { it.length() } },
            ),
        )
    }

    /** False on a keyboard with nothing the user made yet (a fresh install): the heads-up then
     * leaves out "what stays as it is". */
    suspend fun hasOwnData(): Boolean = withContext(Dispatchers.IO) {
        database.wordDao().count() > 0 || database.snippetDao().all().isNotEmpty() ||
            database.clipboardDao().all().isNotEmpty() || customThemes() > 0
    }

    fun displayName(id: String): String = packs.registry[id]?.displayName ?: id

    fun installedPacks(): List<String> =
        packs.installedVersions().keys.filter { it != RestorePlanner.BUILT_IN_LOCALE }.sorted()

    suspend fun backUp(out: OutputStream, parts: Set<BackupPart>) = withContext(Dispatchers.IO) {
        workDir.deleteRecursively()
        workDir.mkdirs()
        try {
            val files = linkedMapOf<String, File>()
            val preferences = parts.associate { part ->
                part.id to BackupPrefs.filesOf(part).associateWith { name ->
                    prefsOf(name).all.mapNotNull { (key, value) -> PrefValue.of(value)?.let { key to it } }.toMap()
                }.filterValues { it.isNotEmpty() }
            }.filterValues { it.isNotEmpty() }
            val words = if (BackupPart.WORDS in parts) database.wordDao().all().map {
                BackupWord(it.word, it.frequency, it.isUserAdded, it.lastUsedTimestamp, it.explicit, it.locale, it.display, it.source)
            } else null
            val snippets = if (BackupPart.SNIPPETS in parts) database.snippetDao().all().map {
                // A secret's text never leaves its sealed form, and its cipher is useless without
                // this phone's Keystore: only the name travels.
                val secret = it.secretCipher != null
                BackupSnippet(it.name, if (secret) null else it.text, secret, if (secret) null else it.shortcut, it.position, it.createdAt, it.updatedAt, !secret && it.expandOnSpace)
            } else null
            val clipboard = if (BackupPart.CLIPBOARD in parts) database.clipboardDao().all().mapNotNull { row ->
                val image = row.imagePath?.let { File(it) }
                if (row.contentType == ClipboardEntity.TYPE_IMAGE && image?.isFile != true) return@mapNotNull null
                image?.let { files["clipboard/${it.name}"] = it }
                BackupClip(row.content, row.timestamp, row.pinned, row.contentType, image?.name)
            } else null
            val packList = if (BackupPart.LANGUAGES in parts) installedPacks().map { id ->
                val zip = File(workDir, "$id.zip")
                zipFolder(File(packRoot, id), zip)
                files["packs/$id.zip"] = zip
                BackupPack(id, packs.installedVersions()[id].orEmpty())
            } else null
            val manifest = BackupManifest(
                BackupArchive.FORMAT, BackupArchive.VERSION, BuildConfig.VERSION_NAME, System.currentTimeMillis(),
                BackupPart.entries.filter { it in parts }.map { it.id },
            )
            BackupArchive.write(out, manifest, BackupData(preferences, words, snippets, clipboard, packList), files)
        } finally {
            workDir.deleteRecursively()
        }
    }

    /** Reads and checks a file. Changes nothing on the keyboard. */
    suspend fun open(input: InputStream): BackupReadResult = withContext(Dispatchers.IO) {
        BackupArchive.read(input, restoreDir)
    }

    fun discard() {
        restoreDir.deleteRecursively()
    }

    /**
     * Puts back exactly the parts in [plan]; parts left out aren't touched. Order matters:
     * 1. the database rows, in one transaction, so a failure there changes nothing;
     * 2. language packs (installing one switches its language on, so this comes before
     *    3. preferences, which then set the languages and their order exactly as saved);
     * 4. a language whose pack couldn't be installed is taken back out of the switching order.
     */
    suspend fun restore(contents: BackupContents, plan: RestorePlan): RestoreOutcome = withContext(Dispatchers.IO) {
        try {
            val chosen = plan.chosen
            val data = contents.data
            val now = System.currentTimeMillis()

            // Clipboard images first, under their own names, so the rows can point at them.
            val clipRows = if (BackupPart.CLIPBOARD in chosen) {
                imagesDir.mkdirs()
                data.clipboard.orEmpty().mapNotNull { clip ->
                    val path = clip.image?.let { name ->
                        val source = File(contents.folder, "clipboard/${File(name).name}")
                        if (!source.isFile) return@mapNotNull null
                        val target = File(imagesDir, source.name)
                        source.copyTo(target, overwrite = true)
                        target.absolutePath
                    }
                    ClipboardEntity(content = clip.content, timestamp = clip.timestamp, pinned = clip.pinned, contentType = clip.contentType, imagePath = path)
                }
            } else null

            database.withTransaction {
                if (BackupPart.WORDS in chosen) {
                    database.wordDao().deleteAll()
                    database.wordDao().insertAll(data.words.orEmpty().map {
                        WordEntity(word = it.word, frequency = it.frequency, isUserAdded = it.isUserAdded, lastUsedTimestamp = it.lastUsedTimestamp, explicit = it.explicit, locale = it.locale, display = it.display, source = it.source?.let { s -> dev.omakey.core.db.WordSource.merged(s, dev.omakey.core.db.WordSource.TYPED) } ?: dev.omakey.core.db.WordSource.fromExplicit(it.explicit))
                    })
                }
                if (BackupPart.SNIPPETS in chosen) {
                    database.snippetDao().deleteAll()
                    database.snippetDao().insertAll(data.snippets.orEmpty().filter { !it.secret && it.text != null }.map {
                        SnippetEntity(name = it.name, text = it.text, secretCipher = null, secretIv = null, shortcut = it.shortcut, expandOnSpace = it.expandOnSpace && it.shortcut != null, position = it.position, createdAt = it.createdAt.takeIf { t -> t > 0 } ?: now, updatedAt = it.updatedAt.takeIf { t -> t > 0 } ?: now)
                    })
                }
                if (clipRows != null) {
                    database.clipboardDao().deleteAll()
                    database.clipboardDao().insertAll(clipRows)
                }
            }
            if (clipRows != null) {
                val keep = clipRows.mapNotNull { it.imagePath }.toSet()
                imagesDir.listFiles()?.forEach { if (it.absolutePath !in keep) it.delete() }
            }

            val skipped = mutableListOf<String>()
            if (BackupPart.LANGUAGES in chosen) {
                plan.packsToRemove.forEach { runCatching { packs.uninstall(it, locales) } }
                for (id in plan.packsToInstall) {
                    val zip = File(contents.folder, "packs/$id.zip")
                    try {
                        if (!zip.isFile) throw InvalidPackException("missing from the backup")
                        packs.installFromFile(zip, locales)
                    } catch (e: InvalidPackException) {
                        skipped += id
                    }
                }
            }

            for (part in chosen) {
                val saved = data.preferences[part.id].orEmpty()
                for (name in BackupPrefs.filesOf(part)) {
                    val editor = prefsOf(name).edit().clear()
                    saved[name].orEmpty().forEach { (key, value) -> value.applyTo(editor, key) }
                    editor.commit()
                }
            }

            if (skipped.isNotEmpty()) {
                val enabled = locales.settings.value.enabledIds
                locales.setEnabled(enabled - skipped.toSet())
            }

            if (BackupPart.WORDS in chosen) {
                val signal = LearnedWordsSignal(context)
                signal.bump()
                signal.close()
            }
            RestoreOutcome(skipped.map { displayName(it) }, plan.secretsToReenter)
        } finally {
            discard()
        }
    }

    private fun prefsOf(name: String) = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    private fun customThemes(): Int =
        RestorePlanner.customThemeCount(prefsOf("omakey_custom_theme_prefs").getString("custom_themes_json", null))

    private fun blockedCount(prefs: android.content.SharedPreferences): Int =
        prefs.all.values.sumOf { (it as? Set<*>)?.size ?: 0 }

    private fun snippetsDetail(rows: List<SnippetEntity>): String {
        val secret = rows.count { it.secretCipher != null }
        val plain = RestorePlanner.snippetsDetail(rows.size, 0)
        return if (secret > 0) "$plain ($secret secret: names only)" else plain
    }

    private fun zipFolder(folder: File, into: File) {
        ZipOutputStream(into.outputStream().buffered()).use { zip ->
            folder.walkTopDown().filter { it.isFile }.forEach { file ->
                zip.putNextEntry(ZipEntry(file.relativeTo(folder).invariantSeparatorsPath))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }
}
