package com.sloptractor.aifeed

import android.os.Bundle
import android.widget.LinearLayout
import android.widget.RadioGroup
import android.widget.SeekBar
import android.widget.TextView
import com.sloptractor.aifeed.logic.AiLabelMatcher
import com.sloptractor.aifeed.logic.PillVisibility

class PillActivity : SubScreenActivity(R.layout.activity_pill, R.string.pill_header) {

    private lateinit var store: PillSettingsStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = PillSettingsStore(this)

        bindChoice(
            R.id.visibility,
            mapOf(
                R.id.visibility_always to PillVisibility.ALWAYS,
                R.id.visibility_matches to PillVisibility.MATCHES_ONLY,
                R.id.visibility_hidden to PillVisibility.HIDDEN,
            ),
            store.visibility,
        ) { store.visibility = it }
        bindChoice(
            R.id.size,
            mapOf(
                R.id.size_small to PillSize.SMALL,
                R.id.size_medium to PillSize.MEDIUM,
                R.id.size_large to PillSize.LARGE,
            ),
            store.style.size,
        ) { changeStyle(store.style.copy(size = it)) }
        bindChoice(
            R.id.color,
            mapOf(
                R.id.color_dark to PillColor.DARK,
                R.id.color_light to PillColor.LIGHT,
                R.id.color_green to PillColor.GREEN,
            ),
            store.style.color,
        ) { changeStyle(store.style.copy(color = it)) }
        setUpOpacity()

        onClick(R.id.reset_position) {
            OverlayPositionStore(this).reset()
            toast(getString(R.string.position_reset))
        }
        onClick(R.id.end_pause) {
            store.endPause()
            showPause()
        }
    }

    override fun onResume() {
        super.onResume()
        showPause()
        showPreview()
    }

    private fun setUpOpacity() {
        findViewById<SeekBar>(R.id.opacity).apply {
            isSaveEnabled = false
            min = PillSettingsStore.MIN_OPACITY
            max = PillSettingsStore.MAX_OPACITY
            progress = store.style.opacityPercent
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) =
                    changeStyle(store.style.copy(opacityPercent = value))

                override fun onStartTrackingTouch(bar: SeekBar) = Unit
                override fun onStopTrackingTouch(bar: SeekBar) = Unit
            })
        }
    }

    private fun <T> bindChoice(groupId: Int, choices: Map<Int, T>, current: T, onChosen: (T) -> Unit) {
        findViewById<RadioGroup>(groupId).apply {
            choices.entries.firstOrNull { it.value == current }?.let { check(it.key) }
            setOnCheckedChangeListener { _, checkedId -> choices[checkedId]?.let(onChosen) }
        }
    }

    private fun changeStyle(style: PillStyle) {
        store.style = style
        showPreview()
    }

    private fun showPreview() {
        val style = store.style
        findViewById<TextView>(R.id.opacity_label).text = getString(R.string.pill_opacity, style.opacityPercent)
        val content = PillContent(this, style)
        val match = PillContent.Match(
            title = AiLabelMatcher.OVERLAY_POSSIBLY_AI,
            rule = getString(R.string.pill_preview_rule),
            isGuess = true,
        )
        content.fill(findViewById<LinearLayout>(R.id.preview_normal), match = null, PillContent.Actions())
        content.fill(findViewById<LinearLayout>(R.id.preview_match), match, PillContent.Actions())
    }

    private fun showPause() {
        setVisible(R.id.pause_card, store.isPaused())
    }
}
