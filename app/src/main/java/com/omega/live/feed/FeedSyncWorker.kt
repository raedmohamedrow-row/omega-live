package com.omega.live.feed

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.omega.live.graph
import java.util.concurrent.TimeUnit

/** Picks up the new feed every 48 hours, the same rhythm as the workflow. Changes the photo if the user asked for that. */
class FeedSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val graph = applicationContext.graph
        if (!graph.feed.isConfigured) return Result.success()
        return try {
            graph.feed.sync()
            if (graph.wallpaper.state.value.autoRotate) graph.feed.applyNext()
            Result.success()
        } catch (e: Exception) {
            Log.w("FeedSyncWorker", "Sync failed", e)
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }

    companion object {
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<FeedSyncWorker>(48, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.UNMETERED)
                        .setRequiresBatteryNotLow(true)
                        .build(),
                )
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork("feed-sync", ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
