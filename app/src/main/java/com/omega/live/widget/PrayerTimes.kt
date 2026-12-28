package com.omega.live.widget

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/** How a country sets Fajr and Isha. Isha is an angle, or a fixed time after Maghrib. */
enum class PrayerMethod(val fajrAngle: Double, val ishaAngle: Double?, val ishaMinutes: Int, val ishaMinutesRamadan: Int) {
    UMM_AL_QURA(18.5, null, 90, 120),
    EGYPT(19.5, 17.5, 0, 0),
}

enum class City(val arabic: String, val english: String, val latitude: Double, val longitude: Double, val zone: String, val method: PrayerMethod) {
    JEDDAH("جدة", "Jeddah", 21.4858, 39.1925, "Asia/Riyadh", PrayerMethod.UMM_AL_QURA),
    MAKKAH("مكة المكرمة", "Makkah", 21.4225, 39.8262, "Asia/Riyadh", PrayerMethod.UMM_AL_QURA),
    MADINAH("المدينة المنورة", "Madinah", 24.4672, 39.6111, "Asia/Riyadh", PrayerMethod.UMM_AL_QURA),
    RIYADH("الرياض", "Riyadh", 24.7136, 46.6753, "Asia/Riyadh", PrayerMethod.UMM_AL_QURA),
    DAMMAM("الدمام", "Dammam", 26.4207, 50.0888, "Asia/Riyadh", PrayerMethod.UMM_AL_QURA),
    TAIF("الطائف", "Taif", 21.2703, 40.4158, "Asia/Riyadh", PrayerMethod.UMM_AL_QURA),
    ABHA("أبها", "Abha", 18.2164, 42.5053, "Asia/Riyadh", PrayerMethod.UMM_AL_QURA),
    TABUK("تبوك", "Tabuk", 28.3835, 36.5662, "Asia/Riyadh", PrayerMethod.UMM_AL_QURA),
    CAIRO("القاهرة", "Cairo", 30.0444, 31.2357, "Africa/Cairo", PrayerMethod.EGYPT),
    ALEXANDRIA("الإسكندرية", "Alexandria", 31.2001, 29.9187, "Africa/Cairo", PrayerMethod.EGYPT),
}

enum class Prayer(val arabic: String, val english: String) {
    FAJR("الفجر", "Fajr"), DHUHR("الظهر", "Dhuhr"), ASR("العصر", "Asr"), MAGHRIB("المغرب", "Maghrib"), ISHA("العشاء", "Isha")
}

class NextPrayer(val prayer: Prayer, val at: LocalDateTime)

/** Prayer times from the position of the sun, worked out on the phone. The mosque's own times can differ by a minute or two. */
object PrayerTimes {
    fun of(date: LocalDate, city: City): Map<Prayer, LocalTime> {
        val offset = ZoneId.of(city.zone).rules.getOffset(date.atTime(12, 0)).totalSeconds / 3600.0
        // Days since 1 January 2000 at noon, for the given local hour.
        fun day(hour: Double) = date.toEpochDay() - 10957 + (hour - 12 - offset) / 24.0
        fun noon(hour: Double) = 12 + offset - city.longitude / 15 - sun(day(hour)).second

        /** Hours between noon and the moment when the sun stands [angle] degrees below the horizon. */
        fun span(angle: Double, hour: Double): Double {
            val declination = sun(day(hour)).first
            val latitude = city.latitude.rad
            val value = (-sin(angle.rad) - sin(latitude) * sin(declination)) / (cos(latitude) * cos(declination))
            return acos(value.coerceIn(-1.0, 1.0)).deg / 15
        }

        val asrDeclination = sun(day(15.5)).first
        val asrAngle = -atan(1 / (1 + tan(abs(city.latitude.rad - asrDeclination)))).deg
        val maghrib = noon(18.0) + span(0.833, 18.0)
        val method = city.method
        val ramadan = Hijri.of(date).month == 9
        val isha = method.ishaAngle?.let { noon(19.5) + span(it, 19.5) }
            ?: (maghrib + (if (ramadan) method.ishaMinutesRamadan else method.ishaMinutes) / 60.0)
        return mapOf(
            Prayer.FAJR to time(noon(5.0) - span(method.fajrAngle, 5.0)),
            Prayer.DHUHR to time(noon(12.0) + 1 / 60.0), // the sun must have passed its highest point
            Prayer.ASR to time(noon(15.5) + span(asrAngle, 15.5)),
            Prayer.MAGHRIB to time(maghrib),
            Prayer.ISHA to time(isha),
        )
    }

    fun next(now: LocalDateTime, city: City): NextPrayer {
        for (date in listOf(now.toLocalDate(), now.toLocalDate().plusDays(1))) {
            for ((prayer, time) in of(date, city)) {
                val at = date.atTime(time)
                if (at.isAfter(now)) return NextPrayer(prayer, at)
            }
        }
        error("there is always a Fajr tomorrow")
    }

    /** How much of the time between the last prayer and the next one has passed, from 0 to 1. */
    fun progress(now: LocalDateTime, city: City): Float {
        val next = next(now, city)
        val day = next.at.toLocalDate()
        val before = if (next.prayer == Prayer.FAJR) day.minusDays(1).let { it.atTime(of(it, city).getValue(Prayer.ISHA)) }
        else day.atTime(of(day, city).getValue(Prayer.entries[next.prayer.ordinal - 1]))
        val whole = java.time.Duration.between(before, next.at).toMinutes().coerceAtLeast(1)
        return (java.time.Duration.between(before, now).toMinutes().toFloat() / whole).coerceIn(0f, 1f)
    }

    /** The sun's declination in radians, and the equation of time in hours. */
    private fun sun(day: Double): Pair<Double, Double> {
        val anomaly = (357.529 + 0.98560028 * day).rad
        val mean = 280.459 + 0.98564736 * day
        val longitude = (mean + 1.915 * sin(anomaly) + 0.020 * sin(2 * anomaly)).rad
        val tilt = (23.439 - 0.00000036 * day).rad
        val ascension = atan2(cos(tilt) * sin(longitude), cos(longitude)).deg / 15
        val equation = ((mean / 15 - ascension) % 24 + 36) % 24 - 12
        return asin(sin(tilt) * sin(longitude)) to equation
    }

    private fun time(hours: Double) = LocalTime.ofSecondOfDay(((hours * 60).roundToInt().mod(1440)) * 60L)

    private val Double.rad get() = this * PI / 180
    private val Double.deg get() = this * 180 / PI
}
