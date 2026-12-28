package com.sloptractor.aifeed.logic

/** Who made the video on screen. */
sealed interface CreatorLookup {
    data class Found(val handle: String) : CreatorLookup

    /** Several creators are visible, usually because the feed is between two videos. */
    data object Ambiguous : CreatorLookup

    data object Missing : CreatorLookup
}

/**
 * Finds the normalized creator handle (lowercase, without leading '@') in the visible
 * accessibility nodes of Instagram Reels and YouTube Shorts.
 *
 * Sources are tried from most to least specific. If one source names several creators the result
 * is [CreatorLookup.Ambiguous]: guessing could block or skip the wrong account.
 */
object CreatorHandleExtractor {

    private const val IG_PROFILE_PREFIX = "Profile picture of "
    private const val YT_CHANNEL_PREFIX = "Go to channel "

    // Handles may contain dots, so only a '.' followed by whitespace or the end terminates one.
    // Collabs are assumed to read "Reel by a and b.", like their profile picture does.
    private val IG_REEL_BY_REGEX =
        Regex("""^(?:Sponsored )?Reel by (\S+?)(?:\.(?=\s|$)| and )""", RegexOption.IGNORE_CASE)

    fun findCreator(app: TargetApp, nodes: List<NodeSnapshot>): CreatorLookup {
        val descriptions = nodes.mapNotNull { it.contentDescription?.trim() }
        val sources: List<(String) -> String?> = when (app) {
            TargetApp.INSTAGRAM -> listOf(::reelOwner, ::profilePictureOwner)
            TargetApp.YOUTUBE -> listOf(::channelLink, ::standaloneHandle)
        }
        for (source in sources) {
            val handles = descriptions.mapNotNullTo(LinkedHashSet()) { normalizeHandle(source(it)) }
            if (handles.size == 1) return CreatorLookup.Found(handles.first())
            if (handles.size > 1) return CreatorLookup.Ambiguous
        }
        return CreatorLookup.Missing
    }

    fun extractHandle(app: TargetApp, nodes: List<NodeSnapshot>): String? =
        (findCreator(app, nodes) as? CreatorLookup.Found)?.handle

    /** "Reel by <handle>. Double tap to play or pause." covers the video itself. */
    private fun reelOwner(description: String): String? =
        IG_REEL_BY_REGEX.find(description)?.groupValues?.get(1)

    /** "Profile picture of <handle>" or "... of <handle> and <handle>". Commenters have these too. */
    private fun profilePictureOwner(description: String): String? =
        description.afterPrefix(IG_PROFILE_PREFIX)?.substringBefore(" and ")

    /** "Go to channel @handle" (or channel name). */
    private fun channelLink(description: String): String? = description.afterPrefix(YT_CHANNEL_PREFIX)

    private fun standaloneHandle(description: String): String? =
        description.takeIf { it.startsWith("@") && !it.contains(' ') }

    private fun String.afterPrefix(prefix: String): String? =
        if (startsWith(prefix, ignoreCase = true)) substring(prefix.length) else null

    fun normalizeHandle(raw: String?): String? {
        val cleaned = raw?.trim()?.removePrefix("@")?.trim()?.lowercase() ?: return null
        return if (cleaned.isEmpty()) null else cleaned
    }
}
