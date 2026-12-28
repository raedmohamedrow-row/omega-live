package com.omega.live.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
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
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import com.omega.live.R
import com.omega.live.graph
import com.omega.live.theme.ThemeConfig
import com.omega.live.ui.MainActivity
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.min

/** One widget class for all lettering designs. The receiver that the user placed says which design it is. */
class ArtWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val widgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val receiver = AppWidgetManager.getInstance(context).getAppWidgetInfo(widgetId)?.provider?.className
        val design = WidgetKind.entries.firstOrNull { it.receiver.name == receiver }?.art ?: ArtDesign.DAY
        provideContent {
            val theme by context.graph.themes.active.collectAsState()
            val look by context.graph.look.state.collectAsState()
            val city by context.graph.city.state.collectAsState()
            val note by context.graph.note.text.collectAsState()
            val tick by WidgetUpdater.tick.collectAsState()
            val habits by context.graph.habits.state.collectAsState()
            Content(design, look.applyTo(theme), listOf(tick, city, note, habits))
        }
    }

    @Composable
    private fun Content(design: ArtDesign, theme: ThemeConfig, changed: List<Any>) {
        val context = LocalContext.current
        val size = LocalSize.current
        val w = size.width.value.coerceAtLeast(40f)
        val h = size.height.value.coerceAtLeast(30f)
        val night = isNight(context)
        val data = remember(changed) { ArtData.read(context) }
        val picture = remember(design, theme, w, h, night, data) {
            // Sharp, but small enough for the launcher to accept.
            val scale = min(context.resources.displayMetrics.density, 1000f / maxOf(w, h))
            val bitmap = Bitmap.createBitmap((w * scale).toInt(), (h * scale).toInt(), Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap).apply { scale(scale, scale) }
            val art = WidgetArt(context)
            // A clock is drawn live on top, so only its card goes into the picture.
            if (design.clock != null) art.card(canvas, w, h, theme, theme.palette(night)) else art.draw(canvas, design, w, h, theme, night, data)
            bitmap
        }
        val tap = when (design) {
            ArtDesign.SYSTEM, ArtDesign.BATTERY_BAR, ArtDesign.STEPS -> actionRunCallback<RefreshAction>()
            ArtDesign.WATER -> actionRunCallback<DrinkAction>()
            ArtDesign.BEADS -> actionRunCallback<BeadAction>()
            ArtDesign.VERSE -> actionRunCallback<NextVerseAction>()
            else -> actionStartActivity<MainActivity>()
        }
        Box(GlanceModifier.fillMaxSize().cornerRadius(min(theme.shape.widget, h / 2).dp).clickable(tap), contentAlignment = Alignment.Center) {
            Image(ImageProvider(picture), contentDescription = null, contentScale = ContentScale.FillBounds, modifier = GlanceModifier.fillMaxSize())
            if (design.clock != null) Clock(design.clock, w, h, theme, night)
            if (design == ArtDesign.PRAYER || design == ArtDesign.PRAYER_BAR) Remaining(design, w, h, theme, night, data)
        }
    }

    @Composable
    private fun Clock(clock: ClockFont, w: Float, h: Float, theme: ThemeConfig, night: Boolean) {
        val context = LocalContext.current
        // Measured, because the fonts differ a lot in width.
        val font = remember(clock, w, h) {
            val paint = android.graphics.Paint().apply {
                typeface = context.resources.getFont(clock.font)
                textSize = 100f
            }
            100f * min(w * 0.84f / paint.measureText("00:00"), h * 0.80f / (paint.fontMetrics.descent - paint.fontMetrics.ascent))
        }
        val views = RemoteViews(context.packageName, clock.layout).apply {
            setTextViewTextSize(R.id.widget_clock, TypedValue.COMPLEX_UNIT_DIP, font)
            setTextColor(R.id.widget_clock, theme.palette(night).primary)
        }
        AndroidRemoteViews(views, GlanceModifier.fillMaxSize())
    }

    /** Counts down to the next prayer by itself, second by second, without waking the app. */
    @Composable
    private fun Remaining(design: ArtDesign, w: Float, h: Float, theme: ThemeConfig, night: Boolean, data: ArtData) {
        val context = LocalContext.current
        val zone = ZoneId.of(data.city.zone)
        val now = LocalDateTime.now(zone)
        val left = Duration.between(now, PrayerTimes.next(now, data.city).at).toMillis()
        val views = RemoteViews(context.packageName, R.layout.widget_countdown_clock).apply {
            setChronometerCountDown(R.id.widget_countdown, true)
            setChronometer(R.id.widget_countdown, SystemClock.elapsedRealtime() + left, null, true)
            setTextColor(R.id.widget_countdown, theme.palette(night).onSurface)
            setTextViewTextSize(R.id.widget_countdown, TypedValue.COMPLEX_UNIT_DIP, min(24f, h * if (design == ArtDesign.PRAYER) 0.16f else 0.27f))
        }
        val pad = min(h * 0.13f, 18f)
        val top = if (design == ArtDesign.PRAYER) h * 0.22f else pad
        Box(GlanceModifier.fillMaxSize().padding(start = (pad * 1.3f).dp, top = top.dp, end = (w / 2).dp), contentAlignment = Alignment.TopStart) {
            AndroidRemoteViews(views, GlanceModifier.fillMaxWidth().height((h * if (design == ArtDesign.PRAYER) 0.22f else 0.38f).dp))
        }
    }
}
