package com.omega.live.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.text.format.DateFormat
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import com.omega.live.R
import com.omega.live.feed.LiveData
import com.omega.live.feed.Match
import com.omega.live.feed.teamName
import com.omega.live.graph
import com.omega.live.theme.ThemeConfig
import com.omega.live.wallpaper.PhotoLoader
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.min

private fun open(link: String) = actionStartActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

private fun isArabic(context: Context) = context.resources.configuration.locales[0].language == "ar"

private fun size(size: Float, weight: Int) = ThemeConfig.TextStyle(size, weight)

@Composable
private fun Header(theme: ThemeConfig, title: String) {
    Text(title, style = theme.text(size(13f, 700)) { it.primary }, maxLines = 1, modifier = GlanceModifier.fillMaxWidth())
}

@Composable
private fun Empty(theme: ThemeConfig, message: Int) {
    Text(LocalContext.current.getString(message), style = theme.text(theme.typography.body) { it.onSurfaceMuted })
}

/** The latest headlines. A tap on one opens it at the publisher. */
class NewsWidget : ThemedWidget() {
    @Composable
    override fun Content(theme: ThemeConfig, tick: Int) {
        val live = LocalContext.current.graph.live
        val news by live.news.collectAsState()
        val source by live.source.collectAsState()
        val rows = ((LocalSize.current.height.value - 44f) / 42f).toInt().coerceIn(1, 7)
        WidgetFrame(theme, padding = 14f, onClick = actionRunCallback<RefreshLiveAction>()) {
            Header(theme, source.title)
            Spacer(GlanceModifier.height(4.dp))
            if (news.isEmpty()) Empty(theme, R.string.live_empty)
            Column(GlanceModifier.fillMaxWidth()) {
                for (item in news.take(rows)) Text(
                    item.title, style = theme.text(size(14f, 500)) { it.onSurface }, maxLines = 2,
                    modifier = GlanceModifier.fillMaxWidth().padding(vertical = 3.dp).clickable(open(item.link)),
                )
            }
        }
    }
}

/** The next match of the user's team: both badges, and a countdown to the start. */
class NextMatchWidget : ThemedWidget() {
    @Composable
    override fun Content(theme: ThemeConfig, tick: Int) {
        val context = LocalContext.current
        val live = context.graph.live
        val matches by live.matches.collectAsState()
        val team by live.team.collectAsState()
        val match = remember(matches, team, tick) { live.nextMatch(Instant.now()) }
        val arabic = isArabic(context)
        WidgetFrame(theme, padding = 12f, horizontal = Alignment.CenterHorizontally, onClick = actionRunCallback<RefreshLiveAction>()) {
            if (match == null) {
                Empty(theme, R.string.live_empty)
                return@WidgetFrame
            }
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Side(theme, live, match.home, match.homeBadge, arabic, GlanceModifier.defaultWeight())
                Column(GlanceModifier.width(112.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    val soon = match.start.isBefore(Instant.now().plusSeconds(24 * 3600))
                    val local = match.start.atZone(ZoneId.systemDefault())
                    val hour = local.format(DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm", Locale.ENGLISH))
                    Text(context.getString(R.string.kick_off), style = theme.text(size(12f, 500)) { it.onSurfaceMuted }, maxLines = 1)
                    if (soon) {
                        val left = match.start.toEpochMilli() - System.currentTimeMillis()
                        val views = RemoteViews(context.packageName, R.layout.widget_countdown_centered).apply {
                            setChronometerCountDown(R.id.widget_countdown, true)
                            setChronometer(R.id.widget_countdown, SystemClock.elapsedRealtime() + left, null, true)
                            setTextColor(R.id.widget_countdown, theme.palette(isNight(context)).onSurface)
                            setTextViewTextSize(R.id.widget_countdown, TypedValue.COMPLEX_UNIT_DIP, 24f)
                        }
                        AndroidRemoteViews(views, GlanceModifier.fillMaxWidth().height(32.dp))
                        Text(hour, style = theme.text(size(12f, 500)) { it.primary }, maxLines = 1)
                    } else {
                        Text(hour, style = theme.text(size(24f, 700)) { it.onSurface }, maxLines = 1)
                        val day = local.format(DateTimeFormatter.ofPattern("EEEE d/M", if (arabic) Locale.forLanguageTag("ar-u-nu-latn") else Locale.ENGLISH))
                        Text(day, style = theme.text(size(12f, 500)) { it.primary }, maxLines = 1)
                    }
                }
                Side(theme, live, match.away, match.awayBadge, arabic, GlanceModifier.defaultWeight())
            }
        }
    }

    @Composable
    private fun Side(theme: ThemeConfig, live: LiveData, name: String, badge: String, arabic: Boolean, modifier: GlanceModifier) {
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            val picture = remember(badge) { live.badge(badge) }
            if (picture != null) Image(ImageProvider(picture), contentDescription = null, modifier = GlanceModifier.size(46.dp))
            Text(teamName(name, arabic), style = theme.text(size(13f, 700)) { it.onSurface }.copy(textAlign = TextAlign.Center), maxLines = 1)
        }
    }
}

/** Results and the next matches of one league. */
class MatchesWidget : ThemedWidget() {
    @Composable
    override fun Content(theme: ThemeConfig, tick: Int) {
        val context = LocalContext.current
        val live = context.graph.live
        val matches by live.matches.collectAsState()
        val league by live.league.collectAsState()
        val rows = ((LocalSize.current.height.value - 44f) / 26f).toInt().coerceIn(1, 9)
        val now = remember(tick) { Instant.now() }
        // The last results first, then what comes next.
        val past = matches.filter { it.hasScore }.sortedBy { it.start }.takeLast(rows / 2)
        val next = matches.filter { !it.hasScore && it.start.isAfter(now.minusSeconds(3 * 3600)) }.sortedBy { it.start }.take(rows - past.size)
        WidgetFrame(theme, padding = 14f, onClick = actionRunCallback<RefreshLiveAction>()) {
            Header(theme, if (isArabic(context)) league.arabic else league.english)
            Spacer(GlanceModifier.height(4.dp))
            if (past.isEmpty() && next.isEmpty()) Empty(theme, R.string.live_empty)
            Column(GlanceModifier.fillMaxWidth()) { for (match in past + next) MatchRow(theme, match) }
        }
    }

    @Composable
    private fun MatchRow(theme: ThemeConfig, match: Match) {
        val context = LocalContext.current
        val local = match.start.atZone(ZoneId.systemDefault())
        val pattern = if (DateFormat.is24HourFormat(context)) "d/M HH:mm" else "d/M h:mm"
        val middle = if (match.hasScore) "${match.homeGoals} - ${match.awayGoals}" else local.format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH))
        Row(GlanceModifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(teamName(match.home, isArabic(context)), style = theme.text(size(13f, 500)) { it.onSurface }.copy(textAlign = TextAlign.End), maxLines = 1, modifier = GlanceModifier.defaultWeight())
            Text(middle, style = theme.text(size(12f, 700)) { if (match.hasScore) it.primary else it.onSurfaceMuted }.copy(textAlign = TextAlign.Center), maxLines = 1, modifier = GlanceModifier.width(82.dp))
            Text(teamName(match.away, isArabic(context)), style = theme.text(size(13f, 500)) { it.onSurface }, maxLines = 1, modifier = GlanceModifier.defaultWeight())
        }
    }
}

/** The newest videos of the channels that the user chose. */
class YouTubeWidget : ThemedWidget() {
    @Composable
    override fun Content(theme: ThemeConfig, tick: Int) {
        val context = LocalContext.current
        val live = context.graph.live
        val videos by live.videos.collectAsState()
        val rows = ((LocalSize.current.height.value - 40f) / 62f).toInt().coerceIn(1, LiveData.SHOWN)
        WidgetFrame(theme, padding = 14f, onClick = actionRunCallback<RefreshLiveAction>()) {
            Header(theme, "YouTube")
            Spacer(GlanceModifier.height(6.dp))
            if (videos.isEmpty()) Empty(theme, R.string.youtube_empty)
            Column(GlanceModifier.fillMaxWidth()) {
                for (video in videos.take(rows)) Row(
                    GlanceModifier.fillMaxWidth().padding(bottom = 6.dp).clickable(open("https://www.youtube.com/watch?v=${video.id}")),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val picture = remember(video.id, tick) { live.thumbnail(video).takeIf { it.exists() }?.let { PhotoLoader.decode(it, 288, 162, software = true) } }
                    if (picture != null) {
                        Image(
                            ImageProvider(picture), contentDescription = null, contentScale = ContentScale.Crop,
                            modifier = GlanceModifier.width(96.dp).height(54.dp).cornerRadius(10.dp),
                        )
                        Spacer(GlanceModifier.width(10.dp))
                    }
                    Column(GlanceModifier.defaultWeight()) {
                        Text(video.title, style = theme.text(size(13f, 500)) { it.onSurface }, maxLines = 2)
                        Text(video.channel, style = theme.text(size(11f, 400)) { it.onSurfaceMuted }, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** The social apps that are on this phone, with their own icons. Nothing to set up. */
class SocialWidget : ThemedWidget() {
    @Composable
    override fun Content(theme: ThemeConfig, tick: Int) {
        val context = LocalContext.current
        val size = LocalSize.current
        val apps = remember(tick) {
            KNOWN.mapNotNull { name ->
                val launch = context.packageManager.getLaunchIntentForPackage(name) ?: return@mapNotNull null
                launch to context.packageManager.getApplicationIcon(name).toBitmap(144, 144)
            }.take(8)
        }
        WidgetFrame(theme, padding = 10f, horizontal = Alignment.CenterHorizontally) {
            if (apps.isEmpty()) Empty(theme, R.string.social_empty)
            val rows = apps.chunked(4)
            val tile = min((size.width.value - 24f) / 4.4f, (size.height.value - 16f) / (rows.size.coerceAtLeast(1) * 1.12f)).coerceIn(28f, 76f)
            for (row in rows) Row(GlanceModifier.fillMaxWidth()) {
                for ((launch, icon) in row) Box(GlanceModifier.defaultWeight(), contentAlignment = Alignment.Center) {
                    Box(
                        GlanceModifier.size(tile.dp).cornerRadius((tile * 0.3f).dp).background(theme.color(0.10f) { it.onSurface }).clickable(actionStartActivity(launch)),
                        contentAlignment = Alignment.Center,
                    ) { Image(ImageProvider(icon), contentDescription = null, modifier = GlanceModifier.size((tile * 0.70f).dp)) }
                }
                repeat(4 - row.size) { Spacer(GlanceModifier.defaultWeight()) }
            }
        }
    }

    private companion object {
        val KNOWN = listOf(
            "com.whatsapp", "com.facebook.katana", "com.instagram.android", "com.google.android.youtube", "com.zhiliaoapp.musically",
            "com.snapchat.android", "com.twitter.android", "org.telegram.messenger", "com.facebook.orca", "com.linkedin.android",
            "com.whatsapp.w4b", "com.ss.android.ugc.trill", "com.instagram.barcelona", "com.pinterest", "com.reddit.frontpage", "com.discord",
        )
    }
}
