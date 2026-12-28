package com.omega.live.widget

import android.content.Context
import com.omega.live.theme.ThemeConfig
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

/** What the widget's card is made of. */
enum class Glass { BLUR, THEME, FROST, SMOKE, CLEAR }

/** The user's choice for all widgets, on top of the theme. [color] is null for the theme's own color. */
data class WidgetLook(val glass: Glass, val color: Int?) {
    fun applyTo(theme: ThemeConfig): ThemeConfig {
        fun palette(base: ThemeConfig.Palette): ThemeConfig.Palette {
            val glassy = if (glass == Glass.THEME) base else base.copy(
                surface = when (glass) { Glass.FROST -> 0xFFFFFFFF.toInt(); Glass.BLUR -> 0xFF20242E.toInt(); else -> 0xFF000000.toInt() },
                onSurface = 0xFFFFFFFF.toInt(), onSurfaceMuted = 0xFFDADAE0.toInt(),
                primary = 0xFFFFFFFF.toInt(), onPrimary = 0xFF101014.toInt(), accent = 0xFFFFB4A8.toInt(),
            )
            return if (color == null) glassy else glassy.copy(primary = color, onPrimary = readableOn(color))
        }
        return theme.copy(
            light = palette(theme.light), dark = palette(theme.dark),
            card = if (glass == Glass.THEME) theme.card else theme.card.copy(style = ThemeConfig.CardStyle.SOLID),
            widget = theme.widget.copy(
                backgroundAlpha = when (glass) {
                    Glass.THEME -> theme.widget.backgroundAlpha
                    Glass.BLUR -> 1f
                    Glass.FROST -> 0.20f
                    Glass.SMOKE -> 0.42f
                    Glass.CLEAR -> 0f
                },
            ),
        )
    }

    private fun readableOn(color: Int) = if (com.omega.live.wallpaper.brightness(color) > 0.55f) 0xFF101014.toInt() else 0xFFFFFFFF.toInt()
}

class WidgetLookStore(context: Context) {
    private val prefs = context.getSharedPreferences("look", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(
        WidgetLook(
            Glass.entries.firstOrNull { it.name == prefs.getString("glass", null) } ?: Glass.BLUR,
            if (prefs.contains("color")) prefs.getInt("color", 0) else null,
        ),
    )
    val state: StateFlow<WidgetLook> = _state

    fun save(look: WidgetLook) {
        prefs.edit().putString("glass", look.glass.name).apply {
            if (look.color == null) remove("color") else putInt("color", look.color)
        }.apply()
        _state.value = look
    }
}

/** The city for the prayer times. */
class CityStore(context: Context) {
    private val prefs = context.getSharedPreferences("city", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(City.entries.firstOrNull { it.name == prefs.getString("city", null) } ?: City.JEDDAH)
    val state: StateFlow<City> = _state

    fun save(city: City) {
        prefs.edit().putString("city", city.name).apply()
        _state.value = city
    }
}
