package com.sloptractor.aifeed

import android.content.Context
import com.sloptractor.aifeed.logic.PillVisibility

enum class PillSize { SMALL, MEDIUM, LARGE }

enum class PillColor { DARK, LIGHT, GREEN }

data class PillStyle(
    val size: PillSize,
    val color: PillColor,
    val opacityPercent: Int,
)

/** Local-only SharedPreferences store for how the overlay pill looks and when it shows. */
class PillSettingsStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var visibility: PillVisibility
        get() = readEnum(KEY_VISIBILITY, PillVisibility.ALWAYS)
        set(value) = prefs.edit().putString(KEY_VISIBILITY, value.name).apply()

    var style: PillStyle
        get() = PillStyle(
            size = readEnum(KEY_SIZE, PillSize.MEDIUM),
            color = readEnum(KEY_COLOR, PillColor.DARK),
            opacityPercent = prefs.getInt(KEY_OPACITY, MAX_OPACITY).coerceIn(MIN_OPACITY, MAX_OPACITY),
        )
        set(value) = prefs.edit()
            .putString(KEY_SIZE, value.size.name)
            .putString(KEY_COLOR, value.color.name)
            .putInt(KEY_OPACITY, value.opacityPercent)
            .apply()

    fun pause() {
        prefs.edit().putLong(KEY_PAUSED_UNTIL, System.currentTimeMillis() + PillVisibility.PAUSE_MS).apply()
    }

    fun endPause() {
        prefs.edit().remove(KEY_PAUSED_UNTIL).apply()
    }

    fun isPaused(): Boolean =
        PillVisibility.isPaused(System.currentTimeMillis(), prefs.getLong(KEY_PAUSED_UNTIL, 0L))

    private inline fun <reified T : Enum<T>> readEnum(key: String, default: T): T {
        val name = prefs.getString(key, null)
        return enumValues<T>().firstOrNull { it.name == name } ?: default
    }

    companion object {
        const val MIN_OPACITY = 30
        const val MAX_OPACITY = 100

        private const val PREFS_NAME = "sloptractor_pill"
        private const val KEY_VISIBILITY = "visibility"
        private const val KEY_SIZE = "size"
        private const val KEY_COLOR = "color"
        private const val KEY_OPACITY = "opacity_percent"
        private const val KEY_PAUSED_UNTIL = "paused_until_ms"
    }
}
