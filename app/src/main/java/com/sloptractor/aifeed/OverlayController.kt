package com.sloptractor.aifeed

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Manages a single compact, draggable TYPE_ACCESSIBILITY_OVERLAY pill:
 * - When there is no AI match: shows only a small "Report AI" button.
 * - When there is an AI match: shows the matched label + Skip, Keep, and Report AI
 *   in the same pill at the same position.
 */
class OverlayController(
    private val context: Context,
    private val positionStore: OverlayPositionStore = OverlayPositionStore(context),
) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var pillView: DraggablePillContainer? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private var currentMatch: MatchOverlayState? = null
    private var reportCallback: (() -> Unit)? = null

    private data class MatchOverlayState(
        val title: String,
        val matchedRule: String,
        val onSkip: () -> Unit,
        val onKeep: () -> Unit,
    )

    private data class SafeBounds(
        val screenWidth: Int,
        val screenHeight: Int,
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int,
    )

    /**
     * Shows the compact "Report AI" button (when no match banner is active) or updates
     * the Report AI action on the currently visible pill.
     */
    fun showReportOnly(onReportClick: () -> Unit) {
        reportCallback = onReportClick
        if (currentMatch != null || pillView != null) {
            // Already displaying the pill (either match or report-only); avoid flicker or interrupting drag.
            return
        }
        renderPill()
    }

    /**
     * Expands the single pill to display the AI match header + Skip, Keep, and Report AI.
     */
    fun showMatch(
        title: String,
        matchedRule: String,
        onSkip: () -> Unit,
        onKeep: () -> Unit,
        onReportClick: () -> Unit,
    ) {
        reportCallback = onReportClick
        currentMatch = MatchOverlayState(
            title = title,
            matchedRule = matchedRule,
            onSkip = onSkip,
            onKeep = onKeep,
        )
        renderPill()
    }

    /**
     * Clears the match state and collapses back to the small "Report AI" button if still on Reels/Shorts.
     */
    fun dismissMatch() {
        if (currentMatch == null) return
        currentMatch = null
        if (reportCallback != null) {
            renderPill()
        } else {
            dismissAll()
        }
    }

    fun dismissAll() {
        currentMatch = null
        reportCallback = null
        removeCurrentView()
    }

    private fun renderPill() {
        val match = currentMatch
        val root = DraggablePillContainer(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.argb(232, 24, 24, 28))
                cornerRadius = dp(28).toFloat()
                setStroke(dp(1), Color.argb(115, 255, 255, 255))
            }
            elevation = dp(8).toFloat()
        }

        if (match == null) {
            // Compact single "Report AI" button (>= 48dp touch target).
            root.setPadding(dp(4), dp(4), dp(4), dp(4))
            val reportBtn = makeActionButton(
                label = context.getString(R.string.pill_report),
                bgColor = Color.rgb(60, 64, 74),
                onClick = { reportCallback?.invoke() },
            ).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                )
            }
            root.addView(reportBtn)
        } else {
            // Compact match pill: header + Skip / Keep / Report AI row (>= 48dp targets, 8dp gaps).
            root.setPadding(dp(10), dp(8), dp(10), dp(8))

            val headerRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8), dp(2), dp(8), dp(8))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                )
            }

            val titleView = TextView(context).apply {
                text = match.title
                setTextColor(Color.WHITE)
                setTypeface(typeface, Typeface.BOLD)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                maxLines = 1
            }

            val ruleView = TextView(context).apply {
                text = context.getString(R.string.pill_rule, match.matchedRule)
                setTextColor(Color.rgb(255, 209, 102))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }

            headerRow.addView(titleView)
            headerRow.addView(ruleView)

            val buttonRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                )
            }

            val skipButton = makeActionButton(
                label = context.getString(R.string.pill_skip),
                bgColor = Color.rgb(214, 54, 69),
                onClick = {
                    val action = match.onSkip
                    dismissMatch()
                    action()
                },
            )

            val keepButton = makeActionButton(
                label = context.getString(R.string.pill_keep),
                bgColor = Color.rgb(72, 76, 86),
                onClick = {
                    val action = match.onKeep
                    dismissMatch()
                    action()
                },
            ).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply {
                    marginStart = dp(BUTTON_SPACING_DP)
                }
            }

            val reportButton = makeActionButton(
                label = context.getString(R.string.pill_report),
                bgColor = Color.rgb(52, 56, 66),
                onClick = { reportCallback?.invoke() },
            ).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply {
                    marginStart = dp(BUTTON_SPACING_DP)
                }
            }

            buttonRow.addView(skipButton)
            buttonRow.addView(keepButton)
            buttonRow.addView(reportButton)

            root.addView(headerRow)
            root.addView(buttonRow)
        }

        val bounds = computeSafeBounds()
        val measured = measurePill(root, bounds)
        val (initialX, initialY) = computeClampedTopLeft(
            pillWidth = measured.first,
            pillHeight = measured.second,
            bounds = bounds,
        )

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = initialX
            y = initialY
        }

        root.onDragDelta = { dx, dy ->
            val lp = layoutParams
            val v = pillView
            if (lp != null && v != null) {
                val safe = computeSafeBounds()
                val w = v.width.takeIf { it > 0 } ?: measured.first
                val h = v.height.takeIf { it > 0 } ?: measured.second
                val maxX = (safe.right - w).coerceAtLeast(safe.left)
                val maxY = (safe.bottom - h).coerceAtLeast(safe.top)
                lp.x = (lp.x + dx).coerceIn(safe.left, maxX)
                lp.y = (lp.y + dy).coerceIn(safe.top, maxY)
                runCatching { windowManager.updateViewLayout(v, lp) }
            }
        }

        root.onDragEnd = {
            val lp = layoutParams
            val v = pillView
            if (lp != null && v != null) {
                val w = v.width.takeIf { it > 0 } ?: measured.first
                val h = v.height.takeIf { it > 0 } ?: measured.second
                positionStore.save(
                    centerX = lp.x + w / 2,
                    centerY = lp.y + h / 2,
                )
            }
        }

        // Re-clamp once laid out with exact final dimensions.
        root.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            val lp = layoutParams ?: return@addOnLayoutChangeListener
            if (v.width <= 0 || v.height <= 0) return@addOnLayoutChangeListener
            val safe = computeSafeBounds()
            val maxX = (safe.right - v.width).coerceAtLeast(safe.left)
            val maxY = (safe.bottom - v.height).coerceAtLeast(safe.top)
            val clampedX = lp.x.coerceIn(safe.left, maxX)
            val clampedY = lp.y.coerceIn(safe.top, maxY)
            if (clampedX != lp.x || clampedY != lp.y) {
                lp.x = clampedX
                lp.y = clampedY
                runCatching { windowManager.updateViewLayout(v, lp) }
            }
        }

        removeCurrentView()
        runCatching {
            windowManager.addView(root, params)
            pillView = root
            layoutParams = params
        }
    }

    private fun removeCurrentView() {
        val view = pillView ?: return
        pillView = null
        layoutParams = null
        runCatching {
            windowManager.removeViewImmediate(view)
        }
    }

    private fun measurePill(view: View, bounds: SafeBounds): Pair<Int, Int> {
        val maxW = (bounds.right - bounds.left).coerceAtLeast(dp(MIN_TOUCH_TARGET_DP))
        val maxH = (bounds.bottom - bounds.top).coerceAtLeast(dp(MIN_TOUCH_TARGET_DP))
        view.measure(
            View.MeasureSpec.makeMeasureSpec(maxW, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(maxH, View.MeasureSpec.AT_MOST),
        )
        return view.measuredWidth to view.measuredHeight
    }

    private fun computeClampedTopLeft(
        pillWidth: Int,
        pillHeight: Int,
        bounds: SafeBounds,
    ): Pair<Int, Int> {
        val maxX = (bounds.right - pillWidth).coerceAtLeast(bounds.left)
        val maxY = (bounds.bottom - pillHeight).coerceAtLeast(bounds.top)

        val saved = positionStore.load()
        if (saved != null) {
            val x = (saved.centerX - pillWidth / 2).coerceIn(bounds.left, maxX)
            val y = (saved.centerY - pillHeight / 2).coerceIn(bounds.top, maxY)
            return x to y
        }

        // Default: right side (clear of the right-side like/comment/share column),
        // ~25% up from the bottom (clear of bottom nav bar & creator/caption row).
        val defaultRightEdge = bounds.screenWidth - dp(RIGHT_ACTION_COLUMN_CLEARANCE_DP)
        val defaultX = (defaultRightEdge - pillWidth).coerceIn(bounds.left, maxX)
        val targetCenterY = (bounds.screenHeight * DEFAULT_VERTICAL_CENTER_RATIO).roundToInt()
        val defaultY = (targetCenterY - pillHeight / 2).coerceIn(bounds.top, maxY)
        return defaultX to defaultY
    }

    private fun computeSafeBounds(): SafeBounds {
        val margin = dp(EDGE_MARGIN_DP)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windowManager.currentWindowMetrics
            val screenRect: Rect = metrics.bounds
            val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() or
                    WindowInsets.Type.displayCutout() or
                    WindowInsets.Type.systemGestures(),
            )
            val left = (insets.left + margin).coerceAtLeast(dp(GESTURE_EDGE_FALLBACK_DP))
            val right = (screenRect.width() - insets.right - margin)
                .coerceAtMost(screenRect.width() - dp(GESTURE_EDGE_FALLBACK_DP))
            val top = insets.top + margin
            val bottom = screenRect.height() - insets.bottom - margin
            return SafeBounds(
                screenWidth = screenRect.width(),
                screenHeight = screenRect.height(),
                left = left,
                top = top,
                right = right.coerceAtLeast(left),
                bottom = bottom.coerceAtLeast(top),
            )
        }

        val dm = context.resources.displayMetrics
        val gestureSide = dp(GESTURE_EDGE_FALLBACK_DP)
        return SafeBounds(
            screenWidth = dm.widthPixels,
            screenHeight = dm.heightPixels,
            left = gestureSide,
            top = dp(36),
            right = (dm.widthPixels - gestureSide).coerceAtLeast(gestureSide),
            bottom = (dm.heightPixels - dp(56)).coerceAtLeast(dp(36)),
        )
    }

    private fun makeActionButton(
        label: String,
        bgColor: Int,
        onClick: () -> Unit,
    ): Button = Button(context).apply {
        text = label
        isAllCaps = false
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        val minTarget = dp(MIN_TOUCH_TARGET_DP)
        minWidth = minTarget
        minimumWidth = minTarget
        minHeight = minTarget
        minimumHeight = minTarget
        setPadding(dp(12), dp(8), dp(12), dp(8))
        val shape = GradientDrawable().apply {
            setColor(bgColor)
            cornerRadius = dp(24).toFloat()
        }
        background = RippleDrawable(ColorStateList.valueOf(Color.argb(80, 255, 255, 255)), shape, null)
        stateListAnimator = null
        setOnClickListener { onClick() }
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics,
        ).toInt()

    /**
     * Container that lets the user drag the pill from anywhere on it while preserving
     * normal button clicks when movement stays below touchSlop.
     */
    private class DraggablePillContainer(context: Context) : LinearLayout(context) {
        private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        private var downRawX = 0f
        private var downRawY = 0f
        private var lastRawX = 0f
        private var lastRawY = 0f
        private var dragging = false

        var onDragDelta: ((dx: Int, dy: Int) -> Unit)? = null
        var onDragEnd: (() -> Unit)? = null

        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = ev.rawX
                    downRawY = ev.rawY
                    lastRawX = ev.rawX
                    lastRawY = ev.rawY
                    dragging = false
                    return false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.rawX - downRawX
                    val dy = ev.rawY - downRawY
                    if (abs(dx) > touchSlop || abs(dy) > touchSlop) {
                        dragging = true
                        lastRawX = ev.rawX
                        lastRawY = ev.rawY
                        return true
                    }
                    return false
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    dragging = false
                    return false
                }
            }
            return false
        }

        override fun onTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = ev.rawX
                    downRawY = ev.rawY
                    lastRawX = ev.rawX
                    lastRawY = ev.rawY
                    dragging = false
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.rawX - lastRawX
                    val dy = ev.rawY - lastRawY
                    if (!dragging && (abs(ev.rawX - downRawX) > touchSlop || abs(ev.rawY - downRawY) > touchSlop)) {
                        dragging = true
                    }
                    if (dragging) {
                        lastRawX = ev.rawX
                        lastRawY = ev.rawY
                        onDragDelta?.invoke(dx.roundToInt(), dy.roundToInt())
                    }
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (dragging) {
                        dragging = false
                        onDragEnd?.invoke()
                    }
                    return true
                }
            }
            return super.onTouchEvent(ev)
        }
    }

    companion object {
        private const val MIN_TOUCH_TARGET_DP = 48
        private const val BUTTON_SPACING_DP = 8
        private const val EDGE_MARGIN_DP = 8
        private const val GESTURE_EDGE_FALLBACK_DP = 20
        // Leaves room for Instagram Reels / YouTube Shorts right-side Like/Comment/Share column.
        private const val RIGHT_ACTION_COLUMN_CLEARANCE_DP = 68
        // ~25% up from the bottom of the screen.
        private const val DEFAULT_VERTICAL_CENTER_RATIO = 0.75f
    }
}
