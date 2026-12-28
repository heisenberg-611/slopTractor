package com.sloptractor.aifeed.logic

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PillVisibilityTest {

    @Test
    fun modesDecideWhenThePillShows() {
        assertTrue(PillVisibility.ALWAYS.shouldShow(hasMatch = false))
        assertFalse(PillVisibility.MATCHES_ONLY.shouldShow(hasMatch = false))
        assertTrue(PillVisibility.MATCHES_ONLY.shouldShow(hasMatch = true))
        assertFalse(PillVisibility.HIDDEN.shouldShow(hasMatch = true))
    }

    @Test
    fun pauseEndsOnTimeAndSurvivesNoClockChange() {
        val now = 1_000_000L
        val until = now + PillVisibility.PAUSE_MS
        assertTrue(PillVisibility.isPaused(now, until))
        assertFalse(PillVisibility.isPaused(until, until))
        assertFalse(PillVisibility.isPaused(now - 1, until))
        assertFalse(PillVisibility.isPaused(now, 0))
    }
}
