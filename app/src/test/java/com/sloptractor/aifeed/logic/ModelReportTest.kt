package com.sloptractor.aifeed.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelReportTest {

    private fun example(source: ExampleSource, creator: Int, caption: String) =
        LearningExample(source, VideoText(TargetApp.INSTAGRAM, "maker" + ('a' + creator % 26), "", caption))

    private val examples = List(40) { example(ExampleSource.REPORTED, it % 13, "castle number ${'a' + it % 26} midjourney #dream 🤖") } +
        List(120) { example(ExampleSource.WATCHED, 13 + it % 13, "my dog plays outside ${'a' + it % 26} today") }

    @Test
    fun strongestCluesAreTheTypicalWords() {
        val report = ModelReport.create(examples, base = null)
        val ai = report.aiClues.associateBy { it.name }
        assertTrue("${ai.keys}", ai.keys.containsAll(listOf("midjourney", "#dream", "🤖")))
        assertEquals(40, ai.getValue("midjourney").aiUses)
        assertEquals(0, ai.getValue("midjourney").otherUses)
        assertTrue(report.otherClues.any { it.name == "dog" })
        assertFalse("a creator's own name says nothing", report.aiClues.any { "username" in it.name })
        assertTrue(report.format().contains("PASSED"))
    }

    /** "wpc waj" and "aiart" have the same index. */
    @Test
    fun rareClueDoesNotTakeTheWeightOfACommonOne() {
        assertEquals(TextFeatures.indexOf("w:aiart"), TextFeatures.indexOf("b:wpc waj"))
        val ai = List(20) { example(ExampleSource.REPORTED, it, "castle in clouds aiart") }
        val other = List(20) { example(ExampleSource.WATCHED, it, "my dog plays outside") } +
            example(ExampleSource.WATCHED, 21, "wpc waj my dog")
        val report = ModelReport.create(ai + other, base = null)
        assertTrue(report.aiClues.any { it.name == "aiart" })
        assertFalse((report.aiClues + report.otherClues).any { it.name == "\"wpc waj\"" })
    }

    @Test
    fun fewExamplesAreReportedAsTooFew() {
        val few = examples.take(3) + examples.takeLast(3)
        assertTrue(ModelReport.create(few, base = null).format().contains("Not run"))
        assertTrue(ModelReport.create(emptyList(), base = null).aiClues.isEmpty())
    }

    @Test
    fun sevenQuickTapsAreNeeded() {
        val counter = TapCounter(needed = 7, maxPauseMs = 1000)
        assertEquals(listOf(6, 5, 4, 3, 2, 1, 0), List(7) { counter.onTap(it * 300L) })
        assertEquals("starts again", 6, counter.onTap(2200))
        assertEquals("a pause starts again", 6, counter.onTap(9000))
    }
}
