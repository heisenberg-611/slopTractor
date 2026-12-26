package com.sloptractor.aifeed

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import com.sloptractor.aifeed.logic.AiLabelMatcher
import com.sloptractor.aifeed.logic.CreatorHandleExtractor
import com.sloptractor.aifeed.logic.FeedScreenDetector
import com.sloptractor.aifeed.logic.MatchResult
import com.sloptractor.aifeed.logic.NodeSnapshot
import com.sloptractor.aifeed.logic.RuleType
import com.sloptractor.aifeed.logic.TargetApp
import com.sloptractor.aifeed.logic.VideoSessionTracker

class AiFeedAccessibilityService : AccessibilityService() {

    private lateinit var keywordStore: KeywordStore
    private lateinit var creatorBlocklistStore: CreatorBlocklistStore
    private lateinit var ruleStatsStore: RuleStatsStore
    private lateinit var overlayController: OverlayController
    private val sessionTracker = VideoSessionTracker()
    private val mainHandler = Handler(Looper.getMainLooper())

    private var pendingPackageName: String? = null
    private var activeApp: TargetApp? = null
    private var activeVideoId: String? = null
    private var activeCreatorHandle: String? = null
    private var lastAutoSkipTimeMs: Long = 0L
    private val scanRunnable = Runnable { inspectActiveWindow() }

    override fun onServiceConnected() {
        super.onServiceConnected()
        keywordStore = KeywordStore(this)
        creatorBlocklistStore = CreatorBlocklistStore(this)
        ruleStatsStore = RuleStatsStore(this)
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
            val creatorHandle = CreatorHandleExtractor.extractHandle(app, nodes)

            activeApp = app
            activeVideoId = update.videoId
            activeCreatorHandle = creatorHandle

            if (update.isNewVideo && BuildConfig.DEBUG) {
                logVisibleNodes(app, nodes)
            }

            var shownMatchOnThisScan = false
            if (!update.overlayAlreadyHandled) {
                val keywords = keywordStore.getKeywords()
                val blockedCreators = creatorBlocklistStore.getBlockedHandles(app)
                val match = AiLabelMatcher.matchNodes(
                    nodes = nodes,
                    keywords = keywords,
                    creatorHandle = creatorHandle,
                    blockedCreators = blockedCreators,
                )
                if (match != null) {
                    if (keywordStore.isAutoSkipEnabled()) {
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastAutoSkipTimeMs >= AUTO_SKIP_COOLDOWN_MS) {
                            lastAutoSkipTimeMs = now
                            sessionTracker.markOverlayShownOrDismissed(update.videoId)
                            overlayController.dismissMatch()
                            ruleStatsStore.recordSkip(match.ruleKey)
                            if (BuildConfig.DEBUG) {
                                Log.d(LOG_TAG, "[${app.displayName}] Auto-skipped (${match.ruleKey})")
                            }
                            performSingleSwipeUp()
                            shownMatchOnThisScan = true
                        }
                    } else {
                        showBannerForMatch(update.videoId, match)
                        shownMatchOnThisScan = true
                    }
                }
            }

            if (!shownMatchOnThisScan) {
                if (update.isNewVideo) {
                    overlayController.dismissMatch()
                }
                if (creatorHandle != null) {
                    overlayController.showReportOnly { onReportCurrentCreator() }
                } else if (update.isNewVideo) {
                    overlayController.dismissAll()
                }
            }
        } finally {
            @Suppress("DEPRECATION")
            root.recycle()
        }
    }

    private fun showBannerForMatch(videoId: String, match: MatchResult) {
        sessionTracker.markOverlayShownOrDismissed(videoId)
        overlayController.showMatch(
            title = match.overlayTitle,
            matchedRule = match.ruleKey,
            onSkip = {
                ruleStatsStore.recordSkip(match.ruleKey)
                performSingleSwipeUp()
            },
            onKeep = {
                ruleStatsStore.recordKeep(match.ruleKey)
            },
            onReportClick = { onReportCurrentCreator() },
        )
    }

    private fun onReportCurrentCreator() {
        val app = activeApp ?: return
        val handle = activeCreatorHandle
        if (handle.isNullOrBlank()) {
            Toast.makeText(this, "Creator handle not readable on this video", Toast.LENGTH_SHORT).show()
            return
        }

        val saved = creatorBlocklistStore.addCreator(app, handle) ?: return
        Toast.makeText(this, "Reported @$saved as AI", Toast.LENGTH_SHORT).show()

        val videoId = activeVideoId ?: return
        val reportMatch = MatchResult(
            ruleType = RuleType.BLOCKED_CREATOR,
            matchedRule = "@$saved",
            overlayTitle = AiLabelMatcher.OVERLAY_POSSIBLY_AI,
            ruleKey = "Reported: @$saved",
        )
        showBannerForMatch(videoId, reportMatch)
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
        activeApp = null
        activeVideoId = null
        activeCreatorHandle = null
        sessionTracker.resetActiveVideo()
        if (::overlayController.isInitialized) {
            overlayController.dismissAll()
        }
    }

    companion object {
        private const val LOG_TAG = "AIFEED"
        private const val SCAN_DEBOUNCE_MS = 350L
        private const val AUTO_SKIP_COOLDOWN_MS = 1200L
        private const val SWIPE_DURATION_MS = 260L
        private const val MAX_TREE_DEPTH = 64
        private const val MAX_NODES = 600
    }
}
