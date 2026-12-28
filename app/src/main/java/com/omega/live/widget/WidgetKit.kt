package com.omega.live.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.graphics.Bitmap
import android.content.res.Configuration
import android.os.Build
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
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
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.TextStyle
import com.omega.live.R
import com.omega.live.feed.LiveDataWorker
import com.omega.live.graph
import com.omega.live.theme.ThemeConfig
import com.omega.live.ui.MainActivity
import com.omega.live.wallpaper.withAlpha

/** Every widget of the app, for the updater and for the list in the app. */
enum class WidgetKind(
    val receiver: Class<out AppWidgetProvider>,
    @param:StringRes val title: Int,
    @param:StringRes val description: Int,
    val create: () -> GlanceAppWidget,
    /** Set for the lettering widgets, which [WidgetArt] draws. */
    val art: ArtDesign? = null,
    /** The picture for the list in the app, for the other widgets. */
    @param:DrawableRes val picture: Int = 0,
) {
    NEWS(NewsWidgetReceiver::class.java, R.string.widget_news_name, R.string.widget_news_description, ::NewsWidget, picture = R.drawable.glass_widget_news),
    NEXT_MATCH(NextMatchWidgetReceiver::class.java, R.string.widget_next_match_name, R.string.widget_next_match_description, ::NextMatchWidget, picture = R.drawable.glass_widget_next_match),
    MATCHES(MatchesWidgetReceiver::class.java, R.string.widget_matches_name, R.string.widget_matches_description, ::MatchesWidget, picture = R.drawable.glass_widget_matches),
    YOUTUBE(YouTubeWidgetReceiver::class.java, R.string.widget_youtube_name, R.string.widget_youtube_description, ::YouTubeWidget, picture = R.drawable.glass_widget_youtube),
    SOCIAL(SocialWidgetReceiver::class.java, R.string.widget_social_name, R.string.widget_social_description, ::SocialWidget, picture = R.drawable.glass_widget_social),
    GREETING(GreetingWidgetReceiver::class.java, R.string.widget_greeting_name, R.string.widget_greeting_description, ::ArtWidget, ArtDesign.GREETING),
    WATER(WaterWidgetReceiver::class.java, R.string.widget_water_name, R.string.widget_water_description, ::ArtWidget, ArtDesign.WATER),
    STEPS(StepsWidgetReceiver::class.java, R.string.widget_steps_name, R.string.widget_steps_description, ::ArtWidget, ArtDesign.STEPS),
    BEADS(BeadsWidgetReceiver::class.java, R.string.widget_beads_name, R.string.widget_beads_description, ::ArtWidget, ArtDesign.BEADS),
    PRAYER_RING(PrayerRingWidgetReceiver::class.java, R.string.widget_prayer_ring_name, R.string.widget_prayer_ring_description, ::ArtWidget, ArtDesign.PRAYER_RING),
    MONTH_ART(MonthArtWidgetReceiver::class.java, R.string.widget_month_art_name, R.string.widget_month_art_description, ::ArtWidget, ArtDesign.MONTH_ART),
    DATE_SQUARE(DateSquareWidgetReceiver::class.java, R.string.widget_date_square_name, R.string.widget_date_square_description, ::ArtWidget, ArtDesign.DATE_SQUARE),
    DATE_BANNER(DateBannerWidgetReceiver::class.java, R.string.widget_date_banner_name, R.string.widget_date_banner_description, ::ArtWidget, ArtDesign.DATE_BANNER),
    YEAR(YearWidgetReceiver::class.java, R.string.widget_year_name, R.string.widget_year_description, ::ArtWidget, ArtDesign.YEAR),
    PRAYER(PrayerWidgetReceiver::class.java, R.string.widget_prayer_name, R.string.widget_prayer_description, ::ArtWidget, ArtDesign.PRAYER),
    PRAYER_BAR(PrayerBarWidgetReceiver::class.java, R.string.widget_prayer_bar_name, R.string.widget_prayer_bar_description, ::ArtWidget, ArtDesign.PRAYER_BAR),
    VERSE(VerseWidgetReceiver::class.java, R.string.widget_verse_name, R.string.widget_verse_description, ::ArtWidget, ArtDesign.VERSE),
    DAY(DayWidgetReceiver::class.java, R.string.widget_day_name, R.string.widget_day_description, ::ArtWidget, ArtDesign.DAY),
    DATE_PAIR(DatePairWidgetReceiver::class.java, R.string.widget_date_pair_name, R.string.widget_date_pair_description, ::ArtWidget, ArtDesign.DATE_PAIR),
    DATE_WIDE(DateWideWidgetReceiver::class.java, R.string.widget_date_wide_name, R.string.widget_date_wide_description, ::ArtWidget, ArtDesign.DATE_WIDE),
    DAY_WIDE(DayWideWidgetReceiver::class.java, R.string.widget_day_wide_name, R.string.widget_day_wide_description, ::ArtWidget, ArtDesign.DAY_WIDE),
    CLOCK_RETRO(ClockRetroWidgetReceiver::class.java, R.string.widget_clock_retro_name, R.string.widget_clock_retro_description, ::ArtWidget, ArtDesign.CLOCK_RETRO),
    CLOCK_NEON(ClockNeonWidgetReceiver::class.java, R.string.widget_clock_neon_name, R.string.widget_clock_neon_description, ::ArtWidget, ArtDesign.CLOCK_NEON),
    CLOCK_TALL(ClockTallWidgetReceiver::class.java, R.string.widget_clock_tall_name, R.string.widget_clock_tall_description, ::ArtWidget, ArtDesign.CLOCK_TALL),
    CLOCK_DECO(ClockDecoWidgetReceiver::class.java, R.string.widget_clock_deco_name, R.string.widget_clock_deco_description, ::ArtWidget, ArtDesign.CLOCK_DECO),
    CALENDAR(CalendarWidgetReceiver::class.java, R.string.widget_calendar_name, R.string.widget_calendar_description, ::ArtWidget, ArtDesign.CALENDAR),
    APPS(AppsWidgetReceiver::class.java, R.string.widget_apps_name, R.string.widget_apps_description, ::AppsWidget, picture = R.drawable.glass_widget_apps),
    SEARCH(SearchWidgetReceiver::class.java, R.string.widget_search_name, R.string.widget_search_description, ::SearchWidget, picture = R.drawable.glass_widget_search),
    SYSTEM(SystemWidgetReceiver::class.java, R.string.widget_system_name, R.string.widget_system_description, ::ArtWidget, ArtDesign.SYSTEM),
    BATTERY_BAR(BatteryBarWidgetReceiver::class.java, R.string.widget_battery_bar_name, R.string.widget_battery_bar_description, ::ArtWidget, ArtDesign.BATTERY_BAR),
    WORDS(WordsWidgetReceiver::class.java, R.string.widget_words_name, R.string.widget_words_description, ::ArtWidget, ArtDesign.WORDS),
    TODAY(TodayWidgetReceiver::class.java, R.string.widget_name, R.string.widget_description, ::TodayWidget, picture = R.drawable.glass_today_widget),
    CLOCK(BigClockWidgetReceiver::class.java, R.string.widget_clock_name, R.string.widget_clock_description, ::BigClockWidget, picture = R.drawable.glass_big_clock_widget),
    MONTH(MonthWidgetReceiver::class.java, R.string.widget_month_name, R.string.widget_month_description, ::MonthWidget, picture = R.drawable.glass_month_widget),
    HIJRI(HijriWidgetReceiver::class.java, R.string.widget_hijri_name, R.string.widget_hijri_description, ::HijriWidget, picture = R.drawable.glass_hijri_widget),
    PHOTO(PhotoWidgetReceiver::class.java, R.string.widget_photo_name, R.string.widget_photo_description, ::PhotoWidget, picture = R.drawable.preview_photo_widget),
    BATTERY(BatteryWidgetReceiver::class.java, R.string.widget_battery_name, R.string.widget_battery_description, ::BatteryWidget, picture = R.drawable.glass_battery_widget),
    COUNTDOWN(CountdownWidgetReceiver::class.java, R.string.widget_countdown_name, R.string.widget_countdown_description, ::CountdownWidget, picture = R.drawable.glass_countdown_widget),
    ;

    companion object {
        /** The kind of a widget on the home screen. */
        fun of(context: Context, id: Int): WidgetKind? {
            val name = AppWidgetManager.getInstance(context)?.getAppWidgetInfo(id)?.provider?.className
            return entries.firstOrNull { it.receiver.name == name }
        }
    }
}

/** The picture behind the card of the widget that is being drawn. */
val LocalBackdrop = staticCompositionLocalOf<Bitmap?> { null }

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

abstract class ArtWidgetReceiver : OmegaWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ArtWidget()
}

class AppsWidgetReceiver : OmegaWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = AppsWidget()
}

class SearchWidgetReceiver : OmegaWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SearchWidget()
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

class PrayerWidgetReceiver : ArtWidgetReceiver()
class PrayerBarWidgetReceiver : ArtWidgetReceiver()
class VerseWidgetReceiver : ArtWidgetReceiver()
class DayWidgetReceiver : ArtWidgetReceiver()
class DatePairWidgetReceiver : ArtWidgetReceiver()
class DateWideWidgetReceiver : ArtWidgetReceiver()
class DayWideWidgetReceiver : ArtWidgetReceiver()
class PrayerRingWidgetReceiver : ArtWidgetReceiver()
class MonthArtWidgetReceiver : ArtWidgetReceiver()
class DateSquareWidgetReceiver : ArtWidgetReceiver()
class DateBannerWidgetReceiver : ArtWidgetReceiver()
class YearWidgetReceiver : ArtWidgetReceiver()
class CalendarWidgetReceiver : ArtWidgetReceiver()
class SystemWidgetReceiver : ArtWidgetReceiver()
class BatteryBarWidgetReceiver : ArtWidgetReceiver()
class WordsWidgetReceiver : ArtWidgetReceiver()

class NewsWidgetReceiver : OmegaWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NewsWidget()
}

class NextMatchWidgetReceiver : OmegaWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NextMatchWidget()
}

class MatchesWidgetReceiver : OmegaWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MatchesWidget()
}

class YouTubeWidgetReceiver : OmegaWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = YouTubeWidget()
}

class SocialWidgetReceiver : OmegaWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SocialWidget()
}

class GreetingWidgetReceiver : ArtWidgetReceiver()
class WaterWidgetReceiver : ArtWidgetReceiver()
class StepsWidgetReceiver : ArtWidgetReceiver()
class BeadsWidgetReceiver : ArtWidgetReceiver()

class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        context.graph.habits.readSteps()
        WidgetUpdater.updateNow(context)
    }
}

class RefreshLiveAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) =
        LiveDataWorker.runNow(context)
}

/** For taps that change a number. The change is saved first, so no tap gets lost. */
abstract class HabitAction(private val change: (Habits) -> Unit) : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        change(context.graph.habits)
        ArtWidget().update(context, glanceId)
    }
}

class DrinkAction : HabitAction({ it.drink(1) })
class BeadAction : HabitAction({ it.bead() })
class NextVerseAction : HabitAction({ it.nextVerse() })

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
    val backdrop = LocalBackdrop.current
    if (backdrop != null) {
        Column(
            GlanceModifier.fillMaxSize().cornerRadius(theme.shape.widget.dp).background(ImageProvider(backdrop), ContentScale.Crop)
                .clickable(onClick).padding(padding.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalAlignment = horizontal,
        ) { content() }
        return
    }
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
