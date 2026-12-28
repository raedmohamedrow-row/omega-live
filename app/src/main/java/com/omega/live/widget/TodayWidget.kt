package com.omega.live.widget

import android.app.AlarmManager
import android.content.Context
import android.os.BatteryManager
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.width
import androidx.glance.text.Text
import com.omega.live.R
import com.omega.live.graph
import com.omega.live.theme.ThemeConfig
import com.omega.live.wallpaper.DayPhase
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class TodayWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(SMALL, WIDE, LARGE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val graph = context.graph
        provideContent {
            val theme by graph.themes.active.collectAsState()
            val note by graph.note.text.collectAsState()
            // Read on every update, so the lines are as fresh as the last refresh.
            val tick by WidgetUpdater.tick.collectAsState()
            Content(theme, note, remember(tick) { TodayInfo.read(context) })
        }
    }

    companion object {
        val SMALL = DpSize(110.dp, 60.dp)
        val WIDE = DpSize(220.dp, 100.dp)
        val LARGE = DpSize(220.dp, 170.dp)
    }
}

/** What the phone knows without asking for any permission. */
class TodayInfo(val phase: DayPhase, val date: String, val battery: Int?, val nextAlarm: String?) {
    companion object {
        fun read(context: Context): TodayInfo {
            // Day and month names in the phone's language. DateTimeFormatter keeps the digits 0-9 in every language.
            val locale = context.resources.configuration.locales[0]
            val pattern = DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM")
            val battery = context.getSystemService(BatteryManager::class.java)
                ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 }
            val time = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
            val alarm = context.getSystemService(AlarmManager::class.java)?.nextAlarmClock
                ?.let { Instant.ofEpochMilli(it.triggerTime).atZone(ZoneId.systemDefault()) }
                ?.takeIf { it.toLocalDateTime().isBefore(LocalDate.now().plusDays(1).atTime(LocalTime.NOON)) }
                ?.format(DateTimeFormatter.ofPattern(time, Locale.ENGLISH))
            return TodayInfo(
                phase = DayPhase.of(LocalTime.now().hour + LocalTime.now().minute / 60f),
                date = LocalDate.now().format(DateTimeFormatter.ofPattern(pattern, locale)),
                battery = battery,
                nextAlarm = alarm,
            )
        }
    }
}

private fun DayPhase.label() = when (this) {
    DayPhase.NIGHT -> R.string.phase_night
    DayPhase.DAWN -> R.string.phase_dawn
    DayPhase.MORNING -> R.string.phase_morning
    DayPhase.AFTERNOON -> R.string.phase_afternoon
    DayPhase.EVENING -> R.string.phase_evening
}

@Composable
private fun Content(theme: ThemeConfig, note: String, info: TodayInfo) {
    val context = LocalContext.current
    val size = LocalSize.current
    val wide = size.width >= TodayWidget.WIDE.width
    val large = wide && size.height >= TodayWidget.LARGE.height
    val widget = theme.widget
    val gap = theme.spacing.xs.dp

    WidgetFrame(theme, padding = if (wide) widget.padding else widget.padding * 0.6f) {
        if (wide) {
            Text(context.getString(info.phase.label()), style = theme.text(theme.typography.caption) { it.primary }, maxLines = 1)
        }
        AndroidRemoteViews(textClock(context, theme, if (large) 52f else if (wide) 44f else 32f))
        if (widget.showDate) {
            Text(info.date, style = theme.text(if (wide) theme.typography.body else theme.typography.caption) { it.onSurface }, maxLines = 1)
        }
        if (wide && (widget.showBattery || widget.showNextAlarm)) {
            Spacer(GlanceModifier.height(gap))
            Row(GlanceModifier.fillMaxWidth()) {
                val style = theme.text(theme.typography.caption) { it.onSurfaceMuted }
                if (widget.showBattery && info.battery != null) {
                    Text(context.getString(R.string.battery, info.battery.toString()), style = style, maxLines = 1)
                    Spacer(GlanceModifier.width(theme.spacing.md.dp))
                }
                if (widget.showNextAlarm && info.nextAlarm != null) {
                    Text(context.getString(R.string.next_alarm, info.nextAlarm), style = style, maxLines = 1)
                }
            }
        }
        if (large && widget.showNote && note.isNotEmpty()) {
            Spacer(GlanceModifier.height(theme.spacing.sm.dp))
            Text(note, style = theme.text(theme.typography.body) { it.onSurface }, maxLines = 2)
        }
    }
}
