package com.sloptractor.aifeed.logic

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.random.Random

/** Result of testing on creators the model was not trained on. */
data class Evaluation(
    val threshold: Float,
    /** Share of AI examples that would be flagged. */
    val foundShare: Float,
    /** Share of other examples that would be flagged by mistake. */
    val wrongShare: Float,
)

sealed interface TrainingResult {
    /** More examples are needed before a test means anything. */
    data object NotEnoughExamples : TrainingResult

    /** Tested, and not good enough to show guesses. */
    data class NotReliable(val evaluation: Evaluation) : TrainingResult

    class Ready(val classifier: CaptionClassifier, val evaluation: Evaluation) : TrainingResult
}

/**
 * Trains [TextModel] from scratch on the stored examples. That takes a fraction of a second, so no
 * trained state is saved, and deleting an example really removes its influence.
 */
object ModelTrainer {

    const val MIN_AI_EXAMPLES = 30
    const val MIN_AI_CREATORS = 10
    const val MIN_OTHER_EXAMPLES = 100

    private const val FOLDS = 5
    private const val MAX_WRONG_SHARE = 0.02f
    private const val MIN_FOUND_SHARE = 0.2f
    private const val MIN_THRESHOLD = 0.5f

    private const val EPOCHS = 12
    private const val LEARNING_RATE = 0.5f
    private const val RANDOM_SEED = 7

    private class Sample(val features: IntArray, val isAi: Boolean, val weight: Float, val creator: String)

    /** [base] is the starting point, normally from the downloaded database. */
    fun train(examples: Collection<LearningExample>, base: TextModel?): TrainingResult {
        val samples = samplesOf(examples)
        val ai = samples.filter { it.isAi }
        val hasEnough = ai.size >= MIN_AI_EXAMPLES &&
            ai.distinctBy { it.creator }.size >= MIN_AI_CREATORS &&
            samples.size - ai.size >= MIN_OTHER_EXAMPLES
        if (!hasEnough) return TrainingResult.NotEnoughExamples

        val evaluation = evaluate(samples, base)
        if (evaluation.foundShare < MIN_FOUND_SHARE) return TrainingResult.NotReliable(evaluation)
        return TrainingResult.Ready(CaptionClassifier(fit(samples, base), evaluation.threshold), evaluation)
    }

    /** The model for a [ModelReport], however few examples there are. Null without both kinds. */
    fun fitForInspection(examples: Collection<LearningExample>, base: TextModel?): TextModel? {
        val samples = samplesOf(examples)
        return if (samples.any { it.isAi } && samples.any { !it.isAi }) fit(samples, base) else null
    }

    private fun samplesOf(examples: Collection<LearningExample>): List<Sample> =
        examples.mapNotNull { example ->
            TextFeatures.extract(example.video)?.let {
                Sample(it, example.source.isAi, example.source.weight, example.video.handle)
            }
        }

    /**
     * Scores every sample with a model that never saw its creator; otherwise the model could pass
     * by recognising creators instead of learning what AI captions look like.
     */
    private fun evaluate(samples: List<Sample>, base: TextModel?): Evaluation {
        val aiScores = ArrayList<Float>()
        val otherScores = ArrayList<Float>()
        val folds = samples.groupBy { Math.floorMod(it.creator.hashCode() * 31 + 17, FOLDS) }
        for ((fold, held) in folds) {
            val model = fit(folds.filterKeys { it != fold }.values.flatten(), base)
            for (sample in held) {
                (if (sample.isAi) aiScores else otherScores).add(model.score(sample.features))
            }
        }

        // The lowest threshold that keeps mistakes within the limit.
        otherScores.sortDescending()
        val allowedMistakes = (otherScores.size * MAX_WRONG_SHARE).toInt()
        val firstRefused = otherScores.getOrElse(allowedMistakes) { 0f }
        val threshold = max(MIN_THRESHOLD, Math.nextUp(firstRefused))
        return Evaluation(
            threshold = threshold,
            foundShare = aiScores.count { it >= threshold } / aiScores.size.toFloat(),
            wrongShare = otherScores.count { it >= threshold } / otherScores.size.toFloat(),
        )
    }

    /**
     * How differently AI and other examples use each feature; 0 for no difference. Scaling by this
     * lets training work with few examples, because common words barely move.
     *
     * Also 0 for a feature from a single creator, such as their name: it explains all their
     * examples perfectly, so training would lean on it instead of on words others use too.
     */
    private fun contrasts(samples: List<Sample>): FloatArray {
        val firstCreator = arrayOfNulls<String>(TextFeatures.SIZE)
        val isShared = BooleanArray(TextFeatures.SIZE)
        val aiUses = FloatArray(TextFeatures.SIZE) { 1f }
        val otherUses = FloatArray(TextFeatures.SIZE) { 1f }
        for (sample in samples) {
            val uses = if (sample.isAi) aiUses else otherUses
            for (feature in sample.features) {
                uses[feature] += 1f
                val creator = firstCreator[feature] ?: sample.creator.also { firstCreator[feature] = it }
                if (creator != sample.creator) isShared[feature] = true
            }
        }
        val aiTotal = samples.count { it.isAi } + 2f
        val otherTotal = samples.count { !it.isAi } + 2f
        return FloatArray(TextFeatures.SIZE) {
            if (isShared[it]) abs(ln((aiUses[it] / aiTotal) / (otherUses[it] / otherTotal))) else 0f
        }
    }

    /** AdaGrad. Both classes count equally, however many examples each has. */
    private fun fit(samples: List<Sample>, base: TextModel?): TextModel {
        val weights = base?.weights?.copyOf() ?: FloatArray(TextFeatures.SIZE)
        val contrasts = contrasts(samples)
        val squares = FloatArray(TextFeatures.SIZE) { 1f }
        var bias = base?.bias ?: 0f
        var biasSquares = 1f

        val aiTotal = samples.filter { it.isAi }.sumOf { it.weight.toDouble() }.toFloat()
        val otherTotal = samples.filterNot { it.isAi }.sumOf { it.weight.toDouble() }.toFloat()
        if (aiTotal == 0f || otherTotal == 0f) return TextModel(bias, weights)
        val aiFactor = samples.size / (2 * aiTotal)
        val otherFactor = samples.size / (2 * otherTotal)

        val order = samples.toMutableList()
        val random = Random(RANDOM_SEED)
        repeat(EPOCHS) {
            order.shuffle(random)
            for (sample in order) {
                val expected = if (sample.isAi) 1f else 0f
                val factor = sample.weight * (if (sample.isAi) aiFactor else otherFactor)
                var sum = 0f
                for (feature in sample.features) sum += weights[feature]
                val value = 1f / sqrt(sample.features.size.toFloat())
                val error = (TextModel.sigmoid(bias + sum * value) - expected) * factor
                for (feature in sample.features) {
                    val gradient = error * value * contrasts[feature]
                    squares[feature] += gradient * gradient
                    weights[feature] -= contrasts[feature] * LEARNING_RATE * gradient / sqrt(squares[feature])
                }
                biasSquares += error * error
                bias -= LEARNING_RATE * error / sqrt(biasSquares)
            }
        }
        return TextModel(bias, weights)
    }
}
