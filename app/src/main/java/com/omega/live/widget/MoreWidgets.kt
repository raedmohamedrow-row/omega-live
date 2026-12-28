package com.omega.live.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.BatteryManager
import androidx.compose.runtime.Composable
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.size
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import com.omega.live.R
import com.omega.live.graph
import com.omega.live.theme.ThemeConfig
import com.omega.live.wallpaper.PhotoLoader
import com.omega.live.wallpaper.withAlpha
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as DateStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.WeekFields
import kotlin.math.abs
import kotlin.math.min

/** What every widget below needs: the active theme, and a new drawing with each update. */
abstract class ThemedWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val kind = WidgetKind.of(context, GlanceAppWidgetManager(context).getAppWidgetId(id))
        provideContent {
            val theme by context.graph.themes.active.collectAsState()
            val look by context.graph.look.state.collectAsState()
            val tick by WidgetUpdater.tick.collectAsState()
            val styles by context.graph.styles.state.collectAsState()
            val style = styles[kind] ?: WidgetStyle()
            val backdrop = remember(style, look, theme, tick) { Backdrop.of(context, style, look) }
            CompositionLocalProvider(LocalBackdrop provides backdrop) { Content(style.applyTo(look.applyTo(theme)), tick) }
        }
    }

    @Composable
    protected abstract fun Content(theme: ThemeConfig, tick: Int)
}

private fun locale(context: Context) = context.resources.configuration.locales[0]

private fun ThemeConfig.sized(size: Float, weight: Int) = ThemeConfig.TextStyle(size, weight)

/** Hours above minutes, as large as the widget allows. */
class BigClockWidget : ThemedWidget() {
    @Composable
    override fun Content(theme: ThemeConfig, tick: Int) {
        val size = LocalSize.current
        val font = min(size.width.value * 0.42f, size.height.value * 0.33f).coerceIn(24f, 110f)
        WidgetFrame(theme, padding = 6f, horizontal = Alignment.CenterHorizontally) {
            TickingClock(theme, font, centered = true, format = "hh" to "HH")
            TickingClock(theme, font, centered = true, format = "mm" to "mm") { it.primary }
        }
    }
}

/** The whole month, with today marked. */
class MonthWidget : ThemedWidget() {
    @Composable
    override fun Content(theme: ThemeConfig, tick: Int) {
        val context = LocalContext.current
        val locale = locale(context)
        val today = remember(tick) { LocalDate.now() }
        val firstDay = WeekFields.of(locale).firstDayOfWeek
        val weeks = monthGrid(today, firstDay)
        val size = LocalSize.current
        val cell = min(size.width.value / 8f, (size.height.value - 24f) / (weeks.size + 2.2f)).coerceIn(12f, 40f)
        val font = (cell * 0.50f).coerceIn(9f, 18f)
        WidgetFrame(theme, padding = 10f, horizontal = Alignment.CenterHorizontally) {
            Text(
                today.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale)),
                style = theme.text(theme.sized(font * 1.15f, 700)) { it.primary }, maxLines = 1,
            )
            Row(GlanceModifier.fillMaxWidth()) {
                for (offset in 0L..6L) DayCell(cell, null) {
                    Text(firstDay.plus(offset).getDisplayName(DateStyle.NARROW, locale), style = theme.text(theme.sized(font * 0.85f, 500)) { it.onSurfaceMuted })
                }
            }
            // One column for all weeks, because a Glance column holds at most 10 children.
            Column(GlanceModifier.fillMaxWidth()) {
                for (week in weeks) Row(GlanceModifier.fillMaxWidth()) {
                    for (day in week) {
                        val isToday = day == today.dayOfMonth
                        DayCell(cell, theme.takeIf { isToday }) {
                            Text(
                                day?.toString().orEmpty(),
                                style = theme.text(theme.sized(font, if (isToday) 700 else 400)) { if (isToday) it.onPrimary else it.onSurface },
                            )
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun androidx.glance.layout.RowScope.DayCell(cell: Float, marked: ThemeConfig?, content: @Composable () -> Unit) {
        Box(GlanceModifier.defaultWeight().height(cell.dp), contentAlignment = Alignment.Center) {
            val circle = GlanceModifier.size(cell.dp)
            Box(
                if (marked != null) circle.cornerRadius((cell / 2).dp).background(marked.color { it.primary }) else circle,
                contentAlignment = Alignment.Center,
            ) { content() }
        }
    }
}

/** The Hijri date, large, with the Gregorian date below it. */
class HijriWidget : ThemedWidget() {
    @Composable
    override fun Content(theme: ThemeConfig, tick: Int) {
        val context = LocalContext.current
        val locale = locale(context)
        val today = remember(tick) { LocalDate.now() }
        val hijri = Hijri.of(today)
        val size = LocalSize.current
        val day = min(size.width.value * 0.34f, size.height.value * 0.38f).coerceIn(24f, 72f)
        WidgetFrame(theme, padding = 10f, horizontal = Alignment.CenterHorizontally) {
            Text(hijri.day.toString(), style = theme.text(theme.sized(day, 700)) { it.primary }, maxLines = 1)
            Text(
                "${context.resources.getStringArray(R.array.hijri_months)[hijri.month - 1]} ${hijri.year}",
                style = theme.text(theme.sized((day * 0.34f).coerceAtLeast(12f), 700)) { it.onSurface }, maxLines = 1,
            )
            Text(
                today.format(DateTimeFormatter.ofPattern("EEEE d MMMM", locale)),
                style = theme.text(theme.sized((day * 0.25f).coerceAtLeast(11f), 400)) { it.onSurfaceMuted }, maxLines = 1,
            )
        }
    }
}

/** A picture from the user's album. A tap shows the next one. */
class PhotoWidget : ThemedWidget() {
    @Composable
    override fun Content(theme: ThemeConfig, tick: Int) {
        val context = LocalContext.current
        val frame = context.graph.frame
        val index by frame.index.collectAsState()
        val size = LocalSize.current
        val file = frame.picture(index)
        val bitmap = remember(file, size) {
            // At most 900 pixels a side: launchers refuse widgets with very large pictures.
            val scale = min(2.6f, 900f / maxOf(size.width.value, size.height.value, 1f))
            file?.let { PhotoLoader.decode(it, (size.width.value * scale).toInt(), (size.height.value * scale).toInt(), software = true) }
        }
        if (bitmap == null) {
            WidgetFrame(theme, horizontal = Alignment.CenterHorizontally) {
                Text(context.getString(R.string.widget_photo_empty), style = theme.text(theme.typography.body) { it.onSurfaceMuted })
            }
        } else {
            Image(
                ImageProvider(bitmap), contentDescription = null, contentScale = ContentScale.Crop,
                modifier = GlanceModifier.fillMaxSize().cornerRadius(theme.shape.widget.dp).clickable(actionRunCallback<NextPhotoAction>()),
            )
        }
    }
}

/** A battery ring. A tap reads the level again. */
class BatteryWidget : ThemedWidget() {
    @Composable
    override fun Content(theme: ThemeConfig, tick: Int) {
        val context = LocalContext.current
        val size = LocalSize.current
        val side = min(size.width.value, size.height.value).coerceIn(48f, 220f) - 20f
        val manager = context.getSystemService(BatteryManager::class.java)
        val level = remember(tick) { manager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.coerceIn(0, 100) ?: 0 }
        val charging = remember(tick) { manager?.isCharging == true }
        val palette = theme.palette(isNight(context))
        WidgetFrame(theme, padding = 10f, onClick = actionRunCallback<RefreshAction>(), horizontal = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.Center) {
                Image(
                    ImageProvider(remember(level, palette) { ring(level, palette) }),
                    contentDescription = context.getString(R.string.battery, level.toString()), modifier = GlanceModifier.size(side.dp),
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$level%", style = theme.text(theme.sized(side * 0.22f, 700)) { it.onSurface })
                    if (charging) Text(context.getString(R.string.charging), style = theme.text(theme.sized((side * 0.10f).coerceAtLeast(9f), 500)) { it.primary })
                }
            }
        }
    }

    private fun ring(level: Int, palette: ThemeConfig.Palette): Bitmap {
        val side = 360
        val stroke = side * 0.09f
        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
        }
        val box = RectF(stroke / 2, stroke / 2, side - stroke / 2, side - stroke / 2)
        paint.color = withAlpha(palette.onSurface, 0.12f)
        canvas.drawArc(box, 0f, 360f, false, paint)
        paint.color = if (level <= 20) palette.accent else palette.primary
        canvas.drawArc(box, -90f, 3.6f * level, false, paint)
        return bitmap
    }
}

/** Days until a date that the user sets in the app. */
class CountdownWidget : ThemedWidget() {
    @Composable
    override fun Content(theme: ThemeConfig, tick: Int) {
        val context = LocalContext.current
        val event by context.graph.countdown.state.collectAsState()
        val today = remember(tick) { LocalDate.now() }
        val size = LocalSize.current
        val font = min(size.width.value * 0.34f, size.height.value * 0.38f).coerceIn(24f, 80f)
        WidgetFrame(theme, padding = 10f, horizontal = Alignment.CenterHorizontally) {
            val current = event
            if (current == null) {
                Text(context.getString(R.string.widget_countdown_empty), style = theme.text(theme.typography.body) { it.onSurfaceMuted })
            } else {
                val days = ChronoUnit.DAYS.between(today, current.date)
                Text(abs(days).toString(), style = theme.text(theme.sized(font, 700)) { it.primary }, maxLines = 1)
                val label = if (days > 0) R.string.days_left else if (days == 0L) R.string.days_today else R.string.days_since
                Text(context.getString(label), style = theme.text(theme.typography.caption) { it.onSurfaceMuted }, maxLines = 1)
                if (current.title.isNotEmpty()) {
                    Spacer(GlanceModifier.height(theme.spacing.xs.dp))
                    Text(current.title, style = theme.text(theme.typography.body) { it.onSurface }.copy(textAlign = TextAlign.Center), maxLines = 1)
                }
            }
        }
    }
}
