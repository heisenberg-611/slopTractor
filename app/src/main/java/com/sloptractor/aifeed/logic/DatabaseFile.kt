package com.sloptractor.aifeed.logic

import java.security.GeneralSecurityException
import java.security.PrivateKey
import java.security.PublicKey
import java.security.Signature
import java.util.Base64
import java.util.Locale
import kotlin.math.abs

/**
 * The downloadable database: a line with a signature, then lines of "key<TAB>value".
 *
 * Nothing after the signature is looked at until the signature has been verified. The values can
 * only say what to look for. Settings such as auto-skip, and which apps are read, are deliberately
 * not part of the format.
 */
object DatabaseFile {

    const val MAX_BYTES = 512 * 1024

    private const val FORMAT = "1"
    private const val SIGNATURE_ALGORITHM = "SHA256withECDSA"
    private const val MAX_SIGNATURE_LINE_BYTES = 200
    private const val MAX_ENTRIES_PER_KEY = 500
    private const val MAX_WEIGHT = 50f
    private const val WEIGHTS_PER_LINE = 200

    private val TEXT_LENGTH = 3..100
    private val SCREEN_ID_REGEX = Regex("[a-z0-9_]{4,64}")
    // Becomes part of the address of the release page, so nothing but a version number is allowed.
    private val VERSION_NAME_REGEX = Regex("""\d{1,4}(\.\d{1,4}){1,3}""")
    private val SCREEN_ID_KEYS = mapOf(
        "instagram_screen_id" to TargetApp.INSTAGRAM,
        "youtube_screen_id" to TargetApp.YOUTUBE,
    )

    fun sign(payload: String, key: PrivateKey): ByteArray {
        val bytes = payload.toByteArray()
        val signature = Signature.getInstance(SIGNATURE_ALGORITHM).run {
            initSign(key)
            update(bytes)
            sign()
        }
        return Base64.getEncoder().encode(signature) + '\n'.code.toByte() + bytes
    }

    /** Null unless [file] was signed with the key belonging to [key] and its content is valid. */
    fun open(file: ByteArray, key: PublicKey): DetectionData? {
        if (file.size > MAX_BYTES) return null
        val lineEnd = file.indexOf('\n'.code.toByte())
        if (lineEnd !in 1..MAX_SIGNATURE_LINE_BYTES) return null
        val isSigned = try {
            Signature.getInstance(SIGNATURE_ALGORITHM).run {
                initVerify(key)
                update(file, lineEnd + 1, file.size - lineEnd - 1)
                verify(Base64.getDecoder().decode(file.copyOf(lineEnd)))
            }
        } catch (_: GeneralSecurityException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }
        return if (isSigned) parse(String(file, lineEnd + 1, file.size - lineEnd - 1)) else null
    }

    fun encode(data: DetectionData): String = buildString {
        fun line(key: String, value: Any) = append(key).append('\t').append(value).append('\n')
        line("format", FORMAT)
        line("version", data.version)
        data.latestApp?.let {
            line("app_version_code", it.versionCode)
            line("app_version_name", it.versionName)
        }
        data.contentLabels.forEach { line("content_label", it) }
        data.profileLabels.forEach { line("profile_label", it) }
        data.keywords.forEach { line("keyword", it) }
        for ((key, app) in SCREEN_ID_KEYS) data.screenIds[app].orEmpty().forEach { line(key, it) }
        data.classifier?.let { classifier ->
            line("model_features", TextFeatures.VERSION)
            line("model_threshold", classifier.threshold)
            line("model_bias", classifier.model.bias)
            classifier.model.weights.withIndex()
                .map { (index, weight) -> index to String.format(Locale.ROOT, "%.3f", weight) }
                .filter { (_, weight) -> weight.toFloat() != 0f }
                .chunked(WEIGHTS_PER_LINE)
                .forEach { chunk -> line("model_weights", chunk.joinToString(" ") { "${it.first}:${it.second}" }) }
        }
    }

    /** Null if anything is out of range: a half-understood database is worse than the old one. */
    fun parse(payload: String): DetectionData? {
        val values = HashMap<String, MutableList<String>>()
        for (line in payload.lineSequence()) {
            if (line.isBlank() || line.startsWith("//")) continue
            val key = line.substringBefore('\t', missingDelimiterValue = "")
            if (key.isEmpty()) return null
            // Unknown keys are ignored, so that newer databases can add some.
            values.getOrPut(key) { ArrayList() }.add(line.substringAfter('\t').trim())
        }
        if (values.values.any { it.size > MAX_ENTRIES_PER_KEY }) return null
        if (values["format"]?.singleOrNull() != FORMAT) return null
        val version = values["version"]?.singleOrNull()?.toIntOrNull()?.takeIf { it > 0 } ?: return null

        val contentLabels = values["content_label"].orEmpty()
        val profileLabels = values["profile_label"].orEmpty()
        val keywords = values["keyword"].orEmpty()
        val screenIds = SCREEN_ID_KEYS.entries.associate { (key, app) -> app to values[key].orEmpty() }
        val isValid = contentLabels.isNotEmpty() &&
            (contentLabels + profileLabels + keywords).all { it.length in TEXT_LENGTH } &&
            screenIds.values.all { ids -> ids.isNotEmpty() && ids.all { SCREEN_ID_REGEX.matches(it) } }
        if (!isValid) return null

        val hasModel = values["model_features"]?.singleOrNull() == TextFeatures.VERSION.toString()
        val classifier = if (hasModel) parseClassifier(values) ?: return null else null
        val hasApp = "app_version_code" in values || "app_version_name" in values
        val latestApp = if (hasApp) parseApp(values) ?: return null else null
        return DetectionData(version, contentLabels, profileLabels, keywords, screenIds, classifier, latestApp)
    }

    private fun parseApp(values: Map<String, List<String>>): AppRelease? {
        val code = values["app_version_code"]?.singleOrNull()?.toIntOrNull()?.takeIf { it > 0 } ?: return null
        val name = values["app_version_name"]?.singleOrNull()?.takeIf { VERSION_NAME_REGEX.matches(it) } ?: return null
        return AppRelease(code, name)
    }

    private fun parseClassifier(values: Map<String, List<String>>): CaptionClassifier? {
        val threshold = values["model_threshold"]?.singleOrNull()?.toFloatOrNull()?.takeIf { it in 0.5f..1f }
        val bias = values["model_bias"]?.singleOrNull()?.toFloatOrNull()?.takeIf { abs(it) <= MAX_WEIGHT }
        if (threshold == null || bias == null) return null
        val weights = FloatArray(TextFeatures.SIZE)
        for (entry in values["model_weights"].orEmpty().flatMap { it.split(' ') }) {
            val index = entry.substringBefore(':').toIntOrNull()?.takeIf { it in weights.indices } ?: return null
            weights[index] = entry.substringAfter(':').toFloatOrNull()?.takeIf { abs(it) <= MAX_WEIGHT } ?: return null
        }
        return CaptionClassifier(TextModel(bias, weights), threshold)
    }
}
