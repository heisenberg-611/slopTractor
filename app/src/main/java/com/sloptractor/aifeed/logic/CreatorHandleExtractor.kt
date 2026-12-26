package com.sloptractor.aifeed.logic

/**
 * Extracts a normalized creator handle (lowercase, without leading '@') from
 * visible accessibility nodes on Instagram Reels and YouTube Shorts.
 */
object CreatorHandleExtractor {

    private const val IG_PROFILE_PREFIX = "Profile picture of "
    private val IG_REEL_BY_REGEX = Regex("""^(?:Sponsored )?Reel by ([^.\s]+)\.""", RegexOption.IGNORE_CASE)
    private const val YT_CHANNEL_PREFIX = "Go to channel "

    fun extractHandle(app: TargetApp, nodes: List<NodeSnapshot>): String? =
        when (app) {
            TargetApp.INSTAGRAM -> extractInstagramHandle(nodes)
            TargetApp.YOUTUBE -> extractYouTubeHandle(nodes)
        }

    private fun extractInstagramHandle(nodes: List<NodeSnapshot>): String? {
        // Primary: "Profile picture of <handle>" (or "Profile picture of <handle> and ...").
        for (node in nodes) {
            val desc = node.contentDescription?.trim() ?: continue
            if (desc.startsWith(IG_PROFILE_PREFIX, ignoreCase = true)) {
                val raw = desc.substring(IG_PROFILE_PREFIX.length).trim()
                val primary = raw.substringBefore(" and ").trim()
                val normalized = normalizeHandle(primary)
                if (normalized != null) return normalized
            }
        }

        // Fallback: "Reel by <handle>. Double tap to play or pause."
        for (node in nodes) {
            val desc = node.contentDescription?.trim() ?: continue
            val match = IG_REEL_BY_REGEX.find(desc) ?: continue
            val normalized = normalizeHandle(match.groupValues[1])
            if (normalized != null) return normalized
        }

        return null
    }

    private fun extractYouTubeHandle(nodes: List<NodeSnapshot>): String? {
        // Primary: "Go to channel @handle" (or channel name).
        for (node in nodes) {
            val desc = node.contentDescription?.trim() ?: continue
            if (desc.startsWith(YT_CHANNEL_PREFIX, ignoreCase = true)) {
                val raw = desc.substring(YT_CHANNEL_PREFIX.length).trim()
                val normalized = normalizeHandle(raw)
                if (normalized != null) return normalized
            }
        }

        // Fallback: standalone "@handle" node.
        for (node in nodes) {
            val desc = node.contentDescription?.trim() ?: continue
            if (desc.startsWith("@") && !desc.contains(' ')) {
                val normalized = normalizeHandle(desc)
                if (normalized != null) return normalized
            }
        }

        return null
    }

    fun normalizeHandle(raw: String?): String? {
        val cleaned = raw?.trim()?.removePrefix("@")?.trim()?.lowercase() ?: return null
        return if (cleaned.isEmpty()) null else cleaned
    }
}
