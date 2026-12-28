package com.omega.live.wallpaper

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import com.omega.live.OmegaApp
import com.omega.live.R
import com.omega.live.graph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Quick Settings button: the next wallpaper. */
class NextWallpaperTile : TileService() {
    override fun onStartListening() {
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            updateTile()
        }
    }

    override fun onClick() {
        val app = application as OmegaApp
        app.scope.launch {
            try {
                app.graph.rotator.next()
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(app, app.getString(R.string.error_with_reason, e.message.orEmpty()), Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}
