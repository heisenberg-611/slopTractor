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
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.Toast
import com.sloptractor.aifeed.logic.AiLabelMatcher
import com.sloptractor.aifeed.logic.CaptionExtractor
import com.sloptractor.aifeed.logic.CreatorHandleExtractor
import com.sloptractor.aifeed.logic.CreatorLookup
import com.sloptractor.aifeed.logic.DetectionData
import com.sloptractor.aifeed.logic.ExampleCollector
import com.sloptractor.aifeed.logic.FeedScreenDetector
import com.sloptractor.aifeed.logic.LearningExample
import com.sloptractor.aifeed.logic.MatchResult
import com.sloptractor.aifeed.logic.NodeSnapshot
import com.sloptractor.aifeed.logic.RuleType
import com.sloptractor.aifeed.logic.ScanThrottle
import com.sloptractor.aifeed.logic.TargetApp
import com.sloptractor.aifeed.logic.VideoSessionTracker
import com.sloptractor.aifeed.logic.VideoText
import com.sloptractor.aifeed.update.DetectionDatabase
import com.sloptractor.aifeed.update.UpdateScheduler
import java.util.concurrent.Executors

class AiFeedAccessibilityService : AccessibilityService() {

    private lateinit var keywordStore: KeywordStore
    private lateinit var creatorBlocklistStore: CreatorBlocklistStore
    private lateinit var ruleStatsStore: RuleStatsStore
    private lateinit var overlayController: OverlayController
    private lateinit var diagnosticLog: DiagnosticLogStore
    private lateinit var learningStore: LearningStore
    private val exampleCollector = ExampleCollector(MIN_WATCH_MS)
    private val sessionTracker = VideoSessionTracker()
    private val scanThrottle = ScanThrottle(SCAN_DEBOUNCE_MS, SCAN_MAX_WAIT_MS, SCAN_HARD_LIMIT_MS)
    private val mainHandler = Handler(Looper.getMainLooper())

    /**
     * Reads the screen. Every node read waits for the other app's main thread, so doing it on our
     * main thread would freeze the pill.
     */
    private val screenReader = Executors.newSingleThreadExecutor()

    // Raised to discard reads that were started before the situation changed.
    private var readGeneration = 0
    private var isScanRunning = false
    private var isScanWanted = false

    @Volatile
    private var pendingPackageName: String? = null
    private var isSessionActive = false
    private var creatorRetries = 0
    private var lastLoggedText: VideoText? = null
    // Only used on the screenReader thread.
    private var lastUnrecognisedIds: List<String>? = null
    private var lastAutoSkipTimeMs: Long = 0L
    private var swipeBusyUntilMs: Long = 0L
    private var pendingSwipe: Runnable? = null
    private var missingRootChecks = 0
    private val scanRunnable = Runnable { inspectActiveWindow() }
    private val foregroundCheckRunnable = Runnable { checkStillInTargetApp() }

    override fun onServiceConnected() {
        super.onServiceConnected()
        keywordStore = KeywordStore(this)
        creatorBlocklistStore = CreatorBlocklistStore(this)
        ruleStatsStore = RuleStatsStore(this)
        overlayController = OverlayController(this)
        diagnosticLog = DiagnosticLogStore(this)
        learningStore = LearningStore(this)
        learningStore.load()
        UpdateScheduler(this).ensureScheduled()
        log { listOf("Service connected") }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString()
        val app = TargetApp.fromPackageName(pkg)
        if (app == null) {
            // Not expected: the service config only subscribes to Instagram and YouTube events.
            // Leaving those apps is detected by checkStillInTargetApp().
            clearActiveSession()
            return
        }

        pendingPackageName = app.packageName
        val isScroll = event?.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED
        scheduleScan(scanThrottle.onEvent(SystemClock.elapsedRealtime(), isScroll))
    }

    private fun scheduleScan(delayMs: Long) {
        mainHandler.removeCallbacks(scanRunnable)
        mainHandler.postDelayed(scanRunnable, delayMs)
    }

    override fun onInterrupt() {
        clearActiveSession()
    }

    override fun onDestroy() {
        clearActiveSession()
        screenReader.shutdown()
        super.onDestroy()
    }

    /**
     * Removes the overlay once Instagram/YouTube is no longer in front. No accessibility event
     * announces this, because events from every other app are filtered out by the service config.
     */
    private fun checkStillInTargetApp() {
        readInBackground(::readActivePackage) { activePkg ->
            missingRootChecks = if (activePkg == null) missingRootChecks + 1 else 0
            val hasLeft = if (activePkg == null) {
                missingRootChecks >= MAX_MISSING_ROOT_CHECKS
            } else {
                TargetApp.fromPackageName(activePkg) == null
            }
            if (hasLeft) clearActiveSession() else scheduleForegroundCheck()
        }
    }

    private fun readActivePackage(): String? {
        val root = activeRoot() ?: return null
        val name = root.packageName?.toString()
        @Suppress("DEPRECATION")
        root.recycle()
        return name
    }

    /** Runs [read] off the main thread and hands its result to [onResult] on the main thread. */
    private fun <T> readInBackground(read: () -> T, onResult: (T) -> Unit) {
        val generation = readGeneration
        screenReader.execute {
            val result = read()
            mainHandler.post { if (generation == readGeneration) onResult(result) }
        }
    }

    private fun discardRunningReads() {
        readGeneration++
        isScanRunning = false
        isScanWanted = false
    }

    /**
     * The window the user is looking at. Under TalkBack the pill itself can be the active window;
     * the feed is then the app window behind it.
     */
    private fun activeRoot(): AccessibilityNodeInfo? {
        val root = rootInActiveWindow ?: return null
        val isOwnOverlay = root.packageName?.toString() == packageName &&
            root.window?.type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY
        if (!isOwnOverlay) return root
        return windows
            .filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
            .firstNotNullOfOrNull { window ->
                window.root?.takeIf { TargetApp.fromPackageName(it.packageName?.toString()) != null }
            }
    }

    private fun scheduleForegroundCheck() {
        mainHandler.removeCallbacks(foregroundCheckRunnable)
        mainHandler.postDelayed(foregroundCheckRunnable, FOREGROUND_CHECK_INTERVAL_MS)
    }

    private fun inspectActiveWindow() {
        scanThrottle.reset()
        val swipeRemainingMs = swipeBusyUntilMs - SystemClock.elapsedRealtime()
        if (swipeRemainingMs > 0) {
            scheduleScan(swipeRemainingMs)
            return
        }

        if (isScanRunning) {
            isScanWanted = true
            return
        }

        isScanRunning = true
        readInBackground(::readScreen) { screen ->
            isScanRunning = false
            if (isScanWanted) {
                isScanWanted = false
                scheduleScan(SCAN_DEBOUNCE_MS)
            }
            onScreenRead(screen)
        }
    }

    private fun onScreenRead(screen: ScreenRead) {
        // Acting on a scan can replace the pill, which must not happen under the finger.
        if (overlayController.isBusy) {
            scheduleScan(TOUCH_RECHECK_MS)
            return
        }
        val feed = when (screen) {
            ScreenRead.Unavailable -> return
            ScreenRead.OtherScreen -> {
                clearActiveSession()
                return
            }
            is ScreenRead.Feed -> screen
        }

        // The creator can load late, and two are visible mid-swipe. Look again soon rather than
        // waiting for an event that may not come.
        if (feed.creator is CreatorLookup.Found) {
            creatorRetries = 0
        } else if (creatorRetries < MAX_CREATOR_RETRIES) {
            creatorRetries++
            scheduleScan(CREATOR_RETRY_MS)
            // Mid-swipe, a label could belong to either video.
            if (feed.creator == CreatorLookup.Ambiguous) return
        }

        val app = feed.app
        val nodes = feed.nodes
        val creatorHandle = (feed.creator as? CreatorLookup.Found)?.handle
        val update = observeVideo(feed) ?: return

        var shownMatchOnThisScan = false
        var match: MatchResult? = null
        if (!update.overlayAlreadyHandled) {
            val keywords = keywordStore.getKeywords()
            val blockedCreators = creatorBlocklistStore.getBlockedHandles(app)
            match = AiLabelMatcher.matchNodes(
                nodes = nodes,
                keywords = keywords,
                creatorHandle = creatorHandle,
                blockedCreators = blockedCreators,
                contentLabels = feed.database.contentLabels,
                profileLabels = feed.database.profileLabels,
                looksLikeAi = feed.looksLikeAi,
            )
            if (match != null) {
                // The caption model guesses, so it may point a video out but never skip it.
                if (keywordStore.isAutoSkipEnabled() && match.ruleType != RuleType.CAPTION_MODEL) {
                    val now = SystemClock.elapsedRealtime()
                    val cooldownRemainingMs = lastAutoSkipTimeMs + AUTO_SKIP_COOLDOWN_MS - now
                    if (cooldownRemainingMs > 0) {
                        // Look again after the cooldown; the screen may not send another event.
                        scheduleScan(cooldownRemainingMs)
                    } else {
                        lastAutoSkipTimeMs = now
                        sessionTracker.markOverlayShownOrDismissed(update.videoId)
                        log { listOf("[${app.displayName}] Auto-skipped (${match.ruleKey})") }
                        swipeToNextVideo(onCompleted = { ruleStatsStore.recordAutoSkip(match.ruleKey) })
                        shownMatchOnThisScan = true
                    }
                } else {
                    log { listOf("[${app.displayName}] Flagged (${match.ruleKey})") }
                    showBannerForMatch(update.videoId, match, feed)
                    shownMatchOnThisScan = true
                }
            }
        }

        collectExample(update.isNewVideo, feed.text, match?.ruleType)

        if (!shownMatchOnThisScan) {
            if (update.isNewVideo) {
                overlayController.dismissMatch()
            }
            if (creatorHandle != null) {
                overlayController.showReportOnly { onReportCurrentCreator() }
            } else if (update.isNewVideo) {
                overlayController.dismissUntilCreatorIsKnown()
            }
        }
    }

    private sealed interface ScreenRead {
        /** Nothing could be read, for example during a window transition. */
        data object Unavailable : ScreenRead

        data object OtherScreen : ScreenRead

        class Feed(
            val app: TargetApp,
            val nodes: List<NodeSnapshot>,
            val creator: CreatorLookup,
            val text: VideoText?,
            val looksLikeAi: Boolean,
            val database: DetectionData,
            val readMs: Long,
        ) : ScreenRead
    }

    private fun readScreen(): ScreenRead {
        val startMs = SystemClock.elapsedRealtime()
        val root = activeRoot() ?: return ScreenRead.Unavailable
        try {
            val app = TargetApp.fromPackageName(root.packageName?.toString() ?: pendingPackageName)
                ?: return ScreenRead.OtherScreen
            val allNodes = ArrayList<NodeSnapshot>(128)
            collectVisibleNodes(root, allNodes, depth = 0)
            val database = DetectionDatabase.current(this)
            if (!FeedScreenDetector.isReelsOrShortsScreen(app, allNodes, database.screenIds.getValue(app))) {
                logUnrecognisedScreen(app, allNodes)
                return ScreenRead.OtherScreen
            }
            lastUnrecognisedIds = null

            val nodes = FeedScreenDetector.withoutFloatingComments(allNodes)
            val creator = CreatorHandleExtractor.findCreator(app, nodes)
            // Without a certain creator the caption could belong to the neighbouring video.
            val text = (creator as? CreatorLookup.Found)?.let { CaptionExtractor.extract(app, nodes, it.handle) }
            return ScreenRead.Feed(
                app = app,
                nodes = nodes,
                creator = creator,
                text = text,
                looksLikeAi = text != null && learningStore.classifier(database)?.looksLikeAi(text) == true,
                database = database,
                readMs = SystemClock.elapsedRealtime() - startMs,
            )
        } finally {
            @Suppress("DEPRECATION")
            root.recycle()
        }
    }

    private fun observeVideo(feed: ScreenRead.Feed): VideoSessionTracker.UpdateResult? {
        val update = sessionTracker.onVideoObserved(
            app = feed.app,
            labels = FeedScreenDetector.extractVisibleLabels(feed.nodes),
            creatorHandle = (feed.creator as? CreatorLookup.Found)?.handle,
        ) ?: return null

        if (!isSessionActive) {
            isSessionActive = true
            scheduleForegroundCheck()
        }
        if (update.isNewVideo) log { describeVideo(feed) }
        logCaption(feed, update.isNewVideo)
        return update
    }

    private fun collectExample(isNewVideo: Boolean, text: VideoText?, match: RuleType?) {
        record(exampleCollector.onVideo(SystemClock.elapsedRealtime(), isNewVideo, text, match))
    }

    private fun record(example: LearningExample?) {
        if (!learningStore.isRecording()) {
            exampleCollector.reset()
            return
        }
        if (example == null) return
        learningStore.record(example)
        log { listOf("Learning example: ${example.source}") }
    }

    private fun showBannerForMatch(videoId: String, match: MatchResult, feed: ScreenRead.Feed) {
        sessionTracker.markOverlayShownOrDismissed(videoId)
        overlayController.showMatch(
            title = match.overlayTitle,
            matchedRule = match.ruleKey,
            isGuess = !match.ruleType.isPlatformLabel,
            onSkip = {
                log { listOf("Skip tapped (${match.ruleKey})") }
                ruleStatsStore.recordSkip(match.ruleKey)
                swipeToNextVideo()
            },
            onKeep = {
                log { listOf("Keep tapped (${match.ruleKey})") }
                ruleStatsStore.recordKeep(match.ruleKey)
                if (!match.ruleType.isPlatformLabel) onNotAi(match, feed)
            },
            onReportClick = { onReportCurrentCreator() },
        )
    }

    /** Uses the [feed] that was flagged, not a new one: the verdict is about what the pill showed. */
    private fun onNotAi(match: MatchResult, feed: ScreenRead.Feed) {
        record(exampleCollector.onVerdict(feed.text, isAi = false))
        if (match.ruleType != RuleType.BLOCKED_CREATOR) return
        val handle = (feed.creator as? CreatorLookup.Found)?.handle ?: return
        creatorBlocklistStore.remove(BlockedCreator(feed.app, handle))
        log { listOf("[${feed.app.displayName}] No longer reported: @$handle") }
        Toast.makeText(this, getString(R.string.report_withdrawn, handle), Toast.LENGTH_SHORT).show()
    }

    /**
     * Blocklists the creator of the video on screen, then moves on to the next video.
     * Reads the screen again: the last scan may still describe the previous video.
     */
    private fun onReportCurrentCreator() {
        readInBackground(::readScreen) { screen -> report(screen as? ScreenRead.Feed) }
    }

    private fun report(feed: ScreenRead.Feed?) {
        val creator = feed?.creator as? CreatorLookup.Found
        val saved = creator?.let { creatorBlocklistStore.addCreator(feed.app, it.handle) }
        if (saved == null) {
            log { listOf("Report refused: ${feed?.creator ?: "screen not readable"}") }
            Toast.makeText(this, R.string.report_creator_unclear, Toast.LENGTH_SHORT).show()
            return
        }

        // Handled, so that this video is not flagged again if the swipe does not leave it.
        observeVideo(feed)?.let { sessionTracker.markOverlayShownOrDismissed(it.videoId) }
        record(exampleCollector.onVerdict(feed.text, isAi = true))
        log { listOf("[${feed.app.displayName}] Reported @$saved") }
        Toast.makeText(this, getString(R.string.report_saved, saved), Toast.LENGTH_SHORT).show()
        swipeToNextVideo()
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

    /** [lines] is only evaluated when something will record it. */
    private fun log(lines: () -> List<String>) {
        val isRecording = diagnosticLog.isEnabled()
        if (!isRecording && !BuildConfig.DEBUG) return
        val messages = lines()
        if (BuildConfig.DEBUG) messages.forEach { Log.d(LOG_TAG, it) }
        if (isRecording) diagnosticLog.append(messages)
    }

    /** The caption can load after the rest of the video, so it gets its own line once it is known. */
    private fun logCaption(feed: ScreenRead.Feed, isNewVideo: Boolean) {
        val text = feed.text
        if (text == null) {
            if (isNewVideo) log { listOf("[${feed.app.displayName}] Caption: not found") }
        } else if (isNewVideo || text != lastLoggedText) {
            log { listOf("[${feed.app.displayName}] Caption of @${text.handle} (${text.displayName}): ${text.caption}") }
        }
        lastLoggedText = text ?: lastLoggedText
    }

    private fun describeVideo(feed: ScreenRead.Feed): List<String> {
        val app = feed.app.displayName
        val header = "=== New video [$app] ${feed.creator}, ${feed.nodes.size} nodes in ${feed.readMs} ms ==="
        return listOf(header) + feed.nodes.mapNotNull { node ->
            val text = node.text?.trim().orEmpty()
            val desc = node.contentDescription?.trim().orEmpty()
            val id = node.viewIdResourceName?.substringAfter(":id/")
            if (text.isEmpty() && desc.isEmpty()) null else "[$app] text=\"$text\" | desc=\"$desc\" | id=$id"
        }
    }

    private fun logUnrecognisedScreen(app: TargetApp, nodes: List<NodeSnapshot>) {
        val ids = FeedScreenDetector.feedRelatedIds(nodes)
        if (ids == lastUnrecognisedIds) return
        lastUnrecognisedIds = ids
        log { listOf("[${app.displayName}] Not a Reels/Shorts screen. Related IDs: $ids") }
    }

    /**
     * Swipes up once, after the user taps Skip or Report, or when opt-in auto-skip matches.
     *
     * The touchable pill is removed first: it can sit where the swipe starts, and would then be
     * dragged instead of the feed. The scan scheduled for after the swipe brings it back.
     */
    private fun swipeToNextVideo(onCompleted: () -> Unit = {}) {
        cancelPendingSwipe()
        // Running reads describe the video being left; a second Report tap must not swipe twice.
        discardRunningReads()
        scheduleForegroundCheck()
        overlayController.leaveForSwipe()

        val swipe = Runnable {
            pendingSwipe = null
            dispatchSwipeUp(onCompleted)
        }
        pendingSwipe = swipe
        mainHandler.postDelayed(swipe, OVERLAY_REMOVAL_DELAY_MS)

        val busyMs = OVERLAY_REMOVAL_DELAY_MS + SWIPE_DURATION_MS + SCAN_DEBOUNCE_MS
        swipeBusyUntilMs = SystemClock.elapsedRealtime() + busyMs
        scheduleScan(busyMs)
    }

    private fun cancelPendingSwipe() {
        pendingSwipe?.let { mainHandler.removeCallbacks(it) }
        pendingSwipe = null
        swipeBusyUntilMs = 0L
    }

    private fun dispatchSwipeUp(onCompleted: () -> Unit) {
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
        val callback = object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) = onCompleted()
            override fun onCancelled(gestureDescription: GestureDescription?) =
                log { listOf("Swipe cancelled") }
        }
        val dispatched = dispatchGesture(gesture, callback, null)
        if (!dispatched) log { listOf("Swipe rejected by the system") }
    }

    private fun clearActiveSession() {
        mainHandler.removeCallbacks(scanRunnable)
        mainHandler.removeCallbacks(foregroundCheckRunnable)
        cancelPendingSwipe()
        discardRunningReads()
        scanThrottle.reset()
        missingRootChecks = 0
        isSessionActive = false
        if (::learningStore.isInitialized) record(exampleCollector.onLeft(SystemClock.elapsedRealtime()))
        creatorRetries = 0
        sessionTracker.resetActiveVideo()
        if (::overlayController.isInitialized) {
            overlayController.dismissAll()
        }
    }

    companion object {
        private const val LOG_TAG = "AIFEED"
        private const val SCAN_DEBOUNCE_MS = 200L
        private const val SCAN_MAX_WAIT_MS = 500L
        private const val SCAN_HARD_LIMIT_MS = 1500L
        private const val TOUCH_RECHECK_MS = 150L
        private const val CREATOR_RETRY_MS = 200L
        private const val MAX_CREATOR_RETRIES = 10
        private const val FOREGROUND_CHECK_INTERVAL_MS = 1000L
        private const val MAX_MISSING_ROOT_CHECKS = 3
        private const val OVERLAY_REMOVAL_DELAY_MS = 50L
        private const val AUTO_SKIP_COOLDOWN_MS = 1200L
        private const val SWIPE_DURATION_MS = 260L
        private const val MIN_WATCH_MS = 3000L
        private const val MAX_TREE_DEPTH = 64
        private const val MAX_NODES = 600
    }
}
