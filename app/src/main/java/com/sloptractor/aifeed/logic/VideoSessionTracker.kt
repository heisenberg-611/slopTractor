package com.sloptractor.aifeed.logic

/**
 * Tracks the currently playing video on Reels/Shorts so that:
 * 1. Each new video is logged once while active.
 * 2. The overlay (or auto-skip) never triggers twice while staying on the same video,
 *    even if minor UI elements change.
 * 3. If the user leaves a video and the same content comes up again later, it is treated
 *    as a fresh appearance and can be flagged/skipped again.
 */
class VideoSessionTracker {

    private var currentApp: TargetApp? = null
    private var currentVideoId: String? = null
    private var currentVideoLabels: MutableSet<String> = LinkedHashSet()
    private var currentVideoHandled: Boolean = false

    data class UpdateResult(
        val videoId: String,
        val isNewVideo: Boolean,
        val overlayAlreadyHandled: Boolean,
    )

    fun onVideoObserved(app: TargetApp, labels: List<String>): UpdateResult? {
        val distinctive = extractDistinctiveLabels(labels)
        if (distinctive.isEmpty()) return null

        val isSameVideo = currentApp == app &&
            currentVideoId != null &&
            hasHighOverlap(currentVideoLabels, distinctive)

        if (isSameVideo) {
            currentVideoLabels.addAll(distinctive)
            val id = currentVideoId!!
            return UpdateResult(
                videoId = id,
                isNewVideo = false,
                overlayAlreadyHandled = currentVideoHandled,
            )
        }

        val newId = buildVideoId(app, distinctive)
        currentApp = app
        currentVideoId = newId
        currentVideoLabels = LinkedHashSet(distinctive)
        currentVideoHandled = false

        return UpdateResult(
            videoId = newId,
            isNewVideo = true,
            overlayAlreadyHandled = false,
        )
    }

    fun markOverlayShownOrDismissed(videoId: String) {
        if (videoId == currentVideoId) {
            currentVideoHandled = true
        }
    }

    fun resetActiveVideo() {
        currentApp = null
        currentVideoId = null
        currentVideoLabels.clear()
        currentVideoHandled = false
    }

    private fun extractDistinctiveLabels(labels: List<String>): Set<String> {
        val nonVolatile = labels
            .asSequence()
            .map { it.trim() }
            .filter { it.length >= 2 }
            .filterNot { isVolatileLabel(it) }
            .map { it.lowercase() }
            .toList()

        val filtered = nonVolatile
            .filterNot { it in GENERIC_CHROME_LABELS }
            .toCollection(LinkedHashSet())

        return if (filtered.isNotEmpty()) filtered else nonVolatile.toCollection(LinkedHashSet())
    }

    private fun hasHighOverlap(existing: Set<String>, incoming: Set<String>): Boolean {
        if (existing.isEmpty() || incoming.isEmpty()) return false
        val intersection = existing.count { it in incoming }
        val minSize = minOf(existing.size, incoming.size)
        return intersection.toDouble() / minSize.toDouble() >= SAME_VIDEO_OVERLAP_THRESHOLD
    }

    private fun buildVideoId(app: TargetApp, distinctive: Set<String>): String {
        val canonical = distinctive.sorted().take(10).joinToString(separator = "|")
        return "${app.packageName}:${canonical.hashCode()}"
    }

    private fun isVolatileLabel(label: String): Boolean {
        if (TIMECODE_REGEX.matches(label)) return true
        if (COMPACT_NUMBER_REGEX.matches(label)) return true
        return false
    }

    companion object {
        private const val SAME_VIDEO_OVERLAP_THRESHOLD = 0.5
        private val TIMECODE_REGEX = Regex("""^\d{1,2}:\d{2}(:\d{2})?$""")
        private val COMPACT_NUMBER_REGEX = Regex("""^\d+([.,]\d+)?[KkMmBb]?$""")

        private val GENERIC_CHROME_LABELS = setOf(
            "like",
            "liked",
            "dislike",
            "comment",
            "comments",
            "share",
            "remix",
            "more",
            "more options",
            "follow",
            "following",
            "subscribe",
            "subscribed",
            "audio",
            "sound",
            "mute",
            "unmute",
            "pause",
            "play",
            "camera",
            "search",
            "reels",
            "shorts",
            "home",
            "back",
            "navigate up",
        )
    }
}
