package com.omega.live.ui

import android.app.DatePickerDialog
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.omega.live.Graph
import com.omega.live.R
import com.omega.live.theme.ThemeConfig
import com.omega.live.wallpaper.ALBUM
import com.omega.live.wallpaper.ALL
import com.omega.live.wallpaper.ClockLayer
import com.omega.live.wallpaper.DayCycle
import com.omega.live.wallpaper.Frame
import com.omega.live.wallpaper.PhotoLoader
import com.omega.live.wallpaper.PhotoScene
import com.omega.live.wallpaper.Rotation
import com.omega.live.wallpaper.Scene
import com.omega.live.wallpaper.WallpaperSettings
import com.omega.live.wallpaper.drawnScene
import com.omega.live.widget.AppsStore
import com.omega.live.widget.City
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The live wallpaper, the automatic change, and what the widgets need to know. */
@Composable
fun SettingsScreen(graph: Graph, jobs: Jobs, padding: PaddingValues) {
    val context = LocalContext.current
    val settings by graph.wallpaper.state.collectAsStateWithLifecycle()
    val city by graph.city.state.collectAsStateWithLifecycle()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(22.dp)) {
        item { Text(stringResource(R.string.tab_settings), style = textStyle(LocalTheme.current.typography.display)) }
        item { ScenePreview(LocalTheme.current, settings) }
        item {
            Button(
                onClick = { if (!openWallpaperPicker(context)) jobs.say(context.getString(R.string.no_live_wallpaper)) },
                modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(LocalTheme.current.shape.medium.dp),
            ) { Text(stringResource(R.string.set_wallpaper)) }
        }
        item { WallpaperSection(graph, settings) }
        item { RotationSection(graph, settings, jobs) }
        item {
            Section(stringResource(R.string.city)) {
                val arabic = context.resources.configuration.locales[0].language == "ar"
                NamedChoices(City.entries.map { it to if (arabic) it.arabic else it.english }, city) { graph.city.save(it) }
            }
        }
        item { AppsSection(graph) }
        item { NoteSection(graph) }
        item { CountdownSection(graph) }
    }
}

/** The real wallpaper scene at small size, with a slider to try any hour of the day. */
@Composable
private fun ScenePreview(theme: ThemeConfig, settings: WallpaperSettings) {
    var hour by rememberSaveable { mutableFloatStateOf(LocalTime.now().let { it.hour + it.minute / 60f }) }
    val file = settings.photo.takeIf { settings.usePhoto }
    val scene by produceState<Scene?>(null, theme, file, settings.clockStyle) {
        val clock = ClockLayer(android.graphics.Typeface.DEFAULT_BOLD, settings.clockStyle)
        val photo = file?.let { withContext(Dispatchers.IO) { PhotoLoader.decode(it, 540, 960) } }
        value = if (photo == null) drawnScene(theme, clock) else PhotoScene(photo, null, clock)
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        val shape = RoundedCornerShape(theme.shape.large.dp)
        Canvas(Modifier.height(340.dp).aspectRatio(9f / 19f).clip(shape).border(1.dp, MaterialTheme.colorScheme.outline, shape)) {
            val current = scene ?: return@Canvas
            val minute = (hour * 60).toInt()
            val text = String.format(Locale.ENGLISH, "%d:%02d", minute / 60 % 24, minute % 60)
            current.resize(size.width.toInt(), size.height.toInt())
            drawIntoCanvas {
                current.draw(it.nativeCanvas, Frame(DayCycle.at(hour, theme.wallpaper.keyframes), 0f, 0f, 0f, text.takeIf { settings.showClock }))
            }
        }
        Slider(value = hour, onValueChange = { hour = it }, valueRange = 0f..23.98f, modifier = Modifier.width(260.dp))
    }
}

@Composable
private fun WallpaperSection(graph: Graph, settings: WallpaperSettings) {
    Section(stringResource(R.string.section_scene)) {
        if (settings.photo != null) Choices(listOf(false to R.string.scene_horizon, true to R.string.scene_photo), settings.usePhoto) { value ->
            graph.wallpaper.update { it.copy(usePhoto = value) }
        }
        Toggle(stringResource(R.string.show_clock), stringResource(R.string.show_clock_hint), settings.showClock) { on ->
            graph.wallpaper.update { it.copy(showClock = on) }
        }
        if (settings.showClock) Choices(
            listOf(
                ThemeConfig.ClockStyle.BIG to R.string.clock_big, ThemeConfig.ClockStyle.STACKED to R.string.clock_stacked,
                ThemeConfig.ClockStyle.OUTLINE to R.string.clock_outline, ThemeConfig.ClockStyle.ANALOG to R.string.clock_analog,
            ),
            settings.clockStyle,
        ) { style -> graph.wallpaper.update { it.copy(clockStyle = style) } }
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

/** When the picture changes by itself, and where the next one comes from. */
@Composable
private fun RotationSection(graph: Graph, settings: WallpaperSettings, jobs: Jobs) {
    val context = LocalContext.current
    Section(stringResource(R.string.section_rotation)) {
        Choices(
            listOf(Rotation.OFF to R.string.rotation_off, Rotation.HOURLY to R.string.rotation_hourly, Rotation.DAILY to R.string.rotation_daily),
            settings.rotation,
        ) { value -> graph.wallpaper.update { it.copy(rotation = value) } }
        Muted(stringResource(R.string.rotation_from))
        Choices(listOf(ALBUM to R.string.section_album, ALL to R.string.category_all) + CATEGORIES, settings.rotateFrom) { value ->
            graph.wallpaper.update { it.copy(rotateFrom = value) }
        }
        Toggle(stringResource(R.string.double_tap), stringResource(R.string.double_tap_hint), settings.doubleTap) { on ->
            graph.wallpaper.update { it.copy(doubleTap = on) }
        }
        TextButton(enabled = !jobs.busy, onClick = { jobs.run({ context.getString(R.string.photo_applied) }) { graph.rotator.next() } }) {
            Text(stringResource(R.string.next_now))
        }
    }
}

private class InstalledApp(val component: String, val label: String, val icon: androidx.compose.ui.graphics.ImageBitmap)

@Composable
private fun AppsSection(graph: Graph) {
    val context = LocalContext.current
    val chosen by graph.apps.state.collectAsStateWithLifecycle()
    var choosing by remember { mutableStateOf(false) }
    Section(stringResource(R.string.widget_apps_name)) {
        Muted(stringResource(R.string.widget_apps_description))
        TextButton(onClick = { choosing = true }) { Text(stringResource(R.string.choose_apps, chosen.size)) }
    }
    if (!choosing) return
    val apps by produceState(emptyList<InstalledApp>()) {
        value = withContext(Dispatchers.IO) {
            val manager = context.packageManager
            manager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).map {
                val component = android.content.ComponentName(it.activityInfo.packageName, it.activityInfo.name)
                InstalledApp(component.flattenToString(), it.loadLabel(manager).toString(), it.loadIcon(manager).toBitmap(96, 96).asImageBitmap())
            }.sortedBy { it.label.lowercase() }
        }
    }
    AlertDialog(
        onDismissRequest = { choosing = false },
        title = { Text(stringResource(R.string.choose_apps, chosen.size)) },
        text = {
            LazyColumn(Modifier.height(420.dp)) {
                items(apps, key = { it.component }) { app ->
                    val on = app.component in chosen
                    Row(
                        Modifier.fillMaxWidth()
                            .toggleable(on, enabled = on || chosen.size < AppsStore.MAX, role = Role.Checkbox) { graph.apps.toggle(app.component) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Image(app.icon, contentDescription = null, modifier = Modifier.size(36.dp))
                        Text(app.label, modifier = Modifier.weight(1f), maxLines = 1)
                        Checkbox(checked = on, onCheckedChange = null)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { choosing = false }) { Text(stringResource(R.string.done)) } },
    )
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

/** The event that the countdown widget shows. */
@Composable
private fun CountdownSection(graph: Graph) {
    val context = LocalContext.current
    val saved by graph.countdown.state.collectAsStateWithLifecycle()
    var title by rememberSaveable(saved?.title) { mutableStateOf(saved?.title.orEmpty()) }
    Section(stringResource(R.string.widget_countdown_name)) {
        OutlinedTextField(
            value = title, onValueChange = { title = it.take(40) }, modifier = Modifier.fillMaxWidth(), singleLine = true,
            placeholder = { Text(stringResource(R.string.countdown_title_hint)) },
        )
        TextButton(onClick = {
            val start = saved?.date ?: LocalDate.now()
            DatePickerDialog(context, { _, year, month, day -> graph.countdown.save(title, LocalDate.of(year, month + 1, day)) },
                start.year, start.monthValue - 1, start.dayOfMonth).show()
        }) {
            Text(saved?.date?.format(DateTimeFormatter.ISO_LOCAL_DATE) ?: stringResource(R.string.countdown_pick))
        }
    }
}
