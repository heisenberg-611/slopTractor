package com.sloptractor.aifeed

import android.content.Context
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.LinearLayout
import kotlin.math.abs

/**
 * Turns touches into drags while keeping normal button taps when the finger barely moves.
 * The visible pill is [content]; scaling a child works reliably, scaling a window's root does not.
 */
class PillContainer(context: Context) : FrameLayout(context) {

    val content = LinearLayout(context)

    /** The picture of the pill shown while it moves; it shrinks and grows with [content]. */
    var mirror: View? = null

    /** Set once the pill's window exists. */
    var drag: PillDrag? = null

    /** While the pill changes its form, a touch could hit a button that was not there a moment ago. */
    var ignoresTouches = false
    private var isIgnoringGesture = false

    /** True from finger down to finger up, including before the movement counts as a drag. */
    var isTouched = false
        private set

    private val configuration = ViewConfiguration.get(context)
    private val touchSlop = configuration.scaledTouchSlop
    private val maxVelocity = configuration.scaledMaximumFlingVelocity.toFloat()
    private val captureRadius = CAPTURE_RADIUS_DP * resources.displayMetrics.density
    private var velocityTracker: VelocityTracker? = null
    private var downRawX = 0f
    private var downRawY = 0f
    private var dragging = false

    init {
        addView(content, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
    }

    fun setCaptured(captured: Boolean) {
        scaleTo(if (captured) CAPTURED_SCALE else PRESSED_SCALE)
        if (captured) performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) isIgnoringGesture = ignoresTouches
        if (isIgnoringGesture) return true
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                isTouched = true
                dragging = false
                downRawX = ev.rawX
                downRawY = ev.rawY
                velocityTracker?.recycle()
                velocityTracker = VelocityTracker.obtain()
                scaleTo(PRESSED_SCALE)
                drag?.onTouchDown()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isTouched = false
                scaleTo(1f)
                if (!dragging) drag?.onTap()
            }
        }
        trackVelocity(ev)
        return super.dispatchTouchEvent(ev)
    }

    /** Takes the gesture over from the buttons once it is a drag. */
    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_MOVE) startDragIfMoved(ev)
        return dragging
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                startDragIfMoved(ev)
                if (dragging) drag?.onDrag(ev.rawX - downRawX, ev.rawY - downRawY, captureRadius)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (dragging) {
                dragging = false
                val tracker = velocityTracker
                tracker?.computeCurrentVelocity(1000, maxVelocity)
                drag?.onDragEnd(tracker?.xVelocity ?: 0f, tracker?.yVelocity ?: 0f)
            }
        }
        return true
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        velocityTracker?.recycle()
        velocityTracker = null
    }

    /** Measures in display coordinates: the window moves with the finger, so local ones barely change. */
    private fun trackVelocity(ev: MotionEvent) {
        val onDisplay = MotionEvent.obtain(ev)
        onDisplay.offsetLocation(ev.rawX - ev.x, ev.rawY - ev.y)
        velocityTracker?.addMovement(onDisplay)
        onDisplay.recycle()
    }

    private fun startDragIfMoved(ev: MotionEvent) {
        if (dragging) return
        if (abs(ev.rawX - downRawX) <= touchSlop && abs(ev.rawY - downRawY) <= touchSlop) return
        dragging = true
        // Start from here, so the pill does not jump by the slop distance.
        downRawX = ev.rawX
        downRawY = ev.rawY
        drag?.onDragStart()
    }

    private fun scaleTo(scale: Float) {
        for (view in listOfNotNull(content, mirror)) {
            view.animate().scaleX(scale).scaleY(scale).setDuration(SCALE_DURATION_MS).start()
        }
    }

    companion object {
        private const val CAPTURE_RADIUS_DP = 88f
        private const val PRESSED_SCALE = 0.94f
        private const val CAPTURED_SCALE = 0.6f
        private const val SCALE_DURATION_MS = 120L
    }
}
