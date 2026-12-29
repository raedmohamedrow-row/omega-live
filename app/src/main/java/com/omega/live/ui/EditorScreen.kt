package com.omega.live.ui

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.omega.live.Graph
import com.omega.live.R
import com.omega.live.graph
import com.omega.live.wallpaper.PhotoLoader
import com.omega.live.widget.ArtData
import com.omega.live.widget.ArtFont
import com.omega.live.widget.Backdrop
import com.omega.live.widget.City
import com.omega.live.widget.Extra
import com.omega.live.widget.Fill
import com.omega.live.widget.Ink
import com.omega.live.widget.VerseEvery
import com.omega.live.widget.WidgetKind
import com.omega.live.widget.WidgetStyle
import com.omega.live.widget.bannerTexts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.math.roundToInt

/** Opens the editor for a widget that is already on the home screen, from the launcher's long-press menu. */
class EditorActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val answer = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        // Launchers before Android 12 ask at once. Going back must still place the widget.
        setResult(RESULT_OK, answer)
        val kind = WidgetKind.of(this, id)
        if (kind == null) {
            finish()
            return
        }
        setContent {
            val theme by graph.themes.active.collectAsStateWithLifecycle()
            OmegaTheme(theme) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { EditorScreen(graph, kind, onClose = ::finish, onSave = ::finish) }
            }
        }
    }
}

/** Everything about the look of one kind of widget, with a preview that changes at once. */
@Composable
fun EditorScreen(graph: Graph, kind: WidgetKind, onClose: () -> Unit, onSave: () -> Unit, onAdd: (() -> Unit)? = null) {
    val theme = LocalTheme.current
    val colors = MaterialTheme.colorScheme
    val saved by graph.styles.state.collectAsStateWithLifecycle()
    var style by remember(kind) { mutableStateOf(saved[kind] ?: WidgetStyle()) }
    val extras = kind.art?.extras.orEmpty()
    BackHandler(onBack = onClose)
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "‹", style = TextStyle(fontSize = 34.sp, color = colors.onBackground),
                modifier = Modifier.clip(CircleShape).clickable(onClickLabel = stringResource(R.string.close), role = Role.Button, onClick = onClose).padding(horizontal = 14.dp),
            )
            Text(stringResource(kind.title), style = textStyle(theme.typography.title), maxLines = 1, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
            TextButton(onClick = { style = WidgetStyle() }) { Text(stringResource(R.string.reset)) }
            Text(
                stringResource(R.string.save), color = colors.onPrimary, style = textStyle(theme.typography.body),
                modifier = Modifier.clip(CircleShape).background(colors.primary).clickable(role = Role.Button) {
                    graph.styles.save(kind, style)
                    onSave()
                }.padding(horizontal = 22.dp, vertical = 12.dp),
            )
        }
        WallpaperBox { Preview(graph, kind, style) }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 18.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BackgroundGroup(style) { style = it }
            if (extras.isNotEmpty()) ContentGroup(graph, extras, style) { style = it }
            if (kind == WidgetKind.APPS) {
                Group(R.string.edit_apps) {
                    OutlinedTextField(
                        value = style.title, onValueChange = { style = style.copy(title = it.take(24)) }, singleLine = true,
                        placeholder = { Text(stringResource(R.string.folder_name)) }, modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    )
                }
                AppsSection(graph)
            }
            if (onAdd != null) TextButton(
                onClick = {
                    graph.styles.save(kind, style)
                    onAdd()
                },
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) { Text(stringResource(R.string.add_to_home)) }
        }
    }
}

@Composable
private fun Preview(graph: Graph, kind: WidgetKind, style: WidgetStyle) {
    val context = LocalContext.current
    val look by graph.look.state.collectAsStateWithLifecycle()
    val city by graph.city.state.collectAsStateWithLifecycle()
    val art = kind.art
    if (art != null) {
        val data = remember(city) { ArtData.read(context) }
        ArtPreview(art, style.applyTo(look.applyTo(LocalTheme.current)), data, style, remember(style, look) { Backdrop.of(context, style, look) })
    } else {
        PicturePreview(kind, style, look.applyTo(LocalTheme.current), look)
    }
}

/** The user's own wallpaper behind the preview, so that the glass looks as it will at home. */
@Composable
fun WallpaperBox(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val settings by context.graph.wallpaper.state.collectAsStateWithLifecycle()
    val photo = settings.photo?.takeIf { settings.usePhoto }
    val picture by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, photo) {
        value = withContext(Dispatchers.IO) { (photo?.let { PhotoLoader.decode(it, 900, 620, software = true) } ?: Backdrop.wallpaper(context)).asImageBitmap() }
    }
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(LocalTheme.current.shape.large.dp)), contentAlignment = Alignment.Center) {
        picture?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize()) }
        Box(Modifier.padding(horizontal = 14.dp, vertical = 20.dp)) { content() }
    }
}

@Composable
private fun BackgroundGroup(style: WidgetStyle, change: (WidgetStyle) -> Unit) {
    var more by remember { mutableStateOf(false) }
    Group(R.string.edit_background) {
        Line { Toggle(stringResource(R.string.edit_enable), null, style.background) { change(style.copy(background = it)) } }
        if (!style.background) return@Group
        Divider()
        Pick(
            R.string.edit_fill, style.fill,
            listOf(
                Fill.THEME to stringResource(R.string.fill_theme), Fill.BLUR to stringResource(R.string.fill_blur),
                Fill.COLOR to stringResource(R.string.fill_color), Fill.GRADIENT to stringResource(R.string.fill_gradient),
            ),
        ) { change(style.copy(fill = it)) }
        if (style.fill == Fill.COLOR || style.fill == Fill.GRADIENT) Swatches(CARD_COLORS, style.fillColor) { color -> if (color != null) change(style.copy(fillColor = color)) }
        Divider()
        More(more) { more = !more }
        if (more) {
            Measure(R.string.edit_opacity, style.opacity ?: 1f, 0f..1f, { "${(it * 100).roundToInt()}%" }) { change(style.copy(opacity = it)) }
            Measure(R.string.edit_corners, style.corners ?: LocalTheme.current.shape.widget, 0f..60f, { "${it.roundToInt()}" }) { change(style.copy(corners = it)) }
        }
    }
}

@Composable
private fun ContentGroup(graph: Graph, extras: Set<Extra>, style: WidgetStyle, change: (WidgetStyle) -> Unit) {
    var more by remember { mutableStateOf(false) }
    Group(R.string.edit_content) {
        if (Extra.CITY in extras) {
            val city by graph.city.state.collectAsStateWithLifecycle()
            val arabic = LocalContext.current.resources.configuration.locales[0].language == "ar"
            Pick(R.string.city, city, City.entries.map { it to if (arabic) it.arabic else it.english }) { graph.city.save(it) }
            Divider()
        }
        if (Extra.CALENDAR in extras) {
            Pick(R.string.edit_calendar, style.hijri, listOf(false to stringResource(R.string.gregorian), true to stringResource(R.string.hijri))) { change(style.copy(hijri = it, format = 0)) }
            Divider()
        }
        if (Extra.FORMAT in extras) {
            val texts = bannerTexts(LocalDate.now(), style.hijri)
            Pick(R.string.edit_format, style.format.mod(texts.size), texts.mapIndexed { index, text -> index to text }) { change(style.copy(format = it)) }
            Divider()
        }
        if (Extra.RHYTHM in extras) {
            Pick(
                R.string.verse_every, style.every,
                listOf(
                    VerseEvery.PRAYER to stringResource(R.string.every_prayer), VerseEvery.HOUR to stringResource(R.string.every_hour),
                    VerseEvery.DAY to stringResource(R.string.every_day), VerseEvery.TAP to stringResource(R.string.every_tap),
                ),
            ) { change(style.copy(every = it)) }
            Muted(stringResource(R.string.verse_every_hint))
            Divider()
        }
        if (Extra.SOURCE in extras) {
            Line { Toggle(stringResource(R.string.edit_source), null, style.source) { change(style.copy(source = it)) } }
            Divider()
        }
        if (Extra.DATE in extras) {
            Line { Toggle(stringResource(R.string.edit_date), null, style.date) { change(style.copy(date = it)) } }
            Divider()
        }
        val arabic = Extra.ARABIC in extras || Extra.LATIN in extras && Extra.CALENDAR in extras && style.hijri
        if (arabic || Extra.LATIN in extras) {
            FontPick(ArtFont.entries.filter { it.arabic == arabic }, style.font) { change(style.copy(font = it)) }
            Divider()
        }
        if (Extra.INK in extras) {
            Pick(
                R.string.edit_style, style.ink,
                listOf(
                    null to stringResource(R.string.ink_auto), Ink.SOLID to stringResource(R.string.ink_solid),
                    Ink.GRADIENT to stringResource(R.string.ink_gradient), Ink.OUTLINE to stringResource(R.string.ink_outline),
                ),
            ) { change(style.copy(ink = it)) }
            Divider()
        }
        More(more) { more = !more }
        if (more) {
            Swatches(listOf<Int?>(null) + SWATCHES, style.color) { change(style.copy(color = it)) }
            Measure(R.string.edit_size, style.scale, 0.5f..1.3f, { "${(it * 100).roundToInt()}%" }) { change(style.copy(scale = it)) }
            if (arabic) {
                Line { Toggle(stringResource(R.string.edit_swash), null, style.swash) { change(style.copy(swash = it)) } }
                Line { Toggle(stringResource(R.string.edit_marks), null, style.marks) { change(style.copy(marks = it)) } }
            }
        }
    }
}

@Composable
private fun Group(title: Int, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Text(stringResource(title), style = textStyle(LocalTheme.current.typography.caption), color = colors.onSurfaceVariant, modifier = Modifier.padding(start = 20.dp, top = 8.dp))
    val shape = RoundedCornerShape(28.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(colors.onSurface.copy(alpha = 0.07f))
            .border(1.dp, Brush.verticalGradient(listOf(colors.onSurface.copy(alpha = 0.16f), Color.Transparent)), shape).padding(horizontal = 20.dp, vertical = 4.dp),
        content = content,
    )
}

@Composable
private fun Line(content: @Composable () -> Unit) = Box(Modifier.fillMaxWidth().padding(vertical = 12.dp)) { content() }

@Composable
private fun Divider() = HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))

@Composable
private fun More(open: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 16.dp)) {
        Text(stringResource(R.string.edit_customize), modifier = Modifier.weight(1f))
        Text(if (open) "−" else "+", color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun <T> Pick(title: Int, selected: T, options: List<Pair<T, String>>, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable(role = Role.DropdownList) { open = true }.padding(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(title))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            Text(options.firstOrNull { it.first == selected }?.second.orEmpty() + "  ▾", color = MaterialTheme.colorScheme.primary, maxLines = 1, textAlign = TextAlign.End)
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                for ((value, label) in options) DropdownMenuItem(text = { Text(label) }, onClick = {
                    open = false
                    onSelect(value)
                })
            }
        }
    }
}

/** Fonts are chosen by their look, each one writing the same word. */
@Composable
private fun FontPick(fonts: List<ArtFont>, selected: ArtFont?, onSelect: (ArtFont?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    @Composable
    fun Sample(font: ArtFont?) {
        if (font == null) Text(stringResource(R.string.ink_auto), color = MaterialTheme.colorScheme.primary)
        else Text(if (font.arabic) "مرحبا" else "HELLO", style = TextStyle(fontFamily = remember(font) { FontFamily(Font(font.id)) }, fontSize = 22.sp, color = MaterialTheme.colorScheme.primary))
    }
    Row(Modifier.fillMaxWidth().clickable(role = Role.DropdownList) { open = true }.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.edit_font), modifier = Modifier.weight(1f))
        Box {
            Sample(selected?.takeIf { it in fonts })
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                for (font in listOf<ArtFont?>(null) + fonts) DropdownMenuItem(text = { Sample(font) }, onClick = {
                    open = false
                    onSelect(font)
                })
            }
        }
    }
}

@Composable
private fun Measure(title: Int, value: Float, range: ClosedFloatingPointRange<Float>, label: (Float) -> String, onChange: (Float) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text(stringResource(title), modifier = Modifier.weight(1f))
        Text(label(value), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Slider(value = value, onValueChange = onChange, valueRange = range)
}

@Composable
private fun Swatches(options: List<Int?>, selected: Int?, onSelect: (Int?) -> Unit) {
    Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for (row in options.chunked(8)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            for (color in row) Swatch(color, color == selected) { onSelect(color) }
            repeat(8 - row.size) { Box(Modifier.size(36.dp)) }
        }
    }
}

private val CARD_COLORS = listOf(
    0xFF0B0B0F, 0xFF1B2A6B, 0xFF3A2BC4, 0xFF6C3BD9, 0xFF0F6E8C, 0xFF0E7A5F, 0xFF8C1F3F, 0xFFF5B800,
    0xFFFFFFFF, 0xFFE8DCC8, 0xFFFFB3A0, 0xFFFF6A3D, 0xFFD6246E, 0xFF2F80FF, 0xFF27C9B8, 0xFF5B6470,
).map { it.toInt() }
