package com.sloptractor.aifeed

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import com.sloptractor.aifeed.logic.CaptionClassifier
import com.sloptractor.aifeed.logic.DetectionData
import com.sloptractor.aifeed.logic.ExampleBook
import com.sloptractor.aifeed.logic.ExampleSource
import com.sloptractor.aifeed.logic.LearningExample
import com.sloptractor.aifeed.logic.ModelReport
import com.sloptractor.aifeed.logic.ModelTrainer
import com.sloptractor.aifeed.logic.TrainingResult
import com.sloptractor.aifeed.update.DetectionDatabase
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Captions with a verdict, kept in private storage, and the model trained on them. Captions are
 * recorded only while the user has learning turned on (debug builds start with it on), and leave
 * the app only through an export the user starts.
 */
class LearningStore(context: Context) {

    class Summary(val aiCount: Int, val otherCount: Int, val result: TrainingResult)

    enum class ModelInUse { NONE, OWN, SHARED }

    class Inspection(val report: ModelReport, val modelInUse: ModelInUse, val durationMs: Long)

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val file = File(appContext.filesDir, "learning_examples.tsv")

    fun isRecording(): Boolean = prefs.getBoolean(KEY_RECORDING, BuildConfig.DEBUG)

    fun setRecording(recording: Boolean) {
        prefs.edit().putBoolean(KEY_RECORDING, recording).apply()
    }

    fun isGuessing(): Boolean = prefs.getBoolean(KEY_GUESSING, true)

    fun setGuessing(guessing: Boolean) {
        prefs.edit().putBoolean(KEY_GUESSING, guessing).apply()
    }

    /** What to judge captions with, or null while there is nothing reliable. */
    fun classifier(database: DetectionData): CaptionClassifier? {
        if (!isGuessing()) return null
        return ownClassifier ?: database.classifier
    }

    /** Trains on what is stored. Called when the service starts. */
    fun load() = scheduleTraining(delayMs = 0)

    fun record(example: LearningExample) {
        WORKER.execute {
            loadExamples()
            if (!BOOK.add(example)) return@execute
            try {
                if (++linesInFile > BOOK.all.size + MAX_STALE_LINES) rewriteFile() else append(example)
            } catch (_: IOException) {
                // Learning must never take the accessibility service down, for example on a full disk.
            }
            untrainedExamples += if (example.source == ExampleSource.WATCHED) 1 else WATCHED_PER_TRAINING
            if (untrainedExamples >= WATCHED_PER_TRAINING) scheduleTraining(TRAINING_DELAY_MS)
        }
    }

    fun summarize(onResult: (Summary) -> Unit) {
        WORKER.execute {
            loadExamples()
            val result = lastResult ?: train()
            val summary = Summary(BOOK.aiCount, BOOK.otherCount, result)
            MAIN_THREAD.post { onResult(summary) }
        }
    }

    /** For developers: tests the model on the stored examples without changing the one in use. */
    fun inspect(onResult: (Inspection) -> Unit) {
        WORKER.execute {
            loadExamples()
            val startMs = SystemClock.elapsedRealtime()
            val shared = DetectionDatabase.current(appContext).classifier
            val report = ModelReport.create(BOOK.all, shared?.model)
            val modelInUse = when {
                !isGuessing() -> ModelInUse.NONE
                ownClassifier != null -> ModelInUse.OWN
                shared != null -> ModelInUse.SHARED
                else -> ModelInUse.NONE
            }
            val inspection = Inspection(report, modelInUse, SystemClock.elapsedRealtime() - startMs)
            MAIN_THREAD.post { onResult(inspection) }
        }
    }

    /** Writes the examples to [target], then reports success on the main thread. */
    fun export(target: Uri, onResult: (Boolean) -> Unit) {
        WORKER.execute {
            loadExamples()
            val completed = try {
                val stream = appContext.contentResolver.openOutputStream(target, "wt")
                    ?: throw IOException("Could not open the chosen file")
                stream.bufferedWriter().use { writer -> BOOK.all.forEach { writer.appendLine(it.encode()) } }
                true
            } catch (_: IOException) {
                false
            } catch (_: SecurityException) {
                // The chosen document can become unavailable before it is written.
                false
            }
            MAIN_THREAD.post { onResult(completed) }
        }
    }

    fun clear(onCleared: () -> Unit) {
        WORKER.execute {
            BOOK.clear()
            file.delete()
            linesInFile = 0
            isLoaded = true
            train()
            MAIN_THREAD.post(onCleared)
        }
    }

    private fun loadExamples() {
        if (isLoaded) return
        isLoaded = true
        if (!file.exists()) return
        try {
            file.forEachLine { line ->
                linesInFile++
                LearningExample.decode(line)?.let { BOOK.add(it) }
            }
        } catch (_: IOException) {
            // Continue with what could be read.
        }
    }

    private fun append(example: LearningExample) = file.appendText(example.encode() + "\n")

    private fun rewriteFile() {
        val replacement = File(file.path + ".new")
        replacement.bufferedWriter().use { writer -> BOOK.all.forEach { writer.appendLine(it.encode()) } }
        if (!replacement.renameTo(file)) throw IOException("Could not replace the examples")
        linesInFile = BOOK.all.size
    }

    private fun scheduleTraining(delayMs: Long) {
        // Several reports in a row need only one training.
        plannedTraining?.cancel(false)
        plannedTraining = WORKER.schedule({ loadExamples(); train() }, delayMs, TimeUnit.MILLISECONDS)
    }

    private fun train(): TrainingResult {
        untrainedExamples = 0
        val result = ModelTrainer.train(BOOK.all, DetectionDatabase.current(appContext).classifier?.model)
        ownClassifier = (result as? TrainingResult.Ready)?.classifier
        lastResult = result
        return result
    }

    companion object {
        private const val PREFS_NAME = "sloptractor_learning"
        private const val KEY_RECORDING = "recording"
        private const val KEY_GUESSING = "guessing"
        private const val WATCHED_PER_TRAINING = 20
        private const val TRAINING_DELAY_MS = 10_000L
        private const val MAX_STALE_LINES = 500

        private val MAIN_THREAD = Handler(Looper.getMainLooper())

        // Everything below is shared by the service and the settings screen, and apart from the
        // volatile fields only touched on this thread.
        private val WORKER = Executors.newSingleThreadScheduledExecutor { task ->
            Thread({
                Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
                task.run()
            }, "learning")
        }
        private val BOOK = ExampleBook()
        private var isLoaded = false
        private var linesInFile = 0
        private var untrainedExamples = 0
        private var lastResult: TrainingResult? = null

        @Volatile
        private var plannedTraining: ScheduledFuture<*>? = null

        @Volatile
        private var ownClassifier: CaptionClassifier? = null
    }
}
