package com.omega.live.widget

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.omega.live.R
import com.omega.live.feed.Match
import com.omega.live.graph
import com.omega.live.ui.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class NoticeSettings(val prayer: Boolean, val match: Boolean)

/**
 * Live notifications for the next prayer and the next match: a countdown and a progress bar in the notification
 * panel and on the lock screen. On Android 16 they ask to be a "live update", which Samsung shows in the Now Bar.
 */
class LiveNotice(private val context: Context) {
    private val prefs = context.getSharedPreferences("notice", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(NoticeSettings(prefs.getBoolean("prayer", false), prefs.getBoolean("match", false)))
    val state: StateFlow<NoticeSettings> = _state

    val isAllowed
        get() = Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun save(settings: NoticeSettings) {
        prefs.edit().putBoolean("prayer", settings.prayer).putBoolean("match", settings.match).apply()
        _state.value = settings
        refresh()
    }

    /** Draws both notifications again, or takes them away. The countdown in them runs by itself. */
    fun refresh() {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val settings = state.value
        if (!isAllowed) return
        val channel = NotificationChannel(CHANNEL, context.getString(R.string.notice_channel), NotificationManager.IMPORTANCE_DEFAULT)
        channel.setSound(null, null)
        channel.enableVibration(false)
        manager.createNotificationChannel(channel)

        if (settings.prayer) manager.notify(PRAYER, prayer()) else manager.cancel(PRAYER)
        val match = if (settings.match) context.graph.live.nextMatch(Instant.now()) else null
        if (match != null) manager.notify(MATCH, match(match)) else manager.cancel(MATCH)
    }

    private fun base(until: Long) = NotificationCompat.Builder(context, CHANNEL)
        .setSmallIcon(R.drawable.ic_omega)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setCategory(NotificationCompat.CATEGORY_PROGRESS)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setWhen(until)
        .setShowWhen(true)
        .setUsesChronometer(true)
        .setChronometerCountDown(true)
        .setRequestPromotedOngoing(true)
        .setContentIntent(
            PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE),
        )

    private fun prayer(): android.app.Notification {
        val arabic = context.resources.configuration.locales[0].language == "ar"
        val city = context.graph.city.state.value
        val zone = ZoneId.of(city.zone)
        val now = LocalDateTime.now(zone)
        val next = PrayerTimes.next(now, city)
        val name = if (arabic) next.prayer.arabic else next.prayer.english
        val time = next.at.toLocalTime().toString()
        val names = Prayer.entries.joinToString("   ") { if (arabic) it.arabic else it.english }
        // Five parts, one for each prayer. The part before the next prayer fills up as its time comes closer.
        val style = NotificationCompat.ProgressStyle()
            .setProgressSegments(Prayer.entries.map { NotificationCompat.ProgressStyle.Segment(PART).setColor(GOLD) })
            .setProgress(dayProgress(now, city, PART))
            .setStyledByProgress(true)
        return base(next.at.atZone(zone).toInstant().toEpochMilli())
            .setContentTitle("$name  $time")
            .setContentText(names)
            .setSubText(if (arabic) city.arabic else city.english)
            .setShortCriticalText(name)
            .setStyle(style)
            .build()
    }

    private fun match(match: Match): android.app.Notification {
        val time = match.start.atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH))
        val waited = PART - (Duration.between(Instant.now(), match.start).toMinutes() * PART / (WINDOW_HOURS * 60)).toInt().coerceIn(0, PART)
        return base(match.start.toEpochMilli())
            .setContentTitle("${match.home}  ×  ${match.away}")
            .setContentText(context.getString(R.string.match_starts, time))
            .setShortCriticalText(time)
            .setStyle(
                NotificationCompat.ProgressStyle()
                    .setProgressSegments(listOf(NotificationCompat.ProgressStyle.Segment(PART).setColor(GOLD)))
                    .setProgress(waited).setStyledByProgress(true),
            )
            .build()
    }

    companion object {
        /** A match shows from this many hours before it starts. */
        const val WINDOW_HOURS = 24L
        private const val CHANNEL = "live"
        private const val PRAYER = 1
        private const val MATCH = 2
        private const val PART = 100
        private const val GOLD = 0xFFF5B800.toInt()

        /** How far the day is, in parts of [part] for each prayer. Before Fajr the first part is filling up. */
        fun dayProgress(now: LocalDateTime, city: City, part: Int): Int {
            val today = now.toLocalDate()
            val next = PrayerTimes.next(now, city)
            val times = PrayerTimes.of(next.at.toLocalDate(), city)
            val before = when (next.prayer) {
                Prayer.FAJR -> next.at.toLocalDate().minusDays(1).let { it.atTime(PrayerTimes.of(it, city).getValue(Prayer.ISHA)) }
                else -> today.atTime(times.getValue(Prayer.entries[next.prayer.ordinal - 1]))
            }
            val whole = Duration.between(before, next.at).toMinutes().coerceAtLeast(1)
            val passed = Duration.between(before, now).toMinutes().coerceIn(0, whole)
            return next.prayer.ordinal * part + (passed * part / whole).toInt()
        }
    }
}
