package com.sloptractor.aifeed.logic

/**
 * Decides how long to wait before scanning the screen after an accessibility event.
 *
 * A plain debounce never fires while events keep arriving faster than [debounceMs] (progress bars,
 * live counters), so the wait is capped. Scrolling restarts the [maxWaitMs] cap so that a scan does
 * not land mid-swipe with two videos on screen, but [hardLimitMs] always applies.
 */
class ScanThrottle(
    private val debounceMs: Long,
    private val maxWaitMs: Long,
    private val hardLimitMs: Long,
) {
    private var firstEventMs: Long? = null
    private var waitStartMs: Long = 0L

    /** Returns the delay from [nowMs] after which the pending scan should run. */
    fun onEvent(nowMs: Long, isScroll: Boolean): Long {
        val first = firstEventMs ?: nowMs.also {
            firstEventMs = it
            waitStartMs = it
        }
        if (isScroll) waitStartMs = nowMs

        val runAt = minOf(nowMs + debounceMs, waitStartMs + maxWaitMs, first + hardLimitMs)
        return (runAt - nowMs).coerceAtLeast(0L)
    }

    /** Call when the pending scan runs or is cancelled. */
    fun reset() {
        firstEventMs = null
    }
}
