package com.sloptractor.aifeed.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class DiagnosticLogFormatTest {

    @Test
    fun rangeIncludesBothEnds() {
        val line = DiagnosticLogFormat.encode(1000, "hello")
        assertTrue(DiagnosticLogFormat.isInRange(line, 1000, 1000))
        assertFalse(DiagnosticLogFormat.isInRange(line, 1001, 2000))
        assertFalse(DiagnosticLogFormat.isInRange(line, 0, 999))
    }

    @Test
    fun damagedLinesAreSkipped() {
        assertFalse(DiagnosticLogFormat.isInRange("", 0, Long.MAX_VALUE))
        assertFalse(DiagnosticLogFormat.isInRange("cut off line", 0, Long.MAX_VALUE))
    }

    @Test
    fun multilineTextStaysOnOneLineAndTabsSurvive() {
        val line = DiagnosticLogFormat.encode(0, "a\r\nb\tc")
        assertFalse(line.contains('\n'))
        assertEquals(
            "1970-01-01 06:00:00.000 +0600  a\\nb\tc",
            DiagnosticLogFormat.toReadable(line, ZoneId.of("Asia/Dhaka")),
        )
    }

    @Test
    fun feedViewIdsAreListedWithoutScreenText() {
        val nodes = listOf(
            NodeSnapshot("private text", "private", "com.instagram.android:id/clips_tab", null),
            NodeSnapshot("other", null, "com.instagram.android:id/row_feed", null),
        )
        assertEquals(listOf("clips_tab"), FeedScreenDetector.feedRelatedIds(nodes))
    }
}
