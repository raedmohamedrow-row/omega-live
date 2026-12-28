package com.omega.live.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.omega.live.Graph
import com.omega.live.R
import com.omega.live.theme.ThemeConfig
import com.omega.live.wallpaper.ClockLayer
import com.omega.live.wallpaper.DayCycle
import com.omega.live.wallpaper.Frame
import com.omega.live.wallpaper.drawnScene
import com.omega.live.widget.ArtData
import com.omega.live.widget.ArtDesign
import com.omega.live.widget.Backdrop
import com.omega.live.widget.WidgetStyle
import com.omega.live.widget.Glass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

val SWATCHES = listOf(
    0xFFFFFFFF, 0xFFDADADA, 0xFFF3DDA8, 0xFFE0CFA9, 0xFFD2AEA2, 0xFFE3A567, 0xFFD2AE35, 0xFFF5B800,
    0xFFFF6E5A, 0xFFFF9A42, 0xFFFAD013, 0xFFB9DC30, 0xFF4EDF57, 0xFF1FDBA3, 0xFF26E0E0, 0xFF66DDFF,
    0xFF5FA6FF, 0xFFA6AEFF, 0xFF9678FF, 0xFFD095FF, 0xFFEE88F5, 0xFFFF7CBF, 0xFFFF8BA3,
).map { it.toInt() }

/** Themes for the whole app and wallpaper, then the color and glass of the widgets. */
@Composable
fun ThemesScreen(graph: Graph, jobs: Jobs, padding: PaddingValues) {
    val context = LocalContext.current
    val theme = LocalTheme.current
    val themes by graph.themes.themes.collectAsStateWithLifecycle()
    val look by graph.look.state.collectAsStateWithLifecycle()
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) jobs.run({ context.getString(R.string.theme_imported) }) {
            val added = withContext(Dispatchers.IO) { graph.themes.add(readText(context, uri)) }
            select(graph, added)
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(18.dp)) {
        item { Text(stringResource(R.string.section_themes), style = textStyle(theme.typography.display)) }
        item {
            val data = remember { ArtData.read(context) }
            WallpaperBox { ArtPreview(ArtDesign.PRAYER, look.applyTo(theme), data, WidgetStyle(), remember(look, theme) { Backdrop.of(context, WidgetStyle(), look) }) }
        }
        item {
            Section(stringResource(R.string.widget_glass)) {
                Choices(
                    listOf(Glass.BLUR to R.string.glass_blur, Glass.THEME to R.string.glass_theme, Glass.FROST to R.string.glass_frost, Glass.SMOKE to R.string.glass_smoke, Glass.CLEAR to R.string.glass_clear),
                    look.glass,
                ) { graph.look.save(look.copy(glass = it)) }
                Text(stringResource(R.string.widget_color), style = textStyle(theme.typography.body))
                // The first circle gives the color back to the theme.
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (row in (listOf<Int?>(null) + SWATCHES).chunked(8)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        for (color in row) Swatch(color, look.color == color) { graph.look.save(look.copy(color = color)) }
                    }
                }
            }
        }
        items(themes.chunked(3), key = { it.first().id }) { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (item in row) ThemeTile(item, item.id == theme.id, Modifier.weight(1f)) { select(graph, item) }
                repeat(3 - row.size) { Box(Modifier.weight(1f)) }
            }
        }
        item {
            TextButton(onClick = { importer.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }) {
                Text(stringResource(R.string.import_theme))
            }
        }
    }
}

/** A theme brings its own depth and clock. The user can change both afterwards. */
private fun select(graph: Graph, theme: ThemeConfig) {
    graph.themes.select(theme.id)
    graph.wallpaper.update {
        it.copy(strength = theme.wallpaper.parallaxStrength, showClock = theme.wallpaper.showClock, clockStyle = theme.wallpaper.clockStyle)
    }
}

@Composable
fun Swatch(color: Int?, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val fill = if (color == null) Brush.sweepGradient(listOf(Color(0xFFFF5F5F), Color(0xFFFFD84A), Color(0xFF4EDF57), Color(0xFF4AA8FF), Color(0xFFC46BFF), Color(0xFFFF5F5F)))
    else Brush.linearGradient(listOf(Color(color), Color(color)))
    Box(
        Modifier.size(36.dp).border(2.dp, if (selected) colors.onSurface else Color.Transparent, CircleShape).padding(4.dp)
            .clip(CircleShape).background(fill).clickable(role = Role.RadioButton, onClick = onClick),
    )
}

@Composable
private fun ThemeTile(item: ThemeConfig, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val sky = remember(item) { DayCycle.at(18f, item.wallpaper.keyframes) }
    val scene = remember(item) { drawnScene(item, ClockLayer(android.graphics.Typeface.DEFAULT_BOLD, item.wallpaper.clockStyle)) }
    val shape = RoundedCornerShape(LocalTheme.current.shape.medium.dp)
    val colors = MaterialTheme.colorScheme
    Column(modifier.clickable(role = Role.Button, onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(
            Modifier.fillMaxWidth().aspectRatio(0.55f).clip(shape)
                .border(if (selected) 3.dp else 1.dp, if (selected) colors.primary else colors.outline, shape),
        ) {
            scene.resize(size.width.toInt(), size.height.toInt())
            drawIntoCanvas { scene.draw(it.nativeCanvas, Frame(sky, 0f, 0f, 0f, "18:00")) }
        }
        Text(
            item.name, style = textStyle(LocalTheme.current.typography.caption), maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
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
