package com.sloptractor.aifeed.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Node order and shapes come from an in-app log of 58 Shorts (Morphe YouTube 21.35.448, English),
 * with names and titles changed.
 */
class ShortsTitleTest {

    private fun described(desc: String) = NodeSnapshot("", desc, null, null)
    private fun repeated(text: String) = NodeSnapshot(text, text, null, null)
    private fun textOnly(text: String) = NodeSnapshot(text, "", null, null)
    private fun button(desc: String, label: String = desc) = listOf(described(desc), repeated(label))

    private val before = listOf(described("Clear Screen"), textOnly("Clear Screen"))
    private val channel = listOf(described("Go to channel @Some.Maker"), repeated("@Some.Maker"))
    private val after = button("like this video along with 13 thousand other people", "13K") +
        button("View 58 comments", "58") + button("Share this video", "Share") + described("Home")

    private fun title(nodes: List<NodeSnapshot>) =
        CaptionExtractor.extract(TargetApp.YOUTUBE, nodes, "some.maker")?.caption

    @Test
    fun plainTitleWithLinkedHashtags() {
        val nodes = before + channel + repeated("Clean it #short\u200b") + textOnly("#short") + after
        assertEquals("Clean it #short\u200b", title(nodes))
    }

    @Test
    fun labelsOfButtonsAreNotTheTitle() {
        val nodes = before + channel.take(1) + channel.drop(1) + button("Subscribe to Some Maker.", "Subscribe") +
            repeated("Rats in the pantry") + button("AI: Content was made with AI", "AI") +
            button("A related video with a much longer title than this one") + repeated("Song · Artist") + after
        assertEquals("Rats in the pantry", title(nodes))
    }

    @Test
    fun officialArtistChannelHasAnExtraDescription() {
        val nodes = before + channel.take(1) + described("@Some.Maker, Official Artist Channel") +
            channel.drop(1) + repeated("He woke up happy") + after
        assertEquals("He woke up happy", title(nodes))
    }

    /** From the same log, Instagram 460.0.0.45.74. */
    @Test
    fun seeMoreButtonIsNotAReelsCaption() {
        val nodes = listOf(described("Profile picture of some.maker"), textOnly("some.maker"), repeated("See more"))
        assertNull(CaptionExtractor.extract(TargetApp.INSTAGRAM, nodes, "some.maker"))
    }

    @Test
    fun missingTitleIsNotGuessed() {
        assertNull(title(before + channel + button("AI: Content was made with AI", "AI") + after))
        assertNull(title(before + channel + after + repeated("Title of the next Short")))
        assertNull(title(before + repeated("No channel here") + after))
    }
}
