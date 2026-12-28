package com.omega.live.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.TimeUnit

/** The short note on the widget. */
class NoteStore(context: Context) {
    private val prefs = context.getSharedPreferences("note", Context.MODE_PRIVATE)
    private val _text = MutableStateFlow(prefs.getString("text", "").orEmpty())
    val text: StateFlow<String> = _text

    fun save(value: String) {
        val clean = value.trim().take(200)
        prefs.edit().putString("text", clean).apply()
        _text.value = clean
    }
}

/** Refreshes the date, battery and alarm lines. The clock ticks by itself. */
class WidgetUpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        WidgetUpdater.updateNow(applicationContext)
        return Result.success()
    }
}

object WidgetUpdater {
    private const val WORK = "widget-update"

    suspend fun updateNow(context: Context) = TodayWidget().updateAll(context)

    /** Runs only while a widget is on the home screen. */
    suspend fun schedule(context: Context, minutes: Int) {
        val work = WorkManager.getInstance(context)
        if (GlanceAppWidgetManager(context).getGlanceIds(TodayWidget::class.java).isEmpty()) {
            work.cancelUniqueWork(WORK)
            return
        }
        val request = PeriodicWorkRequestBuilder<WidgetUpdateWorker>(minutes.coerceAtLeast(15).toLong(), TimeUnit.MINUTES).build()
        work.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    fun stop(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK)
    }
}
