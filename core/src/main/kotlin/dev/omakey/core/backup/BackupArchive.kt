package dev.omakey.core.backup

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.serialization.json.Json

/** A backup file that has been read and checked; [folder] holds its `clipboard/` and `packs/`. */
class BackupContents(val manifest: BackupManifest, val data: BackupData, val folder: File) {
    /** The parts the file holds that this build knows; an unknown part (from a newer omakey) is
     * left out and never offered. */
    val parts: Set<BackupPart> = manifest.parts.mapNotNull { BackupPart.fromId(it) }.toSet()
}

sealed interface BackupReadResult {
    data class Ok(val contents: BackupContents) : BackupReadResult
    data object NotABackup : BackupReadResult
    data class TooNew(val appVersion: String) : BackupReadResult
}

/**
 * Writes and reads the `.omakey` file: a zip of `manifest.json` (first), `data.json`, and the files
 * named by archive path (`clipboard/<name>`, `packs/<id>.zip`).
 *
 * A file the user picks is untrusted, so reading applies PackInstaller's rules: every entry must
 * land inside [read]'s folder (no "zip slip"), entries and bytes are capped as they are written,
 * and any failure deletes what was extracted and reports [BackupReadResult.NotABackup]. Nothing
 * here changes the keyboard: restoring is a separate step, after the user confirms.
 */
object BackupArchive {
    const val FORMAT = "omakey-backup"
    const val VERSION = 1
    const val MAX_ENTRIES = 2_000
    const val MAX_TOTAL_BYTES = 200L * 1024 * 1024

    private const val MANIFEST = "manifest.json"
    private const val DATA = "data.json"

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true }

    fun write(out: OutputStream, manifest: BackupManifest, data: BackupData, files: Map<String, File>) {
        ZipOutputStream(out.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST))
            zip.write(json.encodeToString(BackupManifest.serializer(), manifest).toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry(DATA))
            zip.write(json.encodeToString(BackupData.serializer(), data).toByteArray())
            zip.closeEntry()
            for ((path, file) in files) {
                zip.putNextEntry(ZipEntry(path))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    fun read(input: InputStream, into: File): BackupReadResult {
        into.deleteRecursively()
        into.mkdirs()
        val result = runCatching { extract(input, into) }.getOrElse { BackupReadResult.NotABackup }
        if (result !is BackupReadResult.Ok) into.deleteRecursively()
        return result
    }

    private fun extract(input: InputStream, into: File): BackupReadResult {
        val root = into.canonicalFile
        var manifest: BackupManifest? = null
        var data: BackupData? = null
        var entries = 0
        var total = 0L
        val buffer = ByteArray(64 * 1024)
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (++entries > MAX_ENTRIES) return BackupReadResult.NotABackup
                if (entry.isDirectory) continue
                // The manifest comes first: a file from a newer omakey stops here, before anything
                // else is extracted.
                if (entry.name == MANIFEST || entry.name == DATA) {
                    val bytes = readCapped(zip, buffer, MAX_TOTAL_BYTES - total) ?: return BackupReadResult.NotABackup
                    total += bytes.size
                    val text = bytes.decodeToString()
                    if (entry.name == MANIFEST) {
                        val m = json.decodeFromString(BackupManifest.serializer(), text)
                        if (m.format != FORMAT) return BackupReadResult.NotABackup
                        if (m.version > VERSION) return BackupReadResult.TooNew(m.appVersion)
                        manifest = m
                    } else {
                        data = json.decodeFromString(BackupData.serializer(), text)
                    }
                    continue
                }
                val target = File(root, entry.name).canonicalFile
                if (!target.path.startsWith(root.path + File.separator)) return BackupReadResult.NotABackup
                target.parentFile?.mkdirs()
                target.outputStream().use { out ->
                    while (true) {
                        val read = zip.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > MAX_TOTAL_BYTES) return BackupReadResult.NotABackup
                        out.write(buffer, 0, read)
                    }
                }
            }
        }
        val m = manifest ?: return BackupReadResult.NotABackup
        if (m.version < 1) return BackupReadResult.NotABackup
        val d = data ?: return BackupReadResult.NotABackup
        return BackupReadResult.Ok(BackupContents(m, d, into))
    }

    private fun readCapped(zip: ZipInputStream, buffer: ByteArray, limit: Long): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        while (true) {
            val read = zip.read(buffer)
            if (read < 0) break
            if (out.size() + read > limit) return null
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }
}
