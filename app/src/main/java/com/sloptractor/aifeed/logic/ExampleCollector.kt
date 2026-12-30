package com.sloptractor.aifeed.logic

/**
 * Decides which videos become training examples. A video without a verdict can only be judged once
 * it is left, so each call may return the example of the video before.
 */
class ExampleCollector(private val minWatchMs: Long) {

    private class OpenVideo(
        val shownAtMs: Long,
        var text: VideoText? = null,
        var isLabelledAi: Boolean = false,
        var isFlagged: Boolean = false,
    )

    private var open: OpenVideo? = null

    fun onVideo(nowMs: Long, isNewVideo: Boolean, text: VideoText?, match: RuleType?): LearningExample? {
        val finished = if (isNewVideo) onLeft(nowMs) else null
        if (isNewVideo) open = OpenVideo(shownAtMs = nowMs)
        open?.let {
            // The first caption, before the user expands it: the model judges the short form too.
            it.text = it.text ?: text
            it.isLabelledAi = it.isLabelledAi || match?.isPlatformLabel == true
            it.isFlagged = it.isFlagged || match != null
        }
        return finished
    }

    /** The user decided about the video on screen. */
    fun onVerdict(text: VideoText?, isAi: Boolean): LearningExample? {
        open = null
        return text?.let { LearningExample(if (isAi) ExampleSource.REPORTED else ExampleSource.NOT_AI, it) }
    }

    fun onLeft(nowMs: Long): LearningExample? {
        val video = open ?: return null
        open = null
        val text = video.text ?: return null
        return when {
            video.isLabelledAi -> LearningExample(ExampleSource.PLATFORM_LABEL, text)
            // Skip on a guess is not a verdict: learning from it would confirm the model's own guesses.
            video.isFlagged -> null
            // Swiped away at once: possibly recognised as AI without bothering to report.
            nowMs - video.shownAtMs < minWatchMs -> null
            else -> LearningExample(ExampleSource.WATCHED, text)
        }
    }

    /** Forgets the open video, for example when recording is turned off. */
    fun reset() {
        open = null
    }
}
