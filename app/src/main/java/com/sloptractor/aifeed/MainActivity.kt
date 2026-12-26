package com.sloptractor.aifeed

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var keywordStore: KeywordStore
    private lateinit var creatorBlocklistStore: CreatorBlocklistStore
    private lateinit var ruleStatsStore: RuleStatsStore
    private lateinit var overlayPositionStore: OverlayPositionStore
    private lateinit var statusView: TextView
    private lateinit var keywordsInput: EditText
    private lateinit var statsView: TextView
    private lateinit var blocklistView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        keywordStore = KeywordStore(this)
        creatorBlocklistStore = CreatorBlocklistStore(this)
        ruleStatsStore = RuleStatsStore(this)
        overlayPositionStore = OverlayPositionStore(this)

        val rootScroll = ScrollView(this)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(24))
        }

        val titleView = TextView(this).apply {
            text = "SlopTractor (Feasibility Test)"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTypeface(typeface, Typeface.BOLD)
        }

        val subtitleView = TextView(this).apply {
            text = "Tests whether AccessibilityService can detect AI labels on Instagram Reels and YouTube Shorts. Runs locally with no internet permission."
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, dp(6), 0, dp(16))
        }

        statusView = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, 0, 0, dp(10))
        }

        val enableButton = Button(this).apply {
            text = "Enable Accessibility Service"
            setOnClickListener { showDisclosureDialog() }
        }

        val keywordsHeader = TextView(this).apply {
            text = "User Keywords & Hashtags (one per line, case-insensitive):"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(22), 0, dp(6))
        }

        keywordsInput = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 6
            gravity = Gravity.TOP or Gravity.START
            setText(keywordStore.getRawKeywordsText())
        }

        val buttonRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(10), 0, 0)
        }

        val saveButton = Button(this).apply {
            text = "Save Keywords"
            setOnClickListener {
                val saved = keywordStore.saveRawKeywordsText(keywordsInput.text.toString())
                keywordsInput.setText(saved.joinToString("\n"))
                Toast.makeText(
                    this@MainActivity,
                    "Saved ${saved.size} keyword(s)",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }

        val resetButton = Button(this).apply {
            text = "Reset Defaults"
            setOnClickListener {
                val defaults = keywordStore.resetToDefaults()
                keywordsInput.setText(defaults.joinToString("\n"))
                Toast.makeText(
                    this@MainActivity,
                    "Reset to default keywords",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }

        buttonRow.addView(saveButton)
        buttonRow.addView(resetButton)

        val statsHeader = TextView(this).apply {
            text = "Skip / Keep Counters (per rule):"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(22), 0, dp(6))
        }

        statsView = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        }

        val resetStatsButton = Button(this).apply {
            text = "Reset Counters"
            setOnClickListener {
                ruleStatsStore.reset()
                updateStatsAndBlocklist()
                Toast.makeText(this@MainActivity, "Counters reset", Toast.LENGTH_SHORT).show()
            }
        }

        val blocklistHeader = TextView(this).apply {
            text = "Reported AI Creators (local blocklist):"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(20), 0, dp(6))
        }

        blocklistView = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        }

        val clearBlocklistButton = Button(this).apply {
            text = "Clear Blocklist"
            setOnClickListener {
                creatorBlocklistStore.clear()
                updateStatsAndBlocklist()
                Toast.makeText(this@MainActivity, "Blocklist cleared", Toast.LENGTH_SHORT).show()
            }
        }

        val resetPositionButton = Button(this).apply {
            text = "Reset button position"
            setOnClickListener {
                overlayPositionStore.reset()
                Toast.makeText(this@MainActivity, "Button position reset", Toast.LENGTH_SHORT).show()
            }
        }

        val autoSkipSwitch = Switch(this).apply {
            text = "Auto-skip matched AI content"
            isChecked = keywordStore.isAutoSkipEnabled()
            setPadding(0, dp(14), 0, dp(4))
            setOnCheckedChangeListener { _, isChecked ->
                keywordStore.setAutoSkipEnabled(isChecked)
                val msg = if (isChecked) "Auto-skip enabled" else "Auto-skip disabled"
                Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
            }
        }

        val autoSkipHint = TextView(this).apply {
            text = "Off by default. When on, matched AI videos swipe up automatically instead of waiting for Skip/Keep."
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, 0, 0, dp(8))
        }

        container.addView(titleView)
        container.addView(subtitleView)
        container.addView(statusView)
        container.addView(enableButton)
        container.addView(resetPositionButton)
        container.addView(autoSkipSwitch)
        container.addView(autoSkipHint)
        container.addView(keywordsHeader)
        container.addView(keywordsInput)
        container.addView(buttonRow)
        container.addView(statsHeader)
        container.addView(statsView)
        container.addView(resetStatsButton)
        container.addView(blocklistHeader)
        container.addView(blocklistView)
        container.addView(clearBlocklistButton)

        rootScroll.addView(container)
        setContentView(rootScroll)
    }

    override fun onResume() {
        super.onResume()
        updateServiceStatus()
        updateStatsAndBlocklist()
    }

    private fun updateStatsAndBlocklist() {
        val stats = ruleStatsStore.getAllStats()
        statsView.text = if (stats.isEmpty()) {
            "No Skip/Keep actions recorded yet."
        } else {
            stats.joinToString("\n") { stat ->
                "• ${stat.ruleKey} — Skip: ${stat.skips} | Keep: ${stat.keeps}"
            }
        }

        val blocked = creatorBlocklistStore.getAllEntriesFormatted()
        blocklistView.text = if (blocked.isEmpty()) {
            "None reported yet. Tap \"Report AI\" on any Reel or Short to add its creator."
        } else {
            blocked.joinToString("\n") { "• $it" }
        }
    }

    private fun showDisclosureDialog() {
        AlertDialog.Builder(this)
            .setTitle("Accessibility Service Disclosure")
            .setMessage(
                "SlopTractor uses Android's AccessibilityService strictly for this local feasibility test:\n\n" +
                    "• Scope: Only Instagram (com.instagram.android) and YouTube (com.google.android.youtube), and only on Reels/Shorts screens.\n" +
                    "• Data read: Visible text and content descriptions on screen to match official AI labels, reported creators, and your configured keywords (and log under tag AIFEED in debug builds).\n" +
                    "• Privacy: This app has NO INTERNET permission. Nothing leaves your device.\n" +
                    "• Gestures: By default the app never swipes automatically and only swipes up when you tap \"Skip\". If you turn on Auto-skip, matched AI videos swipe up automatically.\n\n" +
                    "Note (Android 13+): If the toggle is grayed out for a sideloaded APK, open App Info for SlopTractor → ⋮ menu → Allow restricted settings first.",
            )
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Continue to Settings") { _, _ ->
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
            .show()
    }

    private fun updateServiceStatus() {
        val enabled = isAccessibilityServiceEnabled()
        statusView.text = if (enabled) {
            "Service status: ENABLED"
        } else {
            "Service status: DISABLED"
        }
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

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics,
        ).toInt()
}
