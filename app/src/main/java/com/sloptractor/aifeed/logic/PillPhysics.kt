package com.sloptractor.aifeed.logic

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt

/** A damped spring along one axis, in pixels and seconds. */
class Spring(
    private val stiffness: Float = 520f,
    private val dampingRatio: Float = 0.78f,
) {
    var position = 0f
        private set
    var velocity = 0f
        private set
    var target = 0f

    fun start(position: Float, velocity: Float, target: Float) {
        this.position = position
        this.velocity = velocity
        this.target = target
    }

    /** Moves the spring forward by [seconds]. Returns true once it rests on the target. */
    fun advance(seconds: Float): Boolean {
        val damping = 2f * dampingRatio * sqrt(stiffness)
        // Small steps keep the result stable and independent of the frame rate.
        var remaining = seconds.coerceIn(0f, MAX_FRAME_SECONDS)
        while (remaining > 0f) {
            val step = minOf(remaining, STEP_SECONDS)
            velocity += (stiffness * (target - position) - damping * velocity) * step
            position += velocity * step
            remaining -= step
        }
        if (abs(target - position) < REST_DISTANCE_PX && abs(velocity) < REST_VELOCITY_PX) {
            position = target
            velocity = 0f
            return true
        }
        return false
    }

    companion object {
        private const val STEP_SECONDS = 0.002f
        private const val MAX_FRAME_SECONDS = 0.05f
        private const val REST_DISTANCE_PX = 0.5f
        private const val REST_VELOCITY_PX = 20f
    }
}

object PillPhysics {

    // How far ahead a flick carries the pill, as seconds of travel at release speed.
    private const val FLING_SECONDS = 0.15f

    /** The side ([min] or [max]) the pill should glide to, given where it was let go and how fast. */
    fun restingSide(position: Float, velocity: Float, min: Int, max: Int): Int {
        val landing = position + velocity * FLING_SECONDS
        return if (landing < (min + max) / 2f) min else max
    }

    /** Where a flick ends along the side, kept between [min] and [max]. */
    fun restingHeight(position: Float, velocity: Float, min: Int, max: Int): Int =
        (position + velocity * FLING_SECONDS).toInt().coerceIn(min, max)

    fun isWithin(dx: Float, dy: Float, radius: Float): Boolean = hypot(dx, dy) <= radius
}
