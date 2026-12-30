package com.sloptractor.aifeed

import android.content.Context
import com.sloptractor.aifeed.logic.AiLabelMatcher
import com.sloptractor.aifeed.update.DetectionDatabase

class KeywordStore(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getKeywords(): List<String> {
        val own = prefs.getString(KEY_KEYWORDS, null)?.let { AiLabelMatcher.parseKeywords(it) }
        // Older versions also stored the defaults, which would shut out keywords from updates.
        return if (own == null || own == AiLabelMatcher.DEFAULT_KEYWORDS) defaults() else own
    }

    fun getRawKeywordsText(): String = getKeywords().joinToString("\n")

    fun saveRawKeywordsText(raw: String): List<String> {
        val parsed = AiLabelMatcher.parseKeywords(raw)
        if (parsed == defaults()) return resetToDefaults()
        prefs.edit().putString(KEY_KEYWORDS, parsed.joinToString("\n")).apply()
        return parsed
    }

    fun resetToDefaults(): List<String> {
        prefs.edit().remove(KEY_KEYWORDS).apply()
        return defaults()
    }

    /** Changes when a new database is downloaded. */
    private fun defaults(): List<String> = DetectionDatabase.current(appContext).keywords

    fun isAutoSkipEnabled(): Boolean = prefs.getBoolean(KEY_AUTO_SKIP, false)

    fun setAutoSkipEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SKIP, enabled).apply()
    }

    companion object {
        private const val PREFS_NAME = "sloptractor_prefs"
        private const val KEY_KEYWORDS = "keywords_v1"
        private const val KEY_AUTO_SKIP = "auto_skip_enabled"
    }
}
