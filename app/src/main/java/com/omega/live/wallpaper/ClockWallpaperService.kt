package com.omega.live.wallpaper

import android.app.KeyguardManager
import android.app.WallpaperColors
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Typeface
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.service.wallpaper.WallpaperService
import android.text.format.DateFormat
import android.util.Log
import android.view.Choreographer
import android.view.Display
import android.view.MotionEvent
import android.view.SurfaceHolder
import androidx.core.content.ContextCompat
import com.omega.live.OmegaApp
import com.omega.live.graph
import com.omega.live.theme.ThemeConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/**
 * The live wallpaper.
 *
 * It draws on demand instead of all the time: once when the minute changes, and at up to 60 frames a second
 * only while something is moving. Hidden, it draws nothing, and its sensor and receiver are off.
 */
class ClockWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = ClockEngine()

    private inner class ClockEngine : Engine(), Choreographer.FrameCallback {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private val parallax = Parallax()
        private val motion = MotionSource(this@ClockWallpaperService, Handler(Looper.getMainLooper()), ::onGravity)
        private val keyguard = getSystemService(KeyguardManager::class.java)
        private val power = getSystemService(PowerManager::class.java)
        private val displays = getSystemService(DisplayManager::class.java)

        private lateinit var theme: ThemeConfig
        private lateinit var settings: WallpaperSettings
        private var scene: Scene? = null
        private var sky: SkyState? = null
        private var clockText = ""
        private var locked = false

        private var width = 0
        private var height = 0
        private var visible = false
        private var framePosted = false
        private var lastFrameNanos = 0L
        private var receiverOn = false
        private var touchStartX = 0f
        private var touchStartY = 0f
        private var lastTapTime = 0L

        /** One receiver for everything outside the scene that can change it. */
        private val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = refresh()
        }

        override fun onCreate(holder: SurfaceHolder) {
            super.onCreate(holder)
            setTouchEventsEnabled(true)
            setOffsetNotificationsEnabled(true)
            scope.launch {
                combine(graph.themes.active, graph.wallpaper.state) { theme, settings -> theme to settings }
                    .collectLatest { (newTheme, newSettings) ->
                        val next = buildScene(newTheme, newSettings)
                        theme = newTheme
                        settings = newSettings
                        if (width > 0) next.resize(width, height)
                        scene = next
                        refresh(colorsMayChange = true)
                    }
            }
        }

        private suspend fun buildScene(theme: ThemeConfig, settings: WallpaperSettings): Scene {
            val clock = ClockLayer(typeface(theme), settings.clockStyle)
            val file = settings.photo.takeIf { settings.usePhoto } ?: return drawnScene(theme, clock)
            val metrics = resources.displayMetrics
            return withContext(Dispatchers.IO) {
                // A little more than the screen, for the movement at the edges.
                val spare = 1f + 2.2f * MAX_SHIFT
                val longSide = (maxOf(metrics.widthPixels, metrics.heightPixels) * spare).toInt()
                val shortSide = (minOf(metrics.widthPixels, metrics.heightPixels) * spare).toInt()
                val photo = PhotoLoader.decode(file, shortSide, longSide)
                val cutout = settings.cutout?.let { PhotoLoader.decode(it, shortSide, longSide) }
                if (photo == null) drawnScene(theme, clock) else PhotoScene(photo, cutout, clock)
            }
        }

        // --- lifecycle ---

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            this.width = width
            this.height = height
            scene?.resize(width, height)
            refresh()
        }

        /** The system asks for a finished frame here, so draw now and not on the next screen refresh. */
        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder) {
            super.onSurfaceRedrawNeeded(holder)
            updateClock()
            drawFrame()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            width = 0
            height = 0
            cancelFrame()
            super.onSurfaceDestroyed(holder)
        }

        override fun onVisibilityChanged(visible: Boolean) {
            this.visible = visible
            if (visible) {
                if (!receiverOn) {
                    ContextCompat.registerReceiver(
                        this@ClockWallpaperService, receiver, watched, ContextCompat.RECEIVER_NOT_EXPORTED,
                    )
                    receiverOn = true
                }
                refresh()
            } else {
                pause()
            }
        }

        override fun onDestroy() {
            visible = false
            pause()
            scope.cancel()
            scene = null
            super.onDestroy()
        }

        private fun pause() {
            motion.stop()
            parallax.resetTilt()
            parallax.onTouch(0f, 0f)
            cancelFrame()
            if (receiverOn) {
                unregisterReceiver(receiver)
                receiverOn = false
            }
        }

        // --- clock ---

        /** Reads the clock, the lock state and the battery saver again, then draws one frame. */
        private fun refresh(colorsMayChange: Boolean = false) {
            if (scene == null) return
            val before = sky?.phase
            updateClock()
            if (visible) {
                if (settings.strength > 0f && !power.isPowerSaveMode) motion.start() else motion.stop()
            }
            // The system recolors its own buttons and menus from this, so report it only a few times a day.
            if ((colorsMayChange || before != sky?.phase) && Build.VERSION.SDK_INT >= 27) notifyColorsChanged()
            requestFrame()
        }

        private fun updateClock() {
            if (scene == null) return
            val now = LocalTime.now()
            sky = DayCycle.at(now.hour + now.minute / 60f, theme.wallpaper.keyframes)
            val pattern = if (DateFormat.is24HourFormat(this@ClockWallpaperService)) "HH:mm" else "h:mm"
            clockText = now.format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH))
            locked = keyguard.isKeyguardLocked
        }

        override fun onComputeColors(): WallpaperColors? {
            if (Build.VERSION.SDK_INT < 27) return null
            val sky = sky ?: return null
            return WallpaperColors(Color.valueOf(sky.skyMid), Color.valueOf(sky.skyBottom), Color.valueOf(sky.glow))
        }

        // --- movement ---

        private fun onGravity(gx: Float, gy: Float, timeNanos: Long) {
            val rotation = displays.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: 0
            parallax.onGravity(gx, gy, rotation, timeNanos)
            if (!parallax.isSettled) requestFrame()
        }

        override fun onOffsetsChanged(
            xOffset: Float, yOffset: Float, xOffsetStep: Float, yOffsetStep: Float, xPixelOffset: Int, yPixelOffset: Int,
        ) {
            // A step of 0, or of 1 and more, means the launcher has no pages to report.
            if (xOffsetStep > 0f && xOffsetStep < 1f) {
                parallax.onScroll(xOffset)
                requestFrame()
            }
        }

        override fun onTouchEvent(event: MotionEvent) {
            if (width == 0) return
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    val near = abs(event.x - touchStartX) < width * 0.08f && abs(event.y - touchStartY) < width * 0.08f
                    if (near && event.eventTime - lastTapTime < DOUBLE_TAP_MILLIS && scene != null && settings.doubleTap && !locked) {
                        lastTapTime = 0L
                        nextPicture()
                    } else {
                        lastTapTime = event.eventTime
                    }
                    touchStartX = event.x
                    touchStartY = event.y
                }
                MotionEvent.ACTION_MOVE -> parallax.onTouch((event.x - touchStartX) / width, (event.y - touchStartY) / height)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> parallax.onTouch(0f, 0f)
            }
            requestFrame()
        }

        private fun nextPicture() {
            (application as OmegaApp).scope.launch {
                try {
                    graph.rotator.next()
                } catch (e: Exception) {
                    Log.i(TAG, "Kept the current picture: ${e.message}")
                }
            }
        }

        // --- drawing ---

        private fun requestFrame() {
            if (framePosted || !visible || width == 0 || scene == null) return
            framePosted = true
            Choreographer.getInstance().postFrameCallback(this)
        }

        private fun cancelFrame() {
            Choreographer.getInstance().removeFrameCallback(this)
            framePosted = false
        }

        override fun doFrame(frameTimeNanos: Long) {
            framePosted = false
            val passed = frameTimeNanos - lastFrameNanos
            if (passed in 0 until MIN_FRAME_NANOS) { // a 120 Hz screen: skip every other frame
                requestFrame()
                return
            }
            lastFrameNanos = frameTimeNanos
            parallax.step((passed / 1e9f).coerceIn(0f, 0.05f))
            drawFrame()
            if (!parallax.isSettled) requestFrame()
        }

        private fun drawFrame() {
            val scene = scene ?: return
            val sky = sky ?: return
            if (width == 0) return
            val holder = surfaceHolder
            val canvas = try {
                holder.lockHardwareCanvas()
            } catch (e: IllegalStateException) {
                Log.w(TAG, "The surface went away", e)
                null
            } ?: return
            try {
                val clock = clockText.takeIf { settings.showClock && !locked }
                val strength = if (power.isPowerSaveMode) 0f else settings.strength
                scene.draw(canvas, Frame(sky, parallax.x, parallax.y, strength, clock))
            } finally {
                holder.unlockCanvasAndPost(canvas)
            }
        }
    }

    private fun typeface(theme: ThemeConfig): Typeface {
        val family = when (theme.typography.family) {
            ThemeConfig.FontFamily.SANS -> Typeface.SANS_SERIF
            ThemeConfig.FontFamily.SERIF -> Typeface.SERIF
            ThemeConfig.FontFamily.MONO -> Typeface.MONOSPACE
        }
        val weight = theme.typography.display.weight
        return if (Build.VERSION.SDK_INT >= 28) Typeface.create(family, weight, false)
        else Typeface.create(family, if (weight >= 600) Typeface.BOLD else Typeface.NORMAL)
    }

    private companion object {
        const val TAG = "ClockWallpaper"
        const val DOUBLE_TAP_MILLIS = 300L
        const val MIN_FRAME_NANOS = 15_600_000L
        val watched = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        }
    }
}
