package com.omega.live.ui

import android.app.StatusBarManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.omega.live.Graph
import com.omega.live.R
import com.omega.live.theme.ThemeConfig
import com.omega.live.wallpaper.DayCycle
import com.omega.live.wallpaper.NextWallpaperTile
import com.omega.live.widget.ArtData
import com.omega.live.widget.ArtDesign
import com.omega.live.widget.WidgetArt
import com.omega.live.widget.WidgetKind
import kotlinx.coroutines.delay
import java.time.LocalTime

private enum class Group(val title: Int, val kinds: Set<WidgetKind>) {
    ALL(R.string.kind_all, WidgetKind.entries.toSet()),
    LIVE(R.string.kind_live, setOf(WidgetKind.NEWS, WidgetKind.NEXT_MATCH, WidgetKind.MATCHES, WidgetKind.YOUTUBE, WidgetKind.SOCIAL)),
    HEALTH(R.string.kind_health, setOf(WidgetKind.WATER, WidgetKind.STEPS)),
    ISLAMIC(R.string.kind_islamic, setOf(WidgetKind.GREETING, WidgetKind.BEADS, WidgetKind.PRAYER, WidgetKind.PRAYER_BAR, WidgetKind.VERSE, WidgetKind.DATE_PAIR, WidgetKind.HIJRI)),
    CLOCK(R.string.kind_clock, setOf(WidgetKind.CLOCK_RETRO, WidgetKind.CLOCK_NEON, WidgetKind.CLOCK_TALL, WidgetKind.CLOCK_DECO, WidgetKind.CLOCK, WidgetKind.TODAY)),
    DATE(R.string.kind_date, setOf(WidgetKind.CALENDAR, WidgetKind.DAY, WidgetKind.DATE_PAIR, WidgetKind.DATE_WIDE, WidgetKind.DAY_WIDE, WidgetKind.MONTH, WidgetKind.HIJRI, WidgetKind.COUNTDOWN)),
    TOOLS(R.string.kind_tools, setOf(WidgetKind.APPS, WidgetKind.SEARCH, WidgetKind.SYSTEM, WidgetKind.BATTERY_BAR, WidgetKind.BATTERY, WidgetKind.PHOTO, WidgetKind.WORDS)),
}

/** Every widget as it will look, in the user's theme and colors. A tap puts it on the home screen. */
@Composable
fun WidgetsScreen(graph: Graph, jobs: Jobs, padding: PaddingValues) {
    val context = LocalContext.current
    val look by graph.look.state.collectAsStateWithLifecycle()
    var group by rememberSaveable { mutableStateOf(Group.ALL) }
    val theme = look.applyTo(LocalTheme.current)
    var data by remember { mutableStateOf(ArtData.read(context)) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(20_000)
            data = ArtData.read(context)
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(18.dp)) {
        item { Text(stringResource(R.string.section_widgets), style = textStyle(LocalTheme.current.typography.display)) }
        item { Choices(Group.entries.map { it to it.title }, group) { group = it } }
        items(WidgetKind.entries.filter { it in group.kinds }, key = { it.name }) { kind ->
            Column(
                Modifier.fillMaxWidth().clickable(role = Role.Button) {
                    if (!pin(context, kind)) jobs.say(context.getString(R.string.pin_not_supported))
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Showcase {
                    val art = kind.art
                    if (art != null) ArtPreview(art, theme, data)
                    else Image(painterResource(kind.picture), contentDescription = null, modifier = Modifier.height(150.dp))
                }
                Text(stringResource(kind.title), style = textStyle(LocalTheme.current.typography.body), modifier = Modifier.padding(top = 8.dp))
                Text(
                    stringResource(kind.description), style = textStyle(LocalTheme.current.typography.caption), textAlign = TextAlign.Center,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (Build.VERSION.SDK_INT >= 33) item {
            Section(stringResource(R.string.tile_next)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { Muted(stringResource(R.string.tile_description)) }
                    TextButton(onClick = { addTile(context) }) { Text(stringResource(R.string.add)) }
                }
            }
        }
        item { Section(stringResource(R.string.lock_screen_title)) { Muted(stringResource(R.string.lock_screen_steps)) } }
    }
}

/** A colorful background, so that glass looks like glass. It uses the sky of the active theme at this hour. */
@Composable
fun Showcase(content: @Composable () -> Unit) {
    val theme = LocalTheme.current
    val sky = remember(theme) { DayCycle.at(LocalTime.now().hour.toFloat(), theme.wallpaper.keyframes) }
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(theme.shape.large.dp))
            .background(Brush.linearGradient(listOf(Color(sky.skyTop), Color(sky.skyMid), Color(sky.skyBottom))))
            .padding(18.dp),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
fun ArtPreview(design: ArtDesign, theme: ThemeConfig, data: ArtData) {
    val context = LocalContext.current
    val art = remember { WidgetArt(context) }
    val dark = isSystemInDarkTheme()
    val shape = if (design.columns == 2) Modifier.width(170.dp).aspectRatio(1f) else Modifier.fillMaxWidth().aspectRatio(if (design.rows == 1) 4.3f else 2.1f)
    Canvas(shape) {
        drawIntoCanvas {
            val native = it.nativeCanvas
            native.save()
            native.scale(density, density)
            art.draw(native, design, size.width / density, size.height / density, theme, dark, data)
            native.restore()
        }
    }
}

private fun pin(context: Context, kind: WidgetKind): Boolean {
    val manager = AppWidgetManager.getInstance(context) ?: return false
    return manager.isRequestPinAppWidgetSupported && manager.requestPinAppWidget(ComponentName(context, kind.receiver), null, null)
}

@RequiresApi(33)
private fun addTile(context: Context) {
    context.getSystemService(StatusBarManager::class.java)?.requestAddTileService(
        ComponentName(context, NextWallpaperTile::class.java), context.getString(R.string.tile_next),
        Icon.createWithResource(context, R.drawable.ic_omega), context.mainExecutor,
    ) { }
}
