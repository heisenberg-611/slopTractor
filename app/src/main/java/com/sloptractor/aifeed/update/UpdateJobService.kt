package com.sloptractor.aifeed.update

import android.app.job.JobParameters
import android.app.job.JobService
import com.sloptractor.aifeed.logic.DatabaseFile
import java.io.IOException
import kotlin.concurrent.thread

/**
 * Runs in its own process (see the manifest), so the code that talks to the network never shares
 * memory with the accessibility service and what it reads from the screen.
 */
class UpdateJobService : JobService() {

    override fun onStartJob(params: JobParameters): Boolean {
        thread(name = "database-update") {
            val outcome = try {
                DetectionDatabase.install(this, UpdateDownloader.download(DatabaseFile.MAX_BYTES))
            } catch (_: IOException) {
                UpdateOutcome.FAILED
            }
            UpdateScheduler.saveLastCheck(this, UpdateCheck(System.currentTimeMillis(), outcome))
            jobFinished(params, false)
        }
        return true
    }

    /** The download has its own time limit; a daily job needs no retry. */
    override fun onStopJob(params: JobParameters): Boolean = false
}
