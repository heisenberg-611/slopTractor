package com.sloptractor.aifeed

import android.content.Context

data class RuleStat(
    val ruleKey: String,
    val skips: Int,
    val keeps: Int,
)

/**
 * Local-only SharedPreferences store tracking Skip / Keep counts per matched rule.
 */
class RuleStatsStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun recordSkip(ruleKey: String) {
        increment(ruleKey, SKIP_PREFIX)
    }

    fun recordKeep(ruleKey: String) {
        increment(ruleKey, KEEP_PREFIX)
    }

    fun getAllStats(): List<RuleStat> {
        val keys = prefs.getStringSet(KEY_RULE_SET, emptySet()).orEmpty()
        return keys.map { ruleKey ->
            RuleStat(
                ruleKey = ruleKey,
                skips = prefs.getInt(SKIP_PREFIX + ruleKey, 0),
                keeps = prefs.getInt(KEEP_PREFIX + ruleKey, 0),
            )
        }.sortedWith(
            compareByDescending<RuleStat> { it.skips + it.keeps }
                .thenBy { it.ruleKey.lowercase() },
        )
    }

    fun reset() {
        prefs.edit().clear().apply()
    }

    private fun increment(ruleKey: String, prefix: String) {
        val trimmed = ruleKey.trim()
        if (trimmed.isEmpty()) return
        val known = LinkedHashSet(prefs.getStringSet(KEY_RULE_SET, emptySet()).orEmpty())
        known.add(trimmed)
        val countKey = prefix + trimmed
        val nextValue = prefs.getInt(countKey, 0) + 1
        prefs.edit()
            .putStringSet(KEY_RULE_SET, known)
            .putInt(countKey, nextValue)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "sloptractor_rule_stats"
        private const val KEY_RULE_SET = "rule_keys"
        private const val SKIP_PREFIX = "skip::"
        private const val KEEP_PREFIX = "keep::"
    }
}
