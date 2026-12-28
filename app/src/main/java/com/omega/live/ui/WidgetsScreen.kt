package com.omega.live.ui

import android.app.StatusBarManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.omega.live.widget.WidgetLook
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
import com.omega.live.wallpaper.NextWallpaperTile
import com.omega.live.widget.ArtData
import com.omega.live.widget.ArtDesign
import com.omega.live.widget.Backdrop
import com.omega.live.widget.BlurTestReceiver
import com.omega.live.widget.WidgetStyle
import com.omega.live.widget.WidgetArt
import com.omega.live.widget.WidgetKind
import kotlinx.coroutines.delay

private enum class Group(val title: Int, val kinds: Set<WidgetKind>) {
    ALL(R.string.kind_all, WidgetKind.entries.toSet()),
    LIVE(R.string.kind_live, setOf(WidgetKind.NEWS, WidgetKind.NEXT_MATCH, WidgetKind.MATCHES, WidgetKind.YOUTUBE, WidgetKind.SOCIAL)),
    HEALTH(R.string.kind_health, setOf(WidgetKind.WATER, WidgetKind.STEPS)),
    ISLAMIC(R.string.kind_islamic, setOf(WidgetKind.GREETING, WidgetKind.BEADS, WidgetKind.PRAYER_RING, WidgetKind.PRAYER, WidgetKind.PRAYER_BAR, WidgetKind.VERSE, WidgetKind.DATE_PAIR, WidgetKind.HIJRI)),
    CLOCK(R.string.kind_clock, setOf(WidgetKind.CLOCK_RETRO, WidgetKind.CLOCK_NEON, WidgetKind.CLOCK_TALL, WidgetKind.CLOCK_DECO, WidgetKind.CLOCK, WidgetKind.TODAY)),
    DATE(R.string.kind_date, setOf(WidgetKind.MONTH_ART, WidgetKind.DATE_SQUARE, WidgetKind.DATE_BANNER, WidgetKind.YEAR, WidgetKind.CALENDAR, WidgetKind.DAY, WidgetKind.DATE_PAIR, WidgetKind.DATE_WIDE, WidgetKind.DAY_WIDE, WidgetKind.MONTH, WidgetKind.HIJRI, WidgetKind.COUNTDOWN)),
    TOOLS(R.string.kind_tools, setOf(WidgetKind.APPS, WidgetKind.SEARCH, WidgetKind.SYSTEM, WidgetKind.BATTERY_BAR, WidgetKind.BATTERY, WidgetKind.PHOTO, WidgetKind.WORDS)),
}

/** Every widget as it will look, in the user's theme and colors. A tap opens the editor. */
@Composable
fun WidgetsScreen(graph: Graph, padding: PaddingValues, onEdit: (WidgetKind) -> Unit) {
    val context = LocalContext.current
    val look by graph.look.state.collectAsStateWithLifecycle()
    val styles by graph.styles.state.collectAsStateWithLifecycle()
    val wallpaper by graph.wallpaper.state.collectAsStateWithLifecycle()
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
        item {
            Section(stringResource(R.string.widget_blur_test_name)) {
                Muted(stringResource(R.string.widget_blur_test_description))
                TextButton(onClick = { pin(context, BlurTestReceiver::class.java) }) { Text(stringResource(R.string.add_to_home)) }
            }
        }
        item { Choices(Group.entries.map { it to it.title }, group) { group = it } }
        items(WidgetKind.entries.filter { it in group.kinds }, key = { it.name }) { kind ->
            Column(
                Modifier.fillMaxWidth().clickable(role = Role.Button) {
                    onEdit(kind)
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                WallpaperBox {
                    val art = kind.art
                    if (art != null) {
                        val style = styles[kind] ?: WidgetStyle()
                        ArtPreview(art, style.applyTo(theme), data, style, remember(style, look, wallpaper) { Backdrop.of(context, style, look) })
                    } else PicturePreview(kind, styles[kind] ?: WidgetStyle(), theme, look)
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

@Composable
fun ArtPreview(design: ArtDesign, theme: ThemeConfig, data: ArtData, style: WidgetStyle = WidgetStyle(), backdrop: Bitmap? = null) {
    val context = LocalContext.current
    val art = remember { WidgetArt(context) }
    val dark = isSystemInDarkTheme()
    val shape = if (design.columns == 2) Modifier.width(170.dp).aspectRatio(1f) else Modifier.fillMaxWidth().aspectRatio(if (design.rows == 1) 4.3f else 2.1f)
    Canvas(shape) {
        drawIntoCanvas {
            val native = it.nativeCanvas
            native.save()
            native.scale(density, density)
            art.draw(native, design, size.width / density, size.height / density, theme, dark, data, style, backdrop, still = true)
            native.restore()
        }
    }
}

/** The other widgets are drawn by the launcher, so the app shows a picture of them on their real card. */
@Composable
fun PicturePreview(kind: WidgetKind, style: WidgetStyle, theme: ThemeConfig, look: WidgetLook) {
    val context = LocalContext.current
    val own = style.applyTo(theme)
    val palette = own.palette(isSystemInDarkTheme())
    val backdrop = remember(style, look) { Backdrop.of(context, style, look)?.asImageBitmap() }
    val picture = painterResource(kind.picture)
    val rim = Brush.linearGradient(listOf(Color.White.copy(alpha = 0.5f), Color.White.copy(alpha = 0.05f), Color.White.copy(alpha = 0.25f)))
    val shape = RoundedCornerShape(own.shape.widget.dp)
    Box(Modifier.height(150.dp).aspectRatio(picture.intrinsicSize.width / picture.intrinsicSize.height).clip(shape).then(if (style.background) Modifier.border(1.dp, rim, shape) else Modifier)) {
        if (backdrop != null) Image(backdrop, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
        else Box(Modifier.matchParentSize().background(Color(palette.surface).copy(alpha = own.widget.backgroundAlpha)))
        Image(picture, contentDescription = null, modifier = Modifier.matchParentSize())
    }
}

fun pin(context: Context, kind: WidgetKind) = pin(context, kind.receiver)

private fun pin(context: Context, receiver: Class<out AppWidgetProvider>): Boolean {
    val manager = AppWidgetManager.getInstance(context) ?: return false
    return manager.isRequestPinAppWidgetSupported && manager.requestPinAppWidget(ComponentName(context, receiver), null, null)
}

@RequiresApi(33)
private fun addTile(context: Context) {
    context.getSystemService(StatusBarManager::class.java)?.requestAddTileService(
        ComponentName(context, NextWallpaperTile::class.java), context.getString(R.string.tile_next),
        Icon.createWithResource(context, R.drawable.ic_omega), context.mainExecutor,
    ) { }
}
