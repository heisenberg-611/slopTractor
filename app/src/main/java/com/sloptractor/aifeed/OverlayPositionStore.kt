package com.sloptractor.aifeed

import android.content.Context

data class SavedOverlayPosition(
    val centerX: Int,
    val centerY: Int,
)

/**
 * Local-only SharedPreferences store for the draggable overlay pill's saved position.
 */
class OverlayPositionStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): SavedOverlayPosition? {
        if (!prefs.getBoolean(KEY_HAS_SAVED, false)) return null
        return SavedOverlayPosition(
            centerX = prefs.getInt(KEY_CENTER_X, 0),
            centerY = prefs.getInt(KEY_CENTER_Y, 0),
        )
    }

    fun save(centerX: Int, centerY: Int) {
        prefs.edit()
            .putBoolean(KEY_HAS_SAVED, true)
            .putInt(KEY_CENTER_X, centerX)
            .putInt(KEY_CENTER_Y, centerY)
            .apply()
    }

    fun reset() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val PREFS_NAME = "sloptractor_overlay_pos"
        private const val KEY_HAS_SAVED = "has_saved_pos"
        private const val KEY_CENTER_X = "center_x"
        private const val KEY_CENTER_Y = "center_y"
    }
}
