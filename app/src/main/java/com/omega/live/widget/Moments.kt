package com.omega.live.widget

import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** How often the verse changes. A tap always shows another one. */
enum class VerseEvery { PRAYER, HOUR, DAY, TAP }

/** Counts the changes of the verse. It follows from the time alone, so nothing has to run in between. */
fun verseTurn(now: LocalDateTime, city: City, every: VerseEvery): Long {
    val day = now.toLocalDate().toEpochDay()
    return when (every) {
        VerseEvery.PRAYER -> day * 5 + PrayerTimes.of(now.toLocalDate(), city).values.count { !now.toLocalTime().isBefore(it) }
        VerseEvery.HOUR -> day * 24 + now.hour
        VerseEvery.DAY -> day
        VerseEvery.TAP -> 0
    }
}

/** The next time at which something on the home screen has to look different. Midnight always counts, for the dates. */
fun nextMoment(now: LocalDateTime, city: City, prayers: Boolean, hours: Boolean, greeting: Boolean): LocalDateTime {
    val midnight = now.toLocalDate().plusDays(1).atStartOfDay()
    return listOfNotNull(
        midnight,
        PrayerTimes.next(now, city).at.takeIf { prayers },
        now.truncatedTo(ChronoUnit.HOURS).plusHours(1).takeIf { hours },
        listOf(4, 12, 17, 22).map { now.toLocalDate().atTime(it, 0) }.firstOrNull { greeting && it.isAfter(now) },
    ).min()
}

/** One line, or two of nearly the same length. A pause sign stays with the word before it. */
fun verseLines(text: String, limit: Int): List<String> {
    val words = text.split(' ')
    val cuts = (1 until words.size).filter { words[it].first() !in '\u06D6'..'\u06DC' }
    if (text.length <= limit || cuts.isEmpty()) return listOf(text)
    val cut = cuts.minBy { kotlin.math.abs(words.take(it).joinToString(" ").length - text.length / 2) }
    return listOf(words.take(cut).joinToString(" "), words.drop(cut).joinToString(" "))
}
