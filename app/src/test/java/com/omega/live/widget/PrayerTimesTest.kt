package com.omega.live.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.math.abs

/** The expected times come from the "adhan" reference library with the same methods. */
class PrayerTimesTest {
    private fun check(city: City, date: LocalDate, expected: String) {
        val times = PrayerTimes.of(date, city)
        expected.split(" ").zip(Prayer.entries).forEach { (text, prayer) ->
            val difference = abs(LocalTime.parse(text).toSecondOfDay() - times.getValue(prayer).toSecondOfDay()) / 60
            assertTrue("$city $date $prayer: ${times[prayer]} instead of $text", difference <= 2)
        }
    }

    @Test
    fun matchesTheReferenceLibrary() {
        check(City.JEDDAH, LocalDate.of(2026, 12, 28), "05:38 12:25 15:29 17:50 19:20")
        check(City.JEDDAH, LocalDate.of(2026, 6, 21), "04:14 12:25 15:45 19:08 20:38")
        check(City.JEDDAH, LocalDate.of(2026, 3, 20), "05:11 12:31 15:56 18:34 20:04")
        check(City.RIYADH, LocalDate.of(2026, 12, 28), "05:13 11:55 14:54 17:13 18:43")
        check(City.RIYADH, LocalDate.of(2026, 6, 21), "03:33 11:55 15:16 18:45 20:15")
        check(City.CAIRO, LocalDate.of(2026, 12, 28), "05:17 11:58 14:45 17:03 18:26")
        check(City.CAIRO, LocalDate.of(2026, 6, 21), "04:08 12:58 16:32 19:59 21:33") // summer time
        check(City.CAIRO, LocalDate.of(2026, 3, 20), "04:32 12:04 15:30 18:06 19:24")
    }

    @Test
    fun noticeProgressFollowsTheDay() {
        val day = LocalDate.of(2026, 12, 28)
        fun at(hour: Int, minute: Int) = LiveNotice.dayProgress(day.atTime(hour, minute), City.JEDDAH, 100)
        assertTrue(at(1, 0) in 40..70) // on the way to Fajr
        assertTrue(at(6, 0) in 100..110) // just after Fajr
        assertTrue(at(15, 0) in 270..299) // shortly before Asr
        assertTrue(at(19, 0) in 460..499) // shortly before Isha
        assertTrue(at(20, 0) in 0..15) // after Isha it starts again
    }

    @Test
    fun ishaIsLaterInRamadan() {
        val times = PrayerTimes.of(LocalDate.of(2026, 3, 1), City.MAKKAH)
        assertEquals(120, (times.getValue(Prayer.ISHA).toSecondOfDay() - times.getValue(Prayer.MAGHRIB).toSecondOfDay()) / 60)
    }

    @Test
    fun afterIshaTheNextPrayerIsTomorrowsFajr() {
        val next = PrayerTimes.next(LocalDateTime.of(2026, 12, 28, 23, 0), City.JEDDAH)
        assertEquals(Prayer.FAJR, next.prayer)
        assertEquals(LocalDate.of(2026, 12, 29), next.at.toLocalDate())
        assertEquals(Prayer.ASR, PrayerTimes.next(LocalDateTime.of(2026, 12, 28, 13, 0), City.JEDDAH).prayer)
    }
}
