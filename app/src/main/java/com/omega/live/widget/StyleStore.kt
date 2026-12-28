package com.omega.live.widget

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONException
import org.json.JSONObject

/** The user's style for each kind of widget. */
class StyleStore(context: Context) {
    private val prefs = context.getSharedPreferences("styles", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<Map<WidgetKind, WidgetStyle>> = _state

    fun of(kind: WidgetKind) = state.value[kind] ?: WidgetStyle()

    fun save(kind: WidgetKind, style: WidgetStyle) {
        prefs.edit().putString(kind.name, style.toJson().toString()).apply()
        _state.value = _state.value + (kind to style)
    }

    private fun load(): Map<WidgetKind, WidgetStyle> = buildMap {
        for (kind in WidgetKind.entries) {
            val text = prefs.getString(kind.name, null) ?: continue
            try {
                put(kind, WidgetStyle.fromJson(JSONObject(text)))
            } catch (e: JSONException) {
                continue // An unreadable style falls back to the design's own.
            }
        }
    }
}
