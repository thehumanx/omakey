package dev.omakey.core.backup

import android.content.SharedPreferences
import kotlinx.serialization.Serializable

/**
 * What a `.omakey` file holds (docs/superpowers/specs/2026-12-10-backup-restore-design.md).
 * Every field has a default and every reader ignores unknown keys (AGENTS.md invariant 6), so a file
 * from an older or newer omakey still reads. A section is null when its part wasn't backed up.
 */
@Serializable
data class BackupManifest(
    val format: String = "",
    val version: Int = 0,
    val appVersion: String = "",
    val createdAt: Long = 0,
    /** [BackupPart.id]s present in the file. */
    val parts: List<String> = emptyList(),
)

/**
 * One SharedPreferences value with its type, so an int doesn't come back as a long or a float as a
 * double. [type] is one of "string", "int", "long", "float", "bool", "set".
 */
@Serializable
data class PrefValue(
    val type: String = "",
    val string: String? = null,
    val number: Double? = null,
    val long: Long? = null,
    val bool: Boolean? = null,
    val set: List<String>? = null,
) {
    /** The value as SharedPreferences returns it, or null for a type this build doesn't know. */
    fun toValue(): Any? = when (type) {
        "string" -> string
        "int" -> long?.toInt()
        "long" -> long
        "float" -> number?.toFloat()
        "bool" -> bool
        "set" -> set?.toSet()
        else -> null
    }

    fun applyTo(editor: SharedPreferences.Editor, key: String) {
        @Suppress("UNCHECKED_CAST")
        when (val v = toValue()) {
            is String -> editor.putString(key, v)
            is Int -> editor.putInt(key, v)
            is Long -> editor.putLong(key, v)
            is Float -> editor.putFloat(key, v)
            is Boolean -> editor.putBoolean(key, v)
            is Set<*> -> editor.putStringSet(key, v as Set<String>)
            else -> Unit
        }
    }

    companion object {
        fun of(value: Any?): PrefValue? = when (value) {
            is String -> PrefValue("string", string = value)
            is Int -> PrefValue("int", long = value.toLong())
            is Long -> PrefValue("long", long = value)
            is Float -> PrefValue("float", number = value.toDouble())
            is Boolean -> PrefValue("bool", bool = value)
            is Set<*> -> PrefValue("set", set = value.filterIsInstance<String>().sorted())
            else -> null
        }
    }
}

/** A row of `words`: every field of WordEntity. */
@Serializable
data class BackupWord(
    val word: String = "",
    val frequency: Int = 0,
    val isUserAdded: Boolean = true,
    val lastUsedTimestamp: Long = 0,
    val explicit: Boolean = true,
    val locale: String = "en_US",
    val display: String? = null,
    /** [dev.omakey.core.db.WordSource]; null in a backup made before it existed, where
     * [explicit] decides it. */
    val source: Int? = null,
)

/** A snippet. A secret one has [secret] true and never any [text]: only its name travels. */
@Serializable
data class BackupSnippet(
    val name: String = "",
    val text: String? = null,
    val secret: Boolean = false,
    val shortcut: String? = null,
    val position: Int = 0,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val expandOnSpace: Boolean = false,
)

/** A clipboard row. [image] is a file name under the archive's `clipboard/` folder. */
@Serializable
data class BackupClip(
    val content: String = "",
    val timestamp: Long = 0,
    val pinned: Boolean = false,
    val contentType: String = "text",
    val image: String? = null,
)

/** An installed language pack; its files are `packs/<id>.zip` in the archive. */
@Serializable
data class BackupPack(val id: String = "", val version: String = "")

@Serializable
data class BackupData(
    /** Part id → preference file → key → value. */
    val preferences: Map<String, Map<String, Map<String, PrefValue>>> = emptyMap(),
    val words: List<BackupWord>? = null,
    val snippets: List<BackupSnippet>? = null,
    val clipboard: List<BackupClip>? = null,
    val packs: List<BackupPack>? = null,
)
