package com.sloptractor.aifeed.logic

/** The words a creator attached to a video: all that the caption model gets to see. */
data class VideoText(
    val app: TargetApp,
    val handle: String,
    val displayName: String,
    val caption: String,
)

/** Finds the caption of a Reel or the title of a Short among the visible nodes. */
object CaptionExtractor {

    private const val IG_FOLLOW = "Follow"
    // Shown alone on Reels without a visible caption. Known for English only.
    private const val IG_SEE_MORE = "See more"
    private const val YT_CHANNEL_PREFIX = "Go to channel "
    private const val YT_LIKE_BUTTON_PREFIX = "like this video"
    private const val MAX_CAPTION_CHARS = 2_000

    fun extract(app: TargetApp, nodes: List<NodeSnapshot>, handle: String): VideoText? {
        val caption = when (app) {
            TargetApp.INSTAGRAM -> instagramCaption(nodes, handle)
            TargetApp.YOUTUBE -> shortsTitle(nodes, handle)
        } ?: return null
        val displayName = if (app == TargetApp.INSTAGRAM) instagramDisplayName(nodes) else null
        return VideoText(app, handle, displayName.orEmpty(), caption.take(MAX_CAPTION_CHARS))
    }

    /** Instagram repeats the caption in both the text and the description of one node. */
    private fun instagramCaption(nodes: List<NodeSnapshot>, handle: String): String? =
        nodes.mapNotNull { it.repeatedText() }
            .filterNot { it.equals(handle, ignoreCase = true) || it == IG_SEE_MORE }
            .maxByOrNull { it.length }

    private fun instagramDisplayName(nodes: List<NodeSnapshot>): String? =
        nodes.firstNotNullOfOrNull { node ->
            node.contentDescription?.trim()
                ?.takeIf { node.text?.trim() == IG_FOLLOW && it.startsWith("$IG_FOLLOW ") }
                ?.removePrefix("$IG_FOLLOW ")
        }

    /**
     * YouTube also repeats the title in text and description, but does the same for the labels of
     * buttons: Subscribe, the AI label, a related video, sometimes the sound. Those come right after
     * a node that only has a description. The title stands alone, between the channel and the Like
     * button, and comes before a sound that also stands alone.
     */
    private fun shortsTitle(nodes: List<NodeSnapshot>, handle: String): String? {
        val channel = nodes.indexOfFirst { it.descriptionStartsWith(YT_CHANNEL_PREFIX) }
        if (channel < 0) return null
        for (index in channel + 1 until nodes.size) {
            val node = nodes[index]
            if (node.descriptionStartsWith(YT_LIKE_BUTTON_PREFIX)) return null
            val text = node.repeatedText() ?: continue
            val isButtonLabel = nodes[index - 1].let { it.text.isNullOrBlank() && !it.contentDescription.isNullOrBlank() }
            if (!isButtonLabel && CreatorHandleExtractor.normalizeHandle(text) != handle) return text
        }
        return null
    }

    private fun NodeSnapshot.repeatedText(): String? =
        text?.trim()?.takeIf { it.isNotEmpty() && it == contentDescription?.trim() }

    private fun NodeSnapshot.descriptionStartsWith(prefix: String): Boolean =
        contentDescription?.trim()?.startsWith(prefix, ignoreCase = true) == true
}
