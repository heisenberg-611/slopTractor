package com.sloptractor.aifeed.update

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.text.format.DateUtils
import java.io.File
import java.io.IOException

enum class UpdateOutcome { UPDATED, UP_TO_DATE, REJECTED, FAILED }

class UpdateCheck(val timeMs: Long, val outcome: UpdateOutcome)

/** Plans update checks and remembers how the last one went. */
class UpdateScheduler(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val jobs = appContext.getSystemService(JobScheduler::class.java)

    fun isAutomatic(): Boolean = prefs.getBoolean(KEY_AUTOMATIC, true)

    fun setAutomatic(automatic: Boolean) {
        prefs.edit().putBoolean(KEY_AUTOMATIC, automatic).apply()
        if (automatic) ensureScheduled() else jobs.cancel(DAILY_JOB_ID)
    }

    /** Android forgets the job on a restart, so this is called whenever the app or service starts. */
    fun ensureScheduled() {
        if (!isAutomatic() || jobs.getPendingJob(DAILY_JOB_ID) != null) return
        jobs.schedule(job(DAILY_JOB_ID).setPeriodic(DateUtils.DAY_IN_MILLIS).build())
    }

    fun checkNow() {
        jobs.schedule(job(CHECK_NOW_JOB_ID).build())
    }

    fun lastCheck(): UpdateCheck? =
        try {
            val (time, outcome) = statusFile(appContext).readText().split(' ')
            UpdateCheck(time.toLong(), UpdateOutcome.valueOf(outcome))
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: IndexOutOfBoundsException) {
            null
        }

    private fun job(id: Int) = JobInfo.Builder(id, ComponentName(appContext, UpdateJobService::class.java))
        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)

    companion object {
        private const val PREFS_NAME = "sloptractor_updates"
        private const val KEY_AUTOMATIC = "automatic"
        private const val DAILY_JOB_ID = 1
        private const val CHECK_NOW_JOB_ID = 2

        /** A file, because SharedPreferences do not work across processes. */
        private fun statusFile(context: Context) = File(context.filesDir, "update_status")

        internal fun saveLastCheck(context: Context, check: UpdateCheck) {
            try {
                statusFile(context).writeText("${check.timeMs} ${check.outcome.name}")
            } catch (_: IOException) {
                // Only the status text on the Updates screen is lost.
            }
        }
    }
}
