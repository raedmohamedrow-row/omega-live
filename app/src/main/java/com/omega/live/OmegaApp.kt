package com.omega.live

import android.app.Application
import android.content.Context
import com.omega.live.feed.FeedRepository
import com.omega.live.feed.FeedSyncWorker
import com.omega.live.theme.ThemeStore
import com.omega.live.wallpaper.WallpaperSettingsStore
import com.omega.live.widget.NoteStore
import com.omega.live.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** The objects that the app, the wallpaper and the widget share. All three run in one process. */
class Graph(context: Context) {
    val themes = ThemeStore(context)
    val wallpaper = WallpaperSettingsStore(context)
    val note = NoteStore(context)
    val feed = FeedRepository(context, themes, wallpaper)
}

class OmegaApp : Application() {
    val graph by lazy { Graph(this) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        FeedSyncWorker.schedule(this)
        // A new theme or note shows on the widget at once. Everything else waits for the periodic update.
        scope.launch {
            combine(graph.themes.active, graph.note.text) { theme, _ -> theme }.collect { theme ->
                WidgetUpdater.schedule(this@OmegaApp, theme.widget.refreshMinutes)
                WidgetUpdater.updateNow(this@OmegaApp)
            }
        }
    }
}

val Context.graph: Graph get() = (applicationContext as OmegaApp).graph
