package com.omega.live.widget

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class DatesTest {
    @Test
    fun hijriMatchesTheUmmAlQuraCalendar() {
        assertEquals(Hijri(1, 9, 1446), Hijri.of(LocalDate.of(2025, 3, 1)))
        assertEquals(Hijri(10, 12, 1446), Hijri.of(LocalDate.of(2025, 6, 6)))
        assertEquals(Hijri(1, 1, 1447), Hijri.of(LocalDate.of(2025, 6, 26)))
    }

    @Test
    fun monthStartsOnTheRightDay() {
        // 1 December 2026 is a Tuesday.
        val weeks = monthGrid(LocalDate.of(2026, 12, 28), DayOfWeek.SUNDAY)
        assertEquals(listOf(null, null, 1, 2, 3, 4, 5), weeks.first())
        assertEquals(listOf(27, 28, 29, 30, 31, null, null), weeks.last())
        assertEquals(31, weeks.flatten().filterNotNull().size)
    }

    @Test
    fun weekCountFitsTheMonth() {
        // February 2026 starts on a Sunday and has 28 days. August 2026 starts on a Saturday.
        assertEquals(4, monthGrid(LocalDate.of(2026, 2, 10), DayOfWeek.SUNDAY).size)
        assertEquals(6, monthGrid(LocalDate.of(2026, 8, 1), DayOfWeek.SUNDAY).size)
    }
}
