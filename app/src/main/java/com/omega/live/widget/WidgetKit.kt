package com.omega.live.widget

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.TextStyle
import com.omega.live.R
import com.omega.live.graph
import com.omega.live.theme.ThemeConfig
import com.omega.live.ui.MainActivity
import com.omega.live.wallpaper.withAlpha

/** Every widget of the app, for the updater and for the list in the app. */
enum class WidgetKind(
    val receiver: Class<out OmegaWidgetReceiver>,
    @param:StringRes val title: Int,
    @param:StringRes val description: Int,
    val create: () -> GlanceAppWidget,
) {
    TODAY(TodayWidgetReceiver::class.java, R.string.widget_name, R.string.widget_description, ::TodayWidget),
    CLOCK(BigClockWidgetReceiver::class.java, R.string.widget_clock_name, R.string.widget_clock_description, ::BigClockWidget),
    MONTH(MonthWidgetReceiver::class.java, R.string.widget_month_name, R.string.widget_month_description, ::MonthWidget),
    HIJRI(HijriWidgetReceiver::class.java, R.string.widget_hijri_name, R.string.widget_hijri_description, ::HijriWidget),
    PHOTO(PhotoWidgetReceiver::class.java, R.string.widget_photo_name, R.string.widget_photo_description, ::PhotoWidget),
    BATTERY(BatteryWidgetReceiver::class.java, R.string.widget_battery_name, R.string.widget_battery_description, ::BatteryWidget),
    COUNTDOWN(CountdownWidgetReceiver::class.java, R.string.widget_countdown_name, R.string.widget_countdown_description, ::CountdownWidget),
}

/** Starts the periodic update with the first widget, and stops it with the last. */
abstract class OmegaWidgetReceiver : GlanceAppWidgetReceiver() {
    private fun reschedule(context: Context) =
        WidgetUpdater.schedule(context.applicationContext, context.graph.themes.active.value.widget.refreshMinutes)

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        reschedule(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        reschedule(context)
    }
}

class TodayWidgetReceiver : OmegaWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayWidget()
}

class BigClockWidgetReceiver : OmegaWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BigClockWidget()
}

class MonthWidgetReceiver : OmegaWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MonthWidget()
}

class HijriWidgetReceiver : OmegaWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HijriWidget()
}

class PhotoWidgetReceiver : OmegaWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PhotoWidget()
}

class BatteryWidgetReceiver : OmegaWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BatteryWidget()
}

class CountdownWidgetReceiver : OmegaWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CountdownWidget()
}

class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) =
        WidgetUpdater.updateNow(context)
}

class NextPhotoAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        context.graph.frame.advance()
        PhotoWidget().update(context, glanceId)
    }
}

/** A color that follows the phone's light or dark mode without a widget update. */
fun ThemeConfig.color(alpha: Float = 1f, pick: (ThemeConfig.Palette) -> Int) =
    ColorProvider(day = Color(withAlpha(pick(light), alpha)), night = Color(withAlpha(pick(dark), alpha)))

fun ThemeConfig.text(style: ThemeConfig.TextStyle, pick: (ThemeConfig.Palette) -> Int) = TextStyle(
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

/** The card that all widgets share: the theme's surface, corners and border. */
@Composable
fun WidgetFrame(
    theme: ThemeConfig,
    padding: Float = theme.widget.padding,
    onClick: Action = actionStartActivity<MainActivity>(),
    horizontal: Alignment.Horizontal = Alignment.Start,
    content: @Composable () -> Unit,
) {
    // A border is an outer box in the outline color, because Glance has no border of its own.
    val border = if (theme.card.style == ThemeConfig.CardStyle.OUTLINED) theme.card.borderWidth else 0f
    val alpha = theme.widget.backgroundAlpha * if (theme.card.style == ThemeConfig.CardStyle.GLASS) 0.7f else 1f
    Box(
        GlanceModifier.fillMaxSize()
            .cornerRadius(theme.shape.widget.dp)
            .background(theme.color(if (border > 0f) 1f else 0f) { it.outline })
            .padding(border.dp)
            .clickable(onClick),
    ) {
        Column(
            GlanceModifier.fillMaxSize()
                .cornerRadius((theme.shape.widget - border).coerceAtLeast(0f).dp)
                .background(theme.color(alpha) { it.surface })
                .padding(padding.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = horizontal,
        ) { content() }
    }
}

fun isNight(context: Context) =
    context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

/** A system TextClock: it ticks every minute without waking the app. [format] fixes the pattern, for hours or minutes alone. */
@Composable
fun TickingClock(
    theme: ThemeConfig, size: Float, centered: Boolean = false, format: Pair<String, String>? = null,
    pick: (ThemeConfig.Palette) -> Int = { it.onSurface },
) {
    val views = textClock(LocalContext.current, theme, size, centered, format, pick)
    // Foreign views take all the room there is, so they need a fixed height.
    AndroidRemoteViews(views, GlanceModifier.fillMaxWidth().height((size * 1.2f).dp))
}

private fun textClock(
    context: Context, theme: ThemeConfig, size: Float, centered: Boolean, format: Pair<String, String>?,
    pick: (ThemeConfig.Palette) -> Int,
) = RemoteViews(context.packageName, if (centered) R.layout.widget_clock_centered else R.layout.widget_clock).apply {
    setTextViewTextSize(R.id.widget_clock, TypedValue.COMPLEX_UNIT_DIP, size)
    if (format != null) {
        setCharSequence(R.id.widget_clock, "setFormat12Hour", format.first)
        setCharSequence(R.id.widget_clock, "setFormat24Hour", format.second)
    }
    if (Build.VERSION.SDK_INT >= 31) {
        setColorInt(R.id.widget_clock, "setTextColor", pick(theme.light), pick(theme.dark))
    } else {
        setTextColor(R.id.widget_clock, pick(theme.palette(isNight(context))))
    }
}
