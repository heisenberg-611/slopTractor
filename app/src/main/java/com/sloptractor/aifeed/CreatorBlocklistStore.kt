package com.sloptractor.aifeed

import android.content.Context
import com.sloptractor.aifeed.logic.CreatorHandleExtractor
import com.sloptractor.aifeed.logic.TargetApp

/**
 * Local-only SharedPreferences store for reported creator handles, scoped per app.
 */
class CreatorBlocklistStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun addCreator(app: TargetApp, handle: String): String? {
        val normalized = CreatorHandleExtractor.normalizeHandle(handle) ?: return null
        val key = prefKeyFor(app)
        val updated = LinkedHashSet(prefs.getStringSet(key, emptySet()).orEmpty())
        updated.add(normalized)
        prefs.edit().putStringSet(key, updated).apply()
        return normalized
    }

    fun getBlockedHandles(app: TargetApp): Set<String> =
        prefs.getStringSet(prefKeyFor(app), emptySet()).orEmpty().toSet()

    fun getAllEntriesFormatted(): List<String> {
        val entries = ArrayList<String>()
        for (app in TargetApp.entries) {
            val handles = getBlockedHandles(app).sorted()
            for (handle in handles) {
                entries.add("@$handle (${app.displayName})")
            }
        }
        return entries
    }

    fun clear() {
        val editor = prefs.edit()
        for (app in TargetApp.entries) {
            editor.remove(prefKeyFor(app))
        }
        editor.apply()
    }

    private fun prefKeyFor(app: TargetApp): String = "blocked_${app.packageName}"

    companion object {
        private const val PREFS_NAME = "sloptractor_blocklist"
    }
}
