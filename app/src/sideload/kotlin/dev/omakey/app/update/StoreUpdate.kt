package dev.omakey.app.update

import android.content.Context
import dev.omakey.core.update.StoreUpdateInfo

/** Sideload flavor: Play has no say over this build, which checks GitHub instead
 * ([UpdateCheckWorker]). Same API as the Play flavor's, so shared code compiles unchanged. */
@Suppress("UNUSED_PARAMETER")
object StoreUpdate {
    suspend fun check(context: Context): StoreUpdateInfo? = null
}
