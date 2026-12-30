package com.sloptractor.aifeed

import android.content.Context
import android.graphics.Point
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout

/**
 * Content of a display-sized window that never takes touches. While the pill moves, [pill] is drawn
 * here in place of the real one. Moving a view inside a window is done by the GPU in step with the
 * display; moving a window goes through the system process and lags behind the finger.
 */
class PillDragLayer(context: Context, private val dismissTargetSize: Int) : FrameLayout(context) {

    /** Looks exactly like the pill in the touchable window. */
    val pill = LinearLayout(context)

    /** Shown instead of [pill] while it changes between small and wide. */
    val morph = PillMorphView(context)
    private val dismissTarget = DismissTargetView(context)
    private val hide = Runnable { visibility = INVISIBLE }

    init {
        visibility = INVISIBLE
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        addView(dismissTarget, LayoutParams(dismissTargetSize, dismissTargetSize))
        pill.visibility = INVISIBLE
        // Drawn once into a texture, then only moved, scaled and faded.
        pill.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        addView(pill, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        morph.visibility = INVISIBLE
        addView(morph, LayoutParams(0, 0, Gravity.TOP or Gravity.LEFT))
    }

    /** Gets the window ready while the finger is down, so that a drag can start without a gap. */
    fun prepare() {
        removeCallbacks(hide)
        visibility = VISIBLE
    }

    fun setPillVisible(visible: Boolean) {
        pill.visibility = if (visible) VISIBLE else INVISIBLE
    }

    fun setMorphVisible(visible: Boolean) {
        morph.visibility = if (visible) VISIBLE else INVISIBLE
    }

    fun movePill(x: Float, y: Float) {
        pill.translationX = x
        pill.translationY = y
    }

    fun showDismissTarget(visible: Boolean, center: Point) {
        dismissTarget.translationX = center.x - dismissTargetSize / 2f
        dismissTarget.translationY = center.y - dismissTargetSize / 2f
        dismissTarget.show(visible)
    }

    fun setDismissTargetActive(active: Boolean) = dismissTarget.setActive(active)

    fun hideAfter(delayMs: Long) {
        removeCallbacks(hide)
        postDelayed(hide, delayMs)
    }
}
