package com.sloptractor.aifeed

import android.content.Context
import com.sloptractor.aifeed.logic.AiLabelMatcher

class KeywordStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getKeywords(): List<String> {
        val raw = prefs.getString(KEY_KEYWORDS, null) ?: return AiLabelMatcher.DEFAULT_KEYWORDS
        return AiLabelMatcher.parseKeywords(raw)
    }

    fun getRawKeywordsText(): String {
        val stored = prefs.getString(KEY_KEYWORDS, null)
        return stored ?: AiLabelMatcher.DEFAULT_KEYWORDS.joinToString("\n")
    }

    fun saveRawKeywordsText(raw: String): List<String> {
        val parsed = AiLabelMatcher.parseKeywords(raw)
        prefs.edit().putString(KEY_KEYWORDS, parsed.joinToString("\n")).apply()
        return parsed
    }

    fun resetToDefaults(): List<String> {
        val defaults = AiLabelMatcher.DEFAULT_KEYWORDS
        prefs.edit().putString(KEY_KEYWORDS, defaults.joinToString("\n")).apply()
        return defaults
    }

    companion object {
        private const val PREFS_NAME = "sloptractor_prefs"
        private const val KEY_KEYWORDS = "keywords_v1"
    }
}
