package com.sloptractor.aifeed

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.os.Build
import android.util.TypedValue
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.animation.PathInterpolator
import android.widget.LinearLayout
import android.widget.Toast
import android.window.SurfaceSyncGroup
import com.sloptractor.aifeed.logic.PillPhysics
import kotlin.math.roundToInt

/**
 * Manages a single compact, draggable TYPE_ACCESSIBILITY_OVERLAY pill:
 * - When there is no AI match: shows only a small "Report AI" button.
 * - When there is an AI match: shows the matched label + Skip, Keep, and Report AI
 *   in the same pill at the same position.
 * - The user can hide it or restyle it (see [PillSettingsStore]). Detection keeps running either way.
 */
class OverlayController(
    private val context: Context,
    private val positionStore: OverlayPositionStore = OverlayPositionStore(context),
    private val settings: PillSettingsStore = PillSettingsStore(context),
) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var pillView: PillContainer? = null
    private var pillParams: WindowManager.LayoutParams? = null
    private var dragLayer: PillDragLayer? = null

    /** What the pill on screen shows; null for the small one. */
    private var shownMatch: PillContent.Match? = null

    /** Where the picture left by [leaveForSwipe] is, while there is no touchable pill. */
    private var picturePlace: Rect? = null

    private var morphAnimator: ValueAnimator? = null

    /** Jumps to the end of a running change of form. Null when none is running. */
    private var completeMorph: (() -> Unit)? = null

    // Raised to make the waiting steps of a cancelled change of form do nothing.
    private var morphGeneration = 0

    private var currentMatch: MatchOverlayState? = null
    private var reportCallback: (() -> Unit)? = null

    private data class MatchOverlayState(
        val title: String,
        val matchedRule: String,
        val isGuess: Boolean,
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

    /** Whether the pill is being touched or gliding. Reading the screen then would make it stutter. */
    val isBusy: Boolean
        get() = isMoving || completeMorph != null

    private val isMoving: Boolean
        get() = pillView?.isTouched == true || pillView?.drag?.isAnimating == true

    /**
     * Shows the compact "Report AI" button (when no match banner is active) or updates
     * the Report AI action on the currently visible pill.
     */
    fun showReportOnly(onReportClick: () -> Unit) {
        reportCallback = onReportClick
        if (pillView != null) {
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
        isGuess: Boolean,
        onSkip: () -> Unit,
        onKeep: () -> Unit,
        onReportClick: () -> Unit,
    ) {
        reportCallback = onReportClick
        currentMatch = MatchOverlayState(
            title = title,
            matchedRule = matchedRule,
            isGuess = isGuess,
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

    /** The new video's creator is not known yet. The picture left by [leaveForSwipe] may stay. */
    fun dismissUntilCreatorIsKnown() {
        if (picturePlace == null) dismissAll()
    }

    fun dismissAll() {
        currentMatch = null
        reportCallback = null
        removeCurrentView()
    }

    /**
     * Clears the way for a swipe: nothing touchable is left when this returns. A picture of the
     * small pill stays until the next video's pill takes over, so that it does not blink.
     */
    fun leaveForSwipe() {
        completeMorph?.invoke()
        currentMatch = null
        reportCallback = null
        val layer = dragLayer
        val from = currentPlace()
        if (layer == null || from == null || !isPillAllowed()) {
            removeCurrentView()
            return
        }

        val content = PillContent(context, settings.style)
        val to = placeFor(content, match = null)
        layer.morph.setContent(content, from = shownMatch, to = null)
        layer.morph.setPlaces(from, to)
        val isShrinking = shownMatch != null
        layer.morph.progress = if (isShrinking) 0f else 1f
        layer.prepare()
        layer.setPillVisible(false)
        layer.setMorphVisible(true)
        removePill()
        shownMatch = null
        picturePlace = to
        if (isShrinking) {
            completeMorph = {
                morphAnimator?.cancel()
                layer.morph.progress = 1f
                completeMorph = null
            }
            animateMorph(layer, SHRINK_DURATION_MS) { completeMorph = null }
        }
        // In case no pill follows, for example because the creator is not recognised.
        layer.postDelayed({ if (picturePlace === to) removeCurrentView() }, PICTURE_TIMEOUT_MS)
    }

    private fun isPillAllowed(): Boolean =
        !settings.isPaused() && settings.visibility.shouldShow(hasMatch = currentMatch != null)

    private fun pause() {
        settings.pause()
        removeCurrentView()
        Toast.makeText(context, R.string.pill_paused_toast, Toast.LENGTH_LONG).show()
    }

    private fun renderPill() {
        completeMorph?.invoke()
        if (!isPillAllowed()) {
            removeCurrentView()
            return
        }

        val state = currentMatch
        val match = state?.let { PillContent.Match(it.title, it.matchedRule, it.isGuess) }
        val content = PillContent(context, settings.style)
        val actions = PillContent.Actions(
            // The service moves on to the next video, see [leaveForSwipe].
            onSkip = { state?.onSkip?.invoke() },
            onKeep = {
                dismissMatch()
                state?.onKeep?.invoke()
            },
            onReport = { reportCallback?.invoke() },
            onHide = ::pause,
        )
        val from = currentPlace()
        val to = placeFor(content, match)
        val layer = dragLayer ?: addLayer()
        val existing = pillView
        val root = existing ?: PillContainer(context)
        val fill = {
            content.fill(root.content, match, actions)
            content.fill(layer.pill, match, PillContent.Actions())
        }

        if (from != null) {
            layer.morph.setContent(content, from = shownMatch, to = match)
            layer.morph.setPlaces(from, to)
            layer.morph.progress = 0f
        }
        val isFormChanging = shownMatch != null || match != null
        shownMatch = match
        picturePlace = null
        if (existing != null && (from == null || dragLayer == null)) {
            // Nothing to animate from, or no window to do it in.
            fill()
            moveWindow(existing, pillParams ?: return, to.left, to.top)
            return
        }
        if (existing != null) {
            changeForm(root, layer, isPictureShown = false) {
                fill()
                pillParams?.let { moveWindow(root, it, to.left, to.top) }
            }
            return
        }

        fill()
        root.mirror = layer.pill
        addPill(root, layer, to)
        if (from == null) {
            appear(root.content, content.opacity)
        } else {
            root.content.visibility = View.INVISIBLE
            if (!isFormChanging) layer.morph.setPlaces(to, to)
            changeForm(root, layer, isPictureShown = true, isAnimated = isFormChanging) {}
        }
    }

    /**
     * Lets the picture in [layer] grow or shrink while the real pill is invisible, then swaps back.
     * [applyNewForm] changes the real pill, which is one resize instead of one per frame.
     */
    private fun changeForm(
        root: PillContainer,
        layer: PillDragLayer,
        isPictureShown: Boolean,
        isAnimated: Boolean = true,
        applyNewForm: () -> Unit,
    ) {
        val generation = ++morphGeneration
        var isApplied = false
        val finish = {
            if (!isApplied) applyNewForm()
            isApplied = true
            completeMorph = null
            root.ignoresTouches = false
            inSameFrame(root, layer) {
                root.content.visibility = View.VISIBLE
                layer.setMorphVisible(false)
            }
            layer.hideAfter(LAYER_HIDE_DELAY_MS)
        }
        completeMorph = {
            morphGeneration++
            morphAnimator?.cancel()
            finish()
        }
        root.ignoresTouches = true
        layer.prepare()

        // The layer's window needs a moment to appear before it can take over.
        afterFrames(layer, HAND_OVER_FRAMES, generation) {
            if (!isPictureShown) {
                inSameFrame(root, layer) {
                    layer.setMorphVisible(true)
                    root.content.visibility = View.INVISIBLE
                }
            }
            afterFrames(layer, 1, generation) {
                applyNewForm()
                isApplied = true
                if (isAnimated) {
                    val isGrowing = shownMatch != null
                    animateMorph(layer, if (isGrowing) GROW_DURATION_MS else SHRINK_DURATION_MS, finish)
                } else {
                    finish()
                }
            }
        }
    }

    private fun afterFrames(view: View, frames: Int, generation: Int, action: () -> Unit) {
        view.postOnAnimation {
            when {
                generation != morphGeneration -> Unit
                frames > 1 -> afterFrames(view, frames - 1, generation, action)
                else -> action()
            }
        }
    }

    private fun animateMorph(layer: PillDragLayer, durationMs: Long, onEnd: () -> Unit) {
        val generation = morphGeneration
        morphAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = durationMs
            interpolator = MORPH_INTERPOLATOR
            addUpdateListener { layer.morph.progress = it.animatedValue as Float }
            addListener(object : AnimatorListenerAdapter() {
                private var isCancelled = false

                override fun onAnimationCancel(animation: Animator) {
                    isCancelled = true
                }

                override fun onAnimationEnd(animation: Animator) {
                    if (!isCancelled && generation == morphGeneration) onEnd()
                }
            })
            start()
        }
    }

    private fun appear(view: View, opacity: Float) {
        view.alpha = 0f
        view.scaleX = APPEAR_SCALE
        view.scaleY = APPEAR_SCALE
        view.animate().alpha(opacity).scaleX(1f).scaleY(1f).setDuration(APPEAR_DURATION_MS).start()
    }

    /** Where the pill, or the picture of it, is on the display. */
    private fun currentPlace(): Rect? {
        val root = pillView ?: return picturePlace
        val params = pillParams ?: return null
        if (root.width == 0 || root.height == 0) return null
        return Rect(params.x, params.y, params.x + root.width, params.y + root.height)
    }

    private fun placeFor(content: PillContent, match: PillContent.Match?): Rect {
        val sample = LinearLayout(context)
        content.fillWithoutBackground(sample, match)
        val bounds = computeSafeBounds()
        val (width, height) = measurePill(sample, bounds)
        val (x, y) = computeClampedTopLeft(width, height, bounds)
        return Rect(x, y, x + width, y + height)
    }

    private fun addLayer(): PillDragLayer {
        val layer = PillDragLayer(context, dismissTargetSize = dp(DISMISS_TARGET_SIZE_DP))
        runCatching {
            windowManager.addView(layer, dragLayerParams())
            dragLayer = layer
        }
        return layer
    }

    private fun addPill(root: PillContainer, layer: PillDragLayer, place: Rect) {
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                // Lets the glide bounce slightly past the edge.
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = place.left
            y = place.top
            coverWholeDisplay()
            // Otherwise the system slides the window to its new place after the pill has landed.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                setCanPlayMoveAnimation(false)
            }
        }
        root.drag = PillDrag(PillDragHost(root, layer, params))

        // Re-clamp once laid out with exact final dimensions.
        root.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            if (v.width <= 0 || v.height <= 0 || isMoving) return@addOnLayoutChangeListener
            val area = allowedTopLeft(v.width, v.height, computeSafeBounds())
            moveWindow(root, params, params.x.coerceIn(area.left, area.right), params.y.coerceIn(area.top, area.bottom))
        }
        runCatching {
            windowManager.addView(root, params)
            pillView = root
            pillParams = params
        }
    }

    private fun moveWindow(view: View, params: WindowManager.LayoutParams, x: Int, y: Int) {
        if (view !== pillView || (x == params.x && y == params.y)) return
        params.x = x
        params.y = y
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    /** Where the pill's top-left corner may be so that the whole pill stays within [bounds]. */
    private fun allowedTopLeft(pillWidth: Int, pillHeight: Int, bounds: SafeBounds) = Rect(
        bounds.left,
        bounds.top,
        (bounds.right - pillWidth).coerceAtLeast(bounds.left),
        (bounds.bottom - pillHeight).coerceAtLeast(bounds.top),
    )

    private fun removeCurrentView() {
        morphGeneration++
        morphAnimator?.cancel()
        completeMorph = null
        shownMatch = null
        picturePlace = null
        dragLayer?.let { runCatching { windowManager.removeViewImmediate(it) } }
        dragLayer = null
        removePill()
    }

    private fun removePill() {
        val view = pillView ?: return
        view.drag?.stop()
        pillView = null
        pillParams = null
        runCatching {
            windowManager.removeViewImmediate(view)
        }
    }

    private fun dismissTargetCenter(bounds: SafeBounds) =
        Point(bounds.screenWidth / 2, bounds.bottom - dp(DISMISS_TARGET_BOTTOM_DP))

    private fun dragLayerParams() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        coverWholeDisplay()
        // Applies only while the layer is visible, that is, while the pill is touched or moving.
        preferredRefreshRate = highestRefreshRate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            isFrameRatePowerSavingsBalanced = false
        }
    }

    /** The fastest rate the display offers at its current resolution, or 0 for no preference. */
    private fun highestRefreshRate(): Float {
        val display = (context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager)
            .getDisplay(Display.DEFAULT_DISPLAY) ?: return 0f
        val current = display.mode
        return display.supportedModes
            .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
            .maxOfOrNull { it.refreshRate } ?: 0f
    }

    /** Makes [changes] to views in two windows appear on screen together. */
    private fun inSameFrame(first: View, second: View, changes: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val windows = listOfNotNull(first.rootSurfaceControl, second.rootSurfaceControl)
            val sync = SurfaceSyncGroup("pill hand-over")
            windows.forEach { sync.add(it, null) }
            changes()
            sync.markSyncReady()
        } else {
            // Both windows draw in the same pass, so at worst they are one frame apart.
            changes()
        }
    }

    /**
     * Shows the moving pill in [layer] and keeps the touchable window still until it lands.
     * Exactly one of the two is visible in every frame: overlapping see-through pills look darker.
     */
    private inner class PillDragHost(
        private val root: PillContainer,
        private val layer: PillDragLayer,
        private val params: WindowManager.LayoutParams,
    ) : PillDrag.Host {

        private var isLifted = false

        override var x = 0f
            private set
        override var y = 0f
            private set

        override fun restingArea() = allowedTopLeft(root.width, root.height, computeSafeBounds())

        override fun dismissPosition(): Point {
            val center = dismissTargetCenter(computeSafeBounds())
            return Point(center.x - root.width / 2, center.y - root.height / 2)
        }

        override fun moveTo(x: Float, y: Float) {
            this.x = x
            this.y = y
            layer.movePill(x, y)
        }

        override fun onTouchDown() {
            layer.prepare()
            if (!isLifted) moveTo(params.x.toFloat(), params.y.toFloat())
        }

        override fun onLifted() {
            if (isLifted) return
            isLifted = true
            inSameFrame(root, layer) {
                layer.setPillVisible(true)
                root.content.visibility = View.INVISIBLE
            }
        }

        override fun onLanded() {
            if (isLifted) {
                isLifted = false
                inSameFrame(root, layer) {
                    root.content.visibility = View.VISIBLE
                    layer.setPillVisible(false)
                }
            }
            layer.hideAfter(LAYER_HIDE_DELAY_MS)
        }

        override fun showDismissTarget(visible: Boolean) =
            layer.showDismissTarget(visible, dismissTargetCenter(computeSafeBounds()))

        override fun onCapturedChanged(captured: Boolean) {
            root.setCaptured(captured)
            layer.setDismissTargetActive(captured)
        }

        override fun onRestingPlaceChosen(x: Int, y: Int) {
            val bounds = computeSafeBounds()
            val area = allowedTopLeft(root.width, root.height, bounds)
            val centerX = PillPhysics.centerToSave(
                position = x,
                pillWidth = root.width,
                min = area.left,
                max = area.right,
                previous = positionStore.load()?.centerX ?: bounds.screenWidth,
            )
            positionStore.save(centerX = centerX, centerY = y + root.height / 2)
            // Move the invisible touchable window right away, so it is in place when the pill lands.
            moveWindow(root, params, x, y)
        }

        override fun onDismissed() = pause()
    }

    /** Makes x and y mean the same as in [computeSafeBounds], also next to a camera cutout. */
    private fun WindowManager.LayoutParams.coverWholeDisplay() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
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
        val area = allowedTopLeft(pillWidth, pillHeight, bounds)

        val saved = positionStore.load()
        if (saved != null) {
            val x = PillPhysics.savedSide(saved.centerX, bounds.screenWidth, area.left, area.right)
            val y = (saved.centerY - pillHeight / 2).coerceIn(area.top, area.bottom)
            return x to y
        }

        // Default: right side (clear of the right-side like/comment/share column),
        // ~25% up from the bottom (clear of bottom nav bar & creator/caption row).
        val defaultRightEdge = bounds.screenWidth - dp(RIGHT_ACTION_COLUMN_CLEARANCE_DP)
        val defaultX = (defaultRightEdge - pillWidth).coerceIn(area.left, area.right)
        val targetCenterY = (bounds.screenHeight * DEFAULT_VERTICAL_CENTER_RATIO).roundToInt()
        val defaultY = (targetCenterY - pillHeight / 2).coerceIn(area.top, area.bottom)
        return defaultX to defaultY
    }

    private fun computeSafeBounds(): SafeBounds {
        val margin = dp(EDGE_MARGIN_DP)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windowManager.currentWindowMetrics
            val screenRect: Rect = metrics.bounds
            val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout(),
            )
            val left = insets.left + margin
            val right = screenRect.width() - insets.right - margin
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
        return SafeBounds(
            screenWidth = dm.widthPixels,
            screenHeight = dm.heightPixels,
            left = margin,
            top = dp(36),
            right = (dm.widthPixels - margin).coerceAtLeast(margin),
            bottom = (dm.heightPixels - dp(56)).coerceAtLeast(dp(36)),
        )
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics,
        ).toInt()

    companion object {
        private const val MIN_TOUCH_TARGET_DP = 48

        // Long enough for the hand-over frame to be shown before the layer's window goes away.
        private const val LAYER_HIDE_DELAY_MS = 100L
        private const val HAND_OVER_FRAMES = 2
        private const val GROW_DURATION_MS = 300L
        private const val SHRINK_DURATION_MS = 240L
        private const val APPEAR_DURATION_MS = 160L
        private const val APPEAR_SCALE = 0.85f
        private const val PICTURE_TIMEOUT_MS = 2500L

        // Starts fast and settles gently.
        private val MORPH_INTERPOLATOR = PathInterpolator(0.2f, 0f, 0f, 1f)
        private const val DISMISS_TARGET_SIZE_DP = 96
        private const val DISMISS_TARGET_BOTTOM_DP = 88
        private const val EDGE_MARGIN_DP = 4
        // Leaves room for Instagram Reels / YouTube Shorts right-side Like/Comment/Share column.
        private const val RIGHT_ACTION_COLUMN_CLEARANCE_DP = 68
        // ~25% up from the bottom of the screen.
        private const val DEFAULT_VERTICAL_CENTER_RATIO = 0.75f
    }
}
