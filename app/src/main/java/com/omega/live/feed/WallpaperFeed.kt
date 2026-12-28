package com.omega.live.feed

import com.omega.live.BuildConfig
import org.json.JSONObject
import java.net.URI
import java.net.URISyntaxException

/** One entry of data/wallpapers.json. */
data class WallpaperItem(
    val id: String,
    val category: String,
    val title: String,
    val author: String,
    val licenseName: String,
    val sourcePage: String,
    val imageUrl: String,
    val thumbUrl: String,
    val isDark: Boolean,
) {
    /** Sharper than the thumbnail, and much smaller than the original. */
    val previewUrl: String
        get() = when {
            "/500px-" in thumbUrl -> thumbUrl.replace("/500px-", "/1280px-")
            thumbUrl.startsWith("https://raw.githubusercontent.com/") -> imageUrl
            else -> thumbUrl
        }
}

data class ThemeEntry(val id: String, val file: String, val sha256: String)

object FeedParser {
    private const val VERSION = 1
    private val idPattern = Regex("[a-z]+-[a-f0-9]{12}")
    private val themeFile = Regex("[a-z0-9][a-z0-9-]*\\.json")

    /** The app downloads images from these hosts only, whatever the feed says. */
    private val imageHosts = setOf("upload.wikimedia.org", "images-assets.nasa.gov")

    fun wallpapers(text: String): List<WallpaperItem> {
        val array = root(text).getJSONArray("items")
        return (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            WallpaperItem(
                id = item.optString("id"),
                category = item.optString("category"),
                title = item.optString("title"),
                author = item.optString("author"),
                licenseName = item.optJSONObject("license")?.optString("name").orEmpty(),
                sourcePage = item.optString("sourcePage"),
                imageUrl = item.optString("imageUrl"),
                thumbUrl = item.optString("thumbUrl"),
                isDark = item.optString("tone") == "dark",
            ).takeIf {
                idPattern.matches(it.id) && isTrustedImage(it.imageUrl) && isTrustedImage(it.thumbUrl) &&
                    it.sourcePage.startsWith("https://")
            }
        }
    }

    fun themes(text: String): List<ThemeEntry> {
        val array = root(text).getJSONArray("themes")
        return (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            ThemeEntry(item.optString("id"), item.optString("file"), item.optString("sha256"))
                .takeIf { themeFile.matches(it.file) && it.file == "${it.id}.json" }
        }
    }

    fun isTrustedImage(url: String): Boolean = try {
        val uri = URI(url)
        uri.scheme == "https" && (uri.host in imageHosts || isOwnRender(uri))
    } catch (e: URISyntaxException) {
        false
    }

    /** The project's own 3D pictures come from the renders folder of the repository that built the app. */
    private fun isOwnRender(uri: URI) = uri.host == "raw.githubusercontent.com" && BuildConfig.REPOSITORY.isNotEmpty() &&
        uri.path.startsWith("/${BuildConfig.REPOSITORY}/main/renders/") && ".." !in uri.path

    private fun root(text: String): JSONObject {
        val json = JSONObject(text)
        require(json.getInt("schemaVersion") == VERSION) { "the feed needs a newer version of the app" }
        return json
    }
}
