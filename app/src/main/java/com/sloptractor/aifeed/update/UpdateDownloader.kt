package com.sloptractor.aifeed.update

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/**
 * The only code in the app that uses the network; NetworkScopeTest enforces that.
 *
 * It fetches one fixed address and takes no input, so nothing read from the screen can end up in a
 * request. What it returns is untrusted until DatabaseFile has checked the signature.
 */
internal object UpdateDownloader {

    private const val DATABASE_URL =
        "https://raw.githubusercontent.com/heisenberg-611/slopTractor/main/database/sloptractor.db"

    // Android's default user agent names the phone model and system version.
    private const val USER_AGENT = "SlopTractor"
    private const val TIMEOUT_MS = 15_000
    private const val TOTAL_LIMIT_NS = 60_000_000_000L
    private const val BUFFER_BYTES = 8 * 1024

    @Throws(IOException::class)
    fun download(maxBytes: Int): ByteArray {
        val connection = URL(DATABASE_URL).openConnection() as HttpsURLConnection
        try {
            connection.requestMethod = "GET"
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("User-Agent", USER_AGENT)
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw IOException("HTTP ${connection.responseCode}")
            }
            return readAtMost(connection, maxBytes)
        } finally {
            connection.disconnect()
        }
    }

    private fun readAtMost(connection: HttpsURLConnection, maxBytes: Int): ByteArray {
        val startNs = System.nanoTime()
        val result = ByteArrayOutputStream()
        val buffer = ByteArray(BUFFER_BYTES)
        connection.inputStream.use { input ->
            while (true) {
                val count = input.read(buffer)
                if (count < 0) return result.toByteArray()
                if (result.size() + count > maxBytes) throw IOException("File too large")
                if (System.nanoTime() - startNs > TOTAL_LIMIT_NS) throw IOException("Download too slow")
                result.write(buffer, 0, count)
            }
        }
    }
}
