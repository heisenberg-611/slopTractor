package com.sloptractor.aifeed.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PillPhysicsTest {

    /** Returns the seconds needed to come to rest and the furthest position reached. */
    private fun settle(framesPerSecond: Int): Pair<Float, Float> {
        val spring = Spring()
        spring.start(position = 0f, velocity = 0f, target = 800f)
        var seconds = 0f
        var furthest = 0f
        while (!spring.advance(1f / framesPerSecond)) {
            seconds += 1f / framesPerSecond
            furthest = maxOf(furthest, spring.position)
            check(seconds < 5f) { "Spring did not settle" }
        }
        assertEquals(800f, spring.position, 0f)
        return seconds to furthest
    }

    @Test
    fun springSettlesQuicklyWithASmallBounceAtAnyFrameRate() {
        for (framesPerSecond in listOf(60, 90, 120)) {
            val (seconds, furthest) = settle(framesPerSecond)
            assertTrue("took $seconds s", seconds < 0.8f)
            assertTrue("reached $furthest", furthest in 800f..840f)
        }
    }

    @Test
    fun longFrameDoesNotMakeTheSpringExplode() {
        val spring = Spring()
        spring.start(position = 0f, velocity = 0f, target = 100f)
        spring.advance(3f)
        assertTrue(spring.position in 0f..110f)
    }

    @Test
    fun slowReleaseGoesToTheNearerSide() {
        assertEquals(0, PillPhysics.restingSide(position = 300f, velocity = 0f, min = 0, max = 800))
        assertEquals(800, PillPhysics.restingSide(position = 500f, velocity = 0f, min = 0, max = 800))
    }

    @Test
    fun flickCarriesThePillToTheOtherSide() {
        assertEquals(800, PillPhysics.restingSide(position = 100f, velocity = 3000f, min = 0, max = 800))
        assertEquals(0, PillPhysics.restingSide(position = 700f, velocity = -3000f, min = 0, max = 800))
    }

    @Test
    fun verticalFlickStaysOnScreen() {
        assertEquals(700, PillPhysics.restingHeight(position = 400f, velocity = 2000f, min = 100, max = 2000))
        assertEquals(100, PillPhysics.restingHeight(position = 400f, velocity = -9000f, min = 100, max = 2000))
    }

    @Test
    fun smallPillReturnsToTheSideAfterTheWideOneWasDragged() {
        val screen = 1080
        val smallMax = 1080 - 12 - 400
        val wideMax = 1080 - 12 - 900
        for ((widePosition, smallExpected) in listOf(wideMax to smallMax, 12 to 12)) {
            val center = PillPhysics.centerToSave(widePosition, 900, 12, wideMax, previous = 0)
            assertEquals(smallExpected, PillPhysics.savedSide(center, screen, 12, smallMax))
        }
    }

    @Test
    fun pillAsWideAsTheScreenKeepsTheEarlierSide() {
        assertEquals(868, PillPhysics.centerToSave(12, 1056, 12, 12, previous = 868))
    }
}
