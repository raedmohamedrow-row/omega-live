package com.omega.live.widget

import android.content.Context
import com.omega.live.wallpaper.Album
import com.omega.live.wallpaper.WallpaperSettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.time.LocalDate

/** The short note on the Today widget. */
class NoteStore(context: Context) {
    private val prefs = context.getSharedPreferences("note", Context.MODE_PRIVATE)
    private val _text = MutableStateFlow(prefs.getString("text", "").orEmpty())
    val text: StateFlow<String> = _text

    fun save(value: String) {
        val clean = value.trim().take(200)
        prefs.edit().putString("text", clean).apply()
        _text.value = clean
    }
}

data class Countdown(val title: String, val date: LocalDate)

/** The day that the countdown widget waits for. */
class CountdownStore(context: Context) {
    private val prefs = context.getSharedPreferences("countdown", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<Countdown?> = _state

    fun save(title: String, date: LocalDate) {
        prefs.edit().putString("title", title.trim().take(40)).putLong("day", date.toEpochDay()).apply()
        _state.value = load()
    }

    private fun load() = if (prefs.contains("day")) {
        Countdown(prefs.getString("title", "").orEmpty(), LocalDate.ofEpochDay(prefs.getLong("day", 0)))
    } else {
        null
    }
}

/** Which picture the photo widget shows: the user's album, or the wallpaper photo while the album is empty. */
class PhotoFrame(context: Context, private val album: Album, private val wallpaper: WallpaperSettingsStore) {
    private val prefs = context.getSharedPreferences("frame", Context.MODE_PRIVATE)
    private val _index = MutableStateFlow(prefs.getInt("index", 0))
    val index: StateFlow<Int> = _index

    fun picture(index: Int): File? {
        val pictures = album.pictures.value
        return if (pictures.isEmpty()) wallpaper.state.value.photo else pictures[index.mod(pictures.size)]
    }

    fun advance() {
        _index.update { it + 1 }
        prefs.edit().putInt("index", _index.value).apply()
    }
}
