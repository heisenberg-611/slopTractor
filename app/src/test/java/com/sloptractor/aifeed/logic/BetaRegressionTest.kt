package com.sloptractor.aifeed.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regression tests for bugs found after the 0.1 beta. */
class BetaRegressionTest {

    private fun descNode(desc: String) =
        NodeSnapshot(text = "", contentDescription = desc, viewIdResourceName = null, className = null)

    @Test
    fun keywordsDoNotMatchInsideOtherWords() {
        val texts = listOf("Best Thai content creators", "Dubai information desk")
        assertNull(AiLabelMatcher.findMatch(texts, AiLabelMatcher.DEFAULT_KEYWORDS))
    }

    @Test
    fun keywordStillMatchesAtALaterWordStart() {
        assertEquals("AI content", AiLabelMatcher.findMatch(listOf("Thai content or AI content?"), listOf("AI content")))
        assertEquals("#aiart", AiLabelMatcher.findMatch(listOf("cool#AIArtist"), listOf("#aiart")))
    }

    @Test
    fun keywordMatchesNextToScriptsWithoutSpaces() {
        assertEquals("AI content", AiLabelMatcher.findMatch(listOf("これはAI contentです"), listOf("AI content")))
        assertEquals("生成", AiLabelMatcher.findMatch(listOf("AI生成動画"), listOf("生成")))
    }

    @Test
    fun officialContentLabelOutranksEarlierProfileLabel() {
        val nodes = listOf(descNode("AI-generated profile"), descNode("AI content"))
        assertEquals(RuleType.OFFICIAL_LABEL, AiLabelMatcher.matchNodes(nodes, emptyList())?.ruleType)
    }

    @Test
    fun reelByFallbackKeepsDotsInHandle() {
        val dotted = listOf(descNode("Reel by lofipixels.ai. Double tap to play or pause."))
        assertEquals("lofipixels.ai", CreatorHandleExtractor.extractHandle(TargetApp.INSTAGRAM, dotted))
        val atEnd = listOf(descNode("Sponsored Reel by a.b_c."))
        assertEquals("a.b_c", CreatorHandleExtractor.extractHandle(TargetApp.INSTAGRAM, atEnd))
    }

    @Test
    fun differentCreatorIsNewVideoEvenWhenChromeDominates() {
        val chrome = listOf("Create", "Notifications", "Subscriptions", "You")
        val tracker = VideoSessionTracker()
        val first = tracker.onVideoObserved(TargetApp.YOUTUBE, chrome + "First title", "one")!!
        tracker.markOverlayShownOrDismissed(first.videoId)

        val second = tracker.onVideoObserved(TargetApp.YOUTUBE, chrome + "Second title", "two")!!
        assertTrue(second.isNewVideo)
        assertFalse(second.overlayAlreadyHandled)
    }

    @Test
    fun midSwipeScanDoesNotMergeVideosWhenHandlesAreUnknown() {
        val a = listOf("alpha caption", "alpha song")
        val b = listOf("beta caption", "beta song")
        val tracker = VideoSessionTracker()
        tracker.onVideoObserved(TargetApp.INSTAGRAM, a)
        tracker.onVideoObserved(TargetApp.INSTAGRAM, a + b)
        assertTrue(tracker.onVideoObserved(TargetApp.INSTAGRAM, b)!!.isNewVideo)
    }

    @Test
    fun handleLoadingLateOrDisappearingKeepsTheSameVideo() {
        val labels = listOf("caption", "song")
        val tracker = VideoSessionTracker()
        tracker.onVideoObserved(TargetApp.INSTAGRAM, labels, null)
        assertFalse(tracker.onVideoObserved(TargetApp.INSTAGRAM, labels, "one")!!.isNewVideo)
        assertFalse(tracker.onVideoObserved(TargetApp.INSTAGRAM, labels, null)!!.isNewVideo)
        assertTrue(tracker.onVideoObserved(TargetApp.INSTAGRAM, labels, "two")!!.isNewVideo)
    }

    @Test
    fun continuousEventsCannotStarveTheScan() {
        val throttle = ScanThrottle(debounceMs = 350, maxWaitMs = 800, hardLimitMs = 3000)
        assertEquals(350, throttle.onEvent(nowMs = 1000, isScroll = false))
        assertEquals(350, throttle.onEvent(nowMs = 1150, isScroll = false))
        assertEquals(200, throttle.onEvent(nowMs = 1600, isScroll = false))
        assertEquals(0, throttle.onEvent(nowMs = 1900, isScroll = false))
        throttle.reset()
        assertEquals(350, throttle.onEvent(nowMs = 2000, isScroll = false))
    }

    @Test
    fun scrollingPostponesTheScanUpToTheHardLimit() {
        val throttle = ScanThrottle(debounceMs = 350, maxWaitMs = 800, hardLimitMs = 3000)
        throttle.onEvent(nowMs = 0, isScroll = false)
        assertEquals(350, throttle.onEvent(nowMs = 750, isScroll = true))
        assertEquals(350, throttle.onEvent(nowMs = 1000, isScroll = false))
        assertEquals(100, throttle.onEvent(nowMs = 2900, isScroll = true))
    }
}
