package com.tinyandr.locklog.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.tinyandr.locklog.util.Times
import java.util.concurrent.TimeUnit

/**
 * Copies the newest sessions out of the system usage log into [SessionStore].
 *
 * The system log keeps about a day of raw events, so a periodic read is what makes older days
 * survive. Work is best-effort: a missed run only loses the days it never saw.
 */
class StoreWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        if (!UsageLockLog.hasUsageAccess(context)) return Result.success()
        val now = System.currentTimeMillis()
        val today = Times.startOfDay(now)
        val from = Times.daysBack(today, BACKFILL_DAYS - 1)
        runCatching { UsageLockLog.readRangeCached(context, from, now) }
            .onFailure { return Result.retry() }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "store-lock-sessions"

        /** How many days back each run tries to read. */
        private const val BACKFILL_DAYS = 2

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<StoreWorker>(6, TimeUnit.HOURS)
                .setConstraints(Constraints.NONE)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
