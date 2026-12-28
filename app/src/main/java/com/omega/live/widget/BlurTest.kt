package com.omega.live.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.Build
import android.os.Bundle
import android.widget.RemoteViews
import com.omega.live.R
import com.omega.live.graph

/**
 * Step 0: does One UI Home put its own blur behind a widget of ours? A tap shows the next way of asking for it.
 * One UI draws the blur, never this widget, so on other launchers the first four look like plain tinted cards.
 */
class BlurTestReceiver : AppWidgetProvider() {
    private enum class Way(val layout: Int, val tint: Int, val rim: Boolean = false) {
        ROOT_DARK(R.layout.widget_blur_root, 0x4D000000),
        CHILD_DARK(R.layout.widget_blur_child, 0x4D000000),
        ROOT_LIGHT(R.layout.widget_blur_root, 0x40FFFFFF),
        CHILD_RIM(R.layout.widget_blur_child, 0x4D000000, rim = true),

        /** The fallback: a blurred picture that the app draws itself. */
        PICTURE(R.layout.widget_blur_child, 0),
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = ids.forEach { draw(context, manager, it) }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = draw(context, manager, id)

    override fun onDeleted(context: Context, ids: IntArray) = prefs(context).edit().apply { ids.forEach { remove("way-$it") } }.apply()

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (intent.action != NEXT || id == AppWidgetManager.INVALID_APPWIDGET_ID) return
        prefs(context).edit().putInt("way-$id", (prefs(context).getInt("way-$id", 0) + 1) % Way.entries.size).apply()
        AppWidgetManager.getInstance(context)?.let { draw(context, it, id) }
    }

    private fun prefs(context: Context) = context.getSharedPreferences("blur-test", Context.MODE_PRIVATE)

    private fun draw(context: Context, manager: AppWidgetManager, id: Int) {
        val index = prefs(context).getInt("way-$id", 0).coerceIn(Way.entries.indices)
        val way = Way.entries[index]
        val options = manager.getAppWidgetOptions(id)
        val w = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 }?.toFloat() ?: 300f
        val h = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 }?.toFloat() ?: 140f

        val views = RemoteViews(context.packageName, way.layout)
        views.setInt(android.R.id.background, "setBackgroundColor", way.tint)
        views.setImageViewBitmap(R.id.blur_art, art(context, w, h, way))
        views.setTextViewText(R.id.blur_label, "${index + 1}/${Way.entries.size} ${way.name} · ${version()}")
        val next = Intent(context, BlurTestReceiver::class.java).setAction(NEXT).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        views.setOnClickPendingIntent(R.id.blur_art, PendingIntent.getBroadcast(context, id, next, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        manager.updateAppWidget(id, views)
    }

    /** Transparent, apart from the lettering, the rim, and the picture of the fallback. */
    private fun art(context: Context, w: Float, h: Float, way: Way): Bitmap {
        val scale = minOf(context.resources.displayMetrics.density, 1000f / maxOf(w, h))
        val bitmap = Bitmap.createBitmap((w * scale).toInt(), (h * scale).toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap).apply { scale(scale, scale) }
        val picture = way == Way.PICTURE
        val style = WidgetStyle(background = picture, fill = Fill.BLUR, color = 0xFFFFFFFF.toInt(), scale = 0.8f)
        val theme = style.applyTo(context.graph.themes.active.value)
        WidgetArt(context).draw(canvas, ArtDesign.DAY, w, h, theme, true, ArtData.read(context), style, if (picture) Backdrop.wallpaper(context) else null)
        if (way.rim) {
            val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.style = Paint.Style.STROKE
                strokeWidth = 1.4f
                shader = LinearGradient(0f, 0f, w, h, 0xB3FFFFFF.toInt(), 0x1AFFFFFF, Shader.TileMode.CLAMP)
            }
            // The corners that the launcher gives to widgets, so that both curves meet.
            val radius = if (Build.VERSION.SDK_INT >= 31) {
                context.resources.getDimension(android.R.dimen.system_app_widget_background_radius) / context.resources.displayMetrics.density
            } else 28f
            canvas.drawRoundRect(0.7f, 0.7f, w - 0.7f, h - 0.7f, radius, radius, rim)
        }
        return bitmap
    }

    /** For example "One UI 8.5". The field exists only on Samsung phones. */
    private fun version(): String = try {
        val number = Build.VERSION::class.java.getDeclaredField("SEM_PLATFORM_INT").getInt(null) - 90_000
        "One UI ${number / 10_000}.${number % 10_000 / 100}"
    } catch (e: ReflectiveOperationException) {
        "Android ${Build.VERSION.RELEASE}"
    }

    companion object {
        private const val NEXT = "com.omega.live.BLUR_TEST_NEXT"
    }
}
