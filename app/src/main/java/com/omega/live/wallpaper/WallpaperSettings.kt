package com.omega.live.wallpaper

import android.content.Context
import com.omega.live.theme.ThemeConfig.ClockStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

data class WallpaperSettings(
    val usePhoto: Boolean,
    val photo: File?,
    val photoId: String?,
    val showClock: Boolean,
    val clockStyle: ClockStyle,
    val strength: Float,
    val autoRotate: Boolean,
) {
    /** A subject cut-out next to the photo, if one was made: photo.jpg and photo.cutout.png. */
    val cutout: File? get() = photo?.let { File(it.parentFile, "${it.nameWithoutExtension}.cutout.png") }?.takeIf { it.exists() }
}

class WallpaperSettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("wallpaper", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<WallpaperSettings> = _state

    @Synchronized
    fun update(change: (WallpaperSettings) -> WallpaperSettings) {
        val next = change(_state.value)
        prefs.edit()
            .putBoolean("usePhoto", next.usePhoto)
            .putString("photo", next.photo?.path)
            .putString("photoId", next.photoId)
            .putBoolean("showClock", next.showClock)
            .putString("clockStyle", next.clockStyle.name)
            .putFloat("strength", next.strength)
            .putBoolean("autoRotate", next.autoRotate)
            .apply()
        _state.value = next
    }

    private fun load(): WallpaperSettings {
        val photo = prefs.getString("photo", null)?.let(::File)?.takeIf { it.exists() }
        return WallpaperSettings(
            usePhoto = photo != null && prefs.getBoolean("usePhoto", false),
            photo = photo,
            photoId = prefs.getString("photoId", null),
            showClock = prefs.getBoolean("showClock", true),
            clockStyle = ClockStyle.entries.firstOrNull { it.name == prefs.getString("clockStyle", null) } ?: ClockStyle.BIG,
            strength = prefs.getFloat("strength", 0.6f),
            autoRotate = prefs.getBoolean("autoRotate", false),
        )
    }
}
