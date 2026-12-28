package com.omega.live.wallpaper

import kotlin.math.abs
import kotlin.math.exp

/**
 * Combines tilt, touch and home screen scrolling into one smooth camera offset from -1 to 1 on each axis.
 *
 * The resting angle is learned slowly, so the scene settles back to the center however the phone is held.
 * [isSettled] tells the engine when it can stop drawing.
 */
class Parallax {
    var x = 0f
        private set
    var y = 0f
        private set

    private var tiltX = 0f
    private var tiltY = 0f
    private var restX = Float.NaN
    private var restY = Float.NaN
    private var lastTiltNanos = 0L
    private var touchX = 0f
    private var touchY = 0f
    private var scroll = 0f

    private val targetX get() = (tiltX + touchX + scroll).coerceIn(-1f, 1f)
    private val targetY get() = (tiltY + touchY).coerceIn(-1f, 1f)

    val isSettled get() = abs(targetX - x) < SETTLED && abs(targetY - y) < SETTLED

    /**
     * [gx] and [gy] are the direction of gravity along the screen axes, from -1 to 1.
     * [rotation] is the display rotation in quarter turns.
     */
    fun onGravity(gx: Float, gy: Float, rotation: Int, timeNanos: Long) {
        val screenX = when (rotation) { 1 -> -gy; 2 -> -gx; 3 -> gy; else -> gx }
        val screenY = when (rotation) { 1 -> gx; 2 -> -gy; 3 -> -gx; else -> gy }
        if (restX.isNaN()) {
            restX = screenX
            restY = screenY
        } else {
            val seconds = ((timeNanos - lastTiltNanos) / 1e9f).coerceIn(0f, 0.5f)
            val learn = 1f - exp(-seconds / REST_SECONDS)
            restX += (screenX - restX) * learn
            restY += (screenY - restY) * learn
        }
        lastTiltNanos = timeNanos
        tiltX = ((screenX - restX) / FULL_TILT).coerceIn(-1f, 1f)
        tiltY = ((screenY - restY) / FULL_TILT).coerceIn(-1f, 1f)
    }

    /** Drag distance as a fraction of the screen. Call with zeros when the finger lifts. */
    fun onTouch(dx: Float, dy: Float) {
        touchX = (dx * 0.8f).coerceIn(-0.6f, 0.6f)
        touchY = (dy * 0.8f).coerceIn(-0.6f, 0.6f)
    }

    /** Home screen position from 0 to 1. Launchers that do not report it leave this at the middle. */
    fun onScroll(offset: Float) {
        scroll = (0.5f - offset) * 0.8f
    }

    /** Forget the resting angle, because the phone may be held differently when the screen comes back. */
    fun resetTilt() {
        restX = Float.NaN
        restY = Float.NaN
        tiltX = 0f
        tiltY = 0f
    }

    fun step(seconds: Float) {
        val follow = 1f - exp(-seconds / FOLLOW_SECONDS)
        x += (targetX - x) * follow
        y += (targetY - y) * follow
        if (isSettled) {
            x = targetX
            y = targetY
        }
    }

    private companion object {
        const val FULL_TILT = 0.35f // about 20 degrees
        const val REST_SECONDS = 6f
        const val FOLLOW_SECONDS = 0.11f
        const val SETTLED = 0.004f
    }
}
