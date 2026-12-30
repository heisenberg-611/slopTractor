package com.sloptractor.aifeed

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Keeps internet access limited to downloading the detection database. See rule 1 in CLAUDE.md. */
class NetworkScopeTest {

    private val sources = File("src/main/java").walk().filter { it.extension in setOf("kt", "java") }.toList()
    private val manifest = File("src/main/AndroidManifest.xml").readText()

    @Test
    fun onlyTheDownloaderUsesTheNetwork() {
        val network = Regex(
            """java\.net|javax\.net|java\.nio\.channels|android\.net\.(?!Uri\b)|android\.webkit|""" +
                """openConnection|openStream|Socket|WebView|DownloadManager|MediaPlayer|Runtime\.getRuntime|ProcessBuilder""",
        )
        val users = sources.filter { network.containsMatchIn(it.readText()) }.map { it.name }
        assertEquals(listOf("UpdateDownloader.kt"), users)
    }

    @Test
    fun theDownloaderSeesNothingOfTheApp() {
        val text = sources.single { it.name == "UpdateDownloader.kt" }.readText()
        assertFalse(text.contains("import com.sloptractor"))
        assertFalse(text.contains("Context"))
        assertFalse(text.contains("outputStream"))
        assertEquals(1, Regex("https?://").findAll(text).count())
        val callers = sources.filter { it.readText().contains("UpdateDownloader.") }.map { it.name }
        assertEquals(listOf("UpdateJobService.kt"), callers)
    }

    @Test
    fun manifestKeepsTheLimits() {
        val permissions = Regex("""uses-permission android:name="([^"]+)"""").findAll(manifest).map { it.groupValues[1] }
        assertEquals(
            setOf("android.permission.INTERNET", "android.permission.ACCESS_NETWORK_STATE"),
            permissions.toSet(),
        )
        assertTrue(manifest.contains("""android:process=":updater""""))
        assertTrue(manifest.contains("@xml/network_security_config"))
        val config = File("src/main/res/xml/network_security_config.xml").readText()
        assertEquals(listOf("raw.githubusercontent.com"), Regex("""<domain [^>]*>([^<]+)<""").findAll(config).map { it.groupValues[1] }.toList())
        assertFalse(config.contains("cleartextTrafficPermitted=\"true\""))
    }
}
