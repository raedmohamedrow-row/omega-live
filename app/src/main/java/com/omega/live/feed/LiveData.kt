package com.omega.live.feed

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.omega.live.graph
import com.omega.live.widget.WidgetKind
import com.omega.live.widget.WidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.util.concurrent.TimeUnit

/** Arabic news feeds that the publishers offer openly. */
enum class NewsSource(val title: String, val url: String) {
    BBC("BBC عربي", "https://feeds.bbci.co.uk/arabic/rss.xml"),
    JAZEERA("الجزيرة", "https://www.aljazeera.net/rss"),
}

/** Leagues, with their numbers at TheSportsDB. */
enum class League(val arabic: String, val english: String, val id: Int) {
    SAUDI("دوري روشن السعودي", "Saudi Pro League", 4668),
    EGYPT("الدوري المصري", "Egyptian Premier League", 4829),
    CHAMPIONS("دوري أبطال أوروبا", "Champions League", 4480),
    ENGLAND("الدوري الإنجليزي", "Premier League", 4328),
    SPAIN("الدوري الإسباني", "La Liga", 4335),
}

/** What the news, football and video widgets show. The last good copy stays for when there is no network. */
class LiveData(private val context: Context) {
    private val prefs = context.getSharedPreferences("live", Context.MODE_PRIVATE)
    private val folder = File(context.filesDir, "live")

    private val _source = MutableStateFlow(NewsSource.entries.firstOrNull { it.name == prefs.getString("source", null) } ?: NewsSource.BBC)
    val source: StateFlow<NewsSource> = _source
    private val _league = MutableStateFlow(League.entries.firstOrNull { it.name == prefs.getString("league", null) } ?: League.SAUDI)
    val league: StateFlow<League> = _league

    /** Channel numbers with their names. */
    private val _channels = MutableStateFlow(
        prefs.getString("channels", "").orEmpty().lines().filter { "\t" in it }.map { it.substringBefore("\t") to it.substringAfter("\t") },
    )
    val channels: StateFlow<List<Pair<String, String>>> = _channels

    private val _news = MutableStateFlow(cached("news") { LiveParser.news(it) })
    val news: StateFlow<List<Headline>> = _news
    private val _matches = MutableStateFlow(cached("next") { LiveParser.matches(it) } + cached("past") { LiveParser.matches(it) })
    val matches: StateFlow<List<Match>> = _matches
    private val _videos = MutableStateFlow(allVideos())
    val videos: StateFlow<List<Video>> = _videos

    private val _team = MutableStateFlow(prefs.getString("team", "").orEmpty())
    val team: StateFlow<String> = _team

    fun chooseTeam(name: String) {
        prefs.edit().putString("team", name.trim().take(40)).apply()
        _team.value = name.trim().take(40)
    }

    /** The next match of the user's team, or of the league when no team is set. */
    fun nextMatch(now: Instant, hours: Long = 24 * 14): Match? = matches.value
        .filter { !it.hasScore && it.start.isAfter(now) && it.start.isBefore(now.plusSeconds(hours * 3600)) }
        .filter { team.value.isEmpty() || isTeam(it.home, team.value) || isTeam(it.away, team.value) }
        .minByOrNull { it.start }

    fun choose(source: NewsSource) {
        prefs.edit().putString("source", source.name).apply()
        _source.value = source
    }

    fun choose(league: League) {
        prefs.edit().putString("league", league.name).apply()
        _league.value = league
    }

    suspend fun refreshNews() = withContext(Dispatchers.IO) {
        val text = get(source.value.url, 3_000_000).decodeToString()
        val items = LiveParser.news(text)
        if (items.isEmpty()) throw IOException("no news in the feed")
        store("news", text)
        _news.value = items
    }

    suspend fun refreshMatches() = withContext(Dispatchers.IO) {
        // 123 is the public key that TheSportsDB gives to everyone. It returns only a few matches per request.
        val base = "https://www.thesportsdb.com/api/v1/json/123"
        val next = get("$base/eventsnextleague.php?id=${league.value.id}", 2_000_000).decodeToString()
        val past = get("$base/eventspastleague.php?id=${league.value.id}", 2_000_000).decodeToString()
        val items = LiveParser.matches(next) + LiveParser.matches(past)
        saveBadges(items)
        store("next", next)
        store("past", past)
        _matches.value = items
    }

    /** The club badges stay on the phone, so each one is fetched only once. */
    private fun saveBadges(items: List<Match>) {
        for (url in items.flatMap { listOf(it.homeBadge, it.awayBadge) }.filter { it.isNotEmpty() }.distinct()) {
            val file = badgeFile(url)
            if (file.exists()) continue
            try {
                file.writeBytes(get(url, 1_500_000))
            } catch (e: IOException) {
                Log.i(TAG, "No badge: ${e.message}")
            }
        }
    }

    private fun badgeFile(url: String) = File(File(folder, "badges").apply { mkdirs() }, url.substringAfterLast('/'))

    fun badge(url: String): Bitmap? {
        if (url.isEmpty()) return null
        val file = badgeFile(url)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0) return null
        val side = 128
        val sample = (minOf(bounds.outWidth, bounds.outHeight) / side).coerceAtLeast(1)
        return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?.let { Bitmap.createScaledBitmap(it, side, side * it.height / it.width, true) }
    }

    suspend fun refreshVideos() = withContext(Dispatchers.IO) {
        var failure: IOException? = null
        for ((id, _) in channels.value) {
            try {
                val text = get("https://www.youtube.com/feeds/videos.xml?channel_id=$id", 2_000_000).decodeToString()
                if (LiveParser.videos(text).isNotEmpty()) store("yt-$id", text)
            } catch (e: IOException) { // YouTube refuses this address now and then. The last copy stays.
                failure = e
            }
        }
        val videos = allVideos()
        for (video in videos.take(SHOWN)) if (!thumbnail(video).exists()) {
            try {
                thumbnail(video).writeBytes(get("https://i.ytimg.com/vi/${video.id}/mqdefault.jpg", 500_000))
            } catch (e: IOException) {
                Log.i(TAG, "No picture for ${video.id}")
            }
        }
        val keep = videos.take(SHOWN).map { thumbnail(it).name }
        folder.listFiles().orEmpty().filter { it.extension == "jpg" && it.name !in keep }.forEach { it.delete() }
        _videos.value = videos
        if (videos.isEmpty()) failure?.let { throw it }
    }

    fun thumbnail(video: Video) = File(folder.apply { mkdirs() }, "${video.id}.jpg")

    /** Accepts a channel link, an @name or a channel number. */
    suspend fun addChannel(input: String) = withContext(Dispatchers.IO) {
        if (channels.value.size >= 5) throw IOException("5 channels at most")
        val text = input.trim()
        val direct = Regex("UC[A-Za-z0-9_-]{22}").find(text)?.value
        val id = direct ?: run {
            val name = Regex("@[^/?\\s]+").find(text)?.value ?: throw IOException("write the channel link or @name")
            LiveParser.channelId(get("https://www.youtube.com/$name", 6_000_000).decodeToString()) ?: throw IOException("channel not found")
        }
        val feed = get("https://www.youtube.com/feeds/videos.xml?channel_id=$id", 2_000_000).decodeToString()
        val name = LiveParser.videos(feed).firstOrNull()?.channel ?: text.take(40)
        store("yt-$id", feed)
        saveChannels(channels.value.filter { it.first != id } + (id to name))
        refreshVideos()
    }

    fun removeChannel(id: String) {
        File(folder, "yt-$id").delete()
        saveChannels(channels.value.filter { it.first != id })
        _videos.value = allVideos()
    }

    private fun saveChannels(list: List<Pair<String, String>>) {
        prefs.edit().putString("channels", list.joinToString("\n") { "${it.first}\t${it.second.replace(Regex("[\\t\\n]"), " ")}" }).apply()
        _channels.value = list
    }

    private fun allVideos() = channels.value.flatMap { (id, _) -> cached("yt-$id") { LiveParser.videos(it) } }.sortedByDescending { it.published }

    private fun <T> cached(name: String, parse: (String) -> List<T>): List<T> = try {
        File(folder, name).takeIf { it.exists() }?.let { parse(it.readText()) }.orEmpty()
    } catch (e: Exception) {
        emptyList()
    }

    private fun store(name: String, text: String) {
        folder.mkdirs()
        val temp = File(folder, "$name.tmp")
        temp.writeText(text)
        temp.renameTo(File(folder, name))
    }

    private fun get(address: String, limit: Int): ByteArray {
        val connection = URL(address).openConnection() as HttpURLConnection // follows redirects, but never from https to http
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 20_000
            connection.setRequestProperty("User-Agent", FeedRepository.USER_AGENT)
            connection.setRequestProperty("Accept-Language", "ar,en")
            if (connection.responseCode != 200) throw IOException("HTTP ${connection.responseCode}")
            connection.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(32 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) return out.toByteArray()
                    out.write(buffer, 0, count)
                    if (out.size() > limit) throw IOException("the answer is too large")
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        const val SHOWN = 3
        private const val TAG = "LiveData"
    }
}

/** Refreshes only what a placed widget needs, once an hour. */
class LiveDataWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val live = applicationContext.graph.live
        for ((kind, refresh) in listOf<Pair<WidgetKind, suspend () -> Unit>>(
            WidgetKind.NEWS to live::refreshNews,
            WidgetKind.MATCHES to live::refreshMatches,
            WidgetKind.YOUTUBE to live::refreshVideos,
        )) {
            val notice = kind == WidgetKind.MATCHES &&
                (applicationContext.graph.notice.state.value.match || WidgetUpdater.isPlaced(applicationContext, WidgetKind.NEXT_MATCH))
            if (!notice && !WidgetUpdater.isPlaced(applicationContext, kind)) continue
            try {
                refresh()
            } catch (e: Exception) {
                Log.i("LiveDataWorker", "$kind keeps its last copy: ${e.message}")
            }
        }
        WidgetUpdater.updateNow(applicationContext)
        return Result.success()
    }

    companion object {
        private const val WORK = "live-data"

        fun runNow(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                "live-data-now", ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<LiveDataWorker>().build(),
            )
        }

        fun schedule(context: Context, needed: Boolean) {
            val work = WorkManager.getInstance(context)
            if (!needed) {
                work.cancelUniqueWork(WORK)
                return
            }
            val request = PeriodicWorkRequestBuilder<LiveDataWorker>(1, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            work.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
