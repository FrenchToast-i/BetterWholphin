package com.github.damontecres.wholphin.ui.detail.music

import kotlin.math.roundToLong

/**
 * Reads TTML word-timed lyrics from the ArchiveTune sources (YouLyPlus, lrc.red) into the app's
 * own [LyricSheet].
 *
 * The Jellyfin ArchiveTune Lyrics plugin converts the same TTML into Jellyfin lyric objects, but
 * the remote-search routes that expose them need the "Manage lyrics" permission. The source APIs
 * themselves need no Jellyfin permission, so the radio uses them as a fallback when the saved Jellyfin
 * lyric is line-only. This parser mirrors the plugin's TTML reader: paragraph `<p>` elements become
 * lines, timed `<span>` elements become word cues with character positions and tick times, and
 * untimed spans or text stay as line text.
 *
 * All cue times are Jellyfin ticks (10,000,000 per second), like the rest of the lyric model.
 */
internal object TtmlLyrics {
    private val paragraphRegex = Regex("""(?is)<p\b([^>]*)>(.*?)</p>""")
    private val tokenRegex = Regex("""(?is)<span\b([^>]*)>(.*?)</span>|<br\s*/?>|([^<]+)""")
    private val attributeRegex = Regex("""([A-Za-z_:][\w:.-]*)\s*=\s*(?:"([^"]*)"|'([^']*)')""")
    private val tagRegex = Regex("""(?is)<[^>]*>""")
    private val entityRegex = Regex("""&(#x[0-9a-fA-F]+|#\d+|[A-Za-z]+);""")

    fun isTtml(value: String?): Boolean =
        !value.isNullOrBlank() &&
            value.contains("<tt", ignoreCase = true) &&
            value.contains('>')

    fun parse(body: String?): LyricSheet? {
        if (!isTtml(body)) return null
        val text = body!!.trimStart('\uFEFF').trim()
        val lines =
            paragraphRegex
                .findAll(text)
                .mapNotNull { match ->
                    val paragraphs = attributes(match.groupValues[1])
                    val builder = LineBuilder()
                    tokenRegex.findAll(match.groupValues[2]).forEach { token ->
                        val attrsText = token.groups[1]?.value
                        when {
                            attrsText != null -> {
                                val spanAttrs = attributes(attrsText)
                                val role = spanAttrs["role"].orEmpty()
                                if (
                                    role.equals("x-translation", ignoreCase = true) ||
                                    role.equals("x-roman", ignoreCase = true) ||
                                    role.equals("x-romanization", ignoreCase = true)
                                ) {
                                    return@forEach
                                }
                                val raw = stripTags(decode(token.groupValues[2]))
                                if (role.equals("x-bg", ignoreCase = true)) {
                                    val background = squash(raw)
                                    if (background.isNotEmpty()) builder.append(" ($background)")
                                } else {
                                    val begin = parseTimeSeconds(spanAttrs["begin"])
                                    val end =
                                        parseTimeSeconds(spanAttrs["end"])
                                            ?: parseTimeSeconds(spanAttrs["dur"])?.let { duration ->
                                                begin?.plus(duration)
                                            }
                                    val word = squash(raw)
                                    if (begin != null) {
                                        if (word.isNotEmpty()) builder.word(word, begin, end)
                                    } else if (raw.isNotEmpty()) {
                                        builder.append(raw)
                                    }
                                }
                            }

                            token.value.startsWith("<br", ignoreCase = true) -> builder.append(" ")
                            else -> builder.append(decode(token.groupValues[3]))
                        }
                    }
                    val lineText = builder.text().trimEnd()
                    if (lineText.isEmpty()) return@mapNotNull null
                    val start = parseTimeSeconds(paragraphs["begin"]) ?: builder.firstWordStart
                    if (start == null) return@mapNotNull null
                    val cues = builder.cues().filter { (it.endPosition ?: 0) > (it.position ?: 0) }
                    LyricSheetLine(
                        text = lineText,
                        start = toTicks(start),
                        cues = cues.ifEmpty { null },
                    )
                }.sortedBy { it.start ?: Long.MAX_VALUE }
                .toList()
        if (lines.isEmpty()) return null
        return LyricSheet(
            lyrics = lines,
            metadata = LyricSheetMetadata(isSynced = true),
        )
    }

    /** Parses a TTML clock or offset time into seconds. Mirrors the plugin's TTML time rules. */
    fun parseTimeSeconds(
        raw: String?,
        frameRate: Double = 30.0,
    ): Double? {
        if (raw.isNullOrBlank()) return null
        val value = raw.trim()
        val rate = if (frameRate > 0.0) frameRate else 30.0
        return when {
            value.endsWith("ms", ignoreCase = true) -> value.dropLast(2).toDoubleOrNull()?.div(1000.0)
            value.endsWith("s", ignoreCase = true) -> value.dropLast(1).toDoubleOrNull()
            value.endsWith("m", ignoreCase = true) -> value.dropLast(1).toDoubleOrNull()?.times(60.0)
            value.endsWith("h", ignoreCase = true) -> value.dropLast(1).toDoubleOrNull()?.times(3600.0)
            value.endsWith("f", ignoreCase = true) -> value.dropLast(1).toDoubleOrNull()?.div(rate)
            value.endsWith("t", ignoreCase = true) -> value.dropLast(1).toDoubleOrNull()
            else -> {
                val parts = value.replace(';', ':').split(':')
                if (parts.isEmpty() || parts.size > 4) return null
                val numbers =
                    parts.map { part ->
                        part.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: return null
                    }
                when (parts.size) {
                    1 -> numbers[0]
                    2 -> numbers[0] * 60.0 + numbers[1]
                    3 -> numbers[0] * 3600.0 + numbers[1] * 60.0 + numbers[2]
                    else -> numbers[0] * 3600.0 + numbers[1] * 60.0 + numbers[2] + numbers[3] / rate
                }
            }
        }?.takeIf { it.isFinite() && it >= 0.0 }
    }

    private fun attributes(text: String): Map<String, String> =
        attributeRegex.findAll(text).associate { match ->
            val key = match.groups[1]?.value.orEmpty().substringAfter(':').lowercase()
            val value = match.groups[2]?.value ?: match.groups[3]?.value.orEmpty()
            key to value
        }

    private fun stripTags(text: String): String =
        tagRegex.replace(text) { match ->
            if (match.value.startsWith("<br", ignoreCase = true)) " " else ""
        }

    private fun decode(text: String): String =
        entityRegex.replace(text) { match ->
            val code = match.groupValues[1]
            val decoded =
                when {
                    code.startsWith("#x", ignoreCase = true) ->
                        code
                            .substring(2)
                            .toIntOrNull(16)
                            ?.let { String(Character.toChars(it)) }

                    code.startsWith("#") ->
                        code
                            .substring(1)
                            .toIntOrNull()
                            ?.let { String(Character.toChars(it)) }

                    code.equals("amp", ignoreCase = true) -> "&"
                    code.equals("lt", ignoreCase = true) -> "<"
                    code.equals("gt", ignoreCase = true) -> ">"
                    code.equals("quot", ignoreCase = true) -> "\""
                    code.equals("apos", ignoreCase = true) -> "'"
                    code.equals("nbsp", ignoreCase = true) -> " "
                    else -> null
                }
            decoded ?: match.value
        }

    private fun squash(value: String): String =
        value.trim().replace(Regex("""\s+"""), " ")

    private class LineBuilder {
        private val sb = StringBuilder()
        private val words = mutableListOf<WordCue>()

        fun append(value: String) {
            for (character in value) {
                if (character.isWhitespace()) {
                    if (sb.isNotEmpty() && sb.last() != ' ') sb.append(' ')
                } else {
                    sb.append(character)
                }
            }
        }

        fun word(
            word: String,
            startSeconds: Double,
            endSeconds: Double?,
        ) {
            val position = sb.length
            sb.append(word)
            words +=
                WordCue(
                    position = position,
                    endPosition = sb.length,
                    start = toTicks(startSeconds),
                    end = endSeconds?.let { toTicks(it) },
                )
        }

        fun text(): String = sb.toString()

        fun cues(): List<WordCue> = words.toList()

        val firstWordStart: Double?
            get() = words.firstOrNull()?.start?.let { it.toDouble() / TICKS_PER_SECOND }
    }
}

private const val TICKS_PER_SECOND = 10_000_000.0

private fun toTicks(seconds: Double): Long = (seconds.coerceAtLeast(0.0) * TICKS_PER_SECOND).roundToLong()
