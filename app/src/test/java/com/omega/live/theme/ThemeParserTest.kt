package com.omega.live.theme

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ThemeParserTest {
    private val folder = File(System.getProperty("omega.data")!!, "themes")
    private val preset = File(folder, "ios-inspired.json").readText()

    private fun changed(change: JSONObject.() -> Unit) = JSONObject(preset).apply(change).toString()

    @Test
    fun everyShippedThemeParses() {
        val files = folder.listFiles()!!.filter { it.extension == "json" && it.name != "index.json" }
        assertTrue(files.size >= 2)
        for (file in files) assertEquals(file.nameWithoutExtension, ThemeParser.parse(file.readText()).id)
    }

    @Test
    fun presetValuesAreRead() {
        val theme = ThemeParser.parse(preset)
        assertEquals(ThemeConfig.DEFAULT_ID, theme.id)
        assertEquals(0xFF0A66D8.toInt(), theme.light.primary)
        assertEquals(26f, theme.shape.widget)
        assertEquals(9, theme.wallpaper.keyframes.size)
    }

    @Test
    fun missingOptionalSectionsUseDefaults() {
        val theme = ThemeParser.parse(changed { listOf("shape", "spacing", "typography", "icon", "card", "widget").forEach(::remove) })
        assertEquals(16f, theme.spacing.md)
        assertEquals(30, theme.widget.refreshMinutes)
    }

    @Test
    fun unsafeNumbersAreHeldInRange() {
        val theme = ThemeParser.parse(changed {
            getJSONObject("widget").put("refreshMinutes", 1)
            getJSONObject("shape").put("large", 5000)
        })
        assertEquals(15, theme.widget.refreshMinutes)
        assertEquals(96f, theme.shape.large)
    }

    @Test
    fun badFilesAreRefused() {
        val bad = listOf(
            "not json",
            "{}",
            changed { put("schemaVersion", 2) },
            changed { put("id", "../escape") },
            changed { getJSONObject("colors").getJSONObject("dark").put("primary", "blue") },
            changed { getJSONObject("colors").remove("light") },
            changed { getJSONObject("wallpaper").getJSONArray("keyframes").getJSONObject(0).put("hour", 24) },
        )
        for (text in bad) assertThrows(ThemeFormatException::class.java) { ThemeParser.parse(text) }
    }

    @Test
    fun colorsAcceptAlpha() {
        assertEquals(0xFF112233.toInt(), ThemeParser.parseColor("#112233"))
        assertEquals(0x80112233.toInt(), ThemeParser.parseColor("#80112233"))
    }
}
