package com.lyrically.player.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/**
 * Periodic background check (~every 6 hours, network required) for a newer
 * GitHub release. Posts the "update now or later" notification when one is
 * found and the user has updates switched on (Settings → App updates).
 */
class UpdateWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = try {
        Updater.autoCheck(applicationContext)
        Result.success()
    } catch (e: Exception) {
        Result.retry()
    }
}
