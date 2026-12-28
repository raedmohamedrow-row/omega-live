package com.omega.live.wallpaper

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader

/**
 * A mosque seen through a pointed arch with eight-pointed stars and hanging lanterns.
 * A crescent crosses the night sky, and the windows and lanterns light up after sunset. No text and no figures.
 */
class MosqueScene(private val clock: ClockLayer) : Scene {
    private val sky = SkyLayer(crescent = true)
    private var width = 0
    private var height = 0
    private var skyline = Path()
    private var mosque = Path()
    private var windows = Path()
    private var ground = Path()
    private var arch = emptyList<Path>()
    private var stars = Path()
    private var lanterns = Path()
    private var panes = Path()
    private var lamps = emptyList<Pair<Float, Float>>()
    private var shadedFor: SkyState? = null
    private val farPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val mosquePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val windowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val groundPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val archPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val panePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var glowPaints = emptyList<Paint>()

    override fun resize(width: Int, height: Int) {
        if (width == this.width && height == this.height) return
        this.width = width
        this.height = height
        shadedFor = null
        sky.resize(width, height)
        val w = width.toFloat()
        val h = height.toFloat()
        val margin = w * MAX_SHIFT * 1.2f
        val floor = h + margin

        skyline = Path().apply {
            box(-margin, h * 0.625f, w + margin, floor)
            for ((x, r) in listOf(0.04f to 0.05f, 0.24f to 0.07f, 0.76f to 0.06f, 0.97f to 0.075f)) dome(x * w, h * 0.626f, r * w)
            for (x in listOf(0.135f, 0.355f, 0.655f, 0.865f)) minaret(x * w, h * 0.53f, floor, w * 0.018f)
        }

        val wall = h * 0.60f
        mosque = Path().apply {
            box(w * 0.14f, wall, w * 0.86f, floor)
            box(w * 0.29f, h * 0.545f, w * 0.71f, wall + 1)
            box(w * 0.335f, h * 0.520f, w * 0.665f, h * 0.546f)
            dome(w * 0.5f, h * 0.522f, w * 0.165f)
            finial(w * 0.5f, h * 0.522f - w * 0.205f, w * 0.022f)
            for (x in listOf(0.225f, 0.775f)) {
                box((x - 0.06f) * w, h * 0.585f, (x + 0.06f) * w, wall + 1)
                dome(x * w, h * 0.586f, w * 0.058f)
                finial(x * w, h * 0.586f - w * 0.072f, w * 0.011f)
            }
            for (x in listOf(0.085f, 0.915f)) minaret(x * w, h * 0.415f, floor, w * 0.040f)
        }
        windows = Path().apply {
            doorway(w * 0.5f, h * 0.765f, w * 0.075f, h * 0.115f)
            for (x in listOf(0.22f, 0.335f, 0.665f, 0.78f)) doorway(x * w, h * 0.735f, w * 0.030f, h * 0.065f)
            for (i in 0 until 5) doorway(w * (0.38f + i * 0.06f), h * 0.541f, w * 0.011f, h * 0.014f)
        }
        ground = slope(width, height) { 0.775f }

        // Two paths, because overlapping halves with opposite directions would cut a hole in one path.
        arch = listOf(1f, -1f).map { side -> Path().apply { half(w, h, margin, floor, side) } }
        stars = Path()
        val size = w * 0.040f
        for (row in 0 until 4) for (column in 0..row) {
            // The corners above the arch fill up toward the sides.
            val y = h * 0.018f + (3 - row) * size * 2.05f
            val x = size * 0.9f + (row - column) * size * 2.05f
            for (px in listOf(x, w - x)) if (y < archEdge(px / w) * h - size * 1.15f) stars.eightPointStar(px, y, size * 0.82f)
        }

        lanterns = Path()
        panes = Path()
        lamps = listOf(0.20f to 0.235f, 0.80f to 0.205f).map { (x, y) -> x * w to y * h }
        for ((x, y) in lamps) lantern(x, y, w * 0.040f, archEdge(x / w) * h)
        glowPaints = lamps.map { Paint(Paint.ANTI_ALIAS_FLAG) }
    }

    /** Height of the arch opening at a horizontal position from 0 to 1. */
    private fun archEdge(x: Float): Float {
        val side = (kotlin.math.abs(x - 0.5f) / 0.47f).coerceAtMost(1f)
        // An ellipse, sharpened to a point at the top.
        return 0.235f - 0.150f * kotlin.math.sqrt(1f - side * side) - 0.035f * (1f - side) * (1f - side)
    }

    private fun Path.half(w: Float, h: Float, margin: Float, floor: Float, direction: Float) {
        fun x(t: Float) = w * 0.5f + direction * t
        // The halves overlap a little, so no seam shows between them.
        moveTo(x(-2f), -margin)
        lineTo(x(-2f), archEdge(0.5f) * h)
        for (i in 0..40) {
            val t = 0.47f * i / 40f
            lineTo(x(t * w), archEdge(0.5f + t) * h)
        }
        lineTo(x(0.47f * w), floor)
        lineTo(x(0.5f * w + margin), floor)
        lineTo(x(0.5f * w + margin), -margin)
        close()
    }

    private fun Path.minaret(x: Float, top: Float, floor: Float, thick: Float) {
        val half = thick / 2
        box(x - half, top, x + half, floor)
        for (level in listOf(1.6f, 4.6f)) box(x - half * 1.7f, top + thick * level, x + half * 1.7f, top + thick * (level + 0.35f))
        dome(x, top + 1, half * 1.15f)
        finial(x, top - half * 1.4f, half * 0.55f)
    }

    /** The rod and crescent on top of a dome. */
    private fun Path.finial(x: Float, base: Float, size: Float) {
        box(x - size * 0.13f, base - size * 1.1f, x + size * 0.13f, base + size * 0.5f)
        crescent(x, base - size * 1.9f, size)
    }

    private fun Path.doorway(x: Float, bottom: Float, half: Float, tall: Float) {
        box(x - half, bottom - tall + half, x + half, bottom)
        dome(x, bottom - tall + half + 1, half)
    }

    private fun lantern(x: Float, y: Float, r: Float, hook: Float) {
        lanterns.box(x - r * 0.05f, hook - r, x + r * 0.05f, y - r * 1.7f)
        lanterns.dome(x, y - r * 0.9f, r * 0.72f)
        lanterns.polygon(x - r * 0.95f, y - r * 0.92f, x + r * 0.95f, y - r * 0.92f, x + r * 0.62f, y + r * 1.15f, x - r * 0.62f, y + r * 1.15f)
        lanterns.box(x - r * 0.75f, y + r * 1.1f, x + r * 0.75f, y + r * 1.35f)
        for (side in listOf(-1f, 1f)) {
            panes.polygon(x + side * r * 0.10f, y - r * 0.68f, x + side * r * 0.74f, y - r * 0.68f, x + side * r * 0.48f, y + r * 0.92f, x + side * r * 0.10f, y + r * 0.92f)
        }
    }

    private fun shade(state: SkyState) {
        if (shadedFor == state) return
        shadedFor = state
        sky.shade(state)
        val warm = 0xFFFFC766.toInt()
        val shadow = mix(state.skyTop, 0xFF000000.toInt(), 0.58f)
        farPaint.color = mix(mix(state.skyMid, state.skyBottom, 0.5f), shadow, 0.30f)
        mosquePaint.shader = LinearGradient(0f, height * 0.40f, 0f, height * 0.78f,
            mix(state.skyMid, shadow, 0.60f), mix(state.skyMid, shadow, 0.80f), Shader.TileMode.CLAMP)
        windowPaint.color = mix(withAlpha(shadow, 0.55f), warm, state.night)
        groundPaint.shader = LinearGradient(0f, height * 0.775f, 0f, height.toFloat(),
            mix(mix(state.skyBottom, shadow, 0.55f), warm, 0.16f * state.night), mix(shadow, 0xFF000000.toInt(), 0.4f), Shader.TileMode.CLAMP)
        archPaint.color = mix(shadow, 0xFF000000.toInt(), 0.35f)
        starPaint.color = withAlpha(mix(state.glow, warm, 0.6f), 0.34f)
        // By day the lanterns are off, but their glass still catches a little light.
        panePaint.color = mix(withAlpha(state.skyBottom, 0.45f), warm, state.night)
        glowPaints.forEachIndexed { index, paint ->
            val (x, y) = lamps[index]
            paint.shader = RadialGradient(x, y, width * 0.24f, withAlpha(warm, 0.50f * state.night), withAlpha(warm, 0f), Shader.TileMode.CLAMP)
        }
    }

    override fun draw(canvas: Canvas, frame: Frame) {
        if (width == 0) return
        val state = frame.sky
        shade(state)
        sky.draw(canvas, frame)
        clock.draw(canvas, frame, width, height * 0.405f)
        canvas.layer(frame, width, 0.32f) { canvas.drawPath(skyline, farPaint) }
        canvas.layer(frame, width, 0.55f) {
            canvas.drawPath(mosque, mosquePaint)
            canvas.drawPath(windows, windowPaint)
        }
        canvas.layer(frame, width, 0.72f) { canvas.drawPath(ground, groundPaint) }
        canvas.layer(frame, width, 1f) {
            for (half in arch) canvas.drawPath(half, archPaint)
            canvas.drawPath(stars, starPaint)
            if (state.night > 0.02f) lamps.forEachIndexed { index, (x, y) -> canvas.drawCircle(x, y, width * 0.24f, glowPaints[index]) }
            canvas.drawPath(lanterns, archPaint)
            canvas.drawPath(panes, panePaint)
        }
    }
}
