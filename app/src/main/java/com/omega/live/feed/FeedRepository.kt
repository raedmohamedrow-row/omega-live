package com.omega.live.feed

import android.content.Context
import android.util.Log
import com.omega.live.BuildConfig
import com.omega.live.theme.ThemeStore
import com.omega.live.wallpaper.PhotoLoader
import com.omega.live.wallpaper.WallpaperSettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Reads the feed that the GitHub workflow publishes, and keeps the last good copy for offline use. */
class FeedRepository(
    private val context: Context,
    private val themes: ThemeStore,
    private val wallpaper: WallpaperSettingsStore,
) {
    private val cache = File(context.filesDir, "wallpapers.json")
    private val photos = File(context.filesDir, "photos")
    private val lock = Mutex()

    private val _items = MutableStateFlow(loadCached())
    val items: StateFlow<List<WallpaperItem>> = _items

    val isConfigured get() = BuildConfig.REPOSITORY.isNotEmpty()

    /** Downloads the wallpaper list and any new or changed themes. Throws [IOException] or a format error. */
    suspend fun sync() = lock.withLock {
        withContext(Dispatchers.IO) {
            if (!isConfigured) throw IOException("no feed address")
            val base = "https://raw.githubusercontent.com/${BuildConfig.REPOSITORY}/main/data"
            val text = download("$base/wallpapers.json", MAX_TEXT).decodeToString()
            val items = FeedParser.wallpapers(text)
            val temp = File(cache.path + ".tmp")
            temp.writeText(text)
            temp.renameTo(cache)
            _items.value = items

            val index = FeedParser.themes(download("$base/themes/index.json", MAX_TEXT).decodeToString())
            val known = context.getSharedPreferences("feed", Context.MODE_PRIVATE)
            for (entry in index) {
                if (known.getString(entry.id, null) == entry.sha256) continue
                try {
                    val body = download("$base/themes/${entry.file}", MAX_TEXT)
                    if (sha256(body) != entry.sha256) throw IOException("the file does not match the index")
                    themes.add(body.decodeToString())
                    known.edit().putString(entry.id, entry.sha256).apply()
                } catch (e: Exception) { // one bad theme must not block the others
                    Log.w(TAG, "Skipping theme ${entry.id}: ${e.message}")
                }
            }
            themes.keepGenerated(index.map { it.id }.toSet())
        }
    }

    /** Makes a photo of the feed the picture of the live wallpaper. */
    suspend fun apply(item: WallpaperItem) {
        val file = fetch(item)
        wallpaper.update { it.copy(usePhoto = true, photo = file, photoId = item.id) }
    }

    /** Downloads a photo at full size and checks it, unless it is already here. */
    suspend fun fetch(item: WallpaperItem): File = lock.withLock {
        withContext(Dispatchers.IO) {
            photos.mkdirs()
            val file = File(photos, "${item.id}.jpg")
            if (PhotoLoader.size(file) == null) {
                val temp = File(photos, "${item.id}.tmp")
                try {
                    temp.writeBytes(download(item.imageUrl, MAX_IMAGE))
                    val (width, height) = PhotoLoader.size(temp) ?: throw IOException("the photo is damaged")
                    if (width < 1080 || height < 1920) throw IOException("the photo is too small")
                    if (!temp.renameTo(file)) throw IOException("could not save the photo")
                } finally {
                    temp.delete()
                }
            }
            // Keep only this photo and the one in use, so the app does not grow with every update.
            val used = wallpaper.state.value.photo
            photos.listFiles().orEmpty().filterNot { it.name.startsWith(item.id) || it == used }.forEach { it.delete() }
            file
        }
    }

    private fun loadCached(): List<WallpaperItem> {
        val bundled = { context.assets.open("wallpapers.json").bufferedReader().use { it.readText() } }
        for (read in listOf({ cache.readText() }, bundled)) {
            try {
                return FeedParser.wallpapers(read())
            } catch (e: Exception) {
                Log.i(TAG, "No usable copy: ${e.message}")
            }
        }
        return emptyList()
    }

    private fun download(address: String, limit: Int): ByteArray {
        val connection = URL(address).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.instanceFollowRedirects = false // a redirect could leave the trusted hosts
            connection.setRequestProperty("User-Agent", USER_AGENT)
            if (connection.responseCode != 200) throw IOException("HTTP ${connection.responseCode}")
            connection.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) return out.toByteArray()
                    out.write(buffer, 0, count)
                    if (out.size() > limit) throw IOException("the file is too large")
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun sha256(body: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(body).joinToString("") { "%02x".format(it) }

    companion object {
        private const val TAG = "Feed"
        private const val MAX_TEXT = 2_000_000
        private const val MAX_IMAGE = 25_000_000

        /** Wikimedia asks every app to say who it is. */
        val USER_AGENT = "OmegaLive/${BuildConfig.VERSION_NAME} (https://github.com/${BuildConfig.REPOSITORY})"
    }
}
