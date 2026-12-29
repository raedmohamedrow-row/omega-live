package com.omega.live.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest
import java.time.LocalDate
import java.time.LocalDateTime

class VersesTest {
    /** Changes only together with a new comparison against the sources. */
    @Test
    fun notOneCharacterHasChanged() {
        val all = VERSES.joinToString("\n") { "${it.chapter}:${it.number}|${it.text}" }
        val sum = MessageDigest.getInstance("SHA-256").digest(all.toByteArray()).joinToString("") { "%02x".format(it) }
        assertEquals("f4213b53b5aae37cc800cf4909e0a42818204c1762c5c6559933b46e5a0217f3", sum)
        assertEquals(75, VERSES.map { it.chapter to it.number }.distinct().size)
    }

    @Test
    fun aLineNeverStartsWithAPauseSign() {
        for (verse in VERSES) for (limit in listOf(20, 48)) {
            val lines = verseLines(verse.text, limit)
            assertEquals(verse.text, lines.joinToString(" "))
            assertTrue(verse.text, lines.none { it.first() in '\u06D6'..'\u06DC' })
        }
    }

    private val day = LocalDate.of(2026, 12, 29)
    private fun turn(every: VerseEvery, at: LocalDateTime) = verseTurn(at, City.JEDDAH, every)

    @Test
    fun theVerseChangesWithEachPrayer() {
        val turns = listOf(3, 7, 13, 16, 18, 21).map { turn(VerseEvery.PRAYER, day.atTime(it, 0)) }
        assertEquals((0L..5L).toList(), turns.map { it - turns.first() })
        assertEquals("nothing happens at midnight", turns.last(), turn(VerseEvery.PRAYER, day.plusDays(1).atTime(0, 30)))
    }

    @Test
    fun otherRhythms() {
        assertEquals(1, turn(VerseEvery.HOUR, day.atTime(9, 0)) - turn(VerseEvery.HOUR, day.atTime(8, 59)))
        assertEquals(1, turn(VerseEvery.DAY, day.plusDays(1).atStartOfDay()) - turn(VerseEvery.DAY, day.atTime(23, 59)))
        assertEquals(0, turn(VerseEvery.TAP, day.atTime(9, 0)))
    }

    @Test
    fun thePhoneIsOnlyAskedForWhatIsNeeded() {
        val morning = day.atTime(8, 0)
        assertEquals(day.plusDays(1).atStartOfDay(), nextMoment(morning, City.JEDDAH, prayers = false, hours = false, greeting = false))
        assertEquals(day.atTime(9, 0), nextMoment(morning, City.JEDDAH, prayers = false, hours = true, greeting = false))
        assertEquals(day.atTime(12, 0), nextMoment(morning, City.JEDDAH, prayers = false, hours = false, greeting = true))
        assertEquals(12, nextMoment(morning, City.JEDDAH, prayers = true, hours = false, greeting = false).hour)
    }
}
