package com.sloptractor.aifeed

import android.graphics.Point
import android.graphics.Rect
import android.view.Choreographer
import com.sloptractor.aifeed.logic.PillPhysics
import com.sloptractor.aifeed.logic.Spring

/**
 * Moves the pill like a chat head: it follows the finger, glides to a side when let go, and is
 * pulled in by the dismiss target. Positions are the pill's top-left corner on the display.
 */
class PillDrag(private val host: Host) {

    interface Host {
        val x: Float
        val y: Float

        /** Where the pill's top-left corner may rest. */
        fun restingArea(): Rect

        /** Top-left corner that centres the pill on the dismiss target. */
        fun dismissPosition(): Point
        fun moveTo(x: Float, y: Float)

        /** The pill may start moving soon. */
        fun onTouchDown()

        /** The pill starts moving. */
        fun onLifted()

        /** The pill is at rest, or was only tapped. */
        fun onLanded()
        fun showDismissTarget(visible: Boolean)
        fun onCapturedChanged(captured: Boolean)
        fun onRestingPlaceChosen(x: Int, y: Int)
        fun onDismissed()
    }

    private val choreographer = Choreographer.getInstance()
    private val springX = Spring()
    private val springY = Spring()
    private var lastFrameNanos = 0L

    private var area = Rect()
    private var dismissAt = Point()
    private var startX = 0f
    private var startY = 0f
    private var isCaptured = false
    private var isDragging = false
    private var wasCaughtMidGlide = false

    /** Whether the pill is moving on its own. */
    var isAnimating = false
        private set

    private val frameCallback = Choreographer.FrameCallback { onFrame(it) }

    /** Stops a glide under the finger, as when catching a chat head. */
    fun onTouchDown() {
        wasCaughtMidGlide = isAnimating
        stop()
        host.onTouchDown()
    }

    /** The finger was lifted without dragging. */
    fun onTap() {
        if (wasCaughtMidGlide) glideToSide(0f, 0f) else host.onLanded()
    }

    fun onDragStart() {
        area = host.restingArea()
        dismissAt = host.dismissPosition()
        startX = host.x
        startY = host.y
        isCaptured = false
        isDragging = true
        host.onLifted()
        host.showDismissTarget(true)
    }

    fun onDrag(totalDx: Float, totalDy: Float, captureRadius: Float) {
        val x = (startX + totalDx).coerceIn(area.left.toFloat(), area.right.toFloat())
        val y = (startY + totalDy).coerceIn(area.top.toFloat(), area.bottom.toFloat())

        val captured = PillPhysics.isWithin(x - dismissAt.x, y - dismissAt.y, captureRadius)
        if (captured != isCaptured) {
            isCaptured = captured
            host.onCapturedChanged(captured)
            // Spring between the finger and the target instead of jumping.
            if (!isAnimating) animate(0f, 0f)
        }

        // Once the pill has caught up with the finger, hold it there directly.
        val catchUpRadius = captureRadius * CATCH_UP_FRACTION
        if (isAnimating && !captured && PillPhysics.isWithin(springX.position - x, springY.position - y, catchUpRadius)) {
            stop()
        }

        if (isAnimating) {
            springX.target = if (captured) dismissAt.x.toFloat() else x
            springY.target = if (captured) dismissAt.y.toFloat() else y
        } else if (!captured) {
            host.moveTo(x, y)
        }
    }

    fun onDragEnd(velocityX: Float, velocityY: Float) {
        isDragging = false
        host.showDismissTarget(false)
        if (isCaptured) {
            stop()
            host.onDismissed()
        } else {
            glideToSide(velocityX, velocityY)
        }
    }

    fun stop() {
        isAnimating = false
        choreographer.removeFrameCallback(frameCallback)
    }

    private fun glideToSide(velocityX: Float, velocityY: Float) {
        area = host.restingArea()
        val x = PillPhysics.restingSide(host.x, velocityX, area.left, area.right)
        val y = PillPhysics.restingHeight(host.y, velocityY, area.top, area.bottom)
        // Remembered now, so the place is right even if the pill is removed mid-glide.
        host.onRestingPlaceChosen(x, y)
        animate(velocityX, velocityY)
        springX.target = x.toFloat()
        springY.target = y.toFloat()
    }

    private fun animate(velocityX: Float, velocityY: Float) {
        springX.start(host.x, velocityX, host.x)
        springY.start(host.y, velocityY, host.y)
        lastFrameNanos = 0L
        if (!isAnimating) {
            isAnimating = true
            choreographer.postFrameCallback(frameCallback)
        }
    }

    private fun onFrame(frameNanos: Long) {
        if (!isAnimating) return
        val seconds = if (lastFrameNanos == 0L) DEFAULT_FRAME_SECONDS else (frameNanos - lastFrameNanos) / 1e9f
        lastFrameNanos = frameNanos

        val isXResting = springX.advance(seconds)
        val isYResting = springY.advance(seconds)
        host.moveTo(springX.position, springY.position)
        if (isXResting && isYResting) {
            isAnimating = false
            // At rest on the dismiss target the finger is still down.
            if (!isCaptured && !isDragging) host.onLanded()
        } else {
            choreographer.postFrameCallback(frameCallback)
        }
    }

    companion object {
        private const val CATCH_UP_FRACTION = 0.12f
        private const val DEFAULT_FRAME_SECONDS = 1f / 120
    }
}
