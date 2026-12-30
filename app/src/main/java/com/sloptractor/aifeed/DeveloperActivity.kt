package com.sloptractor.aifeed

import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import com.sloptractor.aifeed.LearningStore.ModelInUse

/** Hidden until the version number on the main screen is tapped seven times. */
class DeveloperActivity : SubScreenActivity(R.layout.activity_developer, R.string.developer_header) {

    private lateinit var store: LearningStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = LearningStore(this)
        onClick(R.id.evaluate_model) { evaluate() }
        onClick(R.id.developer_off) {
            DeveloperStore(this).isEnabled = false
            finish()
        }
    }

    private fun evaluate() {
        setEvaluating(true)
        store.inspect { inspection ->
            if (isDestroyed) return@inspect
            setEvaluating(false)
            val modelInUse = when (inspection.modelInUse) {
                ModelInUse.NONE -> R.string.developer_model_none
                ModelInUse.OWN -> R.string.developer_model_own
                ModelInUse.SHARED -> R.string.developer_model_shared
            }
            findViewById<TextView>(R.id.model_report).text = getString(
                R.string.developer_report,
                getString(modelInUse),
                inspection.durationMs,
                inspection.report.format(),
            )
            setVisible(R.id.model_report, true)
        }
    }

    private fun setEvaluating(evaluating: Boolean) {
        findViewById<Button>(R.id.evaluate_model).apply {
            isEnabled = !evaluating
            setText(if (evaluating) R.string.developer_evaluating else R.string.developer_evaluate)
        }
    }
}
