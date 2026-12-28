package com.omega.live.widget

import android.app.AlarmManager
import android.content.Context
import android.content.res.Configuration
import android.os.BatteryManager
import android.os.Build
import android.text.format.DateFormat
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.omega.live.R
import com.omega.live.graph
import com.omega.live.theme.ThemeConfig
import com.omega.live.ui.MainActivity
import com.omega.live.wallpaper.DayPhase
import com.omega.live.wallpaper.withAlpha
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayWidget()

    /** The first widget was placed: start the periodic update. */
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        val minutes = context.graph.themes.active.value.widget.refreshMinutes
        CoroutineScope(Dispatchers.Default).launch { WidgetUpdater.schedule(context.applicationContext, minutes) }
    }

    /** The last widget was removed. */
    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetUpdater.stop(context)
    }
}

class TodayWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(SMALL, WIDE, LARGE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val graph = context.graph
        provideContent {
            val theme by graph.themes.active.collectAsState()
            val note by graph.note.text.collectAsState()
            // Read on every update, so the lines are as fresh as the last refresh.
            Content(theme, note, TodayInfo.read(context))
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

/** A color that follows the phone's light or dark mode without a widget update. */
private fun ThemeConfig.color(alpha: Float = 1f, pick: (ThemeConfig.Palette) -> Int) =
    ColorProvider(day = Color(withAlpha(pick(light), alpha)), night = Color(withAlpha(pick(dark), alpha)))

private fun ThemeConfig.text(style: ThemeConfig.TextStyle, pick: (ThemeConfig.Palette) -> Int) = TextStyle(
    color = color(pick = pick),
    fontSize = style.size.sp,
    fontWeight = when {
        style.weight >= 600 -> FontWeight.Bold
        style.weight >= 500 -> FontWeight.Medium
        else -> FontWeight.Normal
    },
    fontFamily = when (typography.family) {
        ThemeConfig.FontFamily.SANS -> FontFamily.SansSerif
        ThemeConfig.FontFamily.SERIF -> FontFamily.Serif
        ThemeConfig.FontFamily.MONO -> FontFamily.Monospace
    },
)

@Composable
private fun Content(theme: ThemeConfig, note: String, info: TodayInfo) {
    val context = LocalContext.current
    val size = LocalSize.current
    val wide = size.width >= TodayWidget.WIDE.width
    val large = wide && size.height >= TodayWidget.LARGE.height
    val widget = theme.widget
    val gap = theme.spacing.xs.dp

    // A border is an outer box in the outline color, because Glance has no border of its own.
    val border = if (theme.card.style == ThemeConfig.CardStyle.OUTLINED) theme.card.borderWidth else 0f
    val backgroundAlpha = widget.backgroundAlpha * if (theme.card.style == ThemeConfig.CardStyle.GLASS) 0.7f else 1f

    Box(
        GlanceModifier.fillMaxSize()
            .cornerRadius(theme.shape.widget.dp)
            .background(theme.color(if (border > 0f) 1f else 0f) { it.outline })
            .padding(border.dp)
            .clickable(actionStartActivity<MainActivity>()),
    ) {
        Column(
            GlanceModifier.fillMaxSize()
                .cornerRadius((theme.shape.widget - border).coerceAtLeast(0f).dp)
                .background(theme.color(backgroundAlpha) { it.surface })
                .padding((if (wide) widget.padding else widget.padding * 0.6f).dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (wide) {
                Text(context.getString(info.phase.label()), style = theme.text(theme.typography.caption) { it.primary }, maxLines = 1)
            }
            AndroidRemoteViews(clock(context, theme, if (large) 52f else if (wide) 44f else 32f))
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
}

/** A system TextClock: it ticks every minute without waking the app. */
private fun clock(context: Context, theme: ThemeConfig, size: Float) =
    RemoteViews(context.packageName, R.layout.widget_clock).apply {
        setTextViewTextSize(R.id.widget_clock, TypedValue.COMPLEX_UNIT_SP, size)
        if (Build.VERSION.SDK_INT >= 31) {
            setColorInt(R.id.widget_clock, "setTextColor", theme.light.onSurface, theme.dark.onSurface)
        } else {
            val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            setTextColor(R.id.widget_clock, theme.palette(night == Configuration.UI_MODE_NIGHT_YES).onSurface)
        }
    }
