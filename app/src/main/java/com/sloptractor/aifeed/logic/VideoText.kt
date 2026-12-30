package com.sloptractor.aifeed.logic

/** The words a creator attached to a video: all that the caption model gets to see. */
data class VideoText(
    val app: TargetApp,
    val handle: String,
    val displayName: String,
    val caption: String,
)

/** Finds the caption among the visible nodes. */
object CaptionExtractor {

    private const val IG_FOLLOW = "Follow"
    private const val MAX_CAPTION_CHARS = 2_000

    /**
     * Instagram repeats the caption in both the text and the description of one node.
     *
     * Returns null for YouTube: which node holds a Shorts title has not been seen in a real log
     * yet, and training on the wrong text would teach the model nonsense.
     */
    fun extract(app: TargetApp, nodes: List<NodeSnapshot>, handle: String): VideoText? {
        if (app != TargetApp.INSTAGRAM) return null
        val caption = nodes.asSequence()
            .mapNotNull { node -> node.text?.trim()?.takeIf { it == node.contentDescription?.trim() } }
            .filterNot { it.isEmpty() || it.equals(handle, ignoreCase = true) }
            .maxByOrNull { it.length }
            ?.take(MAX_CAPTION_CHARS)
            ?: return null
        val displayName = nodes.firstNotNullOfOrNull { node ->
            node.contentDescription?.trim()
                ?.takeIf { node.text?.trim() == IG_FOLLOW && it.startsWith("$IG_FOLLOW ") }
                ?.removePrefix("$IG_FOLLOW ")
        }
        return VideoText(app, handle, displayName.orEmpty(), caption)
    }
}
