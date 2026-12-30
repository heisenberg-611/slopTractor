package com.sloptractor.aifeed

import android.content.Context
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout

/**
 * Draws the pill while it changes between its small and wide form: one background that grows or
 * shrinks, with the old buttons fading out and the new ones fading in. Only a picture; it covers
 * both places and never changes its own size while animating.
 */
class PillMorphView(context: Context) : FrameLayout(context) {

    private val outgoing = LinearLayout(context)
    private val incoming = LinearLayout(context)
    private var shape: Drawable? = null
    private val start = RectF()
    private val end = RectF()
    private val current = RectF()
    private val outline = Path()
    private val cornerRadius = PillContent.CORNER_RADIUS_DP * resources.displayMetrics.density

    /** From 0, the old form, to 1, the new one. */
    var progress = 1f
        set(value) {
            field = value
            outgoing.alpha = (1f - value / FADE_OUT_END).coerceIn(0f, 1f)
            incoming.alpha = ((value - FADE_IN_START) / (1f - FADE_IN_START)).coerceIn(0f, 1f)
            invalidate()
        }

    init {
        // One texture, so that a see-through pill fades as a whole.
        setLayerType(View.LAYER_TYPE_HARDWARE, null)
        for (child in listOf(outgoing, incoming)) {
            val gravity = Gravity.TOP or Gravity.LEFT
            addView(child, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, gravity))
        }
    }

    fun setContent(content: PillContent, from: PillContent.Match?, to: PillContent.Match?) {
        content.fillWithoutBackground(outgoing, from)
        content.fillWithoutBackground(incoming, to)
        shape = content.createBackground()
        alpha = content.opacity
    }

    /** Places are on the display. */
    fun setPlaces(from: Rect, to: Rect) {
        val area = Rect(from).apply { union(to) }
        layoutParams = layoutParams.apply {
            width = area.width()
            height = area.height()
        }
        translationX = area.left.toFloat()
        translationY = area.top.toFloat()
        start.set(from)
        end.set(to)
        start.offset(-area.left.toFloat(), -area.top.toFloat())
        end.offset(-area.left.toFloat(), -area.top.toFloat())
        outgoing.translationX = start.left
        outgoing.translationY = start.top
        incoming.translationX = end.left
        incoming.translationY = end.top
    }

    override fun dispatchDraw(canvas: Canvas) {
        current.set(
            between(start.left, end.left),
            between(start.top, end.top),
            between(start.right, end.right),
            between(start.bottom, end.bottom),
        )
        shape?.let {
            it.setBounds(current.left.toInt(), current.top.toInt(), current.right.toInt(), current.bottom.toInt())
            it.draw(canvas)
        }
        val radius = minOf(cornerRadius, current.height() / 2)
        outline.rewind()
        outline.addRoundRect(current, radius, radius, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(outline)
        super.dispatchDraw(canvas)
        canvas.restore()
    }

    private fun between(from: Float, to: Float): Float = from + (to - from) * progress

    companion object {
        private const val FADE_OUT_END = 0.35f
        private const val FADE_IN_START = 0.3f
    }
}
