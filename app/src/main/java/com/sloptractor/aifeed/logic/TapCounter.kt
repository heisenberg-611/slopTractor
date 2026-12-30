package com.sloptractor.aifeed.logic

/** Counts quick taps in a row, for switching on something that should not be found by accident. */
class TapCounter(private val needed: Int, private val maxPauseMs: Long) {

    private var taps = 0
    private var lastTapMs = 0L

    /** Returns how many more taps are needed; 0 when done, after which counting starts again. */
    fun onTap(nowMs: Long): Int {
        taps = if (taps > 0 && nowMs - lastTapMs > maxPauseMs) 1 else taps + 1
        lastTapMs = nowMs
        val remaining = needed - taps
        if (remaining == 0) taps = 0
        return remaining
    }
}
