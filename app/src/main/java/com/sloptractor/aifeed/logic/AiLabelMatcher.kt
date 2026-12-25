package com.sloptractor.aifeed.logic

/**
 * Pure Kotlin matcher for detecting AI disclosure keywords in visible text and content descriptions.
 */
object AiLabelMatcher {

    val DEFAULT_KEYWORDS: List<String> = listOf(
        "AI-generated",
        "AI content",
        "Content was made with AI",
        "AI info",
        "altered or synthetic",
        "#aiart",
        "#sora",
    )

    /**
     * Parses a newline-separated list of keywords: trims whitespace, drops blanks,
     * and deduplicates case-insensitively while preserving order.
     */
    fun parseKeywords(raw: String): List<String> {
        val seen = LinkedHashSet<String>()
        val result = ArrayList<String>()
        for (line in raw.lineSequence()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            val normalized = trimmed.lowercase()
            if (seen.add(normalized)) {
                result.add(trimmed)
            }
        }
        return result
    }

    /**
     * Returns the first configured keyword found (case-insensitive substring match)
     * in any of [texts], or null if none match.
     */
    fun findMatch(texts: Iterable<String>, keywords: List<String>): String? {
        val cleanKeywords = keywords.mapNotNull { keyword ->
            val trimmed = keyword.trim()
            if (trimmed.isEmpty()) null else trimmed
        }
        if (cleanKeywords.isEmpty()) return null

        for (text in texts) {
            if (text.isBlank()) continue
            for (keyword in cleanKeywords) {
                if (text.contains(keyword, ignoreCase = true)) {
                    return keyword
                }
            }
        }
        return null
    }
}
