package com.omega.live.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.omega.live.feed.LiveDataWorker
import com.omega.live.graph
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/** Refreshes dates, battery and alarm. Clocks tick by themselves. */
class WidgetUpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        applicationContext.graph.frame.advance()
        applicationContext.graph.habits.refresh()
        applicationContext.graph.habits.readSteps()
        WidgetUpdater.updateNow(applicationContext)
        return Result.success()
    }
}

class PrayerWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        WidgetUpdater.updateNow(applicationContext)
        return Result.success()
    }
}

object WidgetUpdater {
    private const val WORK = "widget-update"
    private val _tick = MutableStateFlow(0)

    /** Widgets that are being drawn right now watch this, so that they read the phone's state again. */
    val tick: StateFlow<Int> = _tick

    private fun placed(context: Context) = WidgetKind.entries.filter { isPlaced(context, it) }

    fun isPlaced(context: Context, kind: WidgetKind) =
        AppWidgetManager.getInstance(context)?.getAppWidgetIds(ComponentName(context, kind.receiver))?.isNotEmpty() == true

    suspend fun updateNow(context: Context) {
        _tick.update { it + 1 }
        // All lettering widgets share one class, so it is updated once.
        for (kind in placed(context).distinctBy { if (it.art != null) "art" else it.name }) kind.create().updateAll(context)
        ClockFaces.update(context)
        val notice = context.graph.notice
        notice.refresh()
        if (notice.state.value.prayer || placed(context).any { it == WidgetKind.PRAYER || it == WidgetKind.PRAYER_BAR || it == WidgetKind.PRAYER_RING }) scheduleNextPrayer(context)
    }

    /** When a prayer time arrives, the widget must move on to the next one. */
    private fun scheduleNextPrayer(context: Context) {
        val city = context.graph.city.state.value
        val now = LocalDateTime.now(ZoneId.of(city.zone))
        val next = PrayerTimes.next(now, city)
        val wait = Duration.between(now, next.at).toMillis() + 5_000
        val request = OneTimeWorkRequestBuilder<PrayerWorker>().setInitialDelay(wait, TimeUnit.MILLISECONDS).build()
        WorkManager.getInstance(context).enqueueUniqueWork("prayer-${next.prayer}", ExistingWorkPolicy.KEEP, request)
    }

    /** Runs only while a widget is in use. */
    fun schedule(context: Context, minutes: Int) {
        val work = WorkManager.getInstance(context)
        val live = listOf(WidgetKind.NEWS, WidgetKind.MATCHES, WidgetKind.NEXT_MATCH, WidgetKind.YOUTUBE).any { isPlaced(context, it) }
        val notice = context.graph.notice.state.value
        LiveDataWorker.schedule(context, live || notice.match)
        if (placed(context).isEmpty() && !notice.prayer && !notice.match) {
            work.cancelUniqueWork(WORK)
            return
        }
        val request = PeriodicWorkRequestBuilder<WidgetUpdateWorker>((if (notice.prayer || notice.match) 15 else minutes.coerceAtLeast(15)).toLong(), TimeUnit.MINUTES).build()
        work.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
    }
}
