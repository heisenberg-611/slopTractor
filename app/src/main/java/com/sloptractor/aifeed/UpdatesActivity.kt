package com.sloptractor.aifeed

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.format.DateUtils
import android.widget.Button
import android.widget.Switch
import android.widget.TextView
import com.sloptractor.aifeed.logic.DatabaseNames
import com.sloptractor.aifeed.update.DetectionDatabase
import com.sloptractor.aifeed.update.UpdateOutcome
import com.sloptractor.aifeed.update.UpdateScheduler

/** Shows the database version and controls the app's only use of the internet. */
class UpdatesActivity : SubScreenActivity(R.layout.activity_updates, R.string.updates_header) {

    private lateinit var scheduler: UpdateScheduler
    private val handler = Handler(Looper.getMainLooper())
    private var checkStartedMs = 0L
    private var waitUntilMs = 0L
    private val pollRunnable = Runnable { pollForResult() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        scheduler = UpdateScheduler(this)
        findViewById<Switch>(R.id.updates_automatic).apply {
            isSaveEnabled = false
            isChecked = scheduler.isAutomatic()
            setOnCheckedChangeListener { _, isChecked -> scheduler.setAutomatic(isChecked) }
        }
        onClick(R.id.check_now) { checkNow() }
    }

    override fun onResume() {
        super.onResume()
        showState()
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(pollRunnable)
        setChecking(false)
    }

    private fun checkNow() {
        checkStartedMs = System.currentTimeMillis()
        waitUntilMs = SystemClock.elapsedRealtime() + MAX_WAIT_MS
        scheduler.checkNow()
        setChecking(true)
        handler.postDelayed(pollRunnable, POLL_INTERVAL_MS)
    }

    /** The check runs in another process, which leaves its result in a file. */
    private fun pollForResult() {
        val isDone = (scheduler.lastCheck()?.timeMs ?: 0L) >= checkStartedMs
        if (!isDone && SystemClock.elapsedRealtime() < waitUntilMs) {
            handler.postDelayed(pollRunnable, POLL_INTERVAL_MS)
            return
        }
        setChecking(false)
        showState()
        if (!isDone) toast(getString(R.string.updates_waiting))
    }

    private fun setChecking(checking: Boolean) {
        findViewById<Button>(R.id.check_now).apply {
            isEnabled = !checking
            setText(if (checking) R.string.updates_checking else R.string.updates_check_now)
        }
    }

    private fun showState() {
        val version = DetectionDatabase.current(this).version
        findViewById<TextView>(R.id.database_version).text =
            if (version == 0) {
                getString(R.string.updates_built_in)
            } else {
                getString(R.string.updates_version, DatabaseNames.nameOf(version), version)
            }

        val check = scheduler.lastCheck()
        findViewById<TextView>(R.id.last_check).text = if (check == null) {
            getString(R.string.updates_never_checked)
        } else {
            val outcome = when (check.outcome) {
                UpdateOutcome.UPDATED -> R.string.updates_updated
                UpdateOutcome.UP_TO_DATE -> R.string.updates_up_to_date
                UpdateOutcome.REJECTED -> R.string.updates_rejected
                UpdateOutcome.FAILED -> R.string.updates_failed
            }
            val time = DateUtils.formatDateTime(
                this,
                check.timeMs,
                DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH,
            )
            getString(R.string.updates_last_check, time, getString(outcome))
        }
    }

    companion object {
        private const val POLL_INTERVAL_MS = 300L
        private const val MAX_WAIT_MS = 30_000L
    }
}
