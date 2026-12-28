package com.omega.live.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.omega.live.Graph
import com.omega.live.R
import com.omega.live.graph
import com.omega.live.widget.WidgetKind
import com.omega.live.widget.WidgetUpdater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val theme by graph.themes.active.collectAsStateWithLifecycle()
            OmegaTheme(theme) { App(graph) }
        }
    }
}

private enum class Tab(@param:StringRes val title: Int, @param:DrawableRes val icon: Int) {
    WALLS(R.string.tab_walls, R.drawable.ic_walls),
    WIDGETS(R.string.tab_widgets, R.drawable.ic_widgets),
    THEMES(R.string.tab_themes, R.drawable.ic_themes),
    SETTINGS(R.string.tab_settings, R.drawable.ic_settings),
}

/** Runs a job, one at a time, and tells the user how it ended. */
class Jobs(val busy: Boolean, private val start: (done: () -> String, work: suspend () -> Unit) -> Unit, val say: (String) -> Unit) {
    fun run(done: () -> String, work: suspend () -> Unit) = start(done, work)
}

@Composable
private fun App(graph: Graph) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val messages = remember { SnackbarHostState() }
    var busy by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf(Tab.WALLS) }
    var editing by rememberSaveable { mutableStateOf<WidgetKind?>(null) }
    val saved = rememberSaveableStateHolder()

    fun say(text: String) {
        scope.launch {
            messages.currentSnackbarData?.dismiss()
            messages.showSnackbar(text)
        }
    }

    val jobs = Jobs(
        busy,
        start = { done, work ->
            if (!busy) {
                busy = true
                say(context.getString(R.string.working))
                scope.launch {
                    val result = try {
                        work()
                        done()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        context.getString(R.string.error_with_reason, e.message ?: e.javaClass.simpleName)
                    } finally {
                        busy = false
                    }
                    say(result)
                }
            }
        },
        say = ::say,
    )

    UpdatePrompt(graph)
    BackHandler(tab != Tab.WALLS) { tab = Tab.WALLS }
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val padding = PaddingValues(16.dp, insets.calculateTopPadding() + 12.dp, 16.dp, insets.calculateBottomPadding() + 108.dp)
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        saved.SaveableStateProvider(tab) {
            when (tab) {
                Tab.WALLS -> WallsScreen(graph, jobs, padding)
                Tab.WIDGETS -> WidgetsScreen(graph, padding) { editing = it }
                Tab.THEMES -> ThemesScreen(graph, jobs, padding)
                Tab.SETTINGS -> SettingsScreen(graph, jobs, padding)
            }
        }
        editing?.let { kind ->
            fun add() {
                if (!pin(context, kind)) say(context.getString(R.string.pin_not_supported))
            }
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                // The first save also puts the widget on the home screen. Later ones change what is there.
                EditorScreen(
                    graph, kind, onClose = { editing = null },
                    onSave = {
                        editing = null
                        if (WidgetUpdater.isPlaced(context, kind)) say(context.getString(R.string.style_saved)) else add()
                    },
                    onAdd = ::add,
                )
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = insets.calculateBottomPadding() + 12.dp)) {
            SnackbarHost(messages)
            UpdateProgress(graph)
            if (editing == null) GlassBar(tab) { tab = it }
        }
    }
}

/** The floating bar. Its rim is brighter at the top, like light on the edge of glass. */
@Composable
private fun GlassBar(current: Tab, onSelect: (Tab) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(36.dp)
    Row(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth()
            .shadow(18.dp, shape, clip = false).clip(shape)
            .background(Brush.verticalGradient(listOf(colors.surface.copy(alpha = 0.96f), colors.surface.copy(alpha = 0.90f))))
            .border(1.dp, Brush.verticalGradient(listOf(colors.onSurface.copy(alpha = 0.30f), colors.onSurface.copy(alpha = 0.05f))), shape)
            .padding(6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        for (tab in Tab.entries) {
            val selected = tab == current
            val tint = if (selected) colors.primary else colors.onSurface
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(30.dp))
                    .background(if (selected) colors.onSurface.copy(alpha = 0.09f) else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(tab) }
                    .semantics { this.selected = selected }
                    .padding(vertical = 9.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(painterResource(tab.icon), contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
                Text(stringResource(tab.title), color = tint, style = textStyle(LocalTheme.current.typography.caption), maxLines = 1)
            }
        }
    }
}
