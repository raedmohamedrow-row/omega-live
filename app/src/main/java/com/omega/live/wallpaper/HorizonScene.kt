package com.omega.live.wallpaper

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Drawn entirely in code: sky, stars, sun or moon, the clock, then five mountain ridges with haze between them.
 * It needs no download, so it is what a new install shows.
 */
class HorizonScene(private val clock: ClockLayer) : Scene {
    private class Ridge(val path: Path, val depth: Float, val top: Float)

    private var width = 0
    private var height = 0
    private var ridges = emptyList<Ridge>()
    private var ridgePaints = emptyList<Paint>()
    private val background = SkyLayer()
    private var shadedFor: SkyState? = null

    override fun resize(width: Int, height: Int) {
        if (width == this.width && height == this.height) return
        this.width = width
        this.height = height
        shadedFor = null
        ridges = RIDGES.mapIndexed { index, (depth, base, relief) -> ridge(index, depth, base, relief) }
        ridgePaints = ridges.map { Paint(Paint.ANTI_ALIAS_FLAG) }
        background.resize(width, height)
    }

    private fun ridge(index: Int, depth: Float, base: Float, relief: Float): Ridge {
        val margin = width * MAX_SHIFT * 1.2f
        val steps = 140
        val phase = index * 1.93f
        val path = Path()
        var top = height.toFloat()
        path.moveTo(-margin, height + margin)
        for (step in 0..steps) {
            val t = step / steps.toFloat()
            // Sharp peaks from folded sine waves, with finer folds on top.
            val peaks = 1f - abs(sin((t * (1.6f + index * 0.35f) + phase) * PI)).toFloat()
            val detail = 1f - abs(sin((t * (5.3f + index) + phase * 2.1f) * PI)).toFloat()
            val grain = sin((t * 23f + phase) * 2 * PI).toFloat()
            val y = height * (base - relief * (0.72f * peaks + 0.24f * detail + 0.025f * grain))
            top = minOf(top, y)
            path.lineTo(-margin + t * (width + 2 * margin), y)
        }
        path.lineTo(width + margin, height + margin)
        path.close()
        return Ridge(path, depth, top)
    }

    /** Gradients are rebuilt only when the time changes, not on every frame. */
    private fun shade(sky: SkyState) {
        if (shadedFor == sky) return
        shadedFor = sky
        background.shade(sky)
        val shadow = mix(sky.skyTop, 0xFF000000.toInt(), 0.62f)
        ridges.forEachIndexed { index, ridge ->
            // Far ridges fade into the sky and near ones fall into shadow, as real haze does.
            val near = (index + 1f) / ridges.size
            val crest = mix(mix(sky.skyMid, sky.skyBottom, 0.35f), shadow, 0.28f + 0.68f * near)
            val foot = mix(crest, sky.skyBottom, 0.5f * (1f - near) + 0.06f)
            ridgePaints[index].shader = LinearGradient(
                0f, ridge.top, 0f, ridge.top + height * 0.3f, crest, foot, Shader.TileMode.CLAMP,
            )
        }
    }

    override fun draw(canvas: Canvas, frame: Frame) {
        if (width == 0) return
        shade(frame.sky)
        background.draw(canvas, frame)
        clock.draw(canvas, frame, width, height * 0.45f)
        ridges.forEachIndexed { index, ridge ->
            canvas.layer(frame, width, ridge.depth) { canvas.drawPath(ridge.path, ridgePaints[index]) }
        }
    }

    private companion object {
        /** Depth, height of the base line, and height of the peaks. */
        val RIDGES = listOf(
            Triple(0.28f, 0.56f, 0.18f),
            Triple(0.42f, 0.63f, 0.15f),
            Triple(0.60f, 0.72f, 0.14f),
            Triple(0.80f, 0.83f, 0.14f),
            Triple(1.00f, 0.95f, 0.13f),
        )
    }
}
