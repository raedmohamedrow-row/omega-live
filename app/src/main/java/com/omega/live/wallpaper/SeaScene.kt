package com.omega.live.wallpaper

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** Open sea with a lighthouse, dhows and waves. The light glitters on the water, and the lighthouse shines at night. */
class SeaScene(private val clock: ClockLayer) : Scene {
    private val sky = SkyLayer()
    private var width = 0
    private var height = 0
    private var headland = Path()
    private var tower = Path()
    private var bands = Path()
    private var beams = Path()
    private var water = Path()
    private var hulls = Path()
    private var sails = Path()
    private var waves = emptyList<Path>()
    private var glitter = emptyList<FloatArray>()
    private var shadedFor: SkyState? = null
    private val landPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val towerPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bandPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val beamPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val waterPaint = Paint()
    private val sailPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glitterPaint = Paint()
    private val wavePaints = List(4) { Paint(Paint.ANTI_ALIAS_FLAG) }

    override fun resize(width: Int, height: Int) {
        if (width == this.width && height == this.height) return
        this.width = width
        this.height = height
        shadedFor = null
        sky.resize(width, height)
        val w = width.toFloat()
        val h = height.toFloat()
        val margin = w * MAX_SHIFT * 1.2f

        water = Path().apply { box(-margin, h * SEA, w + margin, h + margin) }
        headland = Path().apply {
            moveTo(w * 0.52f, h * (SEA + 0.004f))
            for (i in 0..40) {
                val t = i / 40f
                val rise = 0.075f * sin(t * PI.toFloat() / 2) + 0.007f * sin(t * 19f) * t
                lineTo(w * 0.52f + t * (w * 0.48f + margin), h * (SEA - rise))
            }
            lineTo(w + margin, h * (SEA + 0.004f))
            close()
        }

        val x = w * 0.80f
        val foot = h * (SEA - 0.036f)
        val top = h * 0.375f
        val low = w * 0.040f
        val high = w * 0.026f
        tower = Path().apply {
            polygon(x - low, foot, x - high, top, x + high, top, x + low, foot)
            box(x - high * 1.5f, top - h * 0.006f, x + high * 1.5f, top)
            box(x - high * 0.8f, top - h * 0.028f, x + high * 0.8f, top - h * 0.006f)
            dome(x, top - h * 0.028f, high * 0.95f)
        }
        bands = Path().apply {
            for (i in listOf(0.18f, 0.52f)) {
                fun side(t: Float) = high + (low - high) * t
                fun level(t: Float) = top + (foot - top) * t
                polygon(x - side(i), level(i), x + side(i), level(i), x + side(i + 0.17f), level(i + 0.17f), x - side(i + 0.17f), level(i + 0.17f))
            }
        }
        val lamp = top - h * 0.017f
        beams = Path().apply {
            polygon(x, lamp, -margin, lamp - h * 0.075f, -margin, lamp + h * 0.015f)
            polygon(x, lamp, w + margin * 2, lamp - h * 0.02f, w + margin * 2, lamp + h * 0.02f)
        }

        hulls = Path()
        sails = Path()
        dhow(w * 0.27f, h * 0.655f, w * 0.17f)
        dhow(w * 0.55f, h * 0.612f, w * 0.065f)

        waves = List(4) { index ->
            slope(width, height) { t ->
                val swell = sin((t * (2.2f - index * 0.25f) + index * 0.37f) * 2 * PI.toFloat())
                val ripple = sin((t * (6.1f - index * 0.6f) + index * 0.71f) * 2 * PI.toFloat())
                0.70f + index * 0.077f - 0.009f * swell - 0.0035f * ripple
            }
        }
        val random = Random(9)
        glitter = List(70) {
            val depth = random.nextFloat()
            // Offset from the light, height, half length, and strength. The path widens toward the viewer.
            floatArrayOf((random.nextFloat() - 0.5f) * w * (0.10f + 0.34f * depth), h * (SEA + 0.006f + 0.115f * depth),
                w * (0.008f + 0.026f * random.nextFloat()), 0.35f + 0.65f * random.nextFloat())
        }
    }

    /** A traditional Gulf sailing boat: a long raised bow, a leaning mast and one large slanted sail. */
    private fun dhow(x: Float, y: Float, size: Float) {
        hulls.polygon(x - size * 0.62f, y - size * 0.24f, x - size * 0.40f, y - size * 0.10f, x + size * 0.34f, y - size * 0.10f,
            x + size * 0.50f, y - size * 0.22f, x + size * 0.42f, y + size * 0.07f, x - size * 0.30f, y + size * 0.07f)
        hulls.box(x - size * 0.02f, y - size * 1.02f, x + size * 0.012f, y)
        sails.moveTo(x - size * 0.46f, y - size * 0.24f)
        sails.lineTo(x + size * 0.17f, y - size * 1.22f)
        for (i in 0..12) { // the wind fills the back edge
            val t = i / 12f
            sails.lineTo(x + size * (0.17f + 0.23f * t + 0.16f * sin(t * PI.toFloat())), y - size * (1.22f - 1.02f * t))
        }
        sails.close()
    }

    private fun shade(state: SkyState) {
        if (shadedFor == state) return
        shadedFor = state
        sky.shade(state)
        val white = 0xFFFFFFFF.toInt()
        val shadow = mix(state.skyTop, 0xFF000000.toInt(), 0.55f)
        val deep = mix(mix(state.skyTop, 0xFF0B5F7A.toInt(), 0.45f * (1f - state.night)), 0xFF000000.toInt(), 0.18f)
        landPaint.color = mix(state.skyMid, shadow, 0.72f)
        towerPaint.color = mix(mix(white, state.glow, 0.25f), state.skyMid, 0.25f + 0.40f * state.night)
        bandPaint.color = mix(0xFFC8372D.toInt(), state.skyTop, 0.10f + 0.45f * state.night)
        beamPaint.shader = LinearGradient(0f, 0f, width * 0.80f, 0f,
            withAlpha(0xFFFFE9A8.toInt(), 0f), withAlpha(0xFFFFE9A8.toInt(), 0.62f * state.night), Shader.TileMode.CLAMP)
        sailPaint.color = mix(mix(white, state.glow, 0.5f), state.skyMid, 0.10f + 0.45f * state.night)
        waterPaint.shader = LinearGradient(0f, height * SEA, 0f, height * 0.76f, mix(state.skyBottom, deep, 0.38f), deep, Shader.TileMode.CLAMP)
        wavePaints.forEachIndexed { index, paint ->
            val near = (index + 1f) / wavePaints.size
            val crest = mix(mix(deep, state.skyBottom, 0.26f * (1f - near) + 0.05f), shadow, 0.55f * near)
            paint.shader = LinearGradient(0f, height * (0.69f + index * 0.077f), 0f, height * (0.79f + index * 0.077f),
                mix(crest, state.skyBottom, 0.16f), crest, Shader.TileMode.CLAMP)
        }
    }

    override fun draw(canvas: Canvas, frame: Frame) {
        if (width == 0) return
        val state = frame.sky
        shade(state)
        sky.draw(canvas, frame)
        clock.draw(canvas, frame, width, height * 0.41f)
        canvas.layer(frame, width, 0.30f) {
            if (state.night > 0.02f) canvas.drawPath(beams, beamPaint)
            canvas.drawPath(tower, towerPaint)
            canvas.drawPath(bands, bandPaint)
            canvas.drawPath(headland, landPaint)
            canvas.drawPath(water, waterPaint)
            for ((offset, y, half, strength) in glitter) {
                val x = state.lightX * width + offset
                glitterPaint.color = withAlpha(state.glow, strength * 0.7f)
                canvas.drawRect(x - half, y, x + half, y + height * 0.0016f, glitterPaint)
            }
        }
        canvas.layer(frame, width, 0.48f) {
            canvas.drawPath(sails, sailPaint)
            canvas.drawPath(hulls, landPaint)
        }
        waves.forEachIndexed { index, wave ->
            canvas.layer(frame, width, 0.58f + index * 0.14f) { canvas.drawPath(wave, wavePaints[index]) }
        }
    }

    private companion object {
        const val SEA = 0.60f
    }
}
