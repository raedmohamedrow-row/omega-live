package com.omega.live.wallpaper

import android.graphics.Canvas
import com.omega.live.theme.ThemeConfig

/** Everything a scene needs for one frame. [x] and [y] are the camera offset from -1 to 1. */
class Frame(
    val sky: SkyState,
    val x: Float,
    val y: Float,
    /** 0 to 1. Zero switches the movement off. */
    val strength: Float,
    /** The time to draw inside the scene, or null to leave it out. */
    val clock: String?,
)

/** Draws from back to front. A layer's depth runs from 0 (far, still) to 1 (near, moves the most). */
interface Scene {
    fun resize(width: Int, height: Int)
    fun draw(canvas: Canvas, frame: Frame)
}

/** Largest movement of the nearest layer, as a fraction of the screen width. Layers are drawn wider by this much. */
const val MAX_SHIFT = 0.07f

/** Draws one layer, moved by the camera in proportion to its [depth]. */
inline fun Canvas.layer(frame: Frame, width: Int, depth: Float, draw: () -> Unit) {
    val reach = width * MAX_SHIFT * frame.strength * depth
    save()
    translate(frame.x * reach, frame.y * reach)
    draw()
    restore()
}

/** The drawn scene that a theme asks for. */
fun drawnScene(theme: ThemeConfig, clock: ClockLayer): Scene = when (theme.wallpaper.scene) {
    ThemeConfig.SceneKind.HORIZON -> HorizonScene(clock)
    ThemeConfig.SceneKind.TOWN -> TownScene(clock)
    ThemeConfig.SceneKind.SEA -> SeaScene(clock)
    ThemeConfig.SceneKind.MOSQUE -> MosqueScene(clock)
}
