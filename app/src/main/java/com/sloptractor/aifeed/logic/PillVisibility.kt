package com.sloptractor.aifeed.logic

/** When the overlay pill may be on screen. */
enum class PillVisibility {
    ALWAYS,
    MATCHES_ONLY,
    HIDDEN,
    ;

    fun shouldShow(hasMatch: Boolean): Boolean = when (this) {
        ALWAYS -> true
        MATCHES_ONLY -> hasMatch
        HIDDEN -> false
    }

    companion object {
        const val PAUSE_MS = 10L * 60 * 1000

        /**
         * Whether a pause started by dropping the pill on the X is still running. A pause that seems
         * longer than [PAUSE_MS] means the clock was changed, so it is ignored.
         */
        fun isPaused(nowMs: Long, pausedUntilMs: Long): Boolean = pausedUntilMs - nowMs in 1..PAUSE_MS
    }
}
