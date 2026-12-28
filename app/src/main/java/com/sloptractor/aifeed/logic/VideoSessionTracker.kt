package com.sloptractor.aifeed.logic

/**
 * Tracks the currently playing video on Reels/Shorts so that:
 * 1. Each new video is logged once while active.
 * 2. The overlay (or auto-skip) never triggers twice while staying on the same video,
 *    even if minor UI elements change.
 * 3. If the user leaves a video and the same content comes up again later, it is treated
 *    as a fresh appearance and can be flagged/skipped again.
 *
 * Two different creator handles always mean two different videos. Otherwise videos are told apart
 * by how much their visible labels overlap.
 */
class VideoSessionTracker {

    private var currentApp: TargetApp? = null
    private var currentVideoId: String? = null
    private var currentCreatorHandle: String? = null
    private var firstLabels: Set<String> = emptySet()
    private var allLabels: MutableSet<String> = LinkedHashSet()
    private var currentVideoHandled: Boolean = false

    data class UpdateResult(
        val videoId: String,
        val isNewVideo: Boolean,
        val overlayAlreadyHandled: Boolean,
    )

    fun onVideoObserved(
        app: TargetApp,
        labels: List<String>,
        creatorHandle: String? = null,
    ): UpdateResult? {
        val distinctive = extractDistinctiveLabels(labels)
        if (distinctive.isEmpty()) return null

        val isSameVideo = currentApp == app &&
            currentVideoId != null &&
            isSameVideoContent(distinctive, creatorHandle)

        if (isSameVideo) {
            allLabels.addAll(distinctive)
            currentCreatorHandle = creatorHandle ?: currentCreatorHandle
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
        currentCreatorHandle = creatorHandle
        firstLabels = distinctive
        allLabels = LinkedHashSet(distinctive)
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
        currentCreatorHandle = null
        firstLabels = emptySet()
        allLabels = LinkedHashSet()
        currentVideoHandled = false
    }

    private fun isSameVideoContent(incoming: Set<String>, incomingHandle: String?): Boolean {
        val knownHandle = currentCreatorHandle
        if (knownHandle == null || incomingHandle == null) {
            // Compare with the first scan only. A scan taken mid-swipe also contains the next
            // video's labels, so comparing with everything seen would merge the two videos.
            return hasHighOverlap(firstLabels, incoming)
        }
        return knownHandle == incomingHandle && hasHighOverlap(allLabels, incoming)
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
        return COUNTER_REGEX.matches(label)
    }

    companion object {
        private const val SAME_VIDEO_OVERLAP_THRESHOLD = 0.5
        private val TIMECODE_REGEX = Regex("""^\d{1,2}:\d{2}(:\d{2})?$""")
        private val COMPACT_NUMBER_REGEX = Regex("""^\d+([.,]\d+)*[KkMmBb]?$""")

        // "Like number is 179. View likes", "Reposted 4 times", "Message, 12 unread messages".
        private val COUNTER_REGEX = Regex(
            """^(\w+ number is \d.*|Reposted \d+ times?|Message, .*|Profile, .*)$""",
            RegexOption.IGNORE_CASE,
        )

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
            "likes",
            "view likes",
            "repost",
            "save",
            "seekbar",
            "turn sound on",
            "turn sound off",
            "interested",
            "not interested",
            "message",
            "profile",
            "search and explore",
        )
    }
}
