package com.omega.live.wallpaper

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.random.Random

/** The far background that the drawn scenes share: sky, stars, and the sun or moon with its glow. */
class SkyLayer(private val crescent: Boolean = false) {
    private class Star(val x: Float, val y: Float, val radius: Float, val strength: Float)

    private var width = 0
    private var height = 0
    private var stars = emptyList<Star>()
    private var moon = Path()
    private val skyPaint = Paint()
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun resize(width: Int, height: Int) {
        this.width = width
        this.height = height
        val random = Random(7)
        stars = List(110) {
            Star(random.nextFloat() * width, random.nextFloat() * height * 0.55f,
                width * (0.0009f + 0.0019f * random.nextFloat()), 0.35f + 0.65f * random.nextFloat())
        }
    }

    fun shade(sky: SkyState) {
        moon = Path().apply { crescent(sky.lightX * width, sky.lightY * height, width * 0.052f) }
        skyPaint.shader = LinearGradient(
            0f, 0f, 0f, height * 0.72f,
            intArrayOf(sky.skyTop, sky.skyMid, sky.skyBottom), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP,
        )
        glowPaint.shader = RadialGradient(
            sky.lightX * width, sky.lightY * height, width * 0.62f,
            intArrayOf(withAlpha(sky.glow, if (sky.isMoon) 0.34f else 0.62f), withAlpha(sky.glow, 0.12f), withAlpha(sky.glow, 0f)),
            floatArrayOf(0f, 0.42f, 1f), Shader.TileMode.CLAMP,
        )
    }

    fun draw(canvas: Canvas, frame: Frame) {
        val sky = frame.sky
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), skyPaint)
        if (sky.night > 0.02f) canvas.layer(frame, width, 0.05f) {
            for (star in stars) {
                dotPaint.color = withAlpha(0xFFFFFFFF.toInt(), star.strength * sky.night)
                canvas.drawCircle(star.x, star.y, star.radius, dotPaint)
            }
        }
        canvas.layer(frame, width, 0.12f) {
            canvas.drawCircle(sky.lightX * width, sky.lightY * height, width * 0.62f, glowPaint)
            dotPaint.color = mix(sky.glow, 0xFFFFFFFF.toInt(), 0.55f)
            if (sky.isMoon && crescent) canvas.drawPath(moon, dotPaint)
            else canvas.drawCircle(sky.lightX * width, sky.lightY * height, width * (if (sky.isMoon) 0.045f else 0.062f), dotPaint)
        }
    }
}
