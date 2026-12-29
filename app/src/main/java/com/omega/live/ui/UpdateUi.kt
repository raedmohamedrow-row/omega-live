package com.omega.live.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import com.omega.live.BuildConfig
import com.omega.live.Graph
import com.omega.live.OmegaApp
import com.omega.live.R
import com.omega.live.update.Release
import com.omega.live.update.UpdateState
import kotlinx.coroutines.launch

/** Downloads in the app's own scope, so that leaving the screen does not stop it. */
@Composable
private fun rememberInstall(graph: Graph): (Release) -> Unit {
    val context = LocalContext.current
    return { release ->
        if (graph.updater.mayInstall()) (context.applicationContext as OmegaApp).scope.launch { graph.updater.install(release) }
        else context.startActivity(graph.updater.permissionScreen())
    }
}

/** Says by itself, when the app opens, that there is a new version. */
@Composable
fun UpdatePrompt(graph: Graph) {
    val state by graph.updater.state.collectAsStateWithLifecycle()
    var closed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { graph.updater.checkIfDue() }
    val release = (state as? UpdateState.Available)?.release ?: return
    if (closed || graph.updater.isHidden(release)) return
    val install = rememberInstall(graph)
    // Read again on the way back from the permission screen.
    val screen by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val allowed = remember(screen) { graph.updater.mayInstall() }
    AlertDialog(
        onDismissRequest = { closed = true },
        title = { Text(stringResource(R.string.update_title, release.name)) },
        text = { Notes(release) },
        confirmButton = {
            TextButton(onClick = {
                if (allowed) closed = true
                install(release)
            }) { Text(stringResource(if (allowed) R.string.update_now else R.string.update_allow)) }
        },
        dismissButton = {
            TextButton(onClick = {
                graph.updater.later(release)
                closed = true
            }) { Text(stringResource(R.string.update_later)) }
        },
    )
}

@Composable
private fun Notes(release: Release) {
    Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // The notes are in Arabic, also when the app is in English.
        if (release.notes.isNotEmpty()) Text(release.notes, style = LocalTextStyle.current.copy(textDirection = TextDirection.Content), modifier = Modifier.fillMaxWidth())
        Muted(stringResource(R.string.update_size, release.size / 1_000_000f))
    }
}

/** The bar over the tabs while an update is on its way, or when it failed. */
@Composable
fun UpdateProgress(graph: Graph) {
    val state by graph.updater.state.collectAsStateWithLifecycle()
    when (val now = state) {
        is UpdateState.Downloading -> LinearProgressIndicator(progress = { now.share }, modifier = Modifier.fillMaxWidth())
        is UpdateState.Installing -> LinearProgressIndicator(Modifier.fillMaxWidth())
        else -> Unit
    }
}

@Composable
fun UpdateSection(graph: Graph) {
    val context = LocalContext.current
    val state by graph.updater.state.collectAsStateWithLifecycle()
    val install = rememberInstall(graph)
    Section(stringResource(R.string.update_section)) {
        Text(stringResource(R.string.update_version, BuildConfig.VERSION_NAME))
        when (val now = state) {
            UpdateState.Unknown -> Unit
            UpdateState.Checking -> Muted(stringResource(R.string.working))
            UpdateState.Latest -> Muted(stringResource(R.string.update_latest))
            is UpdateState.Available -> {
                Text(stringResource(R.string.update_title, now.release.name))
                Notes(now.release)
            }
            is UpdateState.Downloading -> Muted(stringResource(R.string.update_downloading, (now.share * 100).toInt()))
            is UpdateState.Installing -> Muted(stringResource(R.string.update_installing))
            is UpdateState.Failed -> Text(stringResource(now.message))
        }
        val release = (state as? UpdateState.Available)?.release
        if (release != null) TextButton(onClick = { install(release) }) { Text(stringResource(R.string.update_now)) }
        else TextButton(
            enabled = state !is UpdateState.Checking && state !is UpdateState.Downloading && state !is UpdateState.Installing,
            onClick = { (context.applicationContext as OmegaApp).scope.launch { graph.updater.check() } },
        ) { Text(stringResource(R.string.update_check)) }
    }
}
