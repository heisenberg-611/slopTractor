package com.sloptractor.aifeed

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.Switch
import android.widget.TextView
import com.sloptractor.aifeed.logic.PillVisibility
import com.sloptractor.aifeed.update.DetectionDatabase
import com.sloptractor.aifeed.update.UpdateScheduler

class MainActivity : Activity() {

    private lateinit var keywordStore: KeywordStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        keywordStore = KeywordStore(this)
        setContentView(R.layout.activity_main)

        findViewById<Switch>(R.id.auto_skip).apply {
            // The store is the source of truth, not the saved view state.
            isSaveEnabled = false
            isChecked = keywordStore.isAutoSkipEnabled()
            setOnCheckedChangeListener { _, isChecked -> keywordStore.setAutoSkipEnabled(isChecked) }
        }
    }

    override fun onResume() {
        super.onResume()
        showServiceStatus()
        showMenu()
        UpdateScheduler(this).ensureScheduled()
    }

    private fun showMenu() {
        val creators = CreatorBlocklistStore(this).getAll().size
        val keywords = keywordStore.getKeywords().size
        val rules = RuleStatsStore(this).getAllStats().size
        val logging = DiagnosticLogStore(this).isEnabled()

        val pillSettings = PillSettingsStore(this)
        val pillState = when {
            pillSettings.visibility == PillVisibility.HIDDEN || pillSettings.isPaused() -> R.string.pill_state_hidden
            pillSettings.visibility == PillVisibility.MATCHES_ONLY -> R.string.pill_state_matches
            else -> R.string.on
        }

        showMenuRow(R.id.menu_pill, R.string.pill_header, getString(pillState), PillActivity::class.java)
        showMenuRow(R.id.menu_creators, R.string.creators_header, "$creators", CreatorsActivity::class.java)
        showMenuRow(R.id.menu_keywords, R.string.keywords_header, "$keywords", KeywordsActivity::class.java)
        showMenuRow(
            R.id.menu_learning,
            R.string.learning_header,
            getString(if (LearningStore(this).isRecording()) R.string.on else R.string.off),
            LearningActivity::class.java,
        )
        showMenuRow(R.id.menu_stats, R.string.stats_header, "$rules", StatsActivity::class.java)
        val databaseVersion = DetectionDatabase.current(this).version
        showMenuRow(
            R.id.menu_updates,
            R.string.updates_header,
            if (databaseVersion == 0) "" else "$databaseVersion",
            UpdatesActivity::class.java,
        )
        showMenuRow(
            R.id.menu_logs,
            R.string.logs_header,
            getString(if (logging) R.string.on else R.string.off),
            LogsActivity::class.java,
        )
    }

    private fun showMenuRow(rowId: Int, titleId: Int, value: String, screen: Class<out Activity>) {
        val row = findViewById<View>(rowId)
        row.findViewById<TextView>(R.id.menu_title).setText(titleId)
        row.findViewById<TextView>(R.id.menu_value).text = value
        row.setOnClickListener { startActivity(Intent(this, screen)) }
    }

    private fun showServiceStatus() {
        val enabled = isAccessibilityServiceEnabled()
        findViewById<TextView>(R.id.status).apply {
            setText(if (enabled) R.string.status_on else R.string.status_off)
            setTextColor(getColor(if (enabled) R.color.accent else R.color.status_off))
        }
        findViewById<TextView>(R.id.status_hint)
            .setText(if (enabled) R.string.status_on_hint else R.string.status_off_hint)
        findViewById<Button>(R.id.enable_service).apply {
            setText(if (enabled) R.string.manage_service else R.string.enable_service)
            setOnClickListener { if (enabled) openAccessibilitySettings() else showDisclosureDialog() }
        }
    }

    private fun showDisclosureDialog() {
        AlertDialog.Builder(this)
            .setTitle(R.string.disclosure_title)
            .setMessage(R.string.disclosure_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.disclosure_continue) { _, _ -> openAccessibilitySettings() }
            .show()
    }

    private fun openAccessibilitySettings() {
        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val expected = ComponentName(this, AiFeedAccessibilityService::class.java)
        val enabledServices = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ) ?: return false

        return enabledServices
            .split(':')
            .mapNotNull { ComponentName.unflattenFromString(it) }
            .any { it == expected }
    }
}
