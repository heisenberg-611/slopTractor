package com.sloptractor.aifeed.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Node shapes come from an AIFEED log of Instagram 460.0.0.45.74 (English), with names changed.
 * Mid-swipe and collab cases are constructed.
 */
class CreatorLookupTest {

    private fun node(text: String, desc: String) =
        NodeSnapshot(text = text, contentDescription = desc, viewIdResourceName = null, className = null)

    private fun reel(owner: String, caption: String) = listOf(
        node("", "Turn sound off"),
        node("", "Profile picture of $owner"),
        node(owner, "$owner, Verified"),
        node(caption, caption),
        node("", "Like"),
        node("179", "Like number is 179. View likes"),
        node("", "Repost"),
        node("4", "Reposted 4 times"),
        node("", "Save"),
        node("", "Reel by $owner. Double tap to play or pause."),
        node("", "Reel by $owner. Double tap to play or pause."),
        node("", "Home"),
        node("", "Reels"),
        node("", "Message, 12 unread messages"),
        node("", "Search and explore"),
        node("", "Profile, updates"),
    )

    private fun find(nodes: List<NodeSnapshot>) = CreatorHandleExtractor.findCreator(TargetApp.INSTAGRAM, nodes)

    @Test
    fun reelOwnerWinsOverOtherProfilePictures() {
        val nodes = listOf(node("", "Profile picture of some.commenter")) + reel("real.owner", "Hi")
        assertEquals(CreatorLookup.Found("real.owner"), find(nodes))
    }

    @Test
    fun twoVisibleReelsAreAmbiguousInsteadOfGuessed() {
        assertEquals(CreatorLookup.Ambiguous, find(reel("one", "A") + reel("two", "B")))
        val shorts = listOf(node("", "Go to channel @One"), node("", "Go to channel @Two"))
        assertEquals(CreatorLookup.Ambiguous, CreatorHandleExtractor.findCreator(TargetApp.YOUTUBE, shorts))
    }

    @Test
    fun collabUsesTheFirstOwner() {
        assertEquals(CreatorLookup.Found("one"), find(listOf(node("", "Reel by one and two. Double tap to play or pause."))))
    }

    @Test
    fun noCreatorIsMissing() {
        assertEquals(CreatorLookup.Missing, find(listOf(node("", "Like"))))
    }

    @Test
    fun floatingCommentsAreNotMatchedAsCaption() {
        val nodes = listOf(
            node("", "viewer_1 commented: this is AI-generated"),
            node("this is AI-generated", ""),
        ) + reel("real.owner", "Sunset")
        val cleaned = FeedScreenDetector.withoutFloatingComments(nodes)
        assertNull(AiLabelMatcher.matchNodes(cleaned, AiLabelMatcher.DEFAULT_KEYWORDS))
        assertEquals(nodes.size - 2, cleaned.size)
    }

    @Test
    fun instagramChromeDoesNotMakeTwoReelsLookTheSame() {
        val tracker = VideoSessionTracker()
        tracker.onVideoObserved(TargetApp.INSTAGRAM, FeedScreenDetector.extractVisibleLabels(reel("one", "A cat")))
        val next = FeedScreenDetector.extractVisibleLabels(reel("two", "A dog"))
        assertTrue(tracker.onVideoObserved(TargetApp.INSTAGRAM, next)!!.isNewVideo)
    }
}
