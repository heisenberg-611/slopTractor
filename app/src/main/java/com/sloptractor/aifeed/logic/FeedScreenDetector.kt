package com.sloptractor.aifeed.logic

enum class TargetApp(val packageName: String, val displayName: String) {
    INSTAGRAM("com.instagram.android", "Instagram"),
    YOUTUBE("com.google.android.youtube", "YouTube"),
    ;

    companion object {
        fun fromPackageName(packageName: String?): TargetApp? =
            entries.firstOrNull { it.packageName == packageName }
    }
}

data class NodeSnapshot(
    val text: String?,
    val contentDescription: String?,
    val viewIdResourceName: String?,
    val className: String?,
)

/**
 * Pure Kotlin heuristics to determine whether the current screen is specifically
 * Instagram Reels or YouTube Shorts (and not Home, Search, Profile, Watch page, etc.).
 */
object FeedScreenDetector {

    // Instagram Reels player view-ID markers (excludes bottom nav tab like `clips_tab`).
    private val INSTAGRAM_REELS_ID_MARKERS = listOf(
        "clips_viewer",
        "clips_video",
        "clips_ufi",
        "clips_author",
        "clips_caption",
        "clips_audio",
        "clips_media",
        "clips_swipe",
        "clips_root",
        "clips_recycler",
        "clips_item",
        "clips_like",
        "clips_comment",
        "clips_share",
        "clips_more",
        "clips_action",
        "clips_overlay",
        "clips_attribution",
        "clips_pivot",
    )

    // YouTube Shorts player view-ID markers (excludes bottom nav tab icons).
    private val YOUTUBE_SHORTS_ID_MARKERS = listOf(
        "reel_recycler",
        "reel_player",
        "reel_watch",
        "reel_dyn_",
        "reel_progress",
        "reel_main_toolbar",
        "reel_channel",
        "reel_like",
        "reel_dislike",
        "reel_comment",
        "reel_share",
        "reel_pivot",
        "reel_metapanel",
        "reel_video",
        "shorts_player",
        "shorts_video",
        "shorts_metadata",
        "shorts_action",
        "shorts_toolbar",
        "shorts_reel",
        "shorts_pivot",
    )

    fun isReelsOrShortsScreen(app: TargetApp, nodes: List<NodeSnapshot>): Boolean {
        if (nodes.isEmpty()) return false
        val markers = when (app) {
            TargetApp.INSTAGRAM -> INSTAGRAM_REELS_ID_MARKERS
            TargetApp.YOUTUBE -> YOUTUBE_SHORTS_ID_MARKERS
        }
        return nodes.any { node ->
            val id = node.viewIdResourceName?.lowercase() ?: return@any false
            // Extract the local resource name after `:id/` if present.
            val localId = id.substringAfter(":id/", id)
            markers.any { marker -> localId.contains(marker) }
        }
    }

    /**
     * Collects non-blank visible texts and content descriptions from [nodes],
     * preserving order and removing exact duplicates.
     */
    fun extractVisibleLabels(nodes: List<NodeSnapshot>): List<String> {
        val result = LinkedHashSet<String>()
        for (node in nodes) {
            val text = node.text?.trim()
            if (!text.isNullOrEmpty()) {
                result.add(text)
            }
            val desc = node.contentDescription?.trim()
            if (!desc.isNullOrEmpty()) {
                result.add(desc)
            }
        }
        return result.toList()
    }
}
