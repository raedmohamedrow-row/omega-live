package com.omega.live.theme

import org.json.JSONException
import org.json.JSONObject

class ThemeFormatException(message: String) : Exception(message)

/**
 * Reads and checks a theme file. Themes come from the feed and from the user, so nothing in them is trusted:
 * required fields must be there, and every number is held within a safe range.
 */
object ThemeParser {
    private val idPattern = Regex("[a-z0-9][a-z0-9-]{1,47}")
    private val colorPattern = Regex("#([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})")

    @Throws(ThemeFormatException::class)
    fun parse(text: String): ThemeConfig = try {
        read(JSONObject(text))
    } catch (e: JSONException) {
        throw ThemeFormatException(e.message ?: "not valid JSON")
    }

    private fun read(json: JSONObject): ThemeConfig {
        val schema = json.getInt("schemaVersion")
        if (schema > ThemeConfig.SCHEMA_VERSION) throw ThemeFormatException("this theme needs a newer version of the app")
        if (schema < 1) throw ThemeFormatException("unknown schemaVersion $schema")
        // When version 2 exists, convert a version 1 object here before reading it.

        val id = json.getString("id")
        if (!idPattern.matches(id)) throw ThemeFormatException("bad id")
        val colors = json.getJSONObject("colors")
        return ThemeConfig(
            id = id,
            name = json.getString("name").trim().take(60).ifEmpty { id },
            version = json.getInt("version"),
            author = json.optString("author", "").take(120),
            light = palette(colors.getJSONObject("light")),
            dark = palette(colors.getJSONObject("dark")),
            shape = json.section("shape").let {
                ThemeConfig.Shape(it.dp("small", 10f), it.dp("medium", 16f), it.dp("large", 24f), it.dp("widget", 26f))
            },
            spacing = json.section("spacing").let {
                ThemeConfig.Spacing(it.dp("xs", 4f), it.dp("sm", 8f), it.dp("md", 16f), it.dp("lg", 24f))
            },
            typography = json.section("typography").let {
                ThemeConfig.Typography(
                    family = it.choice("family", ThemeConfig.FontFamily.SANS),
                    display = it.textStyle("display", 34f, 700),
                    title = it.textStyle("title", 20f, 600),
                    body = it.textStyle("body", 16f, 400),
                    caption = it.textStyle("caption", 13f, 400),
                )
            },
            icon = json.section("icon").let {
                ThemeConfig.Icon(
                    it.choice("container", ThemeConfig.IconContainer.ROUNDED),
                    it.dp("size", 30f),
                    it.choice("tint", ThemeConfig.IconTint.PRIMARY),
                )
            },
            card = json.section("card").let {
                ThemeConfig.Card(
                    style = it.choice("style", ThemeConfig.CardStyle.SOLID),
                    alpha = it.number("alpha", 1f, 0f, 1f),
                    elevation = it.dp("elevation", 0f),
                    borderWidth = it.number("borderWidth", 0f, 0f, 4f),
                )
            },
            widget = json.section("widget").let {
                ThemeConfig.Widget(
                    backgroundAlpha = it.number("backgroundAlpha", 1f, 0f, 1f),
                    padding = it.dp("padding", 16f),
                    showDate = it.optBoolean("showDate", true),
                    showBattery = it.optBoolean("showBattery", true),
                    showNextAlarm = it.optBoolean("showNextAlarm", true),
                    showNote = it.optBoolean("showNote", true),
                    // Android allows no periodic work below 15 minutes.
                    refreshMinutes = it.number("refreshMinutes", 30f, 15f, 1440f).toInt(),
                )
            },
            wallpaper = wallpaper(json.getJSONObject("wallpaper")),
        )
    }

    private fun palette(json: JSONObject) = ThemeConfig.Palette(
        background = json.color("background"),
        surface = json.color("surface"),
        primary = json.color("primary"),
        onPrimary = json.color("onPrimary"),
        onSurface = json.color("onSurface"),
        onSurfaceMuted = json.color("onSurfaceMuted"),
        accent = json.color("accent"),
        outline = json.color("outline"),
    )

    private fun wallpaper(json: JSONObject): ThemeConfig.Wallpaper {
        val array = json.getJSONArray("keyframes")
        if (array.length() !in 2..24) throw ThemeFormatException("keyframes must have 2 to 24 entries")
        val frames = List(array.length()) { index ->
            val frame = array.getJSONObject(index)
            ThemeConfig.Keyframe(
                hour = frame.getDouble("hour").toFloat(),
                skyTop = frame.color("skyTop"),
                skyMid = frame.color("skyMid"),
                skyBottom = frame.color("skyBottom"),
                glow = frame.color("glow"),
            )
        }.sortedBy { it.hour }
        if (frames.any { it.hour < 0f || it.hour >= 24f }) throw ThemeFormatException("keyframe hour must be 0 to 24")
        if (frames.distinctBy { it.hour }.size != frames.size) throw ThemeFormatException("two keyframes share an hour")
        return ThemeConfig.Wallpaper(
            scene = json.choice("scene", ThemeConfig.SceneKind.HORIZON),
            clockStyle = json.choice("clockStyle", ThemeConfig.ClockStyle.BIG),
            parallaxStrength = json.number("parallaxStrength", 0.6f, 0f, 1f),
            showClock = json.optBoolean("showClock", true),
            keyframes = frames,
        )
    }

    fun parseColor(value: String): Int {
        if (!colorPattern.matches(value)) throw ThemeFormatException("bad color '$value'")
        val number = value.substring(1).toLong(16)
        return (if (value.length == 7) number or 0xFF000000 else number).toInt()
    }

    private fun JSONObject.color(key: String) = parseColor(getString(key))

    private fun JSONObject.section(key: String) = optJSONObject(key) ?: JSONObject()

    private fun JSONObject.number(key: String, default: Float, min: Float, max: Float): Float {
        val value = optDouble(key, default.toDouble()).toFloat()
        return if (value.isNaN()) default else value.coerceIn(min, max)
    }

    private fun JSONObject.dp(key: String, default: Float) = number(key, default, 0f, 96f)

    private fun JSONObject.textStyle(key: String, size: Float, weight: Int) = section(key).let {
        ThemeConfig.TextStyle(it.number("size", size, 8f, 96f), it.number("weight", weight.toFloat(), 100f, 900f).toInt())
    }

    private inline fun <reified T : Enum<T>> JSONObject.choice(key: String, default: T): T {
        val value = optString(key, "")
        return enumValues<T>().firstOrNull { it.name.equals(value, ignoreCase = true) } ?: default
    }
}
