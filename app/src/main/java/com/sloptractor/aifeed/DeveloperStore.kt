package com.sloptractor.aifeed

import android.content.Context

/** Whether the hidden developer options are on. They only show information. */
class DeveloperStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var isEnabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_ENABLED, value).apply()

    companion object {
        private const val PREFS_NAME = "sloptractor_developer"
        private const val KEY_ENABLED = "enabled"
    }
}
