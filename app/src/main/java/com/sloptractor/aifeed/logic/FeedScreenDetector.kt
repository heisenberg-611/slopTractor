package com.sloptractor.aifeed.logic

enum class TargetApp(
    val packageName: String,
    val displayName: String,
    val alternatePackageNames: Set<String> = emptySet(),
) {
    INSTAGRAM("com.instagram.android", "Instagram"),
    YOUTUBE(
        packageName = "com.google.android.youtube",
        displayName = "YouTube",
        alternatePackageNames = setOf("app.morphe.android.youtube"),
    ),
    ;

    val allPackageNames: List<String>
        get() = listOf(packageName) + alternatePackageNames

    companion object {
        fun fromPackageName(packageName: String?): TargetApp? {
            if (packageName == null) return null
            return entries.firstOrNull {
                it.packageName == packageName || packageName in it.alternatePackageNames
            }
        }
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

    private val FEED_ID_HINTS = listOf("clips", "reel", "shorts")

    private val FLOATING_COMMENT_REGEX =
        Regex("""^\S+ commented: (.*)$""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

    fun builtInScreenIds(app: TargetApp): List<String> = when (app) {
        TargetApp.INSTAGRAM -> INSTAGRAM_REELS_ID_MARKERS
        TargetApp.YOUTUBE -> YOUTUBE_SHORTS_ID_MARKERS
    }

    fun isReelsOrShortsScreen(
        app: TargetApp,
        nodes: List<NodeSnapshot>,
        markers: List<String> = builtInScreenIds(app),
    ): Boolean {
        if (nodes.isEmpty()) return false
        return nodes.any { node ->
            val id = node.viewIdResourceName?.lowercase() ?: return@any false
            // Extract the local resource name after `:id/` if present.
            val localId = id.substringAfter(":id/", id)
            markers.any { marker -> localId.contains(marker) }
        }
    }

    /**
     * View IDs that look related to Reels or Shorts. Logged when a screen is not recognised, to
     * show which IDs an app update renamed. Contains no on-screen text.
     */
    fun feedRelatedIds(nodes: List<NodeSnapshot>): List<String> =
        nodes.mapNotNull { it.viewIdResourceName?.substringAfter(":id/") }
            .filter { id -> FEED_ID_HINTS.any { id.contains(it, ignoreCase = true) } }
            .distinct()

    /**
     * Drops the comments Instagram floats over a Reel. Each is a node described as
     * "<user> commented: <comment>" plus a node with just the comment text. They are written by
     * viewers, so they say nothing reliable about the video.
     */
    fun withoutFloatingComments(nodes: List<NodeSnapshot>): List<NodeSnapshot> {
        val comments = nodes.mapNotNullTo(HashSet()) { node ->
            node.contentDescription?.let { FLOATING_COMMENT_REGEX.find(it.trim()) }?.groupValues?.get(1)?.trim()
        }
        if (comments.isEmpty()) return nodes
        return nodes.filterNot { node ->
            val description = node.contentDescription?.trim().orEmpty()
            FLOATING_COMMENT_REGEX.containsMatchIn(description) ||
                (description.isEmpty() && node.text?.trim() in comments)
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
