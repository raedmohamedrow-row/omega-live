package com.omega.live.widget

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.core.graphics.scale
import com.omega.live.graph
import com.omega.live.wallpaper.DayCycle
import com.omega.live.wallpaper.PhotoLoader
import com.omega.live.wallpaper.SkyState
import com.omega.live.wallpaper.brightness
import com.omega.live.wallpaper.withAlpha
import java.io.File
import java.time.LocalTime

/**
 * The blurred wallpaper behind glass widgets. Android does not let apps read the wallpaper of the phone, so this
 * works from the picture or scene that was set in this app.
 */
object Backdrop {
    private const val W = 96
    private const val H = 192
    private var cache: Pair<String, Bitmap>? = null

    private fun file(context: Context) = File(context.filesDir, "backdrop.png")

    /** Remembers a still picture that was set on the home screen. */
    fun remember(context: Context, picture: Bitmap) {
        file(context).outputStream().use { blur(picture).compress(Bitmap.CompressFormat.PNG, 100, it) }
        synchronized(this) { cache = null }
    }

    /** What the card of a widget is filled with, or null for a plain color. */
    fun of(context: Context, style: WidgetStyle, look: WidgetLook): Bitmap? = when {
        !style.background -> null
        style.fill == Fill.GRADIENT -> gradient(style.fillColor)
        style.fill == Fill.BLUR || style.fill == Fill.THEME && look.glass == Glass.BLUR -> wallpaper(context)
        else -> null
    }

    @Synchronized
    fun wallpaper(context: Context): Bitmap {
        val live = WallpaperManager.getInstance(context).wallpaperInfo?.packageName == context.packageName
        val settings = context.graph.wallpaper.state.value
        val theme = context.graph.themes.active.value
        val still = file(context)
        val photo = settings.photo?.takeIf { settings.usePhoto }
        val key = when {
            !live && still.exists() -> "still ${still.lastModified()}"
            photo != null -> "photo ${photo.path} ${photo.lastModified()}"
            else -> "sky ${theme.id} ${LocalTime.now().hour}"
        }
        cache?.let { if (it.first == key) return it.second }
        val source = when {
            key.startsWith("still") -> PhotoLoader.decode(still, W, H, software = true)
            key.startsWith("photo") && photo != null -> PhotoLoader.decode(photo, W * 2, H * 2, software = true)?.let(::blur)
            else -> null
        }
        val picture = source ?: sky(DayCycle.at(LocalTime.now().hour.toFloat(), theme.wallpaper.keyframes))
        cache = key to picture
        return picture
    }

    /** Shrinking to a few pixels and growing again is a wide and very cheap blur. */
    private fun blur(picture: Bitmap): Bitmap {
        val soft = picture.scale(W, H).scale(W / 4, H / 4).scale(9, 18).scale(W / 3, H / 3).scale(W, H)
        val result = soft.copy(Bitmap.Config.ARGB_8888, true)
        // White letters need a background that is not too bright.
        val small = result.scale(4, 8)
        var light = 0f
        for (x in 0 until 4) for (y in 0 until 8) light += brightness(small.getPixel(x, y)) / 32
        val shade = ((light - 0.42f) * 0.9f).coerceIn(0.06f, 0.45f)
        Canvas(result).drawColor(withAlpha(0xFF0A0E1C.toInt(), shade))
        return result
    }

    private fun sky(sky: SkyState): Bitmap = paint(intArrayOf(sky.skyTop, sky.skyMid, sky.skyBottom)).let(::blur)

    private fun gradient(color: Int): Bitmap {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(color, hsv)
        val other = android.graphics.Color.HSVToColor(floatArrayOf((hsv[0] + 42) % 360, hsv[1], (hsv[2] * 0.72f).coerceAtLeast(0.12f)))
        return paint(intArrayOf(color, other))
    }

    private fun paint(colors: IntArray): Bitmap {
        val bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val paint = Paint().apply { shader = LinearGradient(0f, H * 0.2f, W.toFloat(), H * 0.8f, colors, null, Shader.TileMode.CLAMP) }
        Canvas(bitmap).drawRect(0f, 0f, W.toFloat(), H.toFloat(), paint)
        return bitmap
    }
}
