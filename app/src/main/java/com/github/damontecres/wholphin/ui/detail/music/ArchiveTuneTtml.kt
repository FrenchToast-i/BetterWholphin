package com.github.damontecres.wholphin.ui.detail.music

import com.github.damontecres.wholphin.services.StarNowPlaying
import com.github.damontecres.wholphin.util.WholphinDispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.text.Normalizer
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * What a TTML source needs to look up a lyric: the song metadata from `now-playing.json`.
 *
 * The ArchiveTune sources are looked up by title/artist/optional album and duration, not by a
 * Jellyfin item id. The radio feed already carries all four fields, so the app can ask the same
 * public APIs the Jellyfin plugin uses without needing the plugin's "Manage lyrics" permission.
 */
internal data class TtmlQuery(
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationSeconds: Double? = null,
) {
    val durationParam: Int?
        get() =
            durationSeconds
                ?.takeIf { it.isFinite() && it > 0.0 }
                ?.roundToInt()

    companion object {
        fun from(nowPlaying: StarNowPlaying): TtmlQuery? {
            val artist = nowPlaying.artist?.trim().orEmpty()
            if (nowPlaying.title.isBlank() || artist.isEmpty()) return null
            return TtmlQuery(
                title = nowPlaying.title.trim(),
                artist = artist,
                album = nowPlaying.album?.trim()?.takeIf { it.isNotEmpty() },
                durationSeconds = nowPlaying.durationSeconds,
            )
        }
    }
}

/** Pure parsing and matching shared by the TTML fetcher and its tests. */
internal object ArchiveTuneTtmlPick {
    private val isrcRegex = Regex("""^[A-Z0-9]{12}$""")
    private val bracketsRegex = Regex("""\s*[(\[【][^)\]】]*[)\]】]""")
    private val featuringRegex = Regex("""\s+(?:feat\.?|ft\.?|featuring)\s+.*$""", RegexOption.IGNORE_CASE)
    private val separatorRegex = Regex("""\s*(?:,|&|/|\band\b|\bx\b|\bwith\b|\bfeat\.?|\bft\.?)\s*""", RegexOption.IGNORE_CASE)

    /** Pulls the TTML text out of a source answer (raw TTML or JSON with `ttml`/`lyrics`). */
    fun extractTtml(body: String?): String? {
        if (body.isNullOrBlank()) return null
        val trimmed = body.trim()
        if (trimmed.startsWith("<")) {
            return trimmed.takeIf { TtmlLyrics.isTtml(it) }
        }
        val root = runCatching { Json.parseToJsonElement(trimmed) }.getOrNull() as? JsonObject ?: return null
        val candidate = root.string("ttml") ?: root.string("lyrics") ?: return null
        return candidate.trim().takeIf { TtmlLyrics.isTtml(it) }
    }

    /** The search query lrc.red expects: title and primary artist, without bracketed extras. */
    fun lrcRedQuery(query: TtmlQuery): String =
        "${cleanTitle(query.title)} ${primaryArtist(query.artist)}".trim()

    /**
     * Picks the lrc.red ISRCs worth fetching: title and artist must match and the duration must be
     * within 3 s. The first three matches are kept, like the ArchiveTune plugin's lrc.red source.
     * The search answer does not say which hit has word timing, so the fetcher checks the TTML of
     * those few matches.
     */
    fun lrcRedCandidates(
        searchBody: String?,
        query: TtmlQuery,
    ): List<String> {
        val root = runCatching { searchBody?.let { Json.parseToJsonElement(it) } }.getOrNull() as? JsonObject
            ?: return emptyList()
        val hits = root["hits"] as? JsonArray ?: return emptyList()
        val wantedTitle = norm(query.title)
        if (wantedTitle.isEmpty()) return emptyList()
        val wantedArtists = splitArtists(query.artist)
        val wantedDuration = query.durationSeconds?.takeIf { it.isFinite() && it > 0.0 }
        val out = mutableListOf<String>()
        for (element in hits) {
            val hit = element as? JsonObject ?: continue
            val isrc = hit.string("isrc") ?: continue
            if (!isrcRegex.matches(isrc)) continue
            val title = hit.string("title") ?: continue
            val artist = hit.string("artist") ?: continue
            val candidateTitle = norm(title)
            val titleMatches =
                candidateTitle == wantedTitle ||
                    candidateTitle.contains(wantedTitle) ||
                    wantedTitle.contains(candidateTitle)
            if (!titleMatches) continue
            if (!artistMatches(wantedArtists, artist)) continue
            val duration = hit.double("duration")
            if (wantedDuration != null && duration != null && duration > 0.0 && abs(duration - wantedDuration) > 3.0) {
                continue
            }
            out += isrc
            if (out.size >= 3) break
        }
        return out
    }

    /**
     * Picks word-timed results from a Binimum lyrics-api answer. The API indexes lrc.red by
     * title, artist and an *integer* duration and reports each result's `timing_type`; only
     * `word` results can give word cues. The station's Jellyfin duration can differ from a
     * source release by a few seconds, so word results get a wider 10 s tolerance than the
     * lrc.red search's 3 s.
     */
    fun binimumCandidates(
        body: String?,
        query: TtmlQuery,
    ): List<String> {
        val root = runCatching { body?.let { Json.parseToJsonElement(it) } }.getOrNull() as? JsonObject
            ?: return emptyList()
        val results = root["results"] as? JsonArray ?: return emptyList()
        val wantedTitle = norm(query.title)
        if (wantedTitle.isEmpty()) return emptyList()
        val wantedArtists = splitArtists(query.artist)
        val wantedDuration = query.durationSeconds?.takeIf { it.isFinite() && it > 0.0 }
        val out = mutableListOf<String>()
        for (element in results) {
            val item = element as? JsonObject ?: continue
            if (!item.string("timing_type").equals("word", ignoreCase = true)) continue
            val url = item.string("lyricsUrl") ?: continue
            if (!url.startsWith("https://lrc.red/")) continue
            val title = item.string("track_name") ?: continue
            val artist = item.string("artist_name") ?: continue
            val candidateTitle = norm(title)
            val titleMatches =
                candidateTitle == wantedTitle ||
                    candidateTitle.contains(wantedTitle) ||
                    wantedTitle.contains(candidateTitle)
            if (!titleMatches) continue
            if (!artistMatches(wantedArtists, artist)) continue
            val duration = item.double("duration")
            if (wantedDuration != null && duration != null && duration > 0.0 && abs(duration - wantedDuration) > 10.0) {
                continue
            }
            out += url
            if (out.size >= 3) break
        }
        return out
    }

    private fun cleanTitle(value: String): String {
        var result = bracketsRegex.replace(value, "")
        result = featuringRegex.replace(result, "")
        val dash = result.indexOf(" - ")
        if (dash > 0) result = result.substring(0, dash)
        return result.trim()
    }

    private fun primaryArtist(value: String): String =
        separatorRegex
            .split(value)
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            ?: value.trim()

    private fun artistMatches(
        wanted: List<String>,
        candidate: String,
    ): Boolean {
        val joined = norm(candidate)
        val parts = splitArtists(candidate)
        return wanted.any { w ->
            joined.contains(w) || parts.any { p -> p.contains(w) || w.contains(p) }
        }
    }

    private fun splitArtists(value: String): List<String> =
        separatorRegex
            .split(value)
            .map { norm(it) }
            .filter { it.isNotEmpty() }
            .distinct()

    private fun norm(value: String): String {
        val decomposed = Normalizer.normalize(value, Normalizer.Form.NFD)
        val builder = StringBuilder()
        for (character in decomposed) {
            if (character.isLetterOrDigit()) builder.append(character.lowercaseChar())
        }
        return builder.toString()
    }

    private fun JsonObject.string(name: String): String? =
        (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }

    private fun JsonObject.double(name: String): Double? =
        (this[name] as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toDoubleOrNull()
}

/**
 * Fetches word-timed TTML for a song from the ArchiveTune source APIs (YouLyPlus, then lrc.red).
 *
 * It uses the plain [OkHttpClient], never the Jellyfin auth client, so the household's Jellyfin token
 * is not sent to a third-party host. A source failure is silent and the saved Jellyfin lyric stays
 * on screen. The caller caches the result per song.
 *
 * lrc.red asks clients to identify themselves with a User-Agent and to credit the lyric, so the
 * request carries the same identifying User-Agent as the Jellyfin plugin and the sheet keeps the
 * lrc.red credit in its metadata.
 */
internal class ArchiveTuneTtmlFetcher(
    client: OkHttpClient,
    private val format: Json,
) {
    // Each source call has its own short timeout: a dead mirror must not hold the lyric sheet
    // loading for the whole request. The derived client shares the caller's connection pool.
    private val http: OkHttpClient = client.newBuilder().callTimeout(8, TimeUnit.SECONDS).build()

    suspend fun fetch(query: TtmlQuery): LyricOutcome.Loaded? =
        withContext(WholphinDispatchers.IO) {
            fetchYouLyPlus(query) ?: fetchLrcRed(query) ?: fetchBinimum(query)
        }

    private fun fetchYouLyPlus(query: TtmlQuery): LyricOutcome.Loaded? {
        for (mirror in YOU_LY_PLUS_MIRRORS) {
            val body = get(youLyPlusUrl(mirror, query)) ?: continue
            val ttml = ArchiveTuneTtmlPick.extractTtml(body) ?: continue
            val sheet = TtmlLyrics.parse(ttml) ?: continue
            if (WordHighlight.hasCues(sheet.lyrics)) {
                val credited =
                    sheet.copy(
                        metadata = LyricSheetMetadata(isSynced = true, author = "lyricsplus", creator = "lyricsplus"),
                    )
                return LyricOutcome.Loaded(credited, "YouLyPlus")
            }
        }
        return null
    }

    private fun fetchLrcRed(query: TtmlQuery): LyricOutcome.Loaded? {
        val search = get(lrcRedSearchUrl(query)) ?: return null
        val isrcs = ArchiveTuneTtmlPick.lrcRedCandidates(search, query)
        for (isrc in isrcs) {
            val body = get("https://lrc.red/s/$isrc.ttml") ?: continue
            val sheet = TtmlLyrics.parse(body) ?: continue
            if (WordHighlight.hasCues(sheet.lyrics)) {
                val credited =
                    sheet.copy(
                        metadata =
                            LyricSheetMetadata(
                                isSynced = true,
                                author = "lrc.red",
                                creator = "https://lrc.red/s/$isrc",
                            ),
                    )
                return LyricOutcome.Loaded(credited, "lrc.red")
            }
        }
        return null
    }

    /**
     * Last word source: the Binimum lyrics-api index, which marks word-timed lrc.red results
     * (including recordings the lrc.red search does not surface in its top hits).
     */
    private fun fetchBinimum(query: TtmlQuery): LyricOutcome.Loaded? {
        val body = get(binimumUrl(query)) ?: return null
        val urls = ArchiveTuneTtmlPick.binimumCandidates(body, query)
        for (url in urls) {
            val ttml = get(url) ?: continue
            val sheet = TtmlLyrics.parse(ttml) ?: continue
            if (WordHighlight.hasCues(sheet.lyrics)) {
                val credited =
                    sheet.copy(
                        metadata =
                            LyricSheetMetadata(
                                isSynced = true,
                                author = "lrc.red",
                                creator = url,
                            ),
                    )
                return LyricOutcome.Loaded(credited, "Binimum")
            }
        }
        return null
    }

    private fun get(url: String): String? =
        try {
            val request =
                Request
                    .Builder()
                    .url(url)
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "*/*")
                    .build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                response.body?.string()?.takeIf { it.isNotBlank() }
            }
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: Exception) {
            null
        }

    companion object {
        private const val USER_AGENT = "ArchiveTuneLyrics/1.0 (Jellyfin; +https://github.com/rukamori/ArchiveTune)"

        /** The first two YouLyPlus mirrors in the plugin's list; the rest are rarely up. */
        private val YOU_LY_PLUS_MIRRORS =
            listOf(
                "https://lyricsplus.binimum.org/",
                "https://lyricsplus.prjktla.my.id/",
            )

        internal fun youLyPlusUrl(
            mirror: String,
            query: TtmlQuery,
        ): String {
            val base = if (mirror.endsWith('/')) mirror else "$mirror/"
            val builder = StringBuilder(base).append("v1/ttml/get?title=").append(encode(query.title))
            builder.append("&artist=").append(encode(query.artist))
            query.album?.takeIf { it.isNotBlank() }?.let { builder.append("&album=").append(encode(it)) }
            query.durationParam?.let { builder.append("&duration=").append(it) }
            return builder.toString()
        }

        internal fun lrcRedSearchUrl(query: TtmlQuery): String =
            "https://lrc.red/search.json?q=" + encode(ArchiveTuneTtmlPick.lrcRedQuery(query))

        /** Binimum's API takes an integer duration (a decimal duration is rejected with HTTP 400). */
        internal fun binimumUrl(query: TtmlQuery): String {
            val builder = StringBuilder("https://lyrics-api.binimum.org/?track=").append(encode(query.title))
            builder.append("&artist=").append(encode(query.artist))
            query.album?.takeIf { it.isNotBlank() }?.let { builder.append("&album=").append(encode(it)) }
            query.durationParam?.let { builder.append("&duration=").append(it) }
            return builder.toString()
        }

        private fun encode(value: String): String =
            URLEncoder.encode(value, "UTF-8").replace("+", "%20")
    }
}
