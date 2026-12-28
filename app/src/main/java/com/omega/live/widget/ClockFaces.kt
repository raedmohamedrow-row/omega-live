package com.omega.live.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.os.Bundle
import android.widget.RemoteViews
import com.omega.live.R
import com.omega.live.graph
import com.omega.live.ui.MainActivity
import kotlin.math.min

/**
 * Clocks with the app's own fonts. Launchers do not load fonts of other apps, so the system's ticking clock cannot
 * show them. These clocks are pictures instead, drawn again every minute. The alarm does not wake a sleeping phone.
 */
abstract class ClockFaceReceiver : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = ClockFaces.update(context)
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = ClockFaces.update(context)

    override fun onEnabled(context: Context) = reschedule(context)
    override fun onDisabled(context: Context) = reschedule(context)

    private fun reschedule(context: Context) =
        WidgetUpdater.schedule(context.applicationContext, context.graph.themes.active.value.widget.refreshMinutes)
}

class ClockRetroWidgetReceiver : ClockFaceReceiver()
class ClockNeonWidgetReceiver : ClockFaceReceiver()
class ClockTallWidgetReceiver : ClockFaceReceiver()
class ClockDecoWidgetReceiver : ClockFaceReceiver()

/** The minute alarm, and changes of the time or the time zone. */
class ClockTick : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = ClockFaces.update(context)
}

object ClockFaces {
    fun update(context: Context) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        val placed = WidgetKind.entries.filter { it.art?.clock != null }
            .associateWith { manager.getAppWidgetIds(ComponentName(context, it.receiver)) }.filterValues { it.isNotEmpty() }
        if (placed.isEmpty()) return

        val look = context.graph.look.state.value
        val base = look.applyTo(context.graph.themes.active.value)
        val art = WidgetArt(context)
        val data = ArtData.read(context)
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        for ((kind, ids) in placed) for (id in ids) {
            val style = context.graph.styles.of(kind)
            val options = manager.getAppWidgetOptions(id)
            val w = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 }?.toFloat() ?: 300f
            val h = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 }?.toFloat() ?: 140f
            val scale = min(context.resources.displayMetrics.density, 1000f / maxOf(w, h))
            val bitmap = Bitmap.createBitmap((w * scale).toInt(), (h * scale).toInt(), Bitmap.Config.ARGB_8888)
            art.draw(Canvas(bitmap).apply { scale(scale, scale) }, kind.art ?: continue, w, h, style.applyTo(base), isNight(context), data, style, Backdrop.of(context, style, look))
            val views = RemoteViews(context.packageName, R.layout.widget_picture)
            views.setImageViewBitmap(android.R.id.background, bitmap)
            views.setOnClickPendingIntent(android.R.id.background, open)
            manager.updateAppWidget(id, views)
        }
        next(context)
    }

    private fun next(context: Context) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val tick = PendingIntent.getBroadcast(context, 0, Intent(context, ClockTick::class.java), PendingIntent.FLAG_IMMUTABLE)
        val at = (System.currentTimeMillis() / 60_000 + 1) * 60_000
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) alarms.setExact(AlarmManager.RTC, at, tick)
        else alarms.set(AlarmManager.RTC, at, tick)
    }
}
