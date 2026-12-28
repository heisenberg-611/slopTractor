package com.sloptractor.aifeed

import android.content.Context
import com.sloptractor.aifeed.logic.CreatorHandleExtractor
import com.sloptractor.aifeed.logic.TargetApp

data class BlockedCreator(val app: TargetApp, val handle: String)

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

    fun getAll(): List<BlockedCreator> =
        TargetApp.entries.flatMap { app -> getBlockedHandles(app).sorted().map { BlockedCreator(app, it) } }

    fun remove(creator: BlockedCreator) {
        val remaining = getBlockedHandles(creator.app) - creator.handle
        prefs.edit().putStringSet(prefKeyFor(creator.app), remaining).apply()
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
