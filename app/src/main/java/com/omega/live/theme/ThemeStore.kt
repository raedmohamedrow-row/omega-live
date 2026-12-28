package com.omega.live.theme

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.io.IOException

/**
 * All themes the app knows, and the active one. Files that were downloaded or imported replace
 * a bundled theme with the same id when their version is at least as new.
 */
class ThemeStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("theme", Context.MODE_PRIVATE)
    private val folder = File(context.filesDir, "themes")

    private val _themes = MutableStateFlow(loadAll())
    val themes: StateFlow<List<ThemeConfig>> = _themes

    private val _active = MutableStateFlow(findActive())
    val active: StateFlow<ThemeConfig> = _active

    fun select(id: String) {
        prefs.edit().putString("active", id).apply()
        _active.value = findActive()
    }

    /** Checks and stores a theme file. Throws [ThemeFormatException] when it is not a valid theme. */
    @Synchronized
    fun add(text: String): ThemeConfig {
        val theme = ThemeParser.parse(text)
        folder.mkdirs()
        val temp = File(folder, "${theme.id}.tmp")
        temp.writeText(text)
        if (!temp.renameTo(File(folder, "${theme.id}.json"))) throw IOException("could not save the theme")
        reload()
        return theme
    }

    /** Forgets generated themes that left the feed, but never the one in use. */
    @Synchronized
    fun keepGenerated(ids: Set<String>) {
        folder.listFiles().orEmpty()
            .filter { it.name.startsWith("auto-") && it.nameWithoutExtension !in ids }
            .filter { it.nameWithoutExtension != active.value.id }
            .forEach { it.delete() }
        reload()
    }

    private fun reload() {
        _themes.value = loadAll()
        _active.value = findActive()
    }

    private fun findActive(): ThemeConfig {
        val wanted = prefs.getString("active", null) ?: ThemeConfig.DEFAULT_ID
        val all = _themes.value
        return all.firstOrNull { it.id == wanted } ?: all.first { it.id == ThemeConfig.DEFAULT_ID }
    }

    private fun loadAll(): List<ThemeConfig> {
        val bundled = context.assets.list("themes").orEmpty()
            .filter { it.endsWith(".json") && it != "index.json" }
            .mapNotNull { name -> read(name) { context.assets.open("themes/$name").bufferedReader().use { it.readText() } } }
        val stored = folder.listFiles().orEmpty()
            .filter { it.extension == "json" }
            .mapNotNull { file -> read(file.name) { file.readText() } }
        return (bundled + stored)
            .groupBy { it.id }
            .map { (_, same) -> same.reduce { best, next -> if (next.version >= best.version) next else best } }
            .sortedWith(compareBy({ it.id != ThemeConfig.DEFAULT_ID }, { it.id.startsWith("auto-") }, { it.name }))
    }

    private fun read(name: String, text: () -> String): ThemeConfig? = try {
        ThemeParser.parse(text())
    } catch (e: Exception) {
        Log.w("ThemeStore", "Skipping $name: ${e.message}")
        null
    }
}
