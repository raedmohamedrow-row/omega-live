package com.omega.live.widget

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import kotlin.coroutines.resume

/**
 * Turns the phone's step counter into steps per day. The counter runs since the phone was started, so the
 * day's steps are the growth between two readings. [last] is the previous reading.
 */
data class StepCount(val day: Long, val steps: Int, val last: Long) {
    fun next(today: Long, reading: Long): StepCount {
        // Lower than before means that the phone was restarted, and the counter began again at zero.
        val growth = if (last < 0) 0 else if (reading >= last) reading - last else reading
        return StepCount(today, (if (today == day) steps else 0) + growth.toInt(), reading)
    }
}

data class HabitState(val water: Int, val waterGoal: Int, val steps: Int, val stepGoal: Int, val beads: Int, val verse: Int)

/** Water, steps and prayer beads. Water and beads start again each day. */
class Habits(private val context: Context) {
    private val prefs = context.getSharedPreferences("habits", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<HabitState> = _state

    private fun today() = LocalDate.now().toEpochDay()

    private fun daily(key: String) = if (prefs.getLong("$key-day", 0) == today()) prefs.getInt(key, 0) else 0

    private fun load() = HabitState(
        water = daily("water"), waterGoal = prefs.getInt("waterGoal", 8), steps = daily("steps"),
        stepGoal = prefs.getInt("stepGoal", 8000), beads = daily("beads"), verse = prefs.getInt("verse", 0),
    )

    @Synchronized
    private fun put(key: String, value: Int) {
        prefs.edit().putInt(key, value).putLong("$key-day", today()).apply()
        _state.value = load()
    }

    fun drink(cups: Int) = put("water", (daily("water") + cups).coerceIn(0, 30))
    fun bead() = put("beads", daily("beads") + 1)
    fun resetBeads() = put("beads", 0)
    fun nextVerse() = put("verse", prefs.getInt("verse", 0) + 1)
    fun setWaterGoal(cups: Int) = put("waterGoal", cups.coerceIn(1, 20))
    fun setStepGoal(steps: Int) = put("stepGoal", steps.coerceIn(1000, 40000))

    /** Shows yesterday's numbers as zero after midnight. */
    fun refresh() {
        _state.value = load()
    }

    val canCountSteps
        get() = Build.VERSION.SDK_INT < 29 ||
            context.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

    suspend fun readSteps() {
        if (!canCountSteps) return
        val manager = context.getSystemService(SensorManager::class.java) ?: return
        val sensor = manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return
        val reading = withTimeoutOrNull(3_000) {
            suspendCancellableCoroutine<Long> { waiting ->
                val listener = object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent) {
                        manager.unregisterListener(this)
                        if (waiting.isActive) waiting.resume(event.values[0].toLong())
                    }

                    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
                }
                waiting.invokeOnCancellation { manager.unregisterListener(listener) }
                manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
            }
        } ?: return
        val before = StepCount(prefs.getLong("steps-day", 0), prefs.getInt("steps", 0), prefs.getLong("stepReading", -1))
        val now = before.next(today(), reading)
        prefs.edit().putLong("stepReading", now.last).apply()
        put("steps", now.steps)
    }
}

/** What to say while counting: 33 times each, then 34, as after the prayer. */
fun beadPhrase(count: Int): Pair<String, Int> {
    val place = count % 100
    return when {
        place < 33 -> "سبحان الله" to place
        place < 66 -> "الحمد لله" to place - 33
        else -> "الله أكبر" to place - 66
    }
}
