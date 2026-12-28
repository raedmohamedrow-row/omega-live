package com.omega.live.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.omega.live.graph
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.TimeUnit

/** Refreshes dates, battery and alarm. Clocks tick by themselves. */
class WidgetUpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        applicationContext.graph.frame.advance()
        WidgetUpdater.updateNow(applicationContext)
        return Result.success()
    }
}

object WidgetUpdater {
    private const val WORK = "widget-update"
    private val _tick = MutableStateFlow(0)

    /** Widgets that are being drawn right now watch this, so that they read the phone's state again. */
    val tick: StateFlow<Int> = _tick

    private fun placed(context: Context) = WidgetKind.entries.filter { kind ->
        AppWidgetManager.getInstance(context)?.getAppWidgetIds(ComponentName(context, kind.receiver))?.isNotEmpty() == true
    }

    suspend fun updateNow(context: Context) {
        _tick.update { it + 1 }
        for (kind in placed(context)) kind.create().updateAll(context)
    }

    /** Runs only while a widget is in use. */
    fun schedule(context: Context, minutes: Int) {
        val work = WorkManager.getInstance(context)
        if (placed(context).isEmpty()) {
            work.cancelUniqueWork(WORK)
            return
        }
        val request = PeriodicWorkRequestBuilder<WidgetUpdateWorker>(minutes.coerceAtLeast(15).toLong(), TimeUnit.MINUTES).build()
        work.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
    }
}
