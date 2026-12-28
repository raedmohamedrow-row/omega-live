package com.omega.live.ui

import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.omega.live.Graph
import com.omega.live.R
import com.omega.live.feed.FeedRepository
import com.omega.live.feed.WallpaperItem
import com.omega.live.graph
import com.omega.live.theme.ThemeConfig
import com.omega.live.wallpaper.ALL
import com.omega.live.wallpaper.ClockLayer
import com.omega.live.wallpaper.ClockWallpaperService
import com.omega.live.wallpaper.DayCycle
import com.omega.live.wallpaper.Frame
import com.omega.live.wallpaper.PhotoLoader
import com.omega.live.wallpaper.PhotoScene
import com.omega.live.wallpaper.Scene
import com.omega.live.wallpaper.WallpaperSettings
import com.omega.live.wallpaper.drawnScene
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalTime
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val theme by graph.themes.active.collectAsStateWithLifecycle()
            OmegaTheme(theme) { HomeScreen(graph) }
        }
    }
}

@Composable
private fun HomeScreen(graph: Graph) {
    val context = LocalContext.current
    val theme = LocalTheme.current
    val themes by graph.themes.themes.collectAsStateWithLifecycle()
    val settings by graph.wallpaper.state.collectAsStateWithLifecycle()
    val photos by graph.feed.items.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var category by rememberSaveable { mutableStateOf(CATEGORIES.first().first) }
    val rows = remember(photos, category) { photos.filter { category == ALL || it.category == category }.chunked(2) }
    var status by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    /** Runs one job at a time and always ends with a message, whether it worked or not. */
    fun run(done: () -> String, job: suspend () -> Unit) {
        if (busy) return
        busy = true
        status = context.getString(R.string.working)
        scope.launch {
            status = try {
                job()
                done()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                context.getString(R.string.error_with_reason, e.message ?: e.javaClass.simpleName)
            } finally {
                busy = false
            }
        }
    }

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) run({ context.getString(R.string.theme_imported) }) {
            val added = withContext(Dispatchers.IO) { graph.themes.add(readText(context, uri)) }
            select(graph, added)
        }
    }

    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val side = theme.spacing.md.dp
    LazyColumn(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(side, insets.calculateTopPadding() + side, side, insets.calculateBottomPadding() + side),
        verticalArrangement = Arrangement.spacedBy(theme.spacing.lg.dp),
    ) {
        item {
            Text(
                stringResource(R.string.app_name),
                style = textStyle(theme.typography.display), color = MaterialTheme.colorScheme.onBackground,
            )
        }
        item { Preview(theme, settings) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(theme.spacing.sm.dp)) {
                Button(
                    onClick = { if (!openWallpaperPicker(context)) status = context.getString(R.string.no_live_wallpaper) },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(theme.shape.medium.dp),
                ) { Text(stringResource(R.string.set_wallpaper)) }
                if (status.isNotEmpty()) Muted(status)
            }
        }
        item { WallpaperSection(graph, settings) }
        item {
            Section(stringResource(R.string.section_themes)) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(theme.spacing.sm.dp),
                ) { for (item in themes) ThemeTile(item, item.id == theme.id) { select(graph, item) } }
                TextButton(onClick = { importer.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }) {
                    Text(stringResource(R.string.import_theme))
                }
            }
        }
        item { RotationSection(graph, settings, busy, ::run) }
        item { AlbumSection(graph, settings, busy, ::run) }
        item { WidgetSection { status = it } }
        item { CountdownSection(graph) }
        item { NoteSection(graph) }
        item {
            Section(stringResource(R.string.section_photos)) {
                Choices(listOf(ALL to R.string.category_all) + CATEGORIES, category) { category = it }
                TextButton(
                    enabled = !busy,
                    onClick = {
                        if (!graph.feed.isConfigured) status = context.getString(R.string.feed_not_configured)
                        else run({ context.getString(R.string.feed_updated, graph.feed.items.value.size) }) { graph.feed.sync() }
                    },
                ) { Text(stringResource(R.string.refresh)) }
                if (status.isNotEmpty()) Muted(status)
                if (photos.isEmpty()) Muted(stringResource(R.string.photos_empty))
            }
        }
        items(rows, key = { it.first().id }) { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(side)) {
                for (item in pair) {
                    PhotoTile(item, item.id == settings.photoId && settings.usePhoto, Modifier.weight(1f)) {
                        run({ context.getString(R.string.photo_applied) }) { graph.feed.apply(item) }
                    }
                }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

/** A theme brings its own depth and clock choice. The user can change both afterwards. */
private fun select(graph: Graph, theme: ThemeConfig) {
    graph.themes.select(theme.id)
    graph.wallpaper.update { it.copy(strength = theme.wallpaper.parallaxStrength, showClock = theme.wallpaper.showClock, clockStyle = theme.wallpaper.clockStyle) }
}

@Composable
fun Muted(text: String) {
    Text(text, style = textStyle(LocalTheme.current.typography.caption), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** The real wallpaper scene at small size, with a slider to try any hour of the day. */
@Composable
private fun Preview(theme: ThemeConfig, settings: WallpaperSettings) {
    var hour by rememberSaveable { mutableFloatStateOf(LocalTime.now().let { it.hour + it.minute / 60f }) }
    val file = settings.photo.takeIf { settings.usePhoto }
    val scene by produceState<Scene?>(null, theme, file, settings.clockStyle) {
        val clock = ClockLayer(android.graphics.Typeface.DEFAULT_BOLD, settings.clockStyle)
        val photo = file?.let { withContext(Dispatchers.IO) { PhotoLoader.decode(it, 540, 960) } }
        value = if (photo == null) drawnScene(theme, clock) else PhotoScene(photo, null, clock)
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        val shape = RoundedCornerShape(theme.shape.large.dp)
        Canvas(Modifier.height(320.dp).aspectRatio(9f / 18f).clip(shape).border(1.dp, MaterialTheme.colorScheme.outline, shape)) {
            val current = scene ?: return@Canvas
            val minute = (hour * 60).toInt()
            val text = String.format(Locale.ENGLISH, "%d:%02d", minute / 60 % 24, minute % 60)
            current.resize(size.width.toInt(), size.height.toInt())
            drawIntoCanvas {
                current.draw(
                    it.nativeCanvas,
                    Frame(DayCycle.at(hour, theme.wallpaper.keyframes), 0f, 0f, 0f, text.takeIf { settings.showClock }),
                )
            }
        }
        Slider(value = hour, onValueChange = { hour = it }, valueRange = 0f..23.98f, modifier = Modifier.width(260.dp))
    }
}

@Composable
private fun WallpaperSection(graph: Graph, settings: WallpaperSettings) {
    Section(stringResource(R.string.section_scene)) {
        Row(horizontalArrangement = Arrangement.spacedBy(LocalTheme.current.spacing.sm.dp)) {
            FilterChip(
                selected = !settings.usePhoto,
                onClick = { graph.wallpaper.update { it.copy(usePhoto = false) } },
                label = { Text(stringResource(R.string.scene_horizon)) },
            )
            FilterChip(
                selected = settings.usePhoto, enabled = settings.photo != null,
                onClick = { graph.wallpaper.update { it.copy(usePhoto = true) } },
                label = { Text(stringResource(R.string.scene_photo)) },
            )
        }
        Toggle(stringResource(R.string.show_clock), stringResource(R.string.show_clock_hint), settings.showClock) { on ->
            graph.wallpaper.update { it.copy(showClock = on) }
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(LocalTheme.current.spacing.sm.dp),
        ) {
            for (style in ThemeConfig.ClockStyle.entries) FilterChip(
                selected = settings.clockStyle == style, enabled = settings.showClock,
                onClick = { graph.wallpaper.update { it.copy(clockStyle = style) } },
                label = { Text(stringResource(style.label())) },
            )
        }
        Column {
            Text(stringResource(R.string.depth), style = textStyle(LocalTheme.current.typography.body))
            var strength by remember(settings.strength) { mutableFloatStateOf(settings.strength) }
            Slider(
                value = strength, onValueChange = { strength = it },
                onValueChangeFinished = { graph.wallpaper.update { it.copy(strength = strength) } },
            )
        }
    }
}

private fun ThemeConfig.ClockStyle.label() = when (this) {
    ThemeConfig.ClockStyle.BIG -> R.string.clock_big
    ThemeConfig.ClockStyle.STACKED -> R.string.clock_stacked
    ThemeConfig.ClockStyle.OUTLINE -> R.string.clock_outline
    ThemeConfig.ClockStyle.ANALOG -> R.string.clock_analog
}

@Composable
fun Toggle(title: String, hint: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = textStyle(LocalTheme.current.typography.body))
            if (hint != null) Muted(hint)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** Shows the theme with its own colors, corners and icon shape. */
@Composable
private fun ThemeTile(item: ThemeConfig, selected: Boolean, onClick: () -> Unit) {
    val current = LocalTheme.current
    val sky = remember(item) { DayCycle.at(18f, item.wallpaper.keyframes) }
    val shape = RoundedCornerShape(item.shape.medium.dp)
    Column(Modifier.width(112.dp).clickable(role = Role.Button, onClick = onClick)) {
        val scene = remember(item) { drawnScene(item, ClockLayer(android.graphics.Typeface.DEFAULT_BOLD, item.wallpaper.clockStyle)) }
        Box(
            Modifier.fillMaxWidth().aspectRatio(9f / 16f).clip(shape)
                .drawBehind {
                    scene.resize(size.width.toInt(), size.height.toInt())
                    drawIntoCanvas { scene.draw(it.nativeCanvas, Frame(sky, 0f, 0f, 0f, null)) }
                }
                .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, shape)
                .padding(10.dp),
            contentAlignment = Alignment.BottomStart,
        ) {
            val tint = when (item.icon.tint) {
                ThemeConfig.IconTint.PRIMARY -> item.dark.primary
                ThemeConfig.IconTint.ACCENT -> item.dark.accent
                ThemeConfig.IconTint.MUTED -> item.dark.onSurfaceMuted
            }
            val container = when (item.icon.container) {
                ThemeConfig.IconContainer.CIRCLE -> Modifier.clip(CircleShape).background(Color(item.dark.surface))
                ThemeConfig.IconContainer.ROUNDED -> Modifier.clip(RoundedCornerShape(item.shape.small.dp)).background(Color(item.dark.surface))
                ThemeConfig.IconContainer.NONE -> Modifier
            }
            Box(Modifier.size(item.icon.size.coerceIn(20f, 44f).dp).then(container), contentAlignment = Alignment.Center) {
                Text("Ω", color = Color(tint), style = textStyle(item.typography.body))
            }
        }
        Text(
            item.name, style = textStyle(current.typography.caption), maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = current.spacing.xs.dp),
        )
    }
}

@Composable
private fun NoteSection(graph: Graph) {
    val saved by graph.note.text.collectAsStateWithLifecycle()
    var text by rememberSaveable(saved) { mutableStateOf(saved) }
    Section(stringResource(R.string.section_note)) {
        OutlinedTextField(
            value = text, onValueChange = { text = it.take(200) }, modifier = Modifier.fillMaxWidth(), maxLines = 3,
            placeholder = { Text(stringResource(R.string.note_hint)) },
        )
        TextButton(onClick = { graph.note.save(text) }, enabled = text.trim() != saved) { Text(stringResource(R.string.save)) }
    }
}

/** The credit line stays visible, because most of these licenses require it. A tap on it opens the source page. */
@Composable
private fun PhotoTile(item: WallpaperItem, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val context = LocalContext.current
    val theme = LocalTheme.current
    val shape = RoundedCornerShape(theme.shape.medium.dp)
    val colors = MaterialTheme.colorScheme
    Column(modifier) {
        AsyncImage(
            model = ImageRequest.Builder(context).data(item.thumbUrl)
                .addHeader("User-Agent", FeedRepository.USER_AGENT).crossfade(true).build(),
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().aspectRatio(9f / 14f).clip(shape).background(colors.surface)
                .border(if (selected) 3.dp else 0.dp, if (selected) colors.primary else Color.Transparent, shape)
                .clickable(role = Role.Button, onClick = onClick),
        )
        Text(
            stringResource(R.string.photo_credit, item.author, item.licenseName),
            style = textStyle(theme.typography.caption), color = colors.onSurfaceVariant,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clickable { openPage(context, item.sourcePage) }.padding(vertical = theme.spacing.sm.dp),
        )
    }
}

private fun openWallpaperPicker(context: Context): Boolean {
    val direct = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(
        WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(context, ClockWallpaperService::class.java),
    )
    // Some phones have only the list of all live wallpapers.
    return listOf(direct, Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)).any { intent ->
        try {
            context.startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            false
        }
    }
}

private fun openPage(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: ActivityNotFoundException) {
        // No browser on this phone. The credit itself is already on the screen.
    }
}

/** Theme files are a few kilobytes, so anything large is the wrong file. */
private fun readText(context: Context, uri: Uri): String {
    val limit = 200_000
    val stream = context.contentResolver.openInputStream(uri) ?: throw IOException("cannot open the file")
    val buffer = CharArray(limit + 1)
    var length = 0
    stream.bufferedReader().use { reader ->
        while (length < buffer.size) {
            val count = reader.read(buffer, length, buffer.size - length)
            if (count < 0) break
            length += count
        }
    }
    if (length > limit) throw IOException("the file is too large for a theme")
    return String(buffer, 0, length)
}
