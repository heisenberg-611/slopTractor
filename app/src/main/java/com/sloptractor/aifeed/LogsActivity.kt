package com.sloptractor.aifeed

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.widget.Button
import android.widget.RadioGroup
import android.widget.Switch
import com.sloptractor.aifeed.logic.DatabaseNames
import com.sloptractor.aifeed.logic.DiagnosticLogFormat
import com.sloptractor.aifeed.logic.TargetApp
import com.sloptractor.aifeed.update.DetectionDatabase
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Turns the diagnostic log on or off and exports a time range of it to a file the user picks. */
class LogsActivity : SubScreenActivity(R.layout.activity_logs, R.string.logs_header) {

    private lateinit var store: DiagnosticLogStore
    private lateinit var rangeChoice: RadioGroup

    private var customFromMs = 0L
    private var customToMs = 0L

    // Fixed when Export is tapped and kept while the file picker is open.
    private var exportFromMs = 0L
    private var exportToMs = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = DiagnosticLogStore(this)

        val nowMs = System.currentTimeMillis()
        customFromMs = savedInstanceState?.getLong(STATE_CUSTOM_FROM) ?: (nowMs - DateUtils.HOUR_IN_MILLIS)
        customToMs = savedInstanceState?.getLong(STATE_CUSTOM_TO) ?: nowMs
        exportFromMs = savedInstanceState?.getLong(STATE_EXPORT_FROM) ?: 0L
        exportToMs = savedInstanceState?.getLong(STATE_EXPORT_TO) ?: 0L

        findViewById<Switch>(R.id.log_enabled).apply {
            isSaveEnabled = false
            isChecked = store.isEnabled()
            setOnCheckedChangeListener { _, isChecked -> store.setEnabled(isChecked) }
        }
        rangeChoice = findViewById(R.id.range)
        rangeChoice.setOnCheckedChangeListener { _, _ -> showCustomRange() }
        onClick(R.id.custom_from) { pickTime(customFromMs) { customFromMs = it } }
        onClick(R.id.custom_to) { pickTime(customToMs) { customToMs = it } }
        onClick(R.id.export_log) { startExport() }
        onClick(R.id.delete_log) { confirmDelete() }
    }

    override fun onResume() {
        super.onResume()
        showCustomRange()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong(STATE_CUSTOM_FROM, customFromMs)
        outState.putLong(STATE_CUSTOM_TO, customToMs)
        outState.putLong(STATE_EXPORT_FROM, exportFromMs)
        outState.putLong(STATE_EXPORT_TO, exportToMs)
    }

    private fun showCustomRange() {
        setVisible(R.id.custom_range, rangeChoice.checkedRadioButtonId == R.id.range_custom)
        findViewById<Button>(R.id.custom_from).text = getString(R.string.logs_from, displayTime(customFromMs))
        findViewById<Button>(R.id.custom_to).text = getString(R.string.logs_to, displayTime(customToMs))
    }

    private fun displayTime(timeMs: Long): String = DateUtils.formatDateTime(
        this,
        timeMs,
        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH,
    )

    private fun pickTime(initialMs: Long, onPicked: (Long) -> Unit) {
        val zone = ZoneId.systemDefault()
        val initial = LocalDateTime.ofInstant(Instant.ofEpochMilli(initialMs), zone)
        val onDate = { year: Int, month: Int, day: Int ->
            TimePickerDialog(
                this,
                { _, hour, minute ->
                    val picked = LocalDateTime.of(year, month + 1, day, hour, minute)
                    onPicked(picked.atZone(zone).toInstant().toEpochMilli())
                    showCustomRange()
                },
                initial.hour,
                initial.minute,
                DateFormat.is24HourFormat(this),
            ).show()
        }
        DatePickerDialog(
            this,
            { _, year, month, day -> onDate(year, month, day) },
            initial.year,
            initial.monthValue - 1,
            initial.dayOfMonth,
        ).show()
    }

    private fun startExport() {
        val nowMs = System.currentTimeMillis()
        exportToMs = nowMs
        exportFromMs = when (rangeChoice.checkedRadioButtonId) {
            R.id.range_15_minutes -> nowMs - 15 * DateUtils.MINUTE_IN_MILLIS
            R.id.range_1_hour -> nowMs - DateUtils.HOUR_IN_MILLIS
            R.id.range_24_hours -> nowMs - DateUtils.DAY_IN_MILLIS
            R.id.range_custom -> {
                // The picker works in minutes; include the whole last minute.
                exportToMs = customToMs + DateUtils.MINUTE_IN_MILLIS - 1
                customFromMs
            }
            else -> 0L
        }
        if (exportFromMs > exportToMs) {
            toast(getString(R.string.logs_range_reversed))
            return
        }
        store.count(exportFromMs, exportToMs) { entries ->
            if (isDestroyed) return@count
            if (entries == 0) toast(getString(R.string.logs_none_in_range)) else chooseFile()
        }
    }

    private fun chooseFile() {
        val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm", Locale.ROOT))
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TITLE, "sloptractor-log-$stamp.txt")
        try {
            @Suppress("DEPRECATION") // The replacement needs an AndroidX dependency.
            startActivityForResult(intent, REQUEST_EXPORT)
        } catch (_: ActivityNotFoundException) {
            toast(getString(R.string.logs_export_failed))
        }
    }

    @Deprecated("The replacement needs an AndroidX dependency.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val target = data?.data
        if (requestCode != REQUEST_EXPORT || resultCode != RESULT_OK || target == null) return
        store.export(target, exportHeader(), exportFromMs, exportToMs) { succeeded ->
            toast(getString(if (succeeded) R.string.logs_exported else R.string.logs_export_failed))
        }
    }

    private fun exportHeader(): String {
        val zone = ZoneId.systemDefault()
        val keywordStore = KeywordStore(this)
        val pill = PillSettingsStore(this)
        val database = DetectionDatabase.current(this).version
        val from = if (exportFromMs == 0L) "start" else DiagnosticLogFormat.formatTime(exportFromMs, zone)
        return listOf(
            "SlopTractor ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}, ${BuildConfig.BUILD_TYPE})",
            "Phone: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}",
            "Language: ${Locale.getDefault().toLanguageTag()}",
            installedAppVersions(),
            "Database: ${if (database == 0) "built-in" else "${DatabaseNames.nameOf(database)} ($database)"}",
            "Auto-skip: ${if (keywordStore.isAutoSkipEnabled()) "on" else "off"}",
            "Pill: ${pill.visibility}, ${pill.style}, paused=${pill.isPaused()}",
            "Keywords: ${keywordStore.getKeywords().joinToString(" | ")}",
            "Range: $from to ${DiagnosticLogFormat.formatTime(exportToMs, zone)}",
        ).joinToString("\n")
    }

    private fun installedAppVersions(): String =
        TargetApp.entries.flatMap { app ->
            val primary = "${app.displayName} ${versionOf(app.packageName)}"
            val alternates = app.alternatePackageNames.mapNotNull { pkg ->
                val version = installedVersionOrNull(pkg) ?: return@mapNotNull null
                "$pkg $version"
            }
            listOf(primary) + alternates
        }.joinToString()

    private fun installedVersionOrNull(packageName: String): String? =
        try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "unknown"
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }

    private fun versionOf(packageName: String): String =
        installedVersionOrNull(packageName) ?: "not installed"

    private fun confirmDelete() {
        AlertDialog.Builder(this)
            .setTitle(R.string.logs_delete_question)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.logs_delete) { _, _ ->
                store.clear()
                toast(getString(R.string.logs_deleted))
            }
            .show()
    }

    companion object {
        private const val REQUEST_EXPORT = 1
        private const val STATE_CUSTOM_FROM = "custom_from"
        private const val STATE_CUSTOM_TO = "custom_to"
        private const val STATE_EXPORT_FROM = "export_from"
        private const val STATE_EXPORT_TO = "export_to"
    }
}
