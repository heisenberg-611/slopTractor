package com.sloptractor.aifeed

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.sloptractor.aifeed.logic.AiLabelMatcher
import com.sloptractor.aifeed.logic.FeedScreenDetector
import com.sloptractor.aifeed.logic.NodeSnapshot
import com.sloptractor.aifeed.logic.TargetApp
import com.sloptractor.aifeed.logic.VideoSessionTracker

class AiFeedAccessibilityService : AccessibilityService() {

    private lateinit var keywordStore: KeywordStore
    private lateinit var overlayController: OverlayController
    private val sessionTracker = VideoSessionTracker()
    private val mainHandler = Handler(Looper.getMainLooper())

    private var pendingPackageName: String? = null
    private val scanRunnable = Runnable { inspectActiveWindow() }

    override fun onServiceConnected() {
        super.onServiceConnected()
        keywordStore = KeywordStore(this)
        overlayController = OverlayController(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString()
        val app = TargetApp.fromPackageName(pkg)
        if (app == null) {
            // Left Instagram/YouTube (e.g. switched to launcher or another app).
            clearActiveSession()
            return
        }

        pendingPackageName = app.packageName
        mainHandler.removeCallbacks(scanRunnable)
        mainHandler.postDelayed(scanRunnable, SCAN_DEBOUNCE_MS)
    }

    override fun onInterrupt() {
        clearActiveSession()
    }

    override fun onDestroy() {
        clearActiveSession()
        super.onDestroy()
    }

    private fun inspectActiveWindow() {
        val root = rootInActiveWindow ?: return
        try {
            val activePkg = root.packageName?.toString() ?: pendingPackageName
            val app = TargetApp.fromPackageName(activePkg)
            if (app == null) {
                clearActiveSession()
                return
            }

            val nodes = ArrayList<NodeSnapshot>(128)
            collectVisibleNodes(root, nodes, depth = 0)

            if (!FeedScreenDetector.isReelsOrShortsScreen(app, nodes)) {
                clearActiveSession()
                return
            }

            val visibleLabels = FeedScreenDetector.extractVisibleLabels(nodes)
            val update = sessionTracker.onVideoObserved(app, visibleLabels) ?: return

            if (update.isNewVideo) {
                // Hide any overlay left over from the previous video.
                overlayController.dismiss()
                if (BuildConfig.DEBUG) {
                    logVisibleNodes(app, nodes)
                }
            }

            if (!update.overlayAlreadyHandled) {
                val keywords = keywordStore.getKeywords()
                val matched = AiLabelMatcher.findMatch(visibleLabels, keywords)
                if (matched != null) {
                    sessionTracker.markOverlayShownOrDismissed(update.videoId)
                    overlayController.show(
                        matchedKeyword = matched,
                        onSkip = { performSingleSwipeUp() },
                        onKeep = { /* Overlay already dismissed and video marked handled. */ },
                    )
                }
            }
        } finally {
            @Suppress("DEPRECATION")
            root.recycle()
        }
    }

    private fun collectVisibleNodes(
        node: AccessibilityNodeInfo,
        out: MutableList<NodeSnapshot>,
        depth: Int,
    ) {
        if (depth > MAX_TREE_DEPTH || out.size >= MAX_NODES) return

        val isVisible = node.isVisibleToUser
        val text = node.text?.toString()
        val desc = node.contentDescription?.toString()
        val viewId = node.viewIdResourceName
        val cls = node.className?.toString()

        if (isVisible && (!text.isNullOrBlank() || !desc.isNullOrBlank() || !viewId.isNullOrBlank())) {
            out.add(
                NodeSnapshot(
                    text = text,
                    contentDescription = desc,
                    viewIdResourceName = viewId,
                    className = cls,
                ),
            )
        }

        val childCount = node.childCount
        for (i in 0 until childCount) {
            if (out.size >= MAX_NODES) break
            val child = node.getChild(i) ?: continue
            try {
                collectVisibleNodes(child, out, depth + 1)
            } finally {
                @Suppress("DEPRECATION")
                child.recycle()
            }
        }
    }

    private fun logVisibleNodes(app: TargetApp, nodes: List<NodeSnapshot>) {
        Log.d(LOG_TAG, "=== New video [${app.displayName}] ===")
        var logged = 0
        for (node in nodes) {
            val text = node.text?.trim().orEmpty()
            val desc = node.contentDescription?.trim().orEmpty()
            if (text.isEmpty() && desc.isEmpty()) continue
            Log.d(
                LOG_TAG,
                "[${app.displayName}] text=\"$text\" | desc=\"$desc\"",
            )
            logged++
        }
        if (logged == 0) {
            Log.d(LOG_TAG, "[${app.displayName}] (no visible text or content descriptions)")
        }
    }

    /**
     * Performs a single upward swipe gesture. Only called when the user explicitly taps Skip.
     */
    private fun performSingleSwipeUp() {
        val metrics = resources.displayMetrics
        val x = metrics.widthPixels * 0.5f
        val startY = metrics.heightPixels * 0.78f
        val endY = metrics.heightPixels * 0.22f

        val path = Path().apply {
            moveTo(x, startY)
            lineTo(x, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, SWIPE_DURATION_MS)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        dispatchGesture(gesture, null, null)
    }

    private fun clearActiveSession() {
        mainHandler.removeCallbacks(scanRunnable)
        sessionTracker.resetActiveVideo()
        if (::overlayController.isInitialized) {
            overlayController.dismiss()
        }
    }

    companion object {
        private const val LOG_TAG = "AIFEED"
        private const val SCAN_DEBOUNCE_MS = 350L
        private const val SWIPE_DURATION_MS = 260L
        private const val MAX_TREE_DEPTH = 64
        private const val MAX_NODES = 600
    }
}
