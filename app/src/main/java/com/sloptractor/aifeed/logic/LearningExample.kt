package com.sloptractor.aifeed.logic

/** Why an example counts as AI or not. A higher [strength] replaces a lower one for the same video. */
enum class ExampleSource(val isAi: Boolean, val weight: Float, val strength: Int) {
    /** The user tapped Report & skip. */
    REPORTED(isAi = true, weight = 1f, strength = 2),

    /** The user tapped Not AI. */
    NOT_AI(isAi = false, weight = 1f, strength = 2),

    /** The platform itself labels the video as AI. */
    PLATFORM_LABEL(isAi = true, weight = 1f, strength = 1),

    /** Watched without a report. Weak: some of these are AI videos the user did not notice. */
    WATCHED(isAi = false, weight = 0.3f, strength = 0),
}

data class LearningExample(val source: ExampleSource, val video: VideoText) {

    /** Whether the caption is long enough to learn from. */
    fun isUsable(): Boolean = TextFeatures.extract(video) != null

    /** One line, fields separated by tabs. */
    fun encode(): String =
        listOf(source.name, video.app.name, video.handle, video.displayName, video.caption)
            .joinToString("\t") { escape(it) }

    companion object {
        private const val FIELDS = 5

        fun decode(line: String): LearningExample? {
            val fields = line.split('\t').map { unescape(it) }
            if (fields.size != FIELDS) return null
            val source = ExampleSource.entries.firstOrNull { it.name == fields[0] } ?: return null
            val app = TargetApp.entries.firstOrNull { it.name == fields[1] } ?: return null
            return LearningExample(source, VideoText(app, fields[2], fields[3], fields[4]))
        }

        private fun escape(text: String): String =
            text.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "\\r")

        private fun unescape(text: String): String {
            val result = StringBuilder(text.length)
            var index = 0
            while (index < text.length) {
                val char = text[index++]
                if (char != '\\' || index == text.length) {
                    result.append(char)
                    continue
                }
                when (val escaped = text[index++]) {
                    't' -> result.append('\t')
                    'n' -> result.append('\n')
                    'r' -> result.append('\r')
                    else -> result.append(escaped)
                }
            }
            return result.toString()
        }
    }
}

/** The stored examples: one per video, with the oldest dropped when a side is full. */
class ExampleBook(private val maxPerSide: Int = MAX_PER_SIDE) {

    private val examples = LinkedHashMap<Pair<String, String>, LearningExample>()

    val all: Collection<LearningExample> get() = examples.values
    val aiCount: Int get() = examples.values.count { it.source.isAi && it.isUsable() }
    val otherCount: Int get() = examples.values.count { !it.source.isAi && it.isUsable() }

    /** Returns false if nothing changed. */
    fun add(example: LearningExample): Boolean {
        val key = example.video.handle to example.video.caption
        val known = examples[key]
        if (known == example || (known != null && known.source.strength > example.source.strength)) return false
        examples.remove(key)

        // Earlier videos of this creator were only "not reported yet".
        if (example.source == ExampleSource.REPORTED) {
            examples.values.removeAll {
                it.source == ExampleSource.WATCHED && it.video.handle == example.video.handle
            }
        }
        // The user changed their mind about this creator.
        if (example.source == ExampleSource.NOT_AI) {
            examples.values.removeAll {
                it.source == ExampleSource.REPORTED && it.video.handle == example.video.handle
            }
        }
        examples[key] = example

        val side = examples.values.filter { it.source.isAi == example.source.isAi }
        if (side.size > maxPerSide) {
            // Watched videos arrive constantly and must not push out what the user decided.
            val dropped = side.minBy { it.source.strength }
            examples.remove(dropped.video.handle to dropped.video.caption)
        }
        return true
    }

    fun clear() = examples.clear()

    companion object {
        const val MAX_PER_SIDE = 1_500
    }
}
