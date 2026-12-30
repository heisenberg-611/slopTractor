package com.sloptractor.aifeed.logic

import java.util.Locale

/** A word or other sign in captions, and how the examples use it. */
data class Clue(val name: String, val weight: Float, val aiUses: Int, val otherUses: Int)

/**
 * What a developer needs to judge the caption model. The app's developer screen and the database
 * tool show the same text, so that their results can be compared.
 */
class ModelReport(
    private val examplesBySource: Map<ExampleSource, Int>,
    private val tooShort: Int,
    private val aiCreators: Int,
    private val result: TrainingResult,
    val aiClues: List<Clue>,
    val otherClues: List<Clue>,
) {
    fun format(): String = buildString {
        val aiCount = examplesBySource.filterKeys { it.isAi }.values.sum()
        val otherCount = examplesBySource.values.sum() - aiCount
        appendLine("Examples: $aiCount AI from $aiCreators creators, $otherCount other")
        for (source in ExampleSource.entries) appendLine("  ${source.name}: ${examplesBySource[source] ?: 0}")
        appendLine("  Too short, not used: $tooShort")
        appendLine()
        appendLine("Test on creators it had not seen:")
        when (result) {
            TrainingResult.NotEnoughExamples -> appendLine(
                "  Not run. Needs ${ModelTrainer.MIN_AI_EXAMPLES} AI from ${ModelTrainer.MIN_AI_CREATORS} " +
                    "creators and ${ModelTrainer.MIN_OTHER_EXAMPLES} other.",
            )
            is TrainingResult.NotReliable -> appendTest("NOT RELIABLE, stays silent", result.evaluation)
            is TrainingResult.Ready -> appendTest("PASSED", result.evaluation)
        }
        appendClues("Count most towards AI", aiClues)
        appendClues("Count most towards not AI", otherClues)
        if (result == TrainingResult.NotEnoughExamples && aiClues.isNotEmpty()) {
            appendLine()
            appendLine("Too few examples: these words are mostly chance.")
        }
    }.trimEnd()

    private fun StringBuilder.appendTest(verdict: String, evaluation: Evaluation) {
        appendLine("  $verdict")
        appendLine("  AI found: ${percent(evaluation.foundShare)}")
        appendLine("  Wrongly flagged: ${percent(evaluation.wrongShare)}")
        appendLine("  Flags from score: ${"%.2f".format(Locale.ROOT, evaluation.threshold)}")
    }

    private fun StringBuilder.appendClues(title: String, clues: List<Clue>) {
        if (clues.isEmpty()) return
        appendLine()
        appendLine("$title (weight, uses in AI / other):")
        for (clue in clues) {
            appendLine("  ${"%+.2f".format(Locale.ROOT, clue.weight)}  ${clue.name}  (${clue.aiUses} / ${clue.otherUses})")
        }
    }

    private fun percent(share: Float): String = "%.1f%%".format(Locale.ROOT, share * 100)

    companion object {
        private const val CLUES_PER_SIDE = 15

        /** Trains like the app does, without changing the model in use. */
        fun create(examples: Collection<LearningExample>, base: TextModel?): ModelReport {
            val usable = examples.filter { it.isUsable() }
            val clues = ModelTrainer.fitForInspection(usable, base)?.let { cluesOf(usable, it) }.orEmpty()
            return ModelReport(
                examplesBySource = usable.groupingBy { it.source }.eachCount(),
                tooShort = examples.size - usable.size,
                aiCreators = usable.filter { it.source.isAi }.distinctBy { it.video.handle }.size,
                result = ModelTrainer.train(examples, base),
                aiClues = clues.filter { it.weight > 0 }.sortedByDescending { it.weight }.take(CLUES_PER_SIDE),
                otherClues = clues.filter { it.weight < 0 }.sortedBy { it.weight }.take(CLUES_PER_SIDE),
            )
        }

        private fun cluesOf(examples: List<LearningExample>, model: TextModel): List<Clue> {
            class Uses(var ai: Int = 0, var other: Int = 0)

            val uses = HashMap<String, Uses>()
            for (example in examples) {
                for (name in TextFeatures.names(example.video).toSet()) {
                    val count = uses.getOrPut(name) { Uses() }
                    if (example.source.isAi) count.ai++ else count.other++
                }
            }
            // Names can share an index, and with it a weight that comes from the common one.
            val mostUsed = uses.entries.groupBy { TextFeatures.indexOf(it.key) }
                .values.map { sharing -> sharing.maxBy { it.value.ai + it.value.other } }
            return mostUsed.map { (name, count) ->
                Clue(TextFeatures.readable(name), model.weights[TextFeatures.indexOf(name)], count.ai, count.other)
            }
        }
    }
}
