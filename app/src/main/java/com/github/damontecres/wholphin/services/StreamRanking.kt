package com.github.damontecres.wholphin.services

import kotlinx.serialization.Serializable
import java.util.Locale

/** What kind of release a source looks like, from least to most trustworthy. */
enum class SourceType {
    REMUX,
    BLU_RAY,
    WEB_DL,
    WEB_RIP,
    HDTV,
    SCREENER,
    TELESYNC,
    CAM,
    UNKNOWN,
}

/** The codenames the player's debug stream list uses, best first. */
val STREAM_CODENAMES: List<String> = listOf("alpha", "bravo", "charlie")

/** Everything known about one candidate before it is scored. */
data class StreamCandidate(
    /** The server's original position, used only as the last tie-breaker. */
    val index: Int,
    /** The URL handed to the player (the proxy URL for the personal stream server). */
    val url: String,
    /** Stable identity of the source across answers: provider plus host. */
    val sourceKey: String,
    val upstreamUrl: String = "",
    val provider: String? = null,
    val providerName: String? = null,
    val protocol: String? = null,
    val declaredQuality: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val bitrateBps: Long? = null,
    val codecs: String? = null,
    val audioLanguages: Set<String> = emptySet(),
    val sourceType: SourceType = SourceType.UNKNOWN,
    val releaseGroup: String? = null,
    val fileSizeBytes: Long? = null,
    val durationMinutes: Int? = null,
    val seeders: Int? = null,
    val health: Float? = null,
    /** True/ false only when the name or path actually proves it; null means unknown. */
    val titleMatches: Boolean? = null,
    val yearMatches: Boolean? = null,
    val episodeMatches: Boolean? = null,
    val imdbId: String? = null,
    val isJunk: Boolean = false,
    val isCameraRecording: Boolean = false,
    /** The probe could not fetch this source (timeout, HTTP error, dead address). */
    val probeFailed: Boolean = false,
) {
    /** Provider part of [sourceKey], used for learned preferences. */
    val providerKey: String get() = sourceKey.substringBefore('|').ifBlank { sourceKey }

    val host: String get() = sourceKey.substringAfter('|', "")
}

/** The title being streamed, for matching and for learned preferences. */
data class StreamTitleContext(
    val title: String? = null,
    val year: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val imdbId: String? = null,
    val durationMinutes: Int? = null,
    val preferredLanguage: String = "eng",
)

/** One scored candidate. [rejected] candidates are never offered to the player. */
data class RankedStream(
    val candidate: StreamCandidate,
    val score: Int,
    val rejected: Boolean = false,
)

/** One source's history, stored per profile. */
@Serializable
data class StreamPickRecord(
    val sourceKey: String,
    /** Empty for the cross-title record; the title key for a title-specific record. */
    val titleKey: String = "",
    val chosen: Int = 0,
    val played: Int = 0,
    val failed: Int = 0,
    val updatedAtMs: Long = 0L,
)

/** Learned stream choices and outcomes for one profile. */
@Serializable
data class StreamHistory(
    /** The viewer's last explicit pick for a title, as a provider key. */
    val titleChoice: Map<String, String> = emptyMap(),
    val records: List<StreamPickRecord> = emptyList(),
) {
    fun record(
        sourceKey: String,
        titleKey: String,
    ): StreamPickRecord? =
        records.firstOrNull { it.sourceKey == sourceKey && it.titleKey == titleKey }

    fun recordsForProvider(
        providerKey: String,
        titleKey: String,
    ): List<StreamPickRecord> =
        records.filter {
            it.sourceKey == providerKey && (it.titleKey.isEmpty() || it.titleKey == titleKey)
        }
}

/** The title key shared by the picker, the router and the player's debug list. */
fun streamTitleKey(
    tmdbId: Int,
    season: Int?,
    episode: Int?,
): String =
    if (season != null || episode != null) {
        "tv_${tmdbId}_${season ?: 0}_${episode ?: 0}"
    } else {
        "movie_$tmdbId"
    }

fun streamTitleKey(item: TmdbItem): String =
    if (item.isMovie) "movie_${item.id}" else "tv_${item.id}_${item.season ?: 0}_${item.episode ?: 0}"

/**
 * The stream picker's scoring rules.
 *
 * Pure and deterministic: the same title, candidate list and history always produce the same
 * order. The score is a sum of independent traits so one missing fact does not hide the rest.
 * Facts that prove a source is the wrong thing (a wrong year, a wrong episode, a trailer, a news
 * clip) reject it outright rather than merely lowering its score.
 */
object StreamRanker {
    private val trustedGroups =
        setOf(
            "flux", "ntb", "edith", "hone", "tepes", "sparks", "syncopy", "peculate", "megusta",
            "galaxyrg", "evo", "killers", "fgt", "rarbg", "yts", "ntg", "bone", "qxr", "tigole",
            "don", "cmrg", "deflate", "smurf", "ethel", "cbfm", "nosivid", "pahe", "psa", "lazy",
            "rmteam", "varyg", "stuttershit", "bdremux", "framestor",
        )

    private val englishLanguages = setOf("eng", "en", "english")

    /** Rank every candidate, rejected ones last, in a stable order. */
    fun rank(
        candidates: List<StreamCandidate>,
        context: StreamTitleContext = StreamTitleContext(),
        history: StreamHistory = StreamHistory(),
        titleKey: String = "",
    ): List<RankedStream> =
        candidates
            .map { candidate -> evaluate(candidate, context, history, titleKey) }
            .sortedWith(
                compareBy<RankedStream> { it.rejected }
                    .thenByDescending { it.score }
                    .thenBy { it.candidate.sourceKey }
                    .thenBy { it.candidate.upstreamUrl }
                    .thenBy { it.candidate.index },
            )

    /** The candidates worth offering to the player, best first; rejected sources are gone. */
    fun pick(
        candidates: List<StreamCandidate>,
        context: StreamTitleContext = StreamTitleContext(),
        history: StreamHistory = StreamHistory(),
        titleKey: String = "",
    ): List<RankedStream> = rank(candidates, context, history, titleKey).filterNot { it.rejected }

    fun evaluate(
        candidate: StreamCandidate,
        context: StreamTitleContext = StreamTitleContext(),
        history: StreamHistory = StreamHistory(),
        titleKey: String = "",
    ): RankedStream {
        val imdbMismatch =
            !candidate.imdbId.isNullOrBlank() &&
                !context.imdbId.isNullOrBlank() &&
                !candidate.imdbId.equals(context.imdbId, ignoreCase = true)
        val rejected =
            candidate.isJunk ||
                candidate.titleMatches == false ||
                candidate.yearMatches == false ||
                candidate.episodeMatches == false ||
                imdbMismatch
        if (rejected) return RankedStream(candidate, Int.MIN_VALUE / 4, rejected = true)

        var score = 0

        // Picture size and bitrate: the largest, best-fed picture wins.
        val effectiveWidth = candidate.width ?: qualityWidth(candidate.declaredQuality)
        val effectiveHeight = candidate.height
        score += resolutionScore(effectiveWidth)
        val bitrate = candidate.bitrateBps ?: 0L
        score += bitrateScore(bitrate)
        if (effectiveWidth != null && effectiveWidth >= 1900 && bitrate in 1..1_499_999) {
            // A "1080p" stream under 1.5 Mbps is not a real 1080p release.
            score -= 450
        } else if (effectiveWidth != null && effectiveWidth >= 1200 && bitrate in 1..799_999) {
            score -= 280
        }

        // Release type and group.
        score += sourceTypeScore(candidate.sourceType)
        score += releaseGroupScore(candidate.releaseGroup)

        // Camera recordings and phone-shot copies look like a release in name only.
        if (candidate.isCameraRecording ||
            candidate.sourceType == SourceType.CAM ||
            candidate.sourceType == SourceType.TELESYNC
        ) {
            score -= 900
        }
        if (effectiveWidth != null &&
            effectiveWidth <= 720 &&
            bitrate in 1..899_999
        ) {
            score -= 350
        }

        // File size and size per minute.
        score += sizeScore(candidate.fileSizeBytes, candidate.durationMinutes ?: context.durationMinutes)

        // Health, seeders and probe result.
        score += seederScore(candidate.seeders)
        candidate.health?.let { score += (it.coerceIn(0f, 1f) * 100f).toInt() }
        if (candidate.probeFailed) score -= 1800

        // Language: proper English audio is the default; an explicitly foreign-only source loses.
        score += languageScore(candidate.audioLanguages, context.preferredLanguage)

        // Title, year, episode and id matches.
        when (candidate.titleMatches) {
            true -> score += 300
            else -> Unit
        }
        when (candidate.yearMatches) {
            true -> score += 220
            else -> Unit
        }
        when (candidate.episodeMatches) {
            true -> score += 320
            else -> Unit
        }
        if (!candidate.imdbId.isNullOrBlank() &&
            !context.imdbId.isNullOrBlank() &&
            candidate.imdbId.equals(context.imdbId, ignoreCase = true)
        ) {
            score += 260
        }

        // Learned behaviour: explicit picks, good plays and failures.
        score += learnedScore(candidate, history, titleKey)

        return RankedStream(candidate, score)
    }

    private fun resolutionScore(width: Int?): Int =
        when {
            width == null || width <= 0 -> 0
            width >= 3000 -> 1400
            width >= 1900 -> 1100
            width >= 1200 -> 750
            width >= 850 -> 420
            width >= 600 -> 220
            else -> 80
        }

    private fun bitrateScore(bitrateBps: Long): Int {
        if (bitrateBps <= 0L) return 0
        val mbps = bitrateBps / 1_000_000.0
        return (mbps.coerceIn(0.0, 12.0) * 70.0).toInt()
    }

    private fun sourceTypeScore(type: SourceType): Int =
        when (type) {
            SourceType.REMUX -> 600
            SourceType.BLU_RAY -> 480
            SourceType.WEB_DL -> 420
            SourceType.WEB_RIP -> 280
            SourceType.HDTV -> 160
            SourceType.SCREENER -> -250
            SourceType.TELESYNC -> -700
            SourceType.CAM -> -900
            SourceType.UNKNOWN -> 0
        }

    private fun releaseGroupScore(group: String?): Int {
        val normalized = group?.trim()?.lowercase(Locale.ROOT) ?: return 0
        if (normalized.isEmpty()) return 0
        if (normalized.contains("cam") || normalized.contains("ts")) return -500
        return if (normalized in trustedGroups) 180 else 0
    }

    private fun sizeScore(
        sizeBytes: Long?,
        durationMinutes: Int?,
    ): Int {
        if (sizeBytes == null || sizeBytes <= 0L) return 0
        val megabytes = sizeBytes / 1_048_576.0
        if (durationMinutes != null && durationMinutes > 0) {
            val perMinute = megabytes / durationMinutes
            return when {
                perMinute < 1.5 -> -350
                perMinute < 4.0 -> 60
                perMinute <= 140.0 -> 140
                perMinute <= 260.0 -> 40
                else -> -80
            }
        }
        return when {
            megabytes < 50.0 -> -250
            megabytes < 300.0 -> 40
            megabytes < 700.0 -> 70
            else -> 100
        }
    }

    private fun seederScore(seeders: Int?): Int =
        when {
            seeders == null -> 0
            seeders <= 0 -> -150
            seeders >= 50 -> 160
            seeders >= 10 -> 110
            else -> 50
        }

    /** Whether the source has audio in the viewer's language. */
    private fun languageScore(
        languages: Set<String>,
        preferredLanguage: String,
    ): Int {
        if (languages.isEmpty()) return 0
        val wanted = preferredLanguage.lowercase(Locale.ROOT)
        val normalized = languages.map { it.trim().lowercase(Locale.ROOT) }
        val hasWanted =
            if (wanted in englishLanguages) {
                normalized.any { it in englishLanguages || it.startsWith("en-") }
            } else {
                normalized.any { it == wanted || it.startsWith("$wanted-") }
            }
        return if (hasWanted) 250 else -420
    }

    private fun learnedScore(
        candidate: StreamCandidate,
        history: StreamHistory,
        titleKey: String,
    ): Int {
        if (history.records.isEmpty() && history.titleChoice.isEmpty()) return 0
        var score = 0
        val providerKey = candidate.providerKey
        if (titleKey.isNotBlank() && history.titleChoice[titleKey] == providerKey) {
            score += 4000
        }
        val records = history.recordsForProvider(providerKey, titleKey)
        for (record in records) {
            val titleSpecific = record.titleKey.isNotEmpty() && titleKey.isNotBlank()
            if (titleSpecific) {
                score += record.played.coerceAtMost(3) * 240
                // A failure on this title outweighs a past pick: the viewer saw it break.
                score -= record.failed.coerceAtMost(3) * 5000
            } else {
                score += record.played.coerceAtMost(5) * 60
                score -= record.failed.coerceAtMost(5) * 400
            }
            score += record.chosen.coerceAtMost(3) * 80
        }
        return score
    }

    /** A short human line for the debug list, e.g. "1080p · 4.6 Mbps · Primary". */
    fun describe(candidate: StreamCandidate): String {
        val resolution =
            resolutionLabel(candidate.width ?: qualityWidth(candidate.declaredQuality), candidate.height)
                ?: candidate.declaredQuality?.takeIf { it.isNotBlank() }
        val bitrate =
            candidate.bitrateBps?.takeIf { it > 0L }?.let {
                String.format(Locale.US, "%.1f Mbps", it / 1_000_000.0)
            }
        val provider = candidate.providerName?.takeIf { it.isNotBlank() }
        val type =
            when (candidate.sourceType) {
                SourceType.REMUX -> "REMUX"
                SourceType.BLU_RAY -> "Blu-ray"
                SourceType.WEB_DL -> "WEB-DL"
                SourceType.WEB_RIP -> "WEBRip"
                SourceType.HDTV -> "HDTV"
                SourceType.SCREENER -> "Screener"
                SourceType.TELESYNC -> "Telesync"
                SourceType.CAM -> "CAM"
                SourceType.UNKNOWN -> null
            }
        return listOfNotNull(resolution, bitrate, provider, type).joinToString(" · ").ifBlank { "Stream" }
    }
}

// ---------------------------------------------------------------------------------------------
// Fact parsing
// ---------------------------------------------------------------------------------------------

private val junkPattern =
    Regex(
        """(?:^|[^a-z0-9])(trailer|teaser|news|newscast|clip|sample|interview|reaction|recap|promo|featurette|blooper|deleted|makingof|behindthescenes|advert|commercial)(?:[^a-z0-9]|$)""",
        RegexOption.IGNORE_CASE,
    )

private val episodePatterns =
    listOf(
        Regex("""(?:^|[^a-z0-9])s(\d{1,2})[\s._-]?e(\d{1,2})(?:[^a-z0-9]|$)"""),
        Regex("""(?:^|[^a-z0-9])(\d{1,2})x(\d{1,2})(?:[^a-z0-9]|$)"""),
        Regex("""season[\s._-]?(\d{1,2})[\s._-]?episode[\s._-]?(\d{1,2})"""),
        Regex("""(?:^|/)tv/[^/]+/(\d{1,2})/(\d{1,2})(?:/|$)"""),
    )

private val yearPattern = Regex("""(?:^|[^0-9])((?:19|20)\d{2})(?:[^0-9]|$)""")
private val imdbPattern = Regex("""tt\d{5,9}""", RegexOption.IGNORE_CASE)

/** True when the text carries a word that marks a clip rather than the title itself. */
fun looksLikeJunk(text: String): Boolean = junkPattern.containsMatchIn(text)

/** Detect the release type named in a file name or path. */
fun parseSourceType(text: String): SourceType {
    val lower = text.lowercase(Locale.ROOT)
    val checks =
        listOf(
            SourceType.REMUX to Regex("""(?:^|[^a-z0-9])remux(?:[^a-z0-9]|$)"""),
            SourceType.CAM to Regex("""(?:^|[^a-z0-9])(camrip|hdcam|cam)(?:[^a-z0-9]|$)"""),
            SourceType.TELESYNC to Regex("""(?:^|[^a-z0-9])(telesync|hdts|telecine)(?:[^a-z0-9]|$)"""),
            SourceType.SCREENER to Regex("""(?:^|[^a-z0-9])(screener|dvdscr|scr)(?:[^a-z0-9]|$)"""),
            SourceType.WEB_DL to Regex("""(?:^|[^a-z0-9])web[\s._-]?dl(?:[^a-z0-9]|$)"""),
            SourceType.WEB_RIP to Regex("""(?:^|[^a-z0-9])web[\s._-]?rip(?:[^a-z0-9]|$)"""),
            SourceType.BLU_RAY to Regex("""(?:^|[^a-z0-9])(blu[\s._-]?ray|bdrip|brrip)(?:[^a-z0-9]|$)"""),
            SourceType.HDTV to Regex("""(?:^|[^a-z0-9])(hdtv|hdrip|dvdrip)(?:[^a-z0-9]|$)"""),
        )
    return checks.firstOrNull { it.second.containsMatchIn(lower) }?.first ?: SourceType.UNKNOWN
}

/** A release group written as -GROUP or [GROUP], if the name carries one. */
fun parseReleaseGroup(text: String): String? {
    val trimmed = text.trim().trimEnd('/')
    val bracket = Regex("""\[([A-Za-z0-9]{2,15})]$""").find(trimmed)?.groupValues?.get(1)
    if (bracket != null) return bracket
    val dash =
        Regex("""-([A-Za-z0-9]{2,15})(?:\.(?:mkv|mp4|avi|m3u8)|$)""", RegexOption.IGNORE_CASE)
            .find(trimmed)
            ?.groupValues
            ?.get(1)
    return dash?.takeUnless { it.lowercase(Locale.ROOT) in NON_GROUP_WORDS }
}

private val NON_GROUP_WORDS = setOf("1080p", "720p", "480p", "360p", "hdr", "x264", "x265", "hevc", "aac")

/** Width in pixels for a written quality such as "1080p" or "4K". */
fun qualityWidth(quality: String?): Int? {
    val lower = quality?.trim()?.lowercase(Locale.ROOT) ?: return null
    return when {
        lower.contains("2160") || lower.contains("4k") -> 3840
        lower.contains("1440") -> 2560
        lower.contains("1080") -> 1920
        lower.contains("720") -> 1280
        lower.contains("576") -> 1024
        lower.contains("480") -> 854
        lower.contains("360") -> 640
        lower.contains("240") -> 426
        else -> null
    }
}

private fun resolutionLabel(
    width: Int?,
    height: Int?,
): String? =
    when {
        width == null -> null
        width >= 3000 || (height ?: 0) >= 2000 -> "4K"
        width >= 1900 || (height ?: 0) >= 1000 -> "1080p"
        width >= 1200 || (height ?: 0) >= 700 -> "720p"
        width >= 850 || (height ?: 0) >= 470 -> "480p"
        width >= 600 -> "360p"
        else -> "${width}p"
    }

/** The explicit season and episode in a path, or null when the path does not name one. */
fun parseEpisodeCode(text: String): Pair<Int, Int>? {
    val lower = text.lowercase(Locale.ROOT)
    for (pattern in episodePatterns) {
        val match = pattern.find(lower) ?: continue
        val season = match.groupValues[1].toIntOrNull()
        val episode = match.groupValues[2].toIntOrNull()
        if (season != null && episode != null) return season to episode
    }
    return null
}

/** Explicit years found in the text. */
fun parseYears(text: String): List<String> =
    yearPattern.findAll(text).mapNotNull { it.groupValues.getOrNull(1) }.toList()

/** The IMDb id in a path, lowercased, if there is one. */
fun parseImdbId(text: String): String? = imdbPattern.find(text)?.value?.lowercase(Locale.ROOT)

/** Whether a slug contains every meaningful word of the title. */
fun pathMatchesTitle(
    path: String,
    title: String?,
): Boolean {
    val words =
        normalizeWords(title)
            .filter { it.length >= 3 && it !in setOf("the", "and", "for", "with") }
    if (words.isEmpty()) return false
    val pathWords = normalizeWords(path)
    return words.all { pathWords.contains(it) }
}

private fun normalizeWords(text: String?): List<String> =
    text.orEmpty()
        .lowercase(Locale.ROOT)
        .replace(Regex("""[^a-z0-9]+"""), " ")
        .trim()
        .split(' ')
        .filter { it.isNotEmpty() }

/** What a probed HLS master playlist says about the stream. */
data class HlsProbe(
    val width: Int?,
    val height: Int?,
    val bitrateBps: Long?,
    val codecs: String?,
    val audioLanguages: Set<String>,
)

/**
 * Read the best variant out of an HLS master playlist.
 *
 * Returns null when the body is not a playlist at all. A media playlist (no `EXT-X-STREAM-INF`)
 * still counts as reachable, with no picture facts.
 */
fun parseHlsMaster(text: String?): HlsProbe? {
    if (text.isNullOrBlank() || !text.contains("#EXTM3U")) return null
    var bestWidth: Int? = null
    var bestHeight: Int? = null
    var bestBitrate: Long? = null
    var bestCodecs: String? = null
    var bestPixels = -1L
    val languages = mutableSetOf<String>()
    for (rawLine in text.lineSequence()) {
        val line = rawLine.trim()
        if (line.startsWith("#EXT-X-STREAM-INF")) {
            val resolution = Regex("""RESOLUTION=(\d+)x(\d+)""").find(line)
            val width = resolution?.groupValues?.get(1)?.toIntOrNull()
            val height = resolution?.groupValues?.get(2)?.toIntOrNull()
            val bitrate = Regex("""BANDWIDTH=(\d+)""").find(line)?.groupValues?.get(1)?.toLongOrNull()
            val codecs = Regex("""CODECS="([^"]*)"""").find(line)?.groupValues?.get(1)
            val pixels = (width?.toLong() ?: 0L) * (height?.toLong() ?: 0L)
            if (pixels > bestPixels ||
                (pixels == bestPixels && (bitrate ?: 0L) > (bestBitrate ?: 0L))
            ) {
                bestPixels = pixels
                bestWidth = width
                bestHeight = height
                bestBitrate = bitrate
                bestCodecs = codecs
            }
        } else if (line.startsWith("#EXT-X-MEDIA") && line.contains("TYPE=AUDIO")) {
            Regex("""LANGUAGE="([^"]*)"""").find(line)?.groupValues?.get(1)?.let { languages += it.lowercase(Locale.ROOT) }
            Regex("""NAME="([^"]*)"""").find(line)?.groupValues?.get(1)?.let { languages += it.lowercase(Locale.ROOT) }
        }
    }
    return HlsProbe(bestWidth, bestHeight, bestBitrate, bestCodecs, languages)
}
