package com.omega.live.update

import org.json.JSONException
import org.json.JSONObject

/** One published version of this app. */
data class Release(val code: Long, val name: String, val notes: String, val url: String, val size: Long, val sha256: String)

object ReleaseParser {
    private val tag = Regex("v1\\.0\\.(\\d{1,9})")
    private val digest = Regex("sha256:([a-f0-9]{64})")

    /**
     * Reads GitHub's answer about the latest release. [downloads] is the only place an APK may come from.
     * Returns null when the release has no APK that this app can check.
     */
    fun parse(text: String, downloads: String): Release? = try {
        val json = JSONObject(text)
        val name = json.getString("tag_name")
        val code = tag.matchEntire(name)?.groupValues?.get(1)?.toLong()
        val assets = json.getJSONArray("assets")
        val apk = (0 until assets.length()).map { assets.getJSONObject(it) }.firstOrNull { it.optString("name") == "omega-live.apk" }
        val url = apk?.optString("browser_download_url").orEmpty()
        val sum = digest.matchEntire(apk?.optString("digest").orEmpty())?.groupValues?.get(1)
        if (code == null || apk == null || sum == null || !url.startsWith(downloads)) null
        else Release(code, name.removePrefix("v"), json.optString("body").trim().take(1500), url, apk.optLong("size"), sum)
    } catch (e: JSONException) {
        null
    }
}
