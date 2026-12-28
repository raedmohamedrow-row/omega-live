package com.omega.live.wallpaper

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.omega.live.feed.FeedRepository
import com.omega.live.graph
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Changes the picture: by the clock, by a double tap, or from the Quick Settings tile. */
class Rotator(
    private val feed: FeedRepository,
    private val album: Album,
    private val wallpaper: WallpaperSettingsStore,
) {
    suspend fun next() {
        val settings = wallpaper.state.value
        if (settings.rotateFrom == ALBUM) {
            val file = album.pictures.value.filter { it != settings.photo }.randomOrNull()
                ?: album.pictures.value.firstOrNull() ?: throw IOException("the album is empty")
            wallpaper.update { it.copy(usePhoto = true, photo = file, photoId = null) }
            return
        }
        val items = feed.items.value.filter { settings.rotateFrom == ALL || it.category == settings.rotateFrom }
        val item = items.filter { it.id != settings.photoId }.randomOrNull() ?: throw IOException("there are no photos yet")
        feed.apply(item)
    }
}

class RotationWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        applicationContext.graph.rotator.next()
        Result.success()
    } catch (e: Exception) {
        // Offline, for example. The next turn tries again.
        Log.i("RotationWorker", "Kept the current picture: ${e.message}")
        Result.success()
    }

    companion object {
        private const val WORK = "rotation"

        fun schedule(context: Context, rotation: Rotation) {
            val work = WorkManager.getInstance(context)
            if (rotation == Rotation.OFF) {
                work.cancelUniqueWork(WORK)
                return
            }
            val request = PeriodicWorkRequestBuilder<RotationWorker>(rotation.hours, TimeUnit.HOURS)
                .setInitialDelay(rotation.hours, TimeUnit.HOURS)
                .build()
            work.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
        }
    }
}
