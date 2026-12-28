package com.omega.live.ui

import android.app.StatusBarManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.omega.live.R
import com.omega.live.wallpaper.NextWallpaperTile
import com.omega.live.widget.WidgetKind

/** Every widget with a button that puts it on the home screen, and the way to the lock screen. */
@Composable
fun WidgetSection(onMessage: (String) -> Unit) {
    val context = LocalContext.current
    Section(stringResource(R.string.section_widgets)) {
        for (kind in WidgetKind.entries) Entry(stringResource(kind.title), stringResource(kind.description)) {
            if (!pin(context, kind)) onMessage(context.getString(R.string.pin_not_supported))
        }
        if (Build.VERSION.SDK_INT >= 33) Entry(stringResource(R.string.tile_next), stringResource(R.string.tile_description)) { addTile(context) }
        Text(stringResource(R.string.lock_screen_title), style = textStyle(LocalTheme.current.typography.body))
        Muted(stringResource(R.string.lock_screen_steps))
    }
}

@Composable
private fun Entry(title: String, description: String, onAdd: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = textStyle(LocalTheme.current.typography.body))
            Muted(description)
        }
        TextButton(onClick = onAdd) { Text(stringResource(R.string.add)) }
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
