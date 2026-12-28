package com.omega.live.wallpaper

import com.omega.live.theme.ThemeParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

class SceneMathTest {
    private val frames = ThemeParser.parse(
        File(System.getProperty("omega.data")!!, "themes/ios-inspired.json").readText(),
    ).wallpaper.keyframes

    @Test
    fun skyMatchesAKeyframeAtItsOwnHour() {
        for (frame in frames) assertEquals(frame.skyTop, DayCycle.at(frame.hour, frames).skyTop)
    }

    @Test
    fun skyNeverJumps() {
        var before = DayCycle.at(0f, frames)
        for (minute in 1..1440) { // 1440 is midnight again, so the wrap is covered too
            val now = DayCycle.at(minute / 60f, frames)
            for (shift in listOf(16, 8, 0)) {
                val a = (before.skyBottom ushr shift) and 0xFF
                val b = (now.skyBottom ushr shift) and 0xFF
                assertTrue("jump at minute $minute", abs(a - b) <= 6)
            }
            assertTrue(now.lightX in 0f..1f && now.lightY in 0f..1f)
            before = now
        }
    }

    @Test
    fun sunByDayAndMoonByNight() {
        assertFalse(DayCycle.at(12f, frames).isMoon)
        assertEquals(0.5f, DayCycle.at(12f, frames).lightX, 0.001f)
        assertEquals(0f, DayCycle.at(12f, frames).night, 0.001f)
        assertTrue(DayCycle.at(0f, frames).isMoon)
        assertEquals(0.5f, DayCycle.at(0f, frames).lightX, 0.001f)
        assertEquals(1f, DayCycle.at(0f, frames).night, 0.001f)
        assertEquals(DayPhase.EVENING, DayCycle.at(18f, frames).phase)
    }

    private fun Parallax.run(seconds: Float) = repeat((seconds * 60).toInt()) { step(1 / 60f) }

    @Test
    fun parallaxFollowsTiltThenStopsDrawing() {
        val parallax = Parallax()
        parallax.onGravity(0f, 0.7f, 0, 0)
        assertTrue("at rest there is nothing to draw", parallax.isSettled)
        parallax.onGravity(0.2f, 0.7f, 0, 33_000_000)
        assertFalse(parallax.isSettled)
        parallax.run(1.5f)
        assertTrue(parallax.x > 0.5f)
        assertTrue("the frame loop must end", parallax.isSettled)
    }

    @Test
    fun parallaxReturnsToCenterWhenThePhoneIsHeldStill() {
        val parallax = Parallax()
        parallax.onGravity(0f, 0f, 0, 0)
        var time = 0L
        repeat(60 * 30) {
            time += 33_000_000
            parallax.onGravity(0.3f, 0f, 0, time)
            parallax.step(0.033f)
        }
        assertTrue(abs(parallax.x) < 0.02f)
    }

    @Test
    fun parallaxStaysInRangeAndFollowsScreenRotation() {
        val portrait = Parallax()
        portrait.onGravity(0f, 0f, 0, 0)
        portrait.onGravity(5f, -5f, 0, 1)
        portrait.onTouch(3f, 3f)
        portrait.onScroll(1f)
        portrait.run(2f)
        assertTrue(portrait.x in -1f..1f && portrait.y in -1f..1f)

        val landscape = Parallax()
        landscape.onGravity(0f, 0f, 1, 0)
        landscape.onGravity(0f, -0.2f, 1, 1)
        landscape.run(2f)
        assertTrue(landscape.x > 0.4f && abs(landscape.y) < 0.01f)
    }

    @Test
    fun photosAreNeverDecodedBelowTheScreenSize() {
        assertEquals(1, PhotoLoader.sampleSize(3840, 2560, 1440, 3120))
        assertEquals(2, PhotoLoader.sampleSize(4000, 6400, 1440, 3120))
        assertEquals(1, PhotoLoader.sampleSize(1000, 1000, 1440, 3120))
    }
}
