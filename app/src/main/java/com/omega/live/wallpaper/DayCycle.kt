package com.omega.live.wallpaper

import com.omega.live.theme.ThemeConfig.Keyframe
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

enum class DayPhase {
    NIGHT, DAWN, MORNING, AFTERNOON, EVENING;

    companion object {
        fun of(hour: Float) = when {
            hour < 4.5f || hour >= 20.5f -> NIGHT
            hour < 7f -> DAWN
            hour < 12f -> MORNING
            hour < 17f -> AFTERNOON
            else -> EVENING
        }
    }
}

/** How the scene looks at one minute of the day. Positions are fractions of the screen. */
data class SkyState(
    val hour: Float,
    val phase: DayPhase,
    val skyTop: Int,
    val skyMid: Int,
    val skyBottom: Int,
    val glow: Int,
    /** 0 in full daylight, 1 deep at night. */
    val night: Float,
    val lightX: Float,
    val lightY: Float,
    val isMoon: Boolean,
)

/**
 * Turns the clock into light. The sun crosses the screen from 6:00 to 18:00 and the moon from 18:00 to 6:00.
 * Fixed hours keep the app free of the location permission.
 */
object DayCycle {
    fun at(hourOfDay: Float, keyframes: List<Keyframe>): SkyState {
        val hour = ((hourOfDay % 24f) + 24f) % 24f
        val nextIndex = keyframes.indexOfFirst { it.hour > hour }.let { if (it < 0) 0 else it }
        val next = keyframes[nextIndex]
        val previous = keyframes[(nextIndex - 1 + keyframes.size) % keyframes.size]
        val span = (next.hour - previous.hour + 24f) % 24f
        val passed = (hour - previous.hour + 24f) % 24f
        val t = if (span == 0f) 0f else smooth(passed / span)

        val isMoon = hour < 6f || hour >= 18f
        val progress = (if (isMoon) (hour + 6f) % 24f else hour - 6f) / 12f
        return SkyState(
            hour = hour,
            phase = DayPhase.of(hour),
            skyTop = mix(previous.skyTop, next.skyTop, t),
            skyMid = mix(previous.skyMid, next.skyMid, t),
            skyBottom = mix(previous.skyBottom, next.skyBottom, t),
            glow = mix(previous.glow, next.glow, t),
            night = smooth(((cos((hour / 24.0) * 2 * PI).toFloat() + 0.15f) / 0.7f).coerceIn(0f, 1f)),
            lightX = 0.12f + 0.76f * progress,
            lightY = 0.56f - 0.42f * sin(progress * PI).toFloat(),
            isMoon = isMoon,
        )
    }

    private fun smooth(t: Float) = t * t * (3f - 2f * t)
}

/** Blends two ARGB colors. */
fun mix(from: Int, to: Int, t: Float): Int {
    fun channel(shift: Int): Int {
        val a = (from ushr shift) and 0xFF
        val b = (to ushr shift) and 0xFF
        return (a + (b - a) * t).roundToInt().coerceIn(0, 255) shl shift
    }
    return channel(24) or channel(16) or channel(8) or channel(0)
}

fun withAlpha(color: Int, alpha: Float): Int =
    (color and 0x00FFFFFF) or ((alpha.coerceIn(0f, 1f) * 255f).roundToInt() shl 24)

fun brightness(color: Int): Float {
    val r = (color ushr 16) and 0xFF
    val g = (color ushr 8) and 0xFF
    val b = color and 0xFF
    return max(0f, (0.299f * r + 0.587f * g + 0.114f * b) / 255f)
}
