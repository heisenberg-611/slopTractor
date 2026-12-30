package com.sloptractor.aifeed

import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.widget.Switch
import android.widget.TextView
import com.sloptractor.aifeed.logic.Evaluation
import com.sloptractor.aifeed.logic.ModelTrainer
import com.sloptractor.aifeed.logic.TrainingResult
import com.sloptractor.aifeed.update.DetectionDatabase
import kotlin.math.roundToInt

/** Turns learning from captions on or off, and shows how well it works so far. */
class LearningActivity : SubScreenActivity(R.layout.activity_learning, R.string.learning_header) {

    private lateinit var store: LearningStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = LearningStore(this)
        findViewById<Switch>(R.id.learning_enabled).apply {
            isSaveEnabled = false
            isChecked = store.isRecording()
            setOnCheckedChangeListener { _, isChecked -> store.setRecording(isChecked) }
        }
        findViewById<Switch>(R.id.guessing_enabled).apply {
            isSaveEnabled = false
            isChecked = store.isGuessing()
            setOnCheckedChangeListener { _, isChecked -> store.setGuessing(isChecked) }
        }
        onClick(R.id.export_examples) { chooseFile() }
        onClick(R.id.delete_examples) { confirmDelete() }
    }

    override fun onResume() {
        super.onResume()
        showSummary()
    }

    private fun showSummary() {
        store.summarize { summary ->
            if (isDestroyed) return@summarize
            findViewById<TextView>(R.id.learning_counts).text =
                getString(R.string.learning_counts, summary.aiCount, summary.otherCount)
            findViewById<TextView>(R.id.learning_state).text = describe(summary.result)
        }
    }

    private fun describe(result: TrainingResult): String = when (result) {
        TrainingResult.NotEnoughExamples -> {
            val hasShared = DetectionDatabase.current(this).classifier != null
            val text = getString(
                R.string.learning_collecting,
                ModelTrainer.MIN_AI_EXAMPLES,
                ModelTrainer.MIN_AI_CREATORS,
                ModelTrainer.MIN_OTHER_EXAMPLES,
            )
            if (hasShared) text + " " + getString(R.string.learning_shared_model) else text
        }
        is TrainingResult.NotReliable -> withNumbers(R.string.learning_not_reliable, result.evaluation)
        is TrainingResult.Ready -> withNumbers(R.string.learning_ready, result.evaluation)
    }

    private fun withNumbers(textId: Int, evaluation: Evaluation): String =
        getString(textId, percent(evaluation.foundShare), percent(evaluation.wrongShare))

    private fun percent(share: Float): Int = (share * 100).roundToInt()

    private fun chooseFile() {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("text/tab-separated-values")
            .putExtra(Intent.EXTRA_TITLE, "sloptractor-examples.tsv")
        try {
            @Suppress("DEPRECATION") // The replacement needs an AndroidX dependency.
            startActivityForResult(intent, REQUEST_EXPORT)
        } catch (_: ActivityNotFoundException) {
            toast(getString(R.string.learning_export_failed))
        }
    }

    @Deprecated("The replacement needs an AndroidX dependency.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val target = data?.data
        if (requestCode != REQUEST_EXPORT || resultCode != RESULT_OK || target == null) return
        store.export(target) { succeeded ->
            toast(getString(if (succeeded) R.string.learning_exported else R.string.learning_export_failed))
        }
    }

    private fun confirmDelete() {
        AlertDialog.Builder(this)
            .setTitle(R.string.learning_delete_question)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.learning_delete) { _, _ -> store.clear { showSummary() } }
            .show()
    }

    companion object {
        private const val REQUEST_EXPORT = 1
    }
}
