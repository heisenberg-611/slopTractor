package com.sloptractor.aifeed.logic

import kotlin.math.exp
import kotlin.math.sqrt

/** Logistic regression over [TextFeatures]: one weight per table position, 64 KB in memory. */
class TextModel(val bias: Float, val weights: FloatArray) {

    init {
        require(weights.size == TextFeatures.SIZE)
    }

    /** How much the words resemble known AI videos, from 0 to 1. */
    fun score(features: IntArray): Float {
        if (features.isEmpty()) return 0f
        var sum = 0f
        for (feature in features) sum += weights[feature]
        return sigmoid(bias + sum / sqrt(features.size.toFloat()))
    }

    companion object {
        fun sigmoid(value: Float): Float = 1f / (1f + exp(-value))
    }
}

/** A model together with the score from which a video is flagged. */
class CaptionClassifier(val model: TextModel, val threshold: Float) {

    fun looksLikeAi(video: VideoText): Boolean {
        val features = TextFeatures.extract(video) ?: return false
        return model.score(features) >= threshold
    }
}
