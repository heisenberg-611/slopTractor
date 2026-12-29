package com.sloptractor.aifeed.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class RuleMatchingAndBlocklistTest {

    private val userKeywords = listOf("AI-generated", "AI info", "altered or synthetic", "#aiart", "#sora")

    @Test
    fun matchesOfficialInstagramAiContentBadge() {
        val nodes = listOf(
            NodeSnapshot(text = "suri_suri0518", contentDescription = "", viewIdResourceName = null, className = null),
            NodeSnapshot(text = "", contentDescription = "AI content", viewIdResourceName = null, className = null),
        )
        val match = AiLabelMatcher.matchNodes(nodes, userKeywords)
        assertNotNull(match)
        assertEquals(RuleType.OFFICIAL_LABEL, match!!.ruleType)
        assertEquals("Labelled AI", match.overlayTitle)
        assertEquals("AI content", match.matchedRule)
    }

    @Test
    fun matchesOfficialInstagramAiProfileBadge() {
        val nodes = listOf(
            NodeSnapshot(text = "lunovxai.visuals", contentDescription = "", viewIdResourceName = null, className = null),
            NodeSnapshot(text = "", contentDescription = "AI-generated profile", viewIdResourceName = null, className = null),
        )
        val match = AiLabelMatcher.matchNodes(nodes, userKeywords)
        assertNotNull(match)
        assertEquals(RuleType.AI_PROFILE, match!!.ruleType)
        assertEquals("AI profile", match.overlayTitle)
        assertEquals("AI-generated profile", match.matchedRule)
    }

    @Test
    fun matchesOfficialYouTubeAiLabel() {
        val nodes = listOf(
            NodeSnapshot(text = "", contentDescription = "Go to channel @TechBuyingToday", viewIdResourceName = null, className = null),
            NodeSnapshot(text = "", contentDescription = "AI: Content was made with AI", viewIdResourceName = null, className = null),
        )
        val match = AiLabelMatcher.matchNodes(nodes, userKeywords)
        assertNotNull(match)
        assertEquals(RuleType.OFFICIAL_LABEL, match!!.ruleType)
        assertEquals("Labelled AI", match.overlayTitle)
        assertEquals("AI: Content was made with AI", match.matchedRule)
    }

    @Test
    fun captionSayingAiContentMustNotCountAsOfficialLabel() {
        // Instagram captions populate both text and contentDescription with the caption text.
        val igCaptionNodes = listOf(
            NodeSnapshot(text = "creator", contentDescription = "", viewIdResourceName = null, className = null),
            NodeSnapshot(text = "AI content", contentDescription = "AI content", viewIdResourceName = null, className = null),
        )

        // Without "AI content" in user keywords, it must not match at all.
        assertNull(AiLabelMatcher.matchNodes(igCaptionNodes, userKeywords))

        // Even if the user explicitly adds "AI content" as a keyword, it must classify as KEYWORD, not OFFICIAL_LABEL.
        val keywordMatch = AiLabelMatcher.matchNodes(igCaptionNodes, userKeywords + "AI content")
        assertNotNull(keywordMatch)
        assertNotEquals(RuleType.OFFICIAL_LABEL, keywordMatch!!.ruleType)
        assertEquals(RuleType.KEYWORD, keywordMatch.ruleType)
        assertEquals("Possibly AI", keywordMatch.overlayTitle)

        // A YouTube Short title containing "AI content" in a sentence must not match official exact rule.
        val ytTitleNodes = listOf(
            NodeSnapshot(
                text = "",
                contentDescription = "Why is there so much AI content on my feed?",
                viewIdResourceName = null,
                className = null,
            ),
        )
        assertNull(AiLabelMatcher.matchNodes(ytTitleNodes, userKeywords))
    }

    @Test
    fun matchesUserKeywordInCaptionOrTitleAsPossiblyAi() {
        val nodes = listOf(
            NodeSnapshot(
                text = "#AestheticEdit #AIArt #trending …",
                contentDescription = "#AestheticEdit #AIArt #trending …",
                viewIdResourceName = null,
                className = null,
            ),
        )
        val match = AiLabelMatcher.matchNodes(nodes, userKeywords)
        assertNotNull(match)
        assertEquals(RuleType.KEYWORD, match!!.ruleType)
        assertEquals("Possibly AI", match.overlayTitle)
        assertEquals("#aiart", match.matchedRule)
    }

    @Test
    fun officialLabelTakesPrecedenceOverKeyword() {
        val nodes = listOf(
            NodeSnapshot(text = "", contentDescription = "AI content", viewIdResourceName = null, className = null),
            NodeSnapshot(text = "Made with #sora", contentDescription = "Made with #sora", viewIdResourceName = null, className = null),
        )
        val match = AiLabelMatcher.matchNodes(nodes, userKeywords)
        assertNotNull(match)
        assertEquals(RuleType.OFFICIAL_LABEL, match!!.ruleType)
        assertEquals("Labelled AI", match.overlayTitle)
    }

    @Test
    fun extractsCreatorHandlesFromInstagramAndYouTubeNodes() {
        val igNormal = listOf(
            NodeSnapshot(text = "", contentDescription = "Profile picture of suri_suri0518", viewIdResourceName = null, className = null),
        )
        assertEquals("suri_suri0518", CreatorHandleExtractor.extractHandle(TargetApp.INSTAGRAM, igNormal))

        val igCollab = listOf(
            NodeSnapshot(text = "", contentDescription = "Profile picture of ayush007 and aashna02", viewIdResourceName = null, className = null),
        )
        assertEquals("ayush007", CreatorHandleExtractor.extractHandle(TargetApp.INSTAGRAM, igCollab))

        val igFallback = listOf(
            NodeSnapshot(text = "", contentDescription = "Reel by kelly630y. Double tap to play or pause.", viewIdResourceName = null, className = null),
        )
        assertEquals("kelly630y", CreatorHandleExtractor.extractHandle(TargetApp.INSTAGRAM, igFallback))

        val ytNormal = listOf(
            NodeSnapshot(text = "", contentDescription = "Go to channel @TechBuyingToday", viewIdResourceName = null, className = null),
        )
        assertEquals("techbuyingtoday", CreatorHandleExtractor.extractHandle(TargetApp.YOUTUBE, ytNormal))

        val ytFallback = listOf(
            NodeSnapshot(text = "", contentDescription = "@RitikRiyansh1", viewIdResourceName = null, className = null),
        )
        assertEquals("ritikriyansh1", CreatorHandleExtractor.extractHandle(TargetApp.YOUTUBE, ytFallback))
    }

    @Test
    fun flagsBlocklistedCreatorHandle() {
        val nodes = listOf(
            NodeSnapshot(text = "", contentDescription = "Profile picture of lofipixels.ai", viewIdResourceName = null, className = null),
            NodeSnapshot(text = "Calm evening vibes …", contentDescription = "Calm evening vibes …", viewIdResourceName = null, className = null),
        )
        val handle = CreatorHandleExtractor.extractHandle(TargetApp.INSTAGRAM, nodes)
        val match = AiLabelMatcher.matchNodes(
            nodes = nodes,
            keywords = userKeywords,
            creatorHandle = handle,
            blockedCreators = setOf("lofipixels.ai"),
        )
        assertNotNull(match)
        assertEquals(RuleType.BLOCKED_CREATOR, match!!.ruleType)
        assertEquals("Possibly AI", match.overlayTitle)
        assertEquals("Reported: @lofipixels.ai", match.ruleKey)
    }

    @Test
    fun retriggersIfSameContentComesAgainLater() {
        val tracker = VideoSessionTracker()

        val first = tracker.onVideoObserved(
            TargetApp.INSTAGRAM,
            listOf("@ai_creator", "AI content", "Cool sunset"),
        )!!
        tracker.markOverlayShownOrDismissed(first.videoId)

        // Still on the same video: must not retrigger.
        val stillSame = tracker.onVideoObserved(
            TargetApp.INSTAGRAM,
            listOf("@ai_creator", "AI content", "Cool sunset"),
        )!!
        assertEquals(true, stillSame.overlayAlreadyHandled)

        // Move to a different video.
        tracker.onVideoObserved(
            TargetApp.INSTAGRAM,
            listOf("@other_creator", "Funny cat video"),
        )

        // Same content comes up again later: must trigger again.
        val returned = tracker.onVideoObserved(
            TargetApp.INSTAGRAM,
            listOf("@ai_creator", "AI content", "Cool sunset"),
        )!!
        assertEquals(true, returned.isNewVideo)
        assertEquals(false, returned.overlayAlreadyHandled)
    }

    @Test
    fun recognisesMorpheYouTubePackageAndShortsIds() {
        val app = TargetApp.fromPackageName("app.morphe.android.youtube")
        assertEquals(TargetApp.YOUTUBE, app)

        val shortsNodes = listOf(
            NodeSnapshot(
                text = "",
                contentDescription = "AI: Content was made with AI",
                viewIdResourceName = "app.morphe.android.youtube:id/reel_metapanel",
                className = "android.view.ViewGroup",
            ),
        )
        assertEquals(true, FeedScreenDetector.isReelsOrShortsScreen(app!!, shortsNodes))
    }
}
