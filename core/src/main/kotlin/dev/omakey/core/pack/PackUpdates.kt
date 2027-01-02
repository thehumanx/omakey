package dev.omakey.core.pack

import android.content.Context
import android.content.SharedPreferences
import dev.omakey.core.prefs.PreferenceStore
import dev.omakey.core.update.StoreUpdateNotice
import kotlinx.serialization.json.Json

/**
 * Which installed language packs have a newer version.
 *
 * Known without going online: each app release carries the pack index as it was when it was built
 * ([ASSET], written by `scripts/publish_index.py`). Packs used to be updated only by someone who
 * thought to open "Get more languages"; a user who updated the app for its new Russian words never
 * got them (email, 2027-01-01). A pack published between two app releases is noticed with the next.
 */
object PackUpdates {
    const val ASSET = "published_packs.json"

    private val json = Json { ignoreUnknownKeys = true }

    /** The packs in [text], an index; none when it can't be read, since this is only a notice. */
    fun parse(text: String): List<PackIndexEntry> =
        runCatching { json.decodeFromString(PackIndex.serializer(), text).packs }.getOrDefault(emptyList())

    /** The newest version this app can use, among [known], of each pack in [installed] (version by
     * id) that is behind. In the order of [installed]. */
    fun waiting(known: List<PackIndexEntry>, installed: Map<String, String>, appVersionCode: Int): List<PackIndexEntry> =
        installed.mapNotNull { (id, version) ->
            known.filter { it.id == id && it.isUsable(appVersionCode) && isNewerPackVersion(it.packVersion, version) }
                .reduceOrNull { a, b -> if (isNewerPackVersion(b.packVersion, a.packVersion)) b else a }
        }

    private fun PackIndexEntry.isUsable(appVersionCode: Int) =
        packFormat == PackManifest.FORMAT && minAppVersionCode <= appVersionCode
}

/** [seen]: updates (see [PackUpdateNotice.keyOf]) the chip has done its job for. [tries]: times it
 * was shown since, but gone too soon to be read. */
data class PackUpdateState(val seen: Set<String> = emptySet(), val tries: Int = 0)

/** When the keyboard shows its "Language update" chip: once per pack version, by the same measure
 * of "seen" as [StoreUpdateNotice]. No waiting period: nothing updates packs by itself. */
object PackUpdateNotice {
    fun keyOf(update: PackIndexEntry) = "${update.id}-${update.packVersion}"

    fun shouldOffer(state: PackUpdateState, updates: List<PackIndexEntry>): Boolean = updates.any { keyOf(it) !in state.seen }

    fun afterShown(state: PackUpdateState, updates: List<PackIndexEntry>, visibleMs: Long, tapped: Boolean): PackUpdateState {
        val tries = state.tries + 1
        val done = tapped || visibleMs >= StoreUpdateNotice.SEEN_MS || tries >= StoreUpdateNotice.MAX_TRIES
        return if (done) PackUpdateState(seen = updates.mapTo(HashSet(), ::keyOf)) else state.copy(tries = tries)
    }
}

/** [PackUpdateState], stored. */
class PackUpdatePreferences(context: Context) {
    private val store = PreferenceStore(context, "omakey_pack_update", ::load)
    val state = store.settings

    fun close() = store.close()

    fun save(state: PackUpdateState) = store.edit {
        putStringSet("seen", state.seen)
        putInt("tries", state.tries)
    }

    private fun load(prefs: SharedPreferences) =
        PackUpdateState(prefs.getStringSet("seen", null)?.toSet().orEmpty(), prefs.getInt("tries", 0))
}
