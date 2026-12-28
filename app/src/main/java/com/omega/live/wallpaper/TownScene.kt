package com.omega.live.wallpaper

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * An original anime-style view: tall summer clouds, the clock, a hillside town whose windows light up at night,
 * power lines, and a blossom branch with falling petals up close. Drawn in code, with no characters and no artwork files.
 */
class TownScene(private val clock: ClockLayer) : Scene {
    private class Puff(val x: Float, val y: Float, val radius: Float)
    private class Window(val left: Float, val top: Float, val size: Float, val lit: Boolean)
    private class Blossom(val x: Float, val y: Float, val radius: Float, val pale: Boolean)

    private val sky = SkyLayer()
    private var width = 0
    private var height = 0
    private var farCloud = emptyList<Puff>()
    private var nearCloud = emptyList<Puff>()
    private var hill = Path()
    private var town = Path()
    private var windows = emptyList<Window>()
    private var poles = Path()
    private var branch = Path()
    private var ground = Path()
    private var blossoms = emptyList<Blossom>()
    private var petals = emptyList<Blossom>()
    private var shadedFor: SkyState? = null
    private val cloudLight = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cloudShade = Paint(Paint.ANTI_ALIAS_FLAG)
    private val hillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val townPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val nearPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val windowPaint = Paint()
    private val petalPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun resize(width: Int, height: Int) {
        if (width == this.width && height == this.height) return
        this.width = width
        this.height = height
        shadedFor = null
        sky.resize(width, height)
        val w = width.toFloat()
        val h = height.toFloat()
        val margin = w * MAX_SHIFT * 1.2f
        farCloud = cloud(Random(3), w * 0.80f, h * 0.62f, w * 0.44f, h * 0.17f, 60)
        nearCloud = cloud(Random(11), w * 0.12f, h * 0.64f, w * 0.38f, h * 0.08f, 34)
        hill = slope(width, height) { t -> 0.66f - 0.05f * sin((t * 1.3f + 0.15f) * PI).toFloat() - 0.012f * sin(t * 9 * PI).toFloat() }
        ground = slope(width, height) { t -> 0.93f - 0.045f * t - 0.004f * sin(t * 46f) }
        buildTown(w, h, margin)
        buildPoles(w, h, margin)
        buildBranch(w, h, margin)
    }

    /** Round puffs, piled higher and larger toward the middle, on a level base. */
    private fun cloud(random: Random, centerX: Float, base: Float, halfWidth: Float, rise: Float, count: Int) = List(count) {
        val side = random.nextFloat() * 2f - 1f
        val room = 1f - side * side
        Puff(
            centerX + side * halfWidth,
            base - random.nextFloat() * rise * room,
            halfWidth * (0.12f + 0.14f * room * random.nextFloat() + 0.04f * room),
        )
    }

    private fun buildTown(w: Float, h: Float, margin: Float) {
        val random = Random(21)
        val found = mutableListOf<Window>()
        town = Path()
        var x = -margin
        while (x < w + margin) {
            val wide = w * (0.09f + 0.09f * random.nextFloat())
            val roof = h * (0.70f + 0.07f * random.nextFloat())
            if (random.nextFloat() < 0.6f) { // a house with a pitched roof
                town.moveTo(x - wide * 0.08f, roof)
                town.lineTo(x + wide * 0.5f, roof - wide * 0.34f)
                town.lineTo(x + wide * 1.08f, roof)
                town.close()
            } else { // a flat block with a water tank
                town.box(x + wide * 0.55f, roof - wide * 0.2f, x + wide * 0.85f, roof)
            }
            town.box(x, roof, x + wide, h + margin)
            val pane = w * 0.016f
            var y = roof + pane * 1.4f
            while (y < h * 0.90f) {
                var column = x + pane * 1.2f
                while (column + pane < x + wide - pane * 0.6f) {
                    found += Window(column, y, pane, random.nextFloat() < 0.55f)
                    column += pane * 2.2f
                }
                y += pane * 2.6f
            }
            x += wide * 1.02f
        }
        windows = found
    }

    private fun buildPoles(w: Float, h: Float, margin: Float) {
        poles = Path()
        val tops = listOf(-0.35f to 0.50f, 0.22f to 0.56f, 0.66f to 0.61f, 1.18f to 0.66f)
        for ((x, y) in tops) {
            val thick = w * 0.011f
            poles.box(x * w - thick / 2, y * h, x * w + thick / 2, h + margin)
            for (arm in listOf(0.012f, 0.032f)) poles.box(x * w - w * 0.055f, (y + arm) * h, x * w + w * 0.055f, (y + arm + 0.004f) * h)
        }
        for ((from, to) in tops.zipWithNext()) for (arm in listOf(0.012f, 0.032f)) for (side in listOf(-0.05f, 0.05f)) {
            wire((from.first + side) * w, (from.second + arm) * h, (to.first + side) * w, (to.second + arm) * h, h * 0.022f, w * 0.0028f)
        }
    }

    /** A hanging wire as a thin closed ribbon. */
    private fun wire(x0: Float, y0: Float, x1: Float, y1: Float, sag: Float, thick: Float) {
        fun y(t: Float) = y0 + (y1 - y0) * t + sag * 4f * t * (1f - t)
        poles.moveTo(x0, y0)
        for (i in 1..16) poles.lineTo(x0 + (x1 - x0) * i / 16f, y(i / 16f))
        for (i in 16 downTo 0) poles.lineTo(x0 + (x1 - x0) * i / 16f, y(i / 16f) + thick)
        poles.close()
    }

    private fun buildBranch(w: Float, h: Float, margin: Float) {
        val random = Random(5)
        branch = Path()
        val flowers = mutableListOf<Blossom>()
        // Each limb: start, end and thickness, coming in from the top left corner.
        val limbs = listOf(
            floatArrayOf(-margin, h * 0.035f, w * 0.60f, h * 0.085f, w * 0.030f),
            floatArrayOf(w * 0.16f, h * 0.050f, w * 0.38f, h * 0.170f, w * 0.016f),
            floatArrayOf(-margin, h * 0.090f, w * 0.17f, h * 0.215f, w * 0.018f),
        )
        for ((x0, y0, x1, y1, thick) in limbs) {
            branch.moveTo(x0, y0 - thick / 2)
            branch.lineTo(x1, y1)
            branch.lineTo(x0, y0 + thick / 2)
            branch.close()
            repeat(34) {
                val t = 0.18f + 0.82f * random.nextFloat()
                flowers += Blossom(
                    x0 + (x1 - x0) * t + (random.nextFloat() - 0.5f) * w * 0.12f,
                    y0 + (y1 - y0) * t + (random.nextFloat() - 0.5f) * w * 0.10f,
                    w * (0.012f + 0.016f * random.nextFloat()), random.nextFloat() < 0.5f,
                )
            }
        }
        blossoms = flowers
        petals = List(22) {
            Blossom(random.nextFloat() * w, h * (0.15f + 0.75f * random.nextFloat()),
                w * (0.005f + 0.006f * random.nextFloat()), random.nextFloat() < 0.5f)
        }
    }

    private fun shade(state: SkyState) {
        if (shadedFor == state) return
        shadedFor = state
        sky.shade(state)
        val white = 0xFFFFFFFF.toInt()
        val black = 0xFF000000.toInt()
        val bright = mix(mix(white, state.glow, 0.45f), state.skyMid, 0.62f * state.night)
        cloudLight.color = bright
        cloudShade.color = mix(bright, state.skyMid, 0.45f)
        val shadow = mix(state.skyTop, black, 0.55f)
        hillPaint.shader = LinearGradient(0f, height * 0.60f, 0f, height * 0.75f,
            mix(state.skyMid, shadow, 0.35f), mix(state.skyBottom, shadow, 0.35f), Shader.TileMode.CLAMP)
        townPaint.shader = LinearGradient(0f, height * 0.68f, 0f, height * 0.95f,
            mix(state.skyMid, shadow, 0.68f), mix(state.skyMid, shadow, 0.86f), Shader.TileMode.CLAMP)
        nearPaint.color = mix(shadow, black, 0.45f)
    }

    override fun draw(canvas: Canvas, frame: Frame) {
        if (width == 0) return
        val state = frame.sky
        shade(state)
        sky.draw(canvas, frame)
        clock.draw(canvas, frame, width, height * 0.375f)
        canvas.layer(frame, width, 0.26f) { drawCloud(canvas, farCloud) }
        canvas.layer(frame, width, 0.32f) { drawCloud(canvas, nearCloud) }
        canvas.layer(frame, width, 0.42f) { canvas.drawPath(hill, hillPaint) }
        canvas.layer(frame, width, 0.60f) {
            canvas.drawPath(town, townPaint)
            for (window in windows) {
                val glow = if (window.lit) state.night else 0f
                windowPaint.color = mix(withAlpha(state.skyBottom, 0.16f), 0xFFFFD98A.toInt(), glow)
                canvas.drawRect(window.left, window.top, window.left + window.size, window.top + window.size * 1.25f, windowPaint)
            }
        }
        canvas.layer(frame, width, 0.82f) {
            canvas.drawPath(poles, nearPaint)
            canvas.drawPath(ground, nearPaint)
        }
        canvas.layer(frame, width, 1f) {
            canvas.drawPath(branch, nearPaint)
            drawFlowers(canvas, blossoms, state)
            drawFlowers(canvas, petals, state)
        }
    }

    /** Two flat tones, the way anime clouds are painted: shade first, then light shifted up and to the left. */
    private fun drawCloud(canvas: Canvas, cloud: List<Puff>) {
        for (puff in cloud) canvas.drawCircle(puff.x, puff.y, puff.radius, cloudShade)
        for (puff in cloud) canvas.drawCircle(puff.x - puff.radius * 0.14f, puff.y - puff.radius * 0.22f, puff.radius * 0.86f, cloudLight)
    }

    private fun drawFlowers(canvas: Canvas, flowers: List<Blossom>, state: SkyState) {
        for (flower in flowers) {
            val color = if (flower.pale) 0xFFFFDCE8.toInt() else 0xFFFF9FBF.toInt()
            petalPaint.color = mix(color, state.skyTop, 0.5f * state.night)
            canvas.drawCircle(flower.x, flower.y, flower.radius, petalPaint)
        }
    }
}
