package com.thread.app

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * Daily cleanup of events that stayed in the trash past the retention period (SRD 8.4, 10.3).
 * WorkManager runs it when the system allows, not at an exact time; a missed run simply
 * catches up next time because the purge is based on deletion age.
 */
class TrashPurgeWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        (applicationContext as ThreadApp).container.repository.purgeExpiredTrash()
        Result.success()
    } catch (e: Exception) {
        if (runAttemptCount < 3) Result.retry() else Result.failure()
    }

    companion object {
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<TrashPurgeWorker>(1, TimeUnit.DAYS).build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork("trash-purge", ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
