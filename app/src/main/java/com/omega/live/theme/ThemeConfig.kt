package com.omega.live.theme

/**
 * A theme as described by data/schema/theme.schema.json.
 * Colors are ARGB ints, sizes are dp and text sizes are sp. This file has no Android imports, so it runs in plain unit tests.
 */
data class ThemeConfig(
    val id: String,
    val name: String,
    val version: Int,
    val author: String,
    val light: Palette,
    val dark: Palette,
    val shape: Shape,
    val spacing: Spacing,
    val typography: Typography,
    val icon: Icon,
    val card: Card,
    val widget: Widget,
    val wallpaper: Wallpaper,
) {
    fun palette(isDark: Boolean) = if (isDark) dark else light

    data class Palette(
        val background: Int,
        val surface: Int,
        val primary: Int,
        val onPrimary: Int,
        val onSurface: Int,
        val onSurfaceMuted: Int,
        val accent: Int,
        val outline: Int,
    )

    data class Shape(val small: Float, val medium: Float, val large: Float, val widget: Float)

    data class Spacing(val xs: Float, val sm: Float, val md: Float, val lg: Float)

    enum class FontFamily { SANS, SERIF, MONO }

    data class TextStyle(val size: Float, val weight: Int)

    data class Typography(
        val family: FontFamily,
        val display: TextStyle,
        val title: TextStyle,
        val body: TextStyle,
        val caption: TextStyle,
    )

    enum class IconContainer { CIRCLE, ROUNDED, NONE }

    enum class IconTint { PRIMARY, ACCENT, MUTED }

    data class Icon(val container: IconContainer, val size: Float, val tint: IconTint)

    enum class CardStyle { SOLID, GLASS, OUTLINED }

    data class Card(val style: CardStyle, val alpha: Float, val elevation: Float, val borderWidth: Float)

    data class Widget(
        val backgroundAlpha: Float,
        val padding: Float,
        val showDate: Boolean,
        val showBattery: Boolean,
        val showNextAlarm: Boolean,
        val showNote: Boolean,
        val refreshMinutes: Int,
    )

    data class Keyframe(val hour: Float, val skyTop: Int, val skyMid: Int, val skyBottom: Int, val glow: Int)

    /** Which drawn scene the wallpaper shows. */
    enum class SceneKind { HORIZON, TOWN, SEA, MOSQUE }

    enum class ClockStyle { BIG, STACKED, OUTLINE, ANALOG }

    data class Wallpaper(
        val scene: SceneKind,
        val clockStyle: ClockStyle,
        val parallaxStrength: Float,
        val showClock: Boolean,
        val keyframes: List<Keyframe>,
    )

    companion object {
        /** Raise this when the format changes, and convert older files in [ThemeParser]. */
        const val SCHEMA_VERSION = 1

        /** The built-in iOS-inspired preset, data/themes/ios-inspired.json. */
        const val DEFAULT_ID = "ios-inspired"
    }
}
