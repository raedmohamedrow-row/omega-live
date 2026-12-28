package com.omega.live

import android.app.Application
import android.content.Context
import com.omega.live.feed.FeedRepository
import com.omega.live.feed.FeedSyncWorker
import com.omega.live.feed.LiveData
import com.omega.live.theme.ThemeStore
import com.omega.live.update.Updater
import com.omega.live.wallpaper.Album
import com.omega.live.wallpaper.RotationWorker
import com.omega.live.wallpaper.Rotator
import com.omega.live.wallpaper.WallpaperSettingsStore
import com.omega.live.widget.AppsStore
import com.omega.live.widget.CityStore
import com.omega.live.widget.CountdownStore
import com.omega.live.widget.Habits
import com.omega.live.widget.LiveNotice
import com.omega.live.widget.NoteStore
import com.omega.live.widget.PhotoFrame
import com.omega.live.widget.StyleStore
import com.omega.live.widget.WidgetLookStore
import com.omega.live.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

/** The objects that the app, the wallpaper and the widget share. All three run in one process. */
class Graph(context: Context) {
    val themes = ThemeStore(context)
    val wallpaper = WallpaperSettingsStore(context)
    val note = NoteStore(context)
    val countdown = CountdownStore(context)
    val look = WidgetLookStore(context)
    val styles = StyleStore(context)
    val updater = Updater(context)
    val city = CityStore(context)
    val apps = AppsStore(context)
    val habits = Habits(context)
    val live = LiveData(context)
    val notice = LiveNotice(context)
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
            combine(
                graph.themes.active, merge(graph.note.text, graph.countdown.state, graph.look.state, graph.styles.state, graph.wallpaper.state.map { it.photoId to it.usePhoto }.distinctUntilChanged(), graph.city.state, graph.apps.state, graph.notice.state),
            ) { theme, _ -> theme }.collect { theme ->
                WidgetUpdater.schedule(this@OmegaApp, theme.widget.refreshMinutes)
                WidgetUpdater.updateNow(this@OmegaApp)
            }
        }
    }
}

val Context.graph: Graph get() = (applicationContext as OmegaApp).graph
