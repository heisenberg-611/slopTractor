package com.sloptractor.aifeed.logic

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One stored log line is "<epoch ms><tab><message>". Times become readable only on export. */
object DiagnosticLogFormat {

    private const val SEPARATOR = '\t'
    private val TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS xx", Locale.ROOT)

    fun encode(timeMs: Long, message: String): String =
        "$timeMs$SEPARATOR" + message.replace("\r", "").replace("\n", "\\n")

    fun isInRange(line: String, fromMs: Long, toMs: Long): Boolean {
        val timeMs = line.substringBefore(SEPARATOR, "").toLongOrNull() ?: return false
        return timeMs in fromMs..toMs
    }

    fun toReadable(line: String, zone: ZoneId): String {
        val timeMs = line.substringBefore(SEPARATOR, "").toLongOrNull() ?: return line
        return "${formatTime(timeMs, zone)}  ${line.substringAfter(SEPARATOR)}"
    }

    fun formatTime(timeMs: Long, zone: ZoneId): String =
        TIME_FORMAT.format(Instant.ofEpochMilli(timeMs).atZone(zone))
}
