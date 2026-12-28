package com.omega.live.wallpaper

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.max

/**
 * A photo lit by the time of day: darker and cooler at night, with the glow of the sun or moon moving across it.
 *
 * [cutout] is optional: a transparent picture of the photo's subject, the same size as the photo.
 * With it, the clock sits behind the subject and the subject moves more than its background.
 */
class PhotoScene(
    private val photo: Bitmap,
    private val cutout: Bitmap?,
    private val clock: ClockLayer,
) : Scene {
    private var width = 0
    private var height = 0
    private val matrix = Matrix()
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val tintPaint = Paint()
    private val lightPaint = Paint()
    private var shadedFor: SkyState? = null

    override fun resize(width: Int, height: Int) {
        this.width = width
        this.height = height
        shadedFor = null
    }

    private fun shade(sky: SkyState) {
        if (shadedFor == sky) return
        shadedFor = sky
        tintPaint.shader = LinearGradient(
            0f, 0f, 0f, height.toFloat(),
            withAlpha(sky.skyTop, 0.16f + 0.42f * sky.night), withAlpha(sky.skyBottom, 0.08f + 0.22f * sky.night),
            Shader.TileMode.CLAMP,
        )
        lightPaint.shader = RadialGradient(
            sky.lightX * width, sky.lightY * height, width * 0.9f,
            withAlpha(sky.glow, 0.30f), withAlpha(sky.glow, 0f), Shader.TileMode.CLAMP,
        )
    }

    override fun draw(canvas: Canvas, frame: Frame) {
        if (width == 0) return
        shade(frame.sky)
        drawBitmap(canvas, photo, frame, depth = 0.45f)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), tintPaint)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), lightPaint)
        clock.draw(canvas, frame, width, height * 0.36f)
        if (cutout != null) drawBitmap(canvas, cutout, frame, depth = 1f)
    }

    /** Fills the screen and leaves enough spare edge for the largest movement. */
    private fun drawBitmap(canvas: Canvas, bitmap: Bitmap, frame: Frame, depth: Float) {
        val margin = width * MAX_SHIFT
        val scale = max((width + 2 * margin) / bitmap.width, (height + 2 * margin) / bitmap.height)
        val reach = margin * frame.strength * depth
        matrix.setScale(scale, scale)
        matrix.postTranslate(
            (width - bitmap.width * scale) / 2f + frame.x * reach,
            (height - bitmap.height * scale) / 2f + frame.y * reach,
        )
        canvas.drawBitmap(bitmap, matrix, bitmapPaint)
    }
}
