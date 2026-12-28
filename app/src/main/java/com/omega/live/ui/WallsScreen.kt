package com.omega.live.ui

import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import coil.request.ImageRequest
import com.omega.live.Graph
import com.omega.live.R
import com.omega.live.feed.FeedRepository
import com.omega.live.feed.WallpaperItem
import com.omega.live.wallpaper.ALBUM
import com.omega.live.wallpaper.ALL
import com.omega.live.wallpaper.ClockWallpaperService
import com.omega.live.wallpaper.PhotoLoader
import com.omega.live.widget.Backdrop
import com.omega.live.widget.WidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

private const val DARK = "dark"
private const val LIGHT = "light"

/** The categories of the feed, in the order the app shows them. */
val CATEGORIES = listOf(
    "nature" to R.string.category_nature, "3d" to R.string.category_3d, "sea" to R.string.category_sea,
    "islamic" to R.string.category_islamic, "space" to R.string.category_space, "city" to R.string.category_city,
    "animals" to R.string.category_animals,
)

/** A picture on this screen: from the feed, or the user's own. */
private sealed interface Picture {
    class Feed(val item: WallpaperItem) : Picture
    class Own(val file: File) : Picture
}

@Composable
fun WallsScreen(graph: Graph, jobs: Jobs, padding: PaddingValues) {
    val context = LocalContext.current
    val theme = LocalTheme.current
    val photos by graph.feed.items.collectAsStateWithLifecycle()
    val own by graph.album.pictures.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf(ALL) }
    var open by remember { mutableStateOf<Picture?>(null) }
    // Mixed on purpose: with "All", every screen shows a bit of everything.
    val shown = remember(photos, filter) {
        when (filter) {
            ALL -> photos.sortedBy { it.id.takeLast(6) }
            ALBUM -> emptyList()
            DARK -> photos.filter { it.isDark }.sortedBy { it.id.takeLast(6) }
            LIGHT -> photos.filter { !it.isDark }.sortedBy { it.id.takeLast(6) }
            else -> photos.filter { it.category == filter }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(50)) { uris: List<Uri> ->
        var added = 0
        if (uris.isNotEmpty()) jobs.run({ filter = ALBUM; context.getString(R.string.album_added, added) }) { added = graph.album.add(uris) }
    }

    LazyVerticalGrid(
        GridCells.Fixed(3), Modifier.fillMaxSize(), contentPadding = padding,
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.app_name), style = textStyle(theme.typography.display), modifier = Modifier.weight(1f))
                TextButton(enabled = !jobs.busy, onClick = {
                    if (!graph.feed.isConfigured) jobs.say(context.getString(R.string.feed_not_configured))
                    else jobs.run({ context.getString(R.string.feed_updated, graph.feed.items.value.size) }) { graph.feed.sync() }
                }) { Text(stringResource(R.string.refresh)) }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Choices(
                listOf(ALL to R.string.category_all, ALBUM to R.string.section_album, "nature" to R.string.category_nature, "3d" to R.string.category_3d,
                    DARK to R.string.dark, LIGHT to R.string.light) + CATEGORIES.drop(2),
                filter,
            ) { filter = it }
        }
        if (filter == ALL || filter == ALBUM) {
            item(key = "add") {
                Tile(Modifier.clickable(role = Role.Button) { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(painterResource(R.drawable.ic_plus), contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(34.dp))
                        Text(stringResource(R.string.your_photos), style = textStyle(theme.typography.caption), color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
        if (filter == ALBUM) items(own, key = { it.name }) { file ->
            Tile(Modifier.clickable(role = Role.Button) { open = Picture.Own(file) }) { Photo(file, null) }
        }
        items(shown, key = { it.id }) { item ->
            Tile(Modifier.clickable(role = Role.Button) { open = Picture.Feed(item) }) { Photo(item.thumbUrl, item.title) }
        }
        if (filter == ALBUM && own.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Muted(stringResource(R.string.album_hint)) }
        if (photos.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Muted(stringResource(R.string.photos_empty)) }
    }
    open?.let { picture -> Preview(picture, graph, jobs) { open = null } }
}

@Composable
private fun Tile(modifier: Modifier, content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) {
    val shape = RoundedCornerShape(LocalTheme.current.shape.medium.dp)
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxWidth().aspectRatio(0.55f).clip(shape).background(colors.surface)
            .border(1.dp, Brush.verticalGradient(listOf(colors.onSurface.copy(alpha = 0.18f), Color.Transparent)), shape).then(modifier),
        content = content,
    )
}

@Composable
private fun Photo(source: Any, title: String?, modifier: Modifier = Modifier.fillMaxSize()) {
    // A phone that has just come online fails at first, so a picture is tried again a few times.
    var attempt by remember(source) { mutableIntStateOf(0) }
    var failed by remember(source) { mutableStateOf(false) }
    LaunchedEffect(source, failed) {
        if (!failed || attempt >= 5) return@LaunchedEffect
        delay(2_000L shl attempt)
        attempt++
        failed = false
    }
    AsyncImage(
        // Wikimedia asks every app to say who it is.
        model = ImageRequest.Builder(LocalContext.current).data(source).setParameter("attempt", attempt, memoryCacheKey = null)
            .addHeader("User-Agent", FeedRepository.USER_AGENT).crossfade(true)
            .listener(onError = { _, result ->
                Log.w("OmegaWalls", "No picture: ${result.throwable}")
                failed = true
            }).build(),
        contentDescription = title, contentScale = ContentScale.Crop, modifier = modifier,
    )
}

/** One picture on the whole screen, with its credit and the places it can go. */
@Composable
private fun Preview(picture: Picture, graph: Graph, jobs: Jobs, onClose: () -> Unit) {
    val context = LocalContext.current
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BackHandler(onBack = onClose)
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            when (picture) {
                is Picture.Feed -> {
                    Photo(picture.item.thumbUrl, picture.item.title)
                    Photo(picture.item.previewUrl, null)
                }
                is Picture.Own -> Photo(picture.file, null)
            }
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
                    .navigationBarsPadding().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (picture is Picture.Feed) {
                    val item = picture.item
                    Column(Modifier.clickable { openPage(context, item.sourcePage) }) {
                        Text(item.title, color = Color.White, style = textStyle(LocalTheme.current.typography.body), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(stringResource(R.string.photo_credit, item.author, item.licenseName), color = Color.White.copy(alpha = 0.75f), style = textStyle(LocalTheme.current.typography.caption), maxLines = 2)
                    }
                }
                suspend fun file() = when (picture) {
                    is Picture.Feed -> graph.feed.fetch(picture.item)
                    is Picture.Own -> picture.file
                }
                Button(enabled = !jobs.busy, modifier = Modifier.fillMaxWidth(), onClick = {
                    onClose()
                    jobs.run({ context.getString(R.string.photo_applied) }) {
                        val file = file()
                        graph.wallpaper.update { it.copy(usePhoto = true, photo = file, photoId = (picture as? Picture.Feed)?.item?.id) }
                        if (!isOurWallpaper(context)) openWallpaperPicker(context)
                    }
                }) { Text(stringResource(R.string.use_live)) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((label, target) in listOf(
                        R.string.use_home to WallpaperManager.FLAG_SYSTEM, R.string.use_lock to WallpaperManager.FLAG_LOCK,
                        R.string.use_both to (WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK),
                    )) Button(
                        enabled = !jobs.busy, modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.18f), contentColor = Color.White),
                        onClick = {
                            onClose()
                            jobs.run({ context.getString(R.string.wallpaper_set) }) { setStill(context, file(), target) }
                        },
                    ) { Text(stringResource(label), style = textStyle(LocalTheme.current.typography.caption), maxLines = 1) }
                }
                Row {
                    TextButton(onClick = onClose) { Text(stringResource(R.string.close), color = Color.White) }
                    if (picture is Picture.Own) TextButton(onClick = {
                        if (graph.wallpaper.state.value.photo == picture.file) graph.wallpaper.update { it.copy(usePhoto = false, photo = null) }
                        graph.album.remove(picture.file)
                        onClose()
                    }) { Text(stringResource(R.string.remove), color = Color(0xFFFFB4A8)) }
                }
            }
        }
    }
}

/** An ordinary wallpaper without movement. It works on the lock screen of every phone. */
private suspend fun setStill(context: Context, file: File, target: Int) = withContext(Dispatchers.IO) {
    val metrics = context.resources.displayMetrics
    val bitmap = PhotoLoader.decode(file, minOf(metrics.widthPixels, metrics.heightPixels), maxOf(metrics.widthPixels, metrics.heightPixels), software = true)
        ?: throw IOException("cannot read the picture")
    WallpaperManager.getInstance(context).setBitmap(bitmap, null, true, target)
    if (target and WallpaperManager.FLAG_SYSTEM != 0) {
        Backdrop.remember(context, bitmap)
        WidgetUpdater.updateNow(context)
    }
    Unit
}

fun isOurWallpaper(context: Context) = WallpaperManager.getInstance(context).wallpaperInfo?.packageName == context.packageName

fun openWallpaperPicker(context: Context): Boolean {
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
