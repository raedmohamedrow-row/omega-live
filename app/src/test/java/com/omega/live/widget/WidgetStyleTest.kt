package com.omega.live.widget

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class WidgetStyleTest {
    @Test
    fun aStyleSurvivesSaving() {
        val style = WidgetStyle(
            background = false, fill = Fill.GRADIENT, fillColor = 0xFFF5B800.toInt(), opacity = 0.5f, corners = 12f, font = ArtFont.RAKKAS,
            ink = Ink.OUTLINE, color = -1, scale = 0.75f, marks = false, swash = false, hijri = true, format = 2, source = false,
            every = VerseEvery.DAY, date = true, title = "Work",
        )
        assertEquals(style, WidgetStyle.fromJson(JSONObject(style.toJson().toString())))
        assertEquals(WidgetStyle(), WidgetStyle.fromJson(JSONObject(WidgetStyle().toJson().toString())))
        assertEquals(WidgetStyle(), WidgetStyle.fromJson(JSONObject("{}")))
    }

    @Test
    fun everyWordHasOnePlaceForTheStroke() {
        val words = DAY_LETTERS + GREGORIAN_LETTERS + HIJRI_LETTERS + PRAYER_LETTERS.values
        assertEquals(7 + 12 + 12 + 5, words.size)
        val single = "ادذرزوأإآةءى"
        for (word in words) {
            assertEquals(word, 1, word.count { it == '|' })
            val before = withoutMarks(word.substringBefore('|')).last()
            val after = withoutMarks(word.substringAfter('|')).first()
            assertTrue("$word: $before does not join the next letter", before !in single)
            assertTrue("$word: $after", after != 'ء' && after != ' ')
        }
        assertEquals("الاثنين", plainWord(DAY_LETTERS[0]))
        assertEquals("ديسمبر", plainWord(GREGORIAN_LETTERS[11]))
        for (prayer in Prayer.entries) assertEquals(prayer.arabic, plainWord(PRAYER_LETTERS.getValue(prayer)))
    }

    @Test
    fun bannersWriteBothCalendars() {
        val day = LocalDate.of(2026, 12, 28)
        assertEquals("Mon, December 28, 2026", bannerTexts(day, false).first())
        assertEquals("الاثنين 19 رجب 1448", bannerTexts(day, true).first())
    }
}
