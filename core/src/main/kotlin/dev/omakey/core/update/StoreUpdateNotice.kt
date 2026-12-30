package dev.omakey.core.update

import android.content.Context
import android.content.SharedPreferences
import dev.omakey.core.prefs.PreferenceStore
import java.util.concurrent.TimeUnit

/** What the Play Store said: the version code it has ready for this phone (0: none), and for how
 * many days it has known about it, when it says. */
data class StoreUpdateInfo(val availableVersionCode: Int, val staleDays: Int?)

/**
 * What the keyboard remembers about an update waiting in the Play Store (Play build only).
 *
 * @property available its version code, 0 for none.
 * @property installed the version this was found on; a different one means the user updated.
 * @property behindSinceMs since when [installed] has had an update waiting, whichever version.
 * @property tries times the chip was shown for [available] but gone too soon to be read.
 * @property settled the chip was seen, or shown often enough, for [available].
 * @property settledAtMs when that last happened, for any version.
 */
data class StoreUpdateState(
    val available: Int = 0,
    val installed: Int = 0,
    val behindSinceMs: Long = 0,
    val lastCheckMs: Long = 0,
    val tries: Int = 0,
    val settled: Boolean = false,
    val settledAtMs: Long = 0,
)

/**
 * When the "Update available" chip shows. Play updates most phones by itself within days, so it is
 * only for those left behind: after [PATIENCE_DAYS], once per version, and never twice in that time
 * however often a version comes out.
 */
object StoreUpdateNotice {
    fun checkDue(state: StoreUpdateState, nowMs: Long): Boolean =
        nowMs < state.lastCheckMs || nowMs - state.lastCheckMs >= DAY_MS

    /** [found] null: the check failed (offline, not installed from Play), so nothing is learned. */
    fun afterCheck(state: StoreUpdateState, installed: Int, found: StoreUpdateInfo?, nowMs: Long): StoreUpdateState {
        if (found == null) return state.copy(lastCheckMs = nowMs)
        if (found.availableVersionCode <= installed) {
            return StoreUpdateState(installed = installed, lastCheckMs = nowMs, settledAtMs = state.settledAtMs)
        }
        val known = if (state.available > 0 && state.installed == installed) state.behindSinceMs else nowMs
        val told = found.staleDays?.let { nowMs - it * DAY_MS } ?: nowMs
        val sameVersion = found.availableVersionCode == state.available
        return state.copy(
            available = found.availableVersionCode,
            installed = installed,
            behindSinceMs = minOf(known, told),
            lastCheckMs = nowMs,
            tries = if (sameVersion) state.tries else 0,
            settled = sameVersion && state.settled,
        )
    }

    fun isWaiting(state: StoreUpdateState, installed: Int): Boolean = state.available > installed

    fun shouldOffer(state: StoreUpdateState, installed: Int, nowMs: Long): Boolean =
        isWaiting(state, installed) && !state.settled &&
            nowMs - state.behindSinceMs >= PATIENCE_DAYS * DAY_MS &&
            nowMs - state.settledAtMs >= PATIENCE_DAYS * DAY_MS

    /** The chip went away after [visibleMs]. People open a keyboard to type, which takes it away at
     * once, so a glimpse doesn't count as seen, up to [MAX_TRIES] of them. */
    fun afterShown(state: StoreUpdateState, visibleMs: Long, tapped: Boolean, nowMs: Long): StoreUpdateState {
        val tries = state.tries + 1
        val settled = tapped || visibleMs >= SEEN_MS || tries >= MAX_TRIES
        return state.copy(tries = tries, settled = settled, settledAtMs = if (settled) nowMs else state.settledAtMs)
    }

    const val PATIENCE_DAYS = 7
    const val SEEN_MS = 3_000L
    const val MAX_TRIES = 3
    private val DAY_MS = TimeUnit.DAYS.toMillis(1)
}

/** [StoreUpdateState], stored. */
class StoreUpdatePreferences(context: Context) {
    private val store = PreferenceStore(context, PREFS_NAME, ::load)
    val state = store.settings

    fun close() = store.close()

    fun save(state: StoreUpdateState) = store.edit {
        putInt("available", state.available)
        putInt("installed", state.installed)
        putLong("behind_since", state.behindSinceMs)
        putLong("last_check", state.lastCheckMs)
        putInt("tries", state.tries)
        putBoolean("settled", state.settled)
        putLong("settled_at", state.settledAtMs)
    }

    private fun load(prefs: SharedPreferences) = StoreUpdateState(
        available = prefs.getInt("available", 0),
        installed = prefs.getInt("installed", 0),
        behindSinceMs = prefs.getLong("behind_since", 0),
        lastCheckMs = prefs.getLong("last_check", 0),
        tries = prefs.getInt("tries", 0),
        settled = prefs.getBoolean("settled", false),
        settledAtMs = prefs.getLong("settled_at", 0),
    )

    companion object {
        const val PREFS_NAME = "omakey_store_update"
    }
}
