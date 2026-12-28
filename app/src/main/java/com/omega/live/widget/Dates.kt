package com.omega.live.widget

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField

/** A date in the Umm al-Qura calendar, the official one in Saudi Arabia. */
data class Hijri(val day: Int, val month: Int, val year: Int) {
    companion object {
        fun of(date: LocalDate): Hijri {
            val hijri = HijrahDate.from(date)
            return Hijri(hijri.get(ChronoField.DAY_OF_MONTH), hijri.get(ChronoField.MONTH_OF_YEAR), hijri.get(ChronoField.YEAR))
        }
    }
}

/** The weeks of a month, with null for the empty places before the first and after the last day. */
fun monthGrid(day: LocalDate, firstDayOfWeek: DayOfWeek): List<List<Int?>> {
    val first = day.withDayOfMonth(1)
    val empty = (first.dayOfWeek.value - firstDayOfWeek.value + 7) % 7
    val cells = List<Int?>(empty) { null } + (1..day.lengthOfMonth())
    return cells.chunked(7).map { week -> week + List(7 - week.size) { null } }
}
