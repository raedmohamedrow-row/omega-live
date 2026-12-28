package com.omega.live.wallpaper

import android.graphics.Path
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Small building blocks for the drawn scenes. */
fun Path.polygon(vararg points: Float) {
    moveTo(points[0], points[1])
    for (i in 2 until points.size step 2) lineTo(points[i], points[i + 1])
    close()
}

fun Path.box(left: Float, top: Float, right: Float, bottom: Float) = polygon(left, top, right, top, right, bottom, left, bottom)

/** Land or water from edge to edge, down to the bottom. [top] gives the height as a fraction of the screen. */
fun slope(width: Int, height: Int, top: (Float) -> Float) = Path().apply {
    val margin = width * MAX_SHIFT * 1.2f
    moveTo(-margin, height + margin)
    for (step in 0..100) {
        val t = step / 100f
        lineTo(-margin + t * (width + 2 * margin), height * top(t))
    }
    lineTo(width + margin, height + margin)
    close()
}

/** A dome with a gentle point, standing on [base]. */
fun Path.dome(centerX: Float, base: Float, radius: Float) {
    moveTo(centerX - radius, base)
    for (step in 0..40) {
        val angle = (step / 40f - 0.5f) * PI.toFloat()
        val point = (1f - abs(angle) / 0.55f).coerceAtLeast(0f)
        val bulge = 1f + 0.07f * sin(abs(angle) * 2f)
        lineTo(centerX + radius * sin(angle) * bulge, base - radius * (1.02f * cos(angle) + 0.26f * point * point))
    }
    lineTo(centerX + radius, base)
    close()
}

/** A crescent that opens to the upper right. */
fun Path.crescent(centerX: Float, centerY: Float, radius: Float) {
    val start = 0.15f * PI.toFloat()
    val sweep = 1.2f * PI.toFloat()
    for (step in 0..32) {
        val angle = start + sweep * step / 32f
        val x = centerX + radius * cos(angle)
        val y = centerY + radius * sin(angle)
        if (step == 0) moveTo(x, y) else lineTo(x, y)
    }
    // The inner edge is a flatter curve between the same two tips.
    val middle = start + sweep / 2
    for (step in 32 downTo 0) {
        val angle = start + sweep * step / 32f
        val inset = radius * 0.62f * sin(PI.toFloat() * step / 32f)
        lineTo(centerX + radius * cos(angle) - inset * cos(middle), centerY + radius * sin(angle) - inset * sin(middle))
    }
    close()
}

/** The eight-pointed star of Islamic geometry: two squares, one turned by 45 degrees. */
fun Path.eightPointStar(centerX: Float, centerY: Float, radius: Float) {
    for (step in 0 until 16) {
        val angle = step * PI.toFloat() / 8f
        val reach = if (step % 2 == 0) radius else radius * 0.765f
        val x = centerX + reach * cos(angle)
        val y = centerY + reach * sin(angle)
        if (step == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}
