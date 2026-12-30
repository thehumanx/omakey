package dev.omakey.app.update

import android.content.Context
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.install.model.UpdateAvailability
import dev.omakey.core.update.StoreUpdateInfo
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Asks the Play Store app on this phone whether a newer omakey is ready for this user, which also
 * respects staged rollouts. Google's own library, the one route Play allows. It only answers for a
 * copy installed from Play. Nothing is downloaded or installed: the chip opens the Play page.
 */
object StoreUpdate {
    /** Null when Play couldn't say (offline, no Play Store, not installed from it). */
    suspend fun check(context: Context): StoreUpdateInfo? = runCatching {
        suspendCancellableCoroutine { waiting ->
            AppUpdateManagerFactory.create(context.applicationContext).appUpdateInfo.addOnCompleteListener { task ->
                val info = if (task.isSuccessful) task.result else null
                waiting.resume(
                    info?.let {
                        val ready = it.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE
                        StoreUpdateInfo(if (ready) it.availableVersionCode() else 0, it.clientVersionStalenessDays())
                    },
                )
            }
        }
    }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrNull()
}
