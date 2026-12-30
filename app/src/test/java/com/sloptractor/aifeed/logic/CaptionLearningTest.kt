package com.sloptractor.aifeed.logic

import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The captions are invented. These tests show that learning works, not how accurate it is on real videos. */
class CaptionLearningTest {

    private fun video(handle: String, caption: String) = VideoText(TargetApp.INSTAGRAM, handle, "", caption)

    private val common = List(300) { "word" + ('a' + it % 26) + ('a' + it / 26) }
    private val typicalOfAi = listOf("prompt", "midjourney", "generated", "surreal", "#aivideo", "veo")

    private fun examples(ai: Int, other: Int, random: Random, hint: (Boolean) -> String?) =
        List(ai + other) { index ->
            val isAi = index < ai
            val words = List(10) { common[random.nextInt(common.size)] } + listOfNotNull(hint(isAi))
            LearningExample(
                source = if (isAi) ExampleSource.REPORTED else ExampleSource.WATCHED,
                video = video("creator${'a' + index % 20}x${if (isAi) "p" else "q"}", words.shuffled(random).joinToString(" ")),
            )
        }

    @Test
    fun learnsWordsThatAreTypicalOfAiVideos() {
        val random = Random(1)
        val result = ModelTrainer.train(
            examples(100, 300, random) { isAi -> if (isAi) typicalOfAi.random(random) else null },
            base = null,
        )
        val ready = result as TrainingResult.Ready
        println("Invented captions: ${ready.evaluation}")
        assertTrue("found ${ready.evaluation.foundShare}", ready.evaluation.foundShare > 0.7f)
        assertTrue(ready.evaluation.wrongShare <= 0.02f)
        assertTrue(ready.classifier.looksLikeAi(video("new", "surreal midjourney prompt veo")))
        assertFalse(ready.classifier.looksLikeAi(video("new", common.take(8).joinToString(" "))))
    }

    @Test
    fun staysSilentWhenCaptionsSayNothingAboutAi() {
        val result = ModelTrainer.train(examples(150, 300, Random(2)) { null }, base = null)
        assertTrue("$result", result is TrainingResult.NotReliable)
    }

    @Test
    fun recognisingCreatorsDoesNotCountAsLearning() {
        val examples = List(400) { index ->
            val isAi = index < 150
            val name = "maker" + ('a' + index % 25) + (if (isAi) "one" else "two") + ('a' + index % 25)
            LearningExample(
                if (isAi) ExampleSource.REPORTED else ExampleSource.WATCHED,
                video(name, "$name posts again " + common[Random(index).nextInt(common.size)]),
            )
        }
        assertTrue(ModelTrainer.train(examples, base = null) is TrainingResult.NotReliable)
    }

    @Test
    fun needsEnoughExamplesAndCreators() {
        val random = Random(3)
        val few = examples(29, 300, random) { if (it) "midjourney" else null }
        assertEquals(TrainingResult.NotEnoughExamples, ModelTrainer.train(few, base = null))
        val oneCreator = examples(100, 300, random) { if (it) "midjourney" else null }
            .map { if (it.source.isAi) it.copy(video = it.video.copy(handle = "same")) else it }
        assertEquals(TrainingResult.NotEnoughExamples, ModelTrainer.train(oneCreator, base = null))
    }

    @Test
    fun trainingAFullStoreIsFast() {
        val random = Random(4)
        val size = ExampleBook.MAX_PER_SIDE
        val full = examples(size, size, random) { if (it) typicalOfAi.random(random) else null }
        val startNs = System.nanoTime()
        ModelTrainer.train(full, base = null)
        val trainMs = (System.nanoTime() - startNs) / 1_000_000
        val classifier = CaptionClassifier(TextModel(0f, FloatArray(TextFeatures.SIZE)), 0.9f)
        val scoreStartNs = System.nanoTime()
        full.forEach { classifier.looksLikeAi(it.video) }
        val scoreUs = (System.nanoTime() - scoreStartNs) / 1_000 / full.size
        println("Training on ${full.size} examples incl. test: $trainMs ms; judging one caption: $scoreUs us")
        assertTrue("$trainMs ms", trainMs < 5_000)
    }

    @Test
    fun featuresSeeThroughStylingAndHandleOtherScripts() {
        val plain = TextFeatures.extract(video("a", "Made with AI tools"))
        assertArrayEquals(plain, TextFeatures.extract(video("a", "𝓜𝓪𝓭𝓮 𝔀𝓲𝓽𝓱 𝗔𝗜 𝘁𝗼𝗼𝗹𝘀")))
        assertNull(TextFeatures.extract(video("a", "… …")))
        assertNotNull(TextFeatures.extract(video("a", "এটি এআই দিয়ে তৈরি")))
        val japanese = TextFeatures.extract(video("a", "人工知能で作った動画"))!!.toSet()
        val shared = TextFeatures.extract(video("a", "この人工知能すごい"))!!.count { it in japanese }
        assertTrue("$shared", shared >= 4)
    }

    @Test
    fun captionIsTheNodeWithEqualTextAndDescription() {
        fun node(text: String, desc: String) = NodeSnapshot(text, desc, null, null)
        // Shape from an AIFEED log of Instagram 460.0.0.45.74 (English), names and caption changed.
        val nodes = listOf(
            node("", "Profile picture of some.maker"),
            node("some.maker", "some.maker"),
            node("", "someone · a song"),
            node("Follow", "Follow Some Maker | AI Art"),
            node("A castle in the clouds …", "A castle in the clouds …"),
            node("313", "Comment number is 313. View comments"),
            node("Not interested", ""),
        )
        assertEquals(
            VideoText(TargetApp.INSTAGRAM, "some.maker", "Some Maker | AI Art", "A castle in the clouds …"),
            CaptionExtractor.extract(TargetApp.INSTAGRAM, nodes, "some.maker"),
        )
        assertNull(CaptionExtractor.extract(TargetApp.YOUTUBE, nodes, "some.maker"))
        assertNull(CaptionExtractor.extract(TargetApp.INSTAGRAM, nodes.take(4), "some.maker"))
    }

    @Test
    fun collectorTurnsBehaviourIntoExamples() {
        val a = video("a", "caption a")
        val b = video("b", "caption b")
        val collector = ExampleCollector(minWatchMs = 3000)

        assertNull(collector.onVideo(0, isNewVideo = true, text = null, match = null))
        assertNull(collector.onVideo(200, isNewVideo = false, text = a, match = null))
        assertEquals(LearningExample(ExampleSource.WATCHED, a), collector.onVideo(5000, true, b, null))
        assertNull("left too soon", collector.onLeft(6000))

        collector.onVideo(0, true, a, RuleType.CAPTION_MODEL)
        assertNull("a guess is not a verdict", collector.onLeft(9000))

        collector.onVideo(0, true, a, RuleType.OFFICIAL_LABEL)
        assertEquals(LearningExample(ExampleSource.PLATFORM_LABEL, a), collector.onLeft(100))

        collector.onVideo(0, true, a, null)
        assertEquals(LearningExample(ExampleSource.REPORTED, a), collector.onVerdict(a, isAi = true))
        assertNull("counted once", collector.onLeft(9000))
    }

    @Test
    fun strongerVerdictsWinAndReportsCleanUpWatchedVideos() {
        val book = ExampleBook(maxPerSide = 2)
        val a = video("a", "caption number one")
        assertTrue(book.add(LearningExample(ExampleSource.WATCHED, a)))
        assertTrue(book.add(LearningExample(ExampleSource.NOT_AI, a)))
        assertFalse(book.add(LearningExample(ExampleSource.WATCHED, a)))

        book.add(LearningExample(ExampleSource.WATCHED, video("b", "caption number one")))
        book.add(LearningExample(ExampleSource.REPORTED, video("b", "caption number two")))
        assertEquals(1, book.aiCount)
        assertEquals("watched video of the reported creator is gone", 1, book.otherCount)

        repeat(5) { book.add(LearningExample(ExampleSource.WATCHED, video("c$it", "some other caption"))) }
        assertEquals(2, book.otherCount)
        assertTrue("the user's verdict is kept", book.all.any { it.source == ExampleSource.NOT_AI })
    }

    @Test
    fun notAiWithdrawsEarlierReportsOfThatCreator() {
        val book = ExampleBook()
        book.add(LearningExample(ExampleSource.REPORTED, video("a", "caption number one")))
        book.add(LearningExample(ExampleSource.REPORTED, video("b", "caption number one")))
        book.add(LearningExample(ExampleSource.NOT_AI, video("a", "caption number two")))
        assertEquals(1, book.aiCount)
        assertEquals(1, book.otherCount)
    }

    @Test
    fun examplesSurviveStorage() {
        val example = LearningExample(ExampleSource.REPORTED, video("a.b", "line\none\ttab \\n back\\slash 🤖"))
        assertFalse(example.encode().contains('\n'))
        assertEquals(example, LearningExample.decode(example.encode()))
        assertNull(LearningExample.decode("REPORTED\tINSTAGRAM"))
        assertNull(LearningExample.decode("WHAT\tINSTAGRAM\ta\t\tb"))
    }
}
