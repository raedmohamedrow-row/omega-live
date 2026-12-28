package com.omega.live

import android.app.Application
import android.content.Context
import com.omega.live.feed.FeedRepository
import com.omega.live.feed.FeedSyncWorker
import com.omega.live.theme.ThemeStore
import com.omega.live.wallpaper.Album
import com.omega.live.wallpaper.RotationWorker
import com.omega.live.wallpaper.Rotator
import com.omega.live.wallpaper.WallpaperSettingsStore
import com.omega.live.widget.CountdownStore
import com.omega.live.widget.NoteStore
import com.omega.live.widget.PhotoFrame
import com.omega.live.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** The objects that the app, the wallpaper and the widget share. All three run in one process. */
class Graph(context: Context) {
    val themes = ThemeStore(context)
    val wallpaper = WallpaperSettingsStore(context)
    val note = NoteStore(context)
    val countdown = CountdownStore(context)
    val album = Album(context)
    val feed = FeedRepository(context, themes, wallpaper)
    val rotator = Rotator(feed, album, wallpaper)
    val frame = PhotoFrame(context, album, wallpaper)
}

class OmegaApp : Application() {
    val graph by lazy { Graph(this) }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        FeedSyncWorker.schedule(this)
        scope.launch {
            graph.wallpaper.state.map { it.rotation }.distinctUntilChanged().drop(1).collect {
                RotationWorker.schedule(this@OmegaApp, it)
            }
        }
        // A new theme or note shows on the widget at once. Everything else waits for the periodic update.
        scope.launch {
            combine(graph.themes.active, graph.note.text, graph.countdown.state) { theme, _, _ -> theme }.collect { theme ->
                WidgetUpdater.schedule(this@OmegaApp, theme.widget.refreshMinutes)
                WidgetUpdater.updateNow(this@OmegaApp)
            }
        }
    }
}

val Context.graph: Graph get() = (applicationContext as OmegaApp).graph
