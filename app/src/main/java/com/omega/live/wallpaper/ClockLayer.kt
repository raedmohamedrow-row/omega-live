package com.omega.live.wallpaper

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import com.omega.live.theme.ThemeConfig.ClockStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The big clock that sits between the layers, so nearer ones can cover it. */
class ClockLayer(typeface: Typeface, private val style: ClockStyle) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.typeface = typeface
        textAlign = Paint.Align.CENTER
        strokeCap = Paint.Cap.ROUND
    }

    /** [baseline] is where the bottom of the clock stands, so every style meets the scene at the same height. */
    fun draw(canvas: Canvas, frame: Frame, width: Int, baseline: Float) {
        val text = frame.clock ?: return
        paint.color = withAlpha(mix(0xFFFFFFFF.toInt(), frame.sky.glow, 0.35f), 0.94f)
        // Keeps the clock readable when the sun, the moon or a cloud passes behind it.
        paint.setShadowLayer(width * 0.025f, 0f, width * 0.004f, withAlpha(frame.sky.skyTop, 0.55f))
        paint.style = if (style == ClockStyle.OUTLINE) Paint.Style.STROKE else Paint.Style.FILL
        paint.strokeWidth = width * 0.007f
        canvas.layer(frame, width, DEPTH) {
            val center = width / 2f
            when (style) {
                ClockStyle.BIG, ClockStyle.OUTLINE -> {
                    // Sized for 00:00, so the clock does not jump between 1:11 and 10:08.
                    fit("00:00", width * 0.82f)
                    canvas.drawText(text, center, baseline, paint)
                }
                ClockStyle.STACKED -> {
                    fit("00", width * 0.50f)
                    val (hours, minutes) = text.split(":")
                    canvas.drawText(hours.padStart(2, '0'), center, baseline - paint.textSize * 0.80f, paint)
                    canvas.drawText(minutes, center, baseline, paint)
                }
                ClockStyle.ANALOG -> analog(canvas, frame.sky.hour, center, width * 0.27f, baseline)
            }
        }
    }

    private fun fit(sample: String, target: Float) {
        paint.textSize = 100f
        paint.textSize = 100f * target / paint.measureText(sample)
    }

    private fun analog(canvas: Canvas, hour: Float, x: Float, radius: Float, baseline: Float) {
        val y = baseline - radius
        paint.style = Paint.Style.STROKE
        fun ray(turn: Float, from: Float, to: Float, thick: Float) {
            val angle = turn * 2 * PI.toFloat()
            paint.strokeWidth = radius * thick
            canvas.drawLine(
                x + radius * from * sin(angle), y - radius * from * cos(angle),
                x + radius * to * sin(angle), y - radius * to * cos(angle), paint,
            )
        }
        for (mark in 0 until 12) ray(mark / 12f, if (mark % 3 == 0) 0.82f else 0.90f, 1f, if (mark % 3 == 0) 0.05f else 0.028f)
        ray(hour / 12f % 1f, 0f, 0.50f, 0.085f)
        ray(hour % 1f, 0f, 0.76f, 0.055f)
    }

    private companion object {
        const val DEPTH = 0.22f
    }
}
