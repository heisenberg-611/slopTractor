package com.sloptractor.aifeed.logic

enum class RuleType {
    OFFICIAL_LABEL,
    AI_PROFILE,
    BLOCKED_CREATOR,
    KEYWORD,
    CAPTION_MODEL,
    ;

    /** The platform says so itself; everything else is a guess the user can correct. */
    val isPlatformLabel: Boolean get() = this == OFFICIAL_LABEL || this == AI_PROFILE
}

data class MatchResult(
    val ruleType: RuleType,
    val matchedRule: String,
    val overlayTitle: String,
    val ruleKey: String,
)

/**
 * Pure Kotlin matcher for detecting AI disclosure labels, blocklisted creators,
 * and user-configured keywords/hashtags.
 */
object AiLabelMatcher {

    const val OVERLAY_LABELLED_AI = "Labelled AI"
    const val OVERLAY_AI_PROFILE = "AI profile"
    const val OVERLAY_POSSIBLY_AI = "Possibly AI"

    const val CAPTION_MODEL_RULE = "Caption looks like AI"

    const val OFFICIAL_INSTAGRAM_AI_CONTENT = "AI content"
    const val OFFICIAL_INSTAGRAM_AI_PROFILE = "AI-generated profile"
    const val OFFICIAL_YOUTUBE_AI_LABEL = "AI: Content was made with AI"

    val OFFICIAL_CONTENT_LABELS: List<String> = listOf(
        OFFICIAL_INSTAGRAM_AI_CONTENT,
        OFFICIAL_YOUTUBE_AI_LABEL,
    )

    val OFFICIAL_PROFILE_LABELS: List<String> = listOf(
        OFFICIAL_INSTAGRAM_AI_PROFILE,
    )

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
     * Returns the first configured keyword found in any of [texts], or null if none match.
     * Case-insensitive; a keyword must start at a word boundary ("AI content" does not match
     * "Thai content") but may continue into a longer word ("#aiart" matches "#aiartist").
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
                if (containsAtWordStart(text, keyword)) {
                    return keyword
                }
            }
        }
        return null
    }

    private fun containsAtWordStart(text: String, keyword: String): Boolean {
        var index = text.indexOf(keyword, ignoreCase = true)
        while (index >= 0) {
            val startsMidWord = index > 0 && isLatinWordChar(keyword[0]) && isLatinWordChar(text[index - 1])
            if (!startsMidWord) return true
            index = text.indexOf(keyword, startIndex = index + 1, ignoreCase = true)
        }
        return false
    }

    /** Latin only: scripts such as Japanese do not put spaces between words. */
    private fun isLatinWordChar(char: Char): Boolean =
        char.isDigit() ||
            (char.isLetter() && Character.UnicodeScript.of(char.code) == Character.UnicodeScript.LATIN)

    /**
     * Structured matching with two distinct rule types (plus optional local creator blocklist):
     * 1. Official labels: exact match (case-insensitive) on contentDescription only,
     *    requiring node.text to be blank so captions duplicating text into contentDescription
     *    cannot count as official platform badges.
     * 2. Local reported creator blocklist (matched against extracted creator handle).
     * 3. User keywords/hashtags: case-insensitive match in visible captions/titles (see [findMatch]).
     * 4. The caption model's opinion, passed in as [looksLikeAi].
     */
    fun matchNodes(
        nodes: List<NodeSnapshot>,
        keywords: List<String>,
        creatorHandle: String? = null,
        blockedCreators: Set<String> = emptySet(),
        contentLabels: List<String> = OFFICIAL_CONTENT_LABELS,
        profileLabels: List<String> = OFFICIAL_PROFILE_LABELS,
        looksLikeAi: Boolean = false,
    ): MatchResult? {
        // 1. Official labels. A labelled video outranks a labelled profile wherever each appears.
        findOfficialLabel(nodes, contentLabels)?.let { label ->
            return MatchResult(
                ruleType = RuleType.OFFICIAL_LABEL,
                matchedRule = label,
                overlayTitle = OVERLAY_LABELLED_AI,
                ruleKey = "Official: $label",
            )
        }
        findOfficialLabel(nodes, profileLabels)?.let { label ->
            return MatchResult(
                ruleType = RuleType.AI_PROFILE,
                matchedRule = label,
                overlayTitle = OVERLAY_AI_PROFILE,
                ruleKey = "Profile: $label",
            )
        }

        // 2. Local creator blocklist.
        val normalizedHandle = creatorHandle?.trim()?.removePrefix("@")?.lowercase()
        if (!normalizedHandle.isNullOrEmpty() && blockedCreators.contains(normalizedHandle)) {
            return MatchResult(
                ruleType = RuleType.BLOCKED_CREATOR,
                matchedRule = "@$normalizedHandle",
                overlayTitle = OVERLAY_POSSIBLY_AI,
                ruleKey = "Reported: @$normalizedHandle",
            )
        }

        // 3. User keywords and hashtags contained in captions or titles.
        val captionOrTitleTexts = extractCaptionAndTitleTexts(nodes)
        val matchedKeyword = findMatch(captionOrTitleTexts, keywords)
        if (matchedKeyword != null) {
            return MatchResult(
                ruleType = RuleType.KEYWORD,
                matchedRule = matchedKeyword,
                overlayTitle = OVERLAY_POSSIBLY_AI,
                ruleKey = "Keyword: $matchedKeyword",
            )
        }

        // 4. Caption model.
        if (looksLikeAi) {
            return MatchResult(
                ruleType = RuleType.CAPTION_MODEL,
                matchedRule = CAPTION_MODEL_RULE,
                overlayTitle = OVERLAY_POSSIBLY_AI,
                ruleKey = CAPTION_MODEL_RULE,
            )
        }

        return null
    }

    /** Exact match on contentDescription of nodes with blank text; see [matchNodes]. */
    private fun findOfficialLabel(nodes: List<NodeSnapshot>, labels: List<String>): String? =
        nodes.asSequence()
            .filter { it.text.isNullOrBlank() }
            .mapNotNull { it.contentDescription?.trim() }
            .firstNotNullOfOrNull { desc -> labels.firstOrNull { desc.equals(it, ignoreCase = true) } }

    /**
     * Extracts text candidates for keyword/hashtag matching, skipping known non-caption
     * system chrome like "Translate with AI".
     */
    private fun extractCaptionAndTitleTexts(nodes: List<NodeSnapshot>): List<String> {
        val result = LinkedHashSet<String>()
        for (node in nodes) {
            val text = node.text?.trim()
            if (!text.isNullOrEmpty() && !isIgnoredChrome(text)) {
                result.add(text)
            }
            val desc = node.contentDescription?.trim()
            if (!desc.isNullOrEmpty() && !isIgnoredChrome(desc)) {
                result.add(desc)
            }
        }
        return result.toList()
    }

    private fun isIgnoredChrome(value: String): Boolean =
        value.equals("Translate with AI", ignoreCase = true)
}
