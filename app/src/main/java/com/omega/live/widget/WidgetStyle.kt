package com.omega.live.widget

import com.omega.live.R
import com.omega.live.theme.ThemeConfig
import com.omega.live.wallpaper.brightness
import com.omega.live.wallpaper.withAlpha
import org.json.JSONObject

/** What a widget's card is filled with. */
enum class Fill { THEME, BLUR, COLOR, GRADIENT }

/** How the large lettering is inked. */
enum class Ink { SOLID, GRADIENT, OUTLINE }

/** Fonts for the large lettering. */
enum class ArtFont(val id: Int, val arabic: Boolean) {
    NASKH(R.font.naskh, true), RUQAA(R.font.ruqaa, true), RAKKAS(R.font.rakkas, true), KUFI(R.font.kufi, true),
    MARHEY(R.font.marhey, true), LEMONADA(R.font.lemonada, true),
    BODONI(R.font.bodoni, false), CINZEL(R.font.cinzel, false), BEBAS(R.font.bebas, false), SYNCOPATE(R.font.syncopate, false),
    POIRET(R.font.poiret, false), LIMELIGHT(R.font.limelight, false), ORBITRON(R.font.orbitron, false), MONOTON(R.font.monoton, false),
}

/** The user's changes to one kind of widget. A null or default value leaves the choice to the design and the theme. */
data class WidgetStyle(
    val background: Boolean = true,
    val fill: Fill = Fill.THEME,
    val fillColor: Int = 0xFF1B2A6B.toInt(),
    val opacity: Float? = null,
    val corners: Float? = null,
    val font: ArtFont? = null,
    val ink: Ink? = null,
    val color: Int? = null,
    val scale: Float = 1f,
    /** The small vowel signs around Arabic lettering. */
    val marks: Boolean = true,
    /** The long curved stroke inside Arabic words. */
    val swash: Boolean = true,
    val hijri: Boolean = false,
    val format: Int = 0,
    val source: Boolean = true,
    val every: VerseEvery = VerseEvery.PRAYER,
    val date: Boolean = false,
    val title: String = "",
) {
    /** The theme as this widget sees it. */
    fun applyTo(theme: ThemeConfig): ThemeConfig {
        fun palette(base: ThemeConfig.Palette): ThemeConfig.Palette {
            val filled = when (fill) {
                Fill.THEME -> base
                else -> {
                    val ink = if (fill != Fill.BLUR && brightness(fillColor) > 0.6f) 0xFF101014.toInt() else 0xFFFFFFFF.toInt()
                    base.copy(surface = if (fill == Fill.BLUR) 0xFF20242E.toInt() else fillColor, onSurface = ink, onSurfaceMuted = withAlpha(ink, 0.72f), primary = ink)
                }
            }
            return if (color == null) filled else filled.copy(primary = color, onSurface = color, onSurfaceMuted = withAlpha(color, 0.72f))
        }
        val alpha = when {
            !background -> 0f
            opacity != null -> opacity
            fill == Fill.THEME -> theme.widget.backgroundAlpha
            else -> 1f
        }
        return theme.copy(
            light = palette(theme.light), dark = palette(theme.dark),
            shape = if (corners == null) theme.shape else theme.shape.copy(widget = corners),
            card = if (fill == Fill.THEME && background) theme.card else theme.card.copy(style = ThemeConfig.CardStyle.SOLID),
            widget = theme.widget.copy(backgroundAlpha = alpha),
        )
    }

    fun toJson(): JSONObject = JSONObject()
        .put("background", background).put("fill", fill.name).put("fillColor", fillColor)
        .putOpt("opacity", opacity?.toDouble()).putOpt("corners", corners?.toDouble()).putOpt("font", font?.name).putOpt("ink", ink?.name)
        .putOpt("color", color).put("scale", scale.toDouble()).put("marks", marks).put("swash", swash).put("hijri", hijri)
        .put("format", format).put("source", source).put("every", every.name).put("date", date).put("title", title)

    companion object {
        fun fromJson(json: JSONObject): WidgetStyle {
            val base = WidgetStyle()
            fun number(key: String) = if (json.has(key)) json.getDouble(key).toFloat() else null
            return WidgetStyle(
                background = json.optBoolean("background", true),
                fill = Fill.entries.firstOrNull { it.name == json.optString("fill") } ?: base.fill,
                fillColor = json.optInt("fillColor", base.fillColor),
                opacity = number("opacity")?.coerceIn(0f, 1f), corners = number("corners")?.coerceIn(0f, 80f),
                font = ArtFont.entries.firstOrNull { it.name == json.optString("font") },
                ink = Ink.entries.firstOrNull { it.name == json.optString("ink") },
                color = if (json.has("color")) json.getInt("color") else null,
                scale = (number("scale") ?: 1f).coerceIn(0.5f, 1.3f),
                marks = json.optBoolean("marks", true), swash = json.optBoolean("swash", true), hijri = json.optBoolean("hijri"),
                format = json.optInt("format"), source = json.optBoolean("source", true), every = VerseEvery.entries.firstOrNull { it.name == json.optString("every") } ?: base.every,
                date = json.optBoolean("date"), title = json.optString("title").take(24),
            )
        }
    }
}
