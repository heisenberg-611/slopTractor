package com.sloptractor.aifeed.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiLabelMatcherTest {

    @Test
    fun matchesDefaultKeywordsCaseInsensitively() {
        val defaults = AiLabelMatcher.DEFAULT_KEYWORDS

        assertEquals("AI-generated", AiLabelMatcher.findMatch(listOf("This clip is ai-generated content"), defaults))
        assertEquals("AI-generated", AiLabelMatcher.findMatch(listOf("AI-generated profile"), defaults))
        assertEquals("AI content", AiLabelMatcher.findMatch(listOf("AI content"), defaults))
        assertEquals(
            "Content was made with AI",
            AiLabelMatcher.findMatch(listOf("AI: Content was made with AI"), defaults),
        )
        assertEquals("AI info", AiLabelMatcher.findMatch(listOf("Creator added AI INFO label"), defaults))
        assertEquals(
            "altered or synthetic",
            AiLabelMatcher.findMatch(listOf("Altered or Synthetic Content"), defaults),
        )
        assertEquals("#aiart", AiLabelMatcher.findMatch(listOf("Check out my #AIArt today"), defaults))
        assertEquals("#sora", AiLabelMatcher.findMatch(listOf("Made with #SORA"), defaults))
    }

    @Test
    fun doesNotFalsePositiveOnTranslateWithAiChrome() {
        assertNull(
            AiLabelMatcher.findMatch(
                texts = listOf("Translate with AI", "Follow", "Like"),
                keywords = AiLabelMatcher.DEFAULT_KEYWORDS,
            ),
        )
    }

    @Test
    fun returnsNullWhenNoKeywordMatches() {
        val result = AiLabelMatcher.findMatch(
            texts = listOf("Cooking pasta at home", "Original audio", "Subscribe"),
            keywords = AiLabelMatcher.DEFAULT_KEYWORDS,
        )
        assertNull(result)
    }

    @Test
    fun ignoresBlankKeywordsAndBlankTexts() {
        val result = AiLabelMatcher.findMatch(
            texts = listOf("", "   ", "Normal video"),
            keywords = listOf("", "   ", "AI info"),
        )
        assertNull(result)
    }

    @Test
    fun parseKeywordsTrimsDropsBlanksAndDeduplicatesCaseInsensitively() {
        val parsed = AiLabelMatcher.parseKeywords(
            """
                AI-generated
                
                  #sora  
                ai-generated
                #AIART
                #aiart
            """.trimIndent(),
        )
        assertEquals(listOf("AI-generated", "#sora", "#AIART"), parsed)
    }

    @Test
    fun supportsCustomUserKeywords() {
        val custom = AiLabelMatcher.parseKeywords("midjourney\nrunway gen-3")
        assertEquals(
            "runway gen-3",
            AiLabelMatcher.findMatch(listOf("Generated with Runway Gen-3 Alpha"), custom),
        )
    }
}

class FeedScreenDetectorTest {

    @Test
    fun detectsInstagramReelsButNotHomeFeed() {
        val homeNodes = listOf(
            NodeSnapshot("Instagram", null, "com.instagram.android:id/title_logo", "android.widget.ImageView"),
            NodeSnapshot(null, "Reels", "com.instagram.android:id/clips_tab", "android.widget.FrameLayout"),
        )
        assertFalse(FeedScreenDetector.isReelsOrShortsScreen(TargetApp.INSTAGRAM, homeNodes))

        val reelsNodes = listOf(
            NodeSnapshot("AI info", "AI info", "com.instagram.android:id/clips_attribution_label", "android.widget.TextView"),
            NodeSnapshot(null, "Like", "com.instagram.android:id/clips_like_button", "android.widget.ImageView"),
        )
        assertTrue(FeedScreenDetector.isReelsOrShortsScreen(TargetApp.INSTAGRAM, reelsNodes))
    }

    @Test
    fun detectsYouTubeShortsButNotRegularWatchOrHome() {
        val homeNodes = listOf(
            NodeSnapshot("Home", null, "com.google.android.youtube:id/pivot_bar", "android.view.ViewGroup"),
            NodeSnapshot("Shorts", "Shorts", "com.google.android.youtube:id/tab_shorts", "android.widget.Button"),
        )
        assertFalse(FeedScreenDetector.isReelsOrShortsScreen(TargetApp.YOUTUBE, homeNodes))

        val shortsNodes = listOf(
            NodeSnapshot("Altered or synthetic", null, "com.google.android.youtube:id/reel_metapanel", "android.widget.TextView"),
            NodeSnapshot(null, "Like", "com.google.android.youtube:id/reel_like_button", "android.widget.ImageView"),
        )
        assertTrue(FeedScreenDetector.isReelsOrShortsScreen(TargetApp.YOUTUBE, shortsNodes))
    }

    @Test
    fun extractVisibleLabelsCollectsBothTextAndContentDescriptionWithoutDuplicates() {
        val nodes = listOf(
            NodeSnapshot("AI info", "AI info", null, null),
            NodeSnapshot("Caption text", "More caption info", null, null),
            NodeSnapshot("   ", null, null, null),
        )
        assertEquals(
            listOf("AI info", "Caption text", "More caption info"),
            FeedScreenDetector.extractVisibleLabels(nodes),
        )
    }
}

class VideoSessionTrackerTest {

    @Test
    fun logsOnceAndNeverRepeatsOverlayForSameVideo() {
        val tracker = VideoSessionTracker()

        val first = tracker.onVideoObserved(
            TargetApp.INSTAGRAM,
            listOf("@creator_one", "Sunset over ocean", "Like", "Comment", "0:03"),
        )!!
        assertTrue(first.isNewVideo)
        assertFalse(first.overlayAlreadyHandled)

        // Late-loading AI badge arrives on the same video.
        val second = tracker.onVideoObserved(
            TargetApp.INSTAGRAM,
            listOf("@creator_one", "Sunset over ocean", "AI info", "Like", "Comment", "0:05"),
        )!!
        assertFalse(second.isNewVideo)
        assertFalse(second.overlayAlreadyHandled)
        assertEquals(first.videoId, second.videoId)

        // Overlay shown / dismissed for this video.
        tracker.markOverlayShownOrDismissed(second.videoId)

        // Subsequent UI change on the same video must report overlayAlreadyHandled = true.
        val third = tracker.onVideoObserved(
            TargetApp.INSTAGRAM,
            listOf("@creator_one", "Sunset over ocean", "AI info", "12.4K", "Like"),
        )!!
        assertFalse(third.isNewVideo)
        assertTrue(third.overlayAlreadyHandled)

        // Swiping to a different video starts a fresh video session.
        val nextVideo = tracker.onVideoObserved(
            TargetApp.INSTAGRAM,
            listOf("@creator_two", "Robot cooking #sora", "Like", "Comment"),
        )!!
        assertTrue(nextVideo.isNewVideo)
        assertFalse(nextVideo.overlayAlreadyHandled)
    }
}
