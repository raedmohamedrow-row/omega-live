package com.omega.live.widget

import android.app.SearchManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.speech.RecognizerIntent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.Text
import com.omega.live.R
import androidx.glance.layout.padding
import com.omega.live.ui.MainActivity
import com.omega.live.graph
import com.omega.live.theme.ThemeConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.min

/** The apps on the shortcut widget, in the order that the user chose. */
class AppsStore(context: Context) {
    private val prefs = context.getSharedPreferences("apps", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(prefs.getString("list", "").orEmpty().split("|").filter { it.isNotEmpty() })
    val state: StateFlow<List<String>> = _state

    fun toggle(component: String) {
        val next = if (component in _state.value) _state.value - component else (_state.value + component).take(MAX)
        prefs.edit().putString("list", next.joinToString("|")).apply()
        _state.value = next
    }

    companion object {
        const val MAX = 9
    }
}

/** The user's favorite apps on glass tiles, with their own icons. */
class AppsWidget : ThemedWidget() {
    @Composable
    override fun Content(theme: ThemeConfig, tick: Int) {
        val context = LocalContext.current
        val chosen by context.graph.apps.state.collectAsState()
        val size = LocalSize.current
        val title = context.graph.styles.of(WidgetKind.APPS).title
        // Square like a folder: three in a row. Wide: up to five.
        val columns = if (size.width < size.height * 1.4f) 3 else if (chosen.size > 8) 5 else 4
        val places: List<String?> = chosen + List((columns - chosen.size % columns) % columns) { null }
        val rows = (if (chosen.isEmpty()) List(columns * if (columns == 3) 3 else 2) { null } else places).chunked(columns)
        val top = if (title.isEmpty()) 0f else 22f
        val tile = min((size.width.value - 24f) / (columns * 1.18f), (size.height.value - 20f - top) / (rows.size * 1.16f)).coerceIn(24f, 76f)
        WidgetFrame(theme, padding = 10f, horizontal = Alignment.CenterHorizontally) {
            if (title.isNotEmpty()) Text(title, style = theme.text(ThemeConfig.TextStyle(13f, 600)) { it.onSurface }, maxLines = 1)
            for (row in rows) Row(GlanceModifier.fillMaxWidth().padding(vertical = (tile * 0.07f).dp)) {
                for (name in row) {
                    val component = name?.let(ComponentName::unflattenFromString)
                    val icon = remember(name) { icon(context, component) }
                    val open = if (component == null || icon == null) actionStartActivity(Intent(context, MainActivity::class.java))
                    else actionStartActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    Box(GlanceModifier.defaultWeight(), contentAlignment = Alignment.Center) {
                        Box(
                            GlanceModifier.size(tile.dp).cornerRadius((tile / 2).dp).background(theme.color(0.14f) { it.onSurface }).clickable(open),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (icon != null) Image(ImageProvider(icon), contentDescription = null, modifier = GlanceModifier.size((tile * 0.66f).dp))
                            else Text("+", style = theme.text(ThemeConfig.TextStyle(tile * 0.42f, 500)) { it.onSurfaceMuted })
                        }
                    }
                }
            }
        }
    }

    private fun icon(context: Context, component: ComponentName?): Bitmap? = try {
        component?.let { context.packageManager.getActivityIcon(it).toBitmap(144, 144) }
    } catch (e: android.content.pm.PackageManager.NameNotFoundException) {
        null // The app was removed from the phone.
    }
}

/** A search bar that opens the phone's own search, by text or by voice. */
class SearchWidget : ThemedWidget() {
    @Composable
    override fun Content(theme: ThemeConfig, tick: Int) {
        val context = LocalContext.current
        val search = Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, "").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val voice = Intent(RecognizerIntent.ACTION_WEB_SEARCH).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        WidgetFrame(theme, onClick = actionStartActivity(search)) {
            Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                val tint = ColorFilter.tint(theme.color { it.primary })
                Image(ImageProvider(R.drawable.ic_search), contentDescription = null, colorFilter = tint, modifier = GlanceModifier.size(26.dp))
                Spacer(GlanceModifier.width(12.dp))
                Text(context.getString(R.string.search_hint), style = theme.text(theme.typography.body) { it.onSurfaceMuted }, maxLines = 1, modifier = GlanceModifier.defaultWeight())
                Image(
                    ImageProvider(R.drawable.ic_mic), contentDescription = context.getString(R.string.voice_search), colorFilter = tint,
                    modifier = GlanceModifier.size(28.dp).clickable(actionStartActivity(voice)),
                )
            }
        }
    }
}
