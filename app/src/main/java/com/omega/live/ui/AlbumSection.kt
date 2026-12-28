package com.omega.live.ui

import android.app.DatePickerDialog
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.omega.live.Graph
import com.omega.live.R
import com.omega.live.wallpaper.ALBUM
import com.omega.live.wallpaper.ALL
import com.omega.live.wallpaper.Rotation
import com.omega.live.wallpaper.WallpaperSettings
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** The categories of the feed, in the order the app shows them. */
val CATEGORIES = listOf(
    "nature" to R.string.category_nature, "3d" to R.string.category_3d, "sea" to R.string.category_sea,
    "islamic" to R.string.category_islamic, "space" to R.string.category_space, "city" to R.string.category_city,
    "animals" to R.string.category_animals,
)

/** Runs a job with progress and a result message. */
typealias Job = (done: () -> String, work: suspend () -> Unit) -> Unit

/** One row of choices. */
@Composable
fun <T> Choices(options: List<Pair<T, Int>>, selected: T, onSelect: (T) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(LocalTheme.current.spacing.sm.dp),
    ) {
        for ((value, label) in options) {
            FilterChip(selected = value == selected, onClick = { onSelect(value) }, label = { Text(stringResource(label)) })
        }
    }
}

/** The user's own pictures. Tap to use one, hold to remove it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AlbumSection(graph: Graph, settings: WallpaperSettings, busy: Boolean, run: Job) {
    val context = LocalContext.current
    val theme = LocalTheme.current
    val pictures by graph.album.pictures.collectAsStateWithLifecycle()
    var removing by remember { mutableStateOf<File?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PICK)) { uris: List<Uri> ->
        var added = 0
        if (uris.isNotEmpty()) run({ context.getString(R.string.album_added, added) }) { added = graph.album.add(uris) }
    }
    Section(stringResource(R.string.section_album)) {
        Muted(stringResource(R.string.album_hint))
        if (pictures.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(theme.spacing.sm.dp)) {
            items(pictures, key = { it.name }) { file ->
                val shape = RoundedCornerShape(theme.shape.medium.dp)
                val used = settings.usePhoto && settings.photo == file
                AsyncImage(
                    model = file, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.width(96.dp).height(160.dp).clip(shape).background(MaterialTheme.colorScheme.background)
                        .border(if (used) 3.dp else 0.dp, if (used) MaterialTheme.colorScheme.primary else Color.Transparent, shape)
                        .combinedClickable(
                            onLongClick = { removing = file },
                            onClick = { graph.wallpaper.update { it.copy(usePhoto = true, photo = file, photoId = null) } },
                        ),
                )
            }
        }
        TextButton(
            enabled = !busy,
            onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        ) { Text(stringResource(R.string.album_add)) }
    }
    removing?.let { file ->
        AlertDialog(
            onDismissRequest = { removing = null },
            text = { Text(stringResource(R.string.album_remove_question)) },
            confirmButton = {
                TextButton(onClick = {
                    if (settings.photo == file) graph.wallpaper.update { it.copy(usePhoto = false, photo = null) }
                    graph.album.remove(file)
                    removing = null
                }) { Text(stringResource(R.string.remove)) }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** When the picture changes by itself, and where the next one comes from. */
@Composable
fun RotationSection(graph: Graph, settings: WallpaperSettings, busy: Boolean, run: Job) {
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
        TextButton(enabled = !busy, onClick = { run({ context.getString(R.string.photo_applied) }) { graph.rotator.next() } }) {
            Text(stringResource(R.string.next_now))
        }
    }
}

/** The event that the countdown widget shows. */
@Composable
fun CountdownSection(graph: Graph) {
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

private const val MAX_PICK = 50
