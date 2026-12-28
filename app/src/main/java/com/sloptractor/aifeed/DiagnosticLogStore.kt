package com.sloptractor.aifeed

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.sloptractor.aifeed.logic.DiagnosticLogFormat
import java.io.File
import java.io.IOException
import java.time.ZoneId
import java.util.concurrent.Executors

/**
 * Optional log of what the service saw and did, kept in the app's private storage.
 * It contains on-screen text, so it is written only while the user has turned it on
 * (debug builds start with it on) and leaves the app only through an export the user starts.
 */
class DiagnosticLogStore(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val currentFile = File(appContext.filesDir, "diagnostic.log")
    private val olderFile = File(appContext.filesDir, "diagnostic.old.log")

    fun isEnabled(): Boolean = prefs.getBoolean(KEY_ENABLED, BuildConfig.DEBUG)

    fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun append(messages: List<String>) {
        val timeMs = System.currentTimeMillis()
        FILE_THREAD.execute {
            // Logging must never take the accessibility service down, for example on a full disk.
            try {
                if (currentFile.length() > MAX_FILE_BYTES) {
                    olderFile.delete()
                    currentFile.renameTo(olderFile)
                }
                currentFile.appendText(messages.joinToString("") { DiagnosticLogFormat.encode(timeMs, it) + "\n" })
            } catch (_: IOException) {
            }
        }
    }

    /** Counts entries in the range, then calls [onResult] on the main thread. */
    fun count(fromMs: Long, toMs: Long, onResult: (Int) -> Unit) {
        FILE_THREAD.execute {
            var entries = 0
            val completed = runIo { forEachLine(fromMs, toMs) { entries++ } }
            MAIN_THREAD.post { onResult(if (completed) entries else 0) }
        }
    }

    /** Writes [header] and the entries in the range to [target], then reports success on the main thread. */
    fun export(target: Uri, header: String, fromMs: Long, toMs: Long, onResult: (Boolean) -> Unit) {
        FILE_THREAD.execute {
            val completed = runIo {
                val stream = appContext.contentResolver.openOutputStream(target, "wt")
                    ?: throw IOException("Could not open the chosen file")
                stream.bufferedWriter().use { writer ->
                    writer.appendLine(header).appendLine()
                    val zone = ZoneId.systemDefault()
                    forEachLine(fromMs, toMs) { writer.appendLine(DiagnosticLogFormat.toReadable(it, zone)) }
                }
            }
            MAIN_THREAD.post { onResult(completed) }
        }
    }

    fun clear() {
        FILE_THREAD.execute {
            currentFile.delete()
            olderFile.delete()
        }
    }

    private fun forEachLine(fromMs: Long, toMs: Long, action: (String) -> Unit) {
        for (file in listOf(olderFile, currentFile)) {
            if (!file.exists()) continue
            file.useLines { lines ->
                lines.filter { DiagnosticLogFormat.isInRange(it, fromMs, toMs) }.forEach(action)
            }
        }
    }

    private fun runIo(block: () -> Unit): Boolean =
        try {
            block()
            true
        } catch (_: IOException) {
            false
        } catch (_: SecurityException) {
            // The chosen document can become unavailable before it is written.
            false
        }

    companion object {
        private const val PREFS_NAME = "sloptractor_diagnostic_log"
        private const val KEY_ENABLED = "enabled"

        // Two files of this size are kept, several hundred videos in total.
        private const val MAX_FILE_BYTES = 2L * 1024 * 1024

        // Shared by the service and the settings screen, so reads and writes never overlap.
        private val FILE_THREAD = Executors.newSingleThreadExecutor()
        private val MAIN_THREAD = Handler(Looper.getMainLooper())
    }
}
