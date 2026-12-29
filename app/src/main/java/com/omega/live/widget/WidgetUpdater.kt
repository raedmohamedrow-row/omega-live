package com.omega.live.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.omega.live.OmegaApp
import com.omega.live.feed.LiveDataWorker
import com.omega.live.graph
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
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

/** Something has to look different now: a new day, prayer or verse, or the phone was restarted or its time changed. */
class MomentReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val answer = goAsync()
        (context.applicationContext as OmegaApp).scope.launch {
            try {
                context.graph.habits.refresh()
                WidgetUpdater.updateNow(context.applicationContext)
            } finally {
                answer.finish()
            }
        }
    }
}

object WidgetUpdater {
    private const val WORK = "widget-update"
    private val PRAYERS = setOf(WidgetKind.PRAYER, WidgetKind.PRAYER_BAR, WidgetKind.PRAYER_RING)

    /** Battery, storage, steps, the next alarm, and the progress to the next prayer. */
    private val RESTLESS = setOf(
        WidgetKind.TODAY, WidgetKind.BATTERY, WidgetKind.BATTERY_BAR, WidgetKind.SYSTEM, WidgetKind.STEPS,
        WidgetKind.PRAYER_BAR, WidgetKind.PRAYER_RING, WidgetKind.PHOTO,
    )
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
        scheduleMoment(context)
    }

    /**
     * One alarm for the next change, and none in between. RTC without WAKEUP waits until the phone is awake anyway,
     * and the window of ten minutes lets Android join it with other alarms. With "set" it could be an hour late.
     */
    private fun scheduleMoment(context: Context) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val alarm = PendingIntent.getBroadcast(context, 1, Intent(context, MomentReceiver::class.java), PendingIntent.FLAG_IMMUTABLE)
        val kinds = placed(context)
        val prayerNotice = context.graph.notice.state.value.prayer
        if (kinds.isEmpty() && !prayerNotice) return alarms.cancel(alarm)
        val city = context.graph.city.state.value
        val zone = ZoneId.of(city.zone)
        val every = if (WidgetKind.VERSE in kinds) context.graph.styles.of(WidgetKind.VERSE).every else VerseEvery.TAP
        val next = nextMoment(
            LocalDateTime.now(zone), city,
            prayers = prayerNotice || every == VerseEvery.PRAYER || kinds.any { it in PRAYERS },
            hours = every == VerseEvery.HOUR, greeting = WidgetKind.GREETING in kinds,
        )
        alarms.setWindow(AlarmManager.RTC, next.atZone(zone).toInstant().toEpochMilli() + 2_000, 10 * 60_000L, alarm)
    }

    /** Runs only while a widget is in use. */
    fun schedule(context: Context, minutes: Int) {
        val work = WorkManager.getInstance(context)
        val live = listOf(WidgetKind.NEWS, WidgetKind.MATCHES, WidgetKind.NEXT_MATCH, WidgetKind.YOUTUBE).any { isPlaced(context, it) }
        val notice = context.graph.notice.state.value
        LiveDataWorker.schedule(context, live || notice.match)
        scheduleMoment(context)
        // Only what changes all the time is refreshed all the time. Dates and verses wait for their moment.
        if (placed(context).none { it in RESTLESS } && !notice.prayer && !notice.match) {
            work.cancelUniqueWork(WORK)
            return
        }
        val request = PeriodicWorkRequestBuilder<WidgetUpdateWorker>((if (notice.prayer || notice.match) 15 else minutes.coerceAtLeast(15)).toLong(), TimeUnit.MINUTES).build()
        work.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
    }
}
