package com.sloptractor.aifeed.logic

import com.sloptractor.aifeed.update.DetectionDatabase
import java.io.File
import java.security.KeyPairGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DatabaseFileTest {

    private val keys = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()

    private val data = DetectionData(
        version = 3,
        contentLabels = listOf("AI content"),
        profileLabels = emptyList(),
        keywords = listOf("#aiart"),
        screenIds = TargetApp.entries.associateWith { listOf("some_id") },
        classifier = CaptionClassifier(
            TextModel(-1.5f, FloatArray(TextFeatures.SIZE).also { it[5] = 2.25f; it[16383] = -0.5f }),
            threshold = 0.8f,
        ),
        latestApp = AppRelease(3, "0.3"),
    )
    private val payload = DatabaseFile.encode(data)

    @Test
    fun signedDatabaseIsRead() {
        val opened = DatabaseFile.open(DatabaseFile.sign(payload, keys.private), keys.public)!!
        assertEquals(3, opened.version)
        assertEquals(data.keywords, opened.keywords)
        assertEquals(data.screenIds, opened.screenIds)
        val classifier = opened.classifier!!
        assertEquals(0.8f, classifier.threshold)
        assertEquals(-1.5f, classifier.model.bias)
        assertEquals(2.25f, classifier.model.weights[5])
        assertEquals(-0.5f, classifier.model.weights[16383])
    }

    @Test
    fun anyChangeOrOtherKeyIsRefused() {
        val file = DatabaseFile.sign(payload, keys.private)
        for (index in file.indices step 7) {
            val changed = file.copyOf().also { it[index] = (it[index].toInt() xor 1).toByte() }
            assertNull("byte $index", DatabaseFile.open(changed, keys.public))
        }
        assertNull(DatabaseFile.open(file.copyOf(file.size - 1), keys.public))
        assertNull(DatabaseFile.open(file, DetectionDatabase.publicKey()))
        assertNull(DatabaseFile.open(payload.toByteArray(), keys.public))
        assertNull(DatabaseFile.open(ByteArray(0), keys.public))
        assertNull(DatabaseFile.open(ByteArray(DatabaseFile.MAX_BYTES + 1), keys.public))
    }

    @Test
    fun invalidContentIsRefusedEvenWhenSigned() {
        val broken = listOf(
            payload.replace("format\t1", "format\t2"),
            payload.replace("version\t3", "version\t0"),
            payload.replace("keyword\t#aiart", "keyword\ta"),
            payload.replace("content_label\tAI content\n", ""),
            payload.replace("instagram_screen_id\tsome_id", "instagram_screen_id\t.*"),
            payload.replace("5:2.250", "99999:2.250"),
            payload.replace("5:2.250", "5:NaN"),
            payload.replace("model_threshold\t0.8", "model_threshold\t0.1"),
            payload + "garbage\n",
            payload.replace("app_version_name\t0.3", "app_version_name\t../../evil"),
            payload.replace("app_version_name\t0.3\n", ""),
        )
        for (text in broken) assertNull(text.take(300), DatabaseFile.parse(text))
        assertNotNull("unknown keys are for newer versions", DatabaseFile.parse(payload + "new_key\tx\n"))
    }

    @Test
    fun onlyANewerAppIsOffered() {
        val opened = DatabaseFile.parse(payload)!!
        assertEquals(AppRelease(3, "0.3"), opened.newerApp(installedVersionCode = 2))
        assertNull(opened.newerApp(installedVersionCode = 3))
        assertNull(opened.newerApp(installedVersionCode = 4))
        assertNull(DetectionData.BUILT_IN.newerApp(installedVersionCode = 1))
    }

    @Test
    fun everyVersionHasItsOwnName() {
        assertEquals("Sirius", DatabaseNames.nameOf(1))
        assertEquals("Orion", DatabaseNames.nameOf(2))
        val names = (1..500).map { DatabaseNames.nameOf(it) }
        assertEquals(names.size, names.toSet().size)
    }

    @Test
    fun publishedDatabaseMatchesTheKeyInTheApp() {
        val file = File("../database/sloptractor.db").readBytes()
        assertNotNull(DatabaseFile.open(file, DetectionDatabase.publicKey()))
    }

    @Test
    fun databaseValuesAreUsedForDetection() {
        val nodes = listOf(NodeSnapshot("", "KI-Inhalt", "com.instagram.android:id/new_player", null))
        assertNull(AiLabelMatcher.matchNodes(nodes, emptyList()))
        val match = AiLabelMatcher.matchNodes(nodes, emptyList(), contentLabels = listOf("KI-Inhalt"))
        assertEquals(RuleType.OFFICIAL_LABEL, match?.ruleType)
        assertEquals(true, FeedScreenDetector.isReelsOrShortsScreen(TargetApp.INSTAGRAM, nodes, listOf("new_player")))
        val guess = AiLabelMatcher.matchNodes(nodes, emptyList(), looksLikeAi = true)
        assertEquals(RuleType.CAPTION_MODEL, guess?.ruleType)
    }
}
