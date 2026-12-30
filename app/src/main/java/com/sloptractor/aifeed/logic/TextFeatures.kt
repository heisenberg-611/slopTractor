package com.sloptractor.aifeed.logic

import java.text.Normalizer
import java.util.Locale

/**
 * Turns a video's words into positions in a fixed-size table ("feature hashing"), so the model
 * needs no word list and always has the same small size.
 *
 * The phone and the database tool share this code. Raise [VERSION] when the output changes:
 * weights trained with another version are meaningless.
 */
object TextFeatures {

    const val VERSION = 1
    const val SIZE = 1 shl 14

    private const val MIN_CAPTION_WORDS = 3
    private const val MAX_FEATURES = 256

    // Part of what is hashed: changing one needs a new [VERSION].
    private const val WORD = "w:"
    private const val HASHTAG = "h:"
    private const val WORD_PAIR = "b:"
    private const val SYMBOL = "e:"
    private const val HANDLE_PART = "u:"
    private const val NAME_WORD = "n:"
    private const val PREFIX_LENGTH = 2

    private val WORD_REGEX = Regex("""#?[\p{L}\p{N}][\p{L}\p{M}\p{N}_]*""")
    private val NUMBER_REGEX = Regex("""\p{N}+""")
    private val HANDLE_SEPARATOR_REGEX = Regex("""[^\p{L}]+""")

    // Written without spaces, so "words" are whole sentences there; pairs of characters are used.
    private val UNSPACED_SCRIPTS = setOf(
        Character.UnicodeScript.HAN,
        Character.UnicodeScript.HIRAGANA,
        Character.UnicodeScript.KATAKANA,
        Character.UnicodeScript.THAI,
        Character.UnicodeScript.LAO,
        Character.UnicodeScript.KHMER,
        Character.UnicodeScript.MYANMAR,
    )

    /** Null when the caption is too short to say anything. */
    fun extract(video: VideoText): IntArray? {
        val names = names(video)
        if (names.isEmpty()) return null
        return names.mapTo(LinkedHashSet()) { indexOf(it) }.take(MAX_FEATURES).toIntArray()
    }

    /** The features before hashing, each with a prefix for its kind; empty for a short caption. */
    fun names(video: VideoText): List<String> {
        val caption = normalize(video.caption)
        val words = wordsOf(caption)
        if (words.size < MIN_CAPTION_WORDS) return emptyList()

        val names = ArrayList<String>()
        var previous: String? = null
        for (word in words) {
            val plain = word.removePrefix("#")
            names.add(WORD + plain)
            if (word != plain) names.add(HASHTAG + plain)
            previous?.let { names.add("$WORD_PAIR$it $plain") }
            previous = plain
        }
        symbolsOf(caption).forEach { names.add(SYMBOL + it) }
        normalize(video.handle).split(HANDLE_SEPARATOR_REGEX)
            .filter { it.isNotEmpty() }
            .forEach { names.add(HANDLE_PART + it) }
        wordsOf(normalize(video.displayName)).forEach { names.add(NAME_WORD + it) }
        return names
    }

    /** A name from [names] as a person would write it. */
    fun readable(name: String): String {
        val value = name.drop(PREFIX_LENGTH)
        return when (name.take(PREFIX_LENGTH)) {
            HASHTAG -> "#$value"
            WORD_PAIR -> "\"$value\""
            SYMBOL -> value.toIntOrNull()?.let { String(Character.toChars(it)) } ?: value
            HANDLE_PART -> "$value (in username)"
            NAME_WORD -> "$value (in display name)"
            else -> value
        }
    }

    /** NFKC also turns decorative letters, common in captions, into plain ones. */
    private fun normalize(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase(Locale.ROOT)

    private fun wordsOf(text: String): List<String> =
        WORD_REGEX.findAll(text).flatMap { match ->
            val word = match.value
            when {
                NUMBER_REGEX.matches(word) -> listOf("0")
                word.length > 2 && isUnspaced(word) -> word.removePrefix("#").windowed(2)
                else -> listOf(word)
            }
        }.toList()

    private fun isUnspaced(word: String): Boolean =
        Character.UnicodeScript.of(word.codePointAt(word.length / 2)) in UNSPACED_SCRIPTS

    /** Emoji and similar symbols. */
    private fun symbolsOf(text: String): Set<Int> {
        val symbols = LinkedHashSet<Int>()
        var index = 0
        while (index < text.length) {
            val codePoint = text.codePointAt(index)
            if (Character.getType(codePoint) == Character.OTHER_SYMBOL.toInt()) symbols.add(codePoint)
            index += Character.charCount(codePoint)
        }
        return symbols
    }

    /** String.hashCode is the same everywhere; the mixing spreads it over the low bits. */
    fun indexOf(feature: String): Int {
        var h = feature.hashCode()
        h = (h xor (h ushr 16)) * -0x7a143595
        h = (h xor (h ushr 13)) * -0x3d4d51cb
        return (h xor (h ushr 16)) and (SIZE - 1)
    }
}
