package com.sloptractor.aifeed

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View

/** The X at the bottom of the screen that hides the pill when it is dropped there. */
class DismissTargetView(context: Context) : View(context) {

    private val density = resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(190, 20, 20, 24) }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 2 * density
    }

    // Drawn values, animated between hidden (0), shown (1) and active (ACTIVE_SCALE).
    private var circleScale = 0f
        set(value) {
            field = value
            invalidate()
        }
    private var animator: ValueAnimator? = null

    init {
        visibility = INVISIBLE
    }

    fun show(visible: Boolean) {
        if (visible) visibility = VISIBLE
        animateTo(if (visible) 1f else 0f)
    }

    fun setActive(active: Boolean) {
        fill.color = if (active) Color.argb(230, 200, 40, 56) else Color.argb(190, 20, 20, 24)
        animateTo(if (active) ACTIVE_SCALE else 1f)
    }

    override fun onDraw(canvas: Canvas) {
        val centerX = width / 2f
        val centerY = height / 2f
        val radius = RADIUS_DP * density * circleScale
        val arm = ARM_DP * density * circleScale
        canvas.drawCircle(centerX, centerY, radius, fill)
        canvas.drawCircle(centerX, centerY, radius, stroke)
        canvas.drawLine(centerX - arm, centerY - arm, centerX + arm, centerY + arm, stroke)
        canvas.drawLine(centerX - arm, centerY + arm, centerX + arm, centerY - arm, stroke)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        animator?.cancel()
    }

    private fun animateTo(scale: Float) {
        animator?.cancel()
        animator = ValueAnimator.ofFloat(circleScale, scale).apply {
            duration = DURATION_MS
            addUpdateListener {
                circleScale = it.animatedValue as Float
                // Growing also starts at 0, and must not hide the target it is about to show.
                if (scale == 0f && circleScale == 0f) visibility = INVISIBLE
            }
            start()
        }
    }

    companion object {
        private const val RADIUS_DP = 30f
        private const val ARM_DP = 9f
        private const val ACTIVE_SCALE = 1.45f
        private const val DURATION_MS = 160L
    }
}
