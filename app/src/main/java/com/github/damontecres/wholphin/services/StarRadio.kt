package com.github.damontecres.wholphin.services

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.jellyfin.sdk.model.serializer.toUUID
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * The Star 102.5 live radio station.
 *
 * The station address lives in one place here. Change [DEFAULT_BASE_URL] to point the app at
 * another host or port; every stream, now-playing and icon URL is built from it.
 *
 * The server serves the station under `/star1025` (the stream, now-playing feed and icon), so
 * [stationRoot] appends that path unless the configured address already ends with it. The
 * default only names the host and port, as the household knows it.
 */
object StarRadioConfig {
    const val DEFAULT_BASE_URL: String = "http://192.168.1.88:8102"
    const val STATION_NAME: String = "Star 102.5"
    const val STATION_SUBTITLE: String = "Live radio"
    const val STATION_PATH: String = "/star1025"

    /**
     * The slow now-playing poll interval: what the feed is polled at while the current item has
     * plenty of time left, so an unchanged station is not hammered.
     */
    const val POLL_INTERVAL_MS: Long = 12_000L

    /**
     * How far the audio heard through the HLS stream is behind the station's own clock when no
     * HLS stream clock is available (the fallback path).
     *
     * The station serves 2 s HLS segments, and Media3 starts a live HLS stream three target
     * durations (6 s) behind the playlist's live edge. The player's audio buffer adds about
     * 0.3 s, so the heard audio lags `now-playing.json` by about 6.3 s. The station position used
     * for lyrics and the transport subtracts this delay so they follow what is heard.
     *
     * The station's `EXT-X-PROGRAM-DATE-TIME` labels now match the audio (measured at about
     * 0.1-0.2 s in December 2026, after the server fix), so the normal path uses the player's
     * HLS stream time (`windowStartTimeMs + currentPosition`) corrected by the measured offset
     * from [StarHlsClockTracker], which is about zero for a correct station and still corrects
     * a station whose PDT regresses behind the audio. This constant is only the fallback when
     * the playlist has no PDT or no correction has been measured yet.
     */
    const val STREAM_DELAY_MS: Long = 6_300L

    /**
     * How far the direct MP3 stream heard in the app is behind the station's own clock.
     *
     * The direct MP3 has no `EXT-X-PROGRAM-DATE-TIME` timeline, and its real heard delay is
     * about 1.5 s (measured at 1520 ms against the station clock, December 2026), much shorter
     * than the HLS live-edge delay. It is kept separate from [STREAM_DELAY_MS] so the fallback
     * after an HLS error does not overcorrect the lyrics.
     */
    const val DIRECT_STREAM_DELAY_MS: Long = 1_500L

    /** The fallback stream delay for the stream URL currently playing (HLS or direct MP3). */
    fun streamDelayMs(streamUrl: String?): Long {
        val path = streamUrl?.trim()?.substringBefore('?')?.substringBefore('#').orEmpty()
        return if (path.endsWith("/direct.mp3", ignoreCase = true)) {
            DIRECT_STREAM_DELAY_MS
        } else {
            STREAM_DELAY_MS
        }
    }

    /** How often the station's HLS playlist is polled to measure its real stream clock. */
    const val HLS_CLOCK_POLL_MS: Long = 400L

    /** The fast poll interval used while an item is about to end or a jingle is on air. */
    const val FAST_POLL_INTERVAL_MS: Long = 1_500L

    /**
     * How close to the listed end of the current item the fast poll starts. A jingle is short,
     * and the station feed can be a second or two behind the audio, so the window is wider than
     * one fast poll.
     */
    const val END_POLL_WINDOW_MS: Long = 8_000L

    /**
     * How many fast polls the same unchanged item gets before the interval backs off. This
     * covers a normal jingle or an item running a few seconds over its listed end without
     * letting a stuck feed be polled every 1.5 s forever.
     */
    const val FAST_POLL_BUDGET: Int = 6

    /**
     * A stable fake Jellyfin item id for the station tag. It is only used to key the music
     * service's queue/state; the station itself is not a Jellyfin item.
     */
    val STATION_ID: UUID = UUID.fromString("0f102500-0000-4000-8000-000000001025")

    fun normalizedBaseUrl(baseUrl: String = DEFAULT_BASE_URL): String {
        val trimmed = baseUrl.trim().trimEnd('/')
        return trimmed.ifEmpty { DEFAULT_BASE_URL }
    }

    fun stationRoot(baseUrl: String = DEFAULT_BASE_URL): String {
        val base = normalizedBaseUrl(baseUrl)
        return if (base.endsWith(STATION_PATH, ignoreCase = true)) base else "$base$STATION_PATH"
    }

    fun hlsUrl(baseUrl: String = DEFAULT_BASE_URL): String = "${stationRoot(baseUrl)}/index.m3u8"

    fun directUrl(baseUrl: String = DEFAULT_BASE_URL): String = "${stationRoot(baseUrl)}/direct.mp3"

    fun nowPlayingUrl(baseUrl: String = DEFAULT_BASE_URL): String = "${stationRoot(baseUrl)}/now-playing.json"

    fun iconUrl(baseUrl: String = DEFAULT_BASE_URL): String = "${stationRoot(baseUrl)}/icon.png"

    /**
     * The station's base address when [streamUrl] is one of its streams, else null.
     *
     * A Live TV channel only hands the player its provider stream URL (for example
     * `http://192.168.1.88:8102/star1025/index.m3u8`). Finding the station path in that URL is
     * what lets the Live TV player recognize Star 102.5 and read the same now-playing feed and
     * lyrics as the Music tab.
     */
    fun baseUrlForStream(streamUrl: String?): String? {
        val trimmed = streamUrl?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val marker = STATION_PATH.lowercase()
        val pathIndex = trimmed.lowercase().indexOf(marker)
        if (pathIndex <= 0) return null
        val after = trimmed.getOrNull(pathIndex + marker.length)
        if (after != null && after != '/' && after != '?' && after != '#') return null
        return trimmed.substring(0, pathIndex).trimEnd('/').ifEmpty { null }
    }
}

enum class StarItemKind {
    SONG,
    JINGLE,
}

/**
 * One answer from `now-playing.json`: the current live item on the station.
 *
 * [elapsedSeconds] is the station's own clock when the answer was built. The client adds the
 * time since it fetched the answer to get the live position (see [StarRadioPosition]).
 */
data class StarNowPlaying(
    val station: String = StarRadioConfig.STATION_NAME,
    val kind: StarItemKind,
    val title: String,
    val artist: String? = null,
    val album: String? = null,
    val itemId: UUID? = null,
    val durationSeconds: Double? = null,
    val elapsedSeconds: Double = 0.0,
    val startedAt: String? = null,
    val nextKind: String? = null,
    val queueAhead: Int = 0,
    /**
     * Wall-clock time (Unix ms) when the station built this answer, if the station supplies it.
     * With the player's own stream time (HLS `EXT-X-PROGRAM-DATE-TIME` + playback position) this
     * maps the song clock exactly, without a fixed stream delay.
     */
    val serverTimeMs: Long? = null,
) {
    val isSong: Boolean get() = kind == StarItemKind.SONG

    /** The line the station surfaces show: "Now playing: <song> by <artist>". */
    val nowPlayingLine: String
        get() =
            when {
                isSong && !artist.isNullOrBlank() -> "Now playing: $title by $artist"
                else -> "Now playing: $title"
            }

    /**
     * Identity of the current item for lyric reloads. The start time is part of it so a song
     * that is played again later counts as a new track and re-syncs its lyrics.
     */
    val trackKey: String
        get() = listOf(kind.name, itemId?.toString() ?: title, artist.orEmpty(), startedAt.orEmpty()).joinToString("|")

    /** The Jellyfin item whose lyrics belong to this item, or null for a jingle. */
    val lyricItemId: UUID?
        get() = if (isSong) itemId else null
}

internal object StarNowPlayingParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; explicitNulls = false }

    fun parse(body: String): StarNowPlaying? {
        if (body.isBlank()) return null
        val obj = runCatching { json.parseToJsonElement(body) }.getOrNull() as? JsonObject ?: return null
        val kind =
            when (obj.string("kind")?.lowercase()) {
                "song" -> StarItemKind.SONG
                "jingle" -> StarItemKind.JINGLE
                else -> return null
            }
        val title = obj.string("title") ?: return null
        val station = obj.string("station") ?: StarRadioConfig.STATION_NAME
        val itemId =
            obj.string("itemId")?.let { raw ->
                // Jellyfin sends item ids without dashes; the SDK helper accepts both forms.
                runCatching { raw.toUUID() }.getOrNull()
            }
        val durationSeconds =
            obj.double("durationSeconds")?.takeIf { it.isFinite() && it >= 0.0 }
        val elapsedSeconds =
            obj.double("elapsedSeconds")?.takeIf { it.isFinite() }?.coerceAtLeast(0.0) ?: 0.0
        val queueAhead =
            obj.double("queueAhead")?.takeIf { it.isFinite() }?.toInt()?.coerceAtLeast(0) ?: 0
        val serverTimeMs =
            obj.double("serverTimeMs")?.takeIf { it.isFinite() && it > 0.0 }?.roundToLong()
        return StarNowPlaying(
            station = station,
            kind = kind,
            title = title,
            artist = obj.string("artist"),
            album = obj.string("album"),
            itemId = itemId,
            durationSeconds = durationSeconds,
            elapsedSeconds = elapsedSeconds,
            startedAt = obj.string("startedAt"),
            nextKind = obj.string("nextKind"),
            queueAhead = queueAhead,
            serverTimeMs = serverTimeMs,
        )
    }

    private fun JsonObject.string(name: String): String? =
        (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }

    private fun JsonObject.double(name: String): Double? =
        (this[name] as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toDoubleOrNull()
}

/**
 * The station's position in the current item.
 *
 * `now-playing.json` reports how many seconds the station had played when the answer was fetched;
 * the real position is that number plus the time elapsed since the fetch, clamped to the item's
 * duration. The server also plays a jingle past its listed duration in the sample feed, so the
 * upper clamp keeps the position sane.
 */
object StarRadioPosition {
    fun positionMs(
        nowPlaying: StarNowPlaying?,
        fetchedAtMs: Long,
        nowMs: Long,
    ): Long {
        if (nowPlaying == null) return 0L
        val elapsedMs = (nowPlaying.elapsedSeconds * 1000.0).roundToLong().coerceAtLeast(0L)
        val sinceFetchMs = (nowMs - fetchedAtMs).coerceAtLeast(0L)
        val raw = elapsedMs + sinceFetchMs
        val durationMs =
            nowPlaying.durationSeconds
                ?.takeIf { it.isFinite() && it > 0.0 }
                ?.let { (it * 1000.0).roundToLong() }
        return if (durationMs != null) raw.coerceIn(0L, durationMs) else raw.coerceAtLeast(0L)
    }

    /** The position the viewer actually hears: the station's clock minus the stream delay. */
    fun audiblePositionMs(
        nowPlaying: StarNowPlaying?,
        fetchedAtMs: Long,
        nowMs: Long,
        delayMs: Long = StarRadioConfig.STREAM_DELAY_MS,
    ): Long {
        if (nowPlaying == null) return 0L
        val stationMs = positionMs(nowPlaying, fetchedAtMs, nowMs)
        return (stationMs - delayMs.coerceAtLeast(0L)).coerceAtLeast(0L)
    }

    /**
     * The station's position in [nowPlaying] at a stream time, using the player's own clock.
     *
     * [streamTimeUtcMs] is the real wall-clock time of the audio the player is rendering. The
     * HLS `EXT-X-PROGRAM-DATE-TIME` timeline (`windowStartTimeMs + currentPosition`) gives the
     * station's printed time, corrected with [pdtCorrectionMs]. A correct station needs about
     * zero correction because its PDT matches the audio; the correction stays because a
     * station whose PDT lags behind the audio is still handled. Both timestamps are Unix ms
     * from the station, so their difference is exact and includes playlist lag, rebuffering,
     * pauses and song transitions. Returns null when the station does not send
     * [StarNowPlaying.serverTimeMs], so the caller can use the fixed-delay estimate.
     *
     * The result is not clamped below zero: a value below zero means the station has moved on to
     * this item while the listener still hears the end of the previous one.
     */
    fun elapsedAtStreamTimeMs(
        nowPlaying: StarNowPlaying?,
        streamTimeUtcMs: Long,
        pdtCorrectionMs: Long = 0L,
    ): Long? {
        val serverTimeMs = nowPlaying?.serverTimeMs?.takeIf { it > 0L } ?: return null
        val elapsedMs = (nowPlaying.elapsedSeconds * 1000.0).roundToLong().coerceAtLeast(0L)
        return elapsedMs + (streamTimeUtcMs + pdtCorrectionMs - serverTimeMs)
    }

    /** The audible position in [nowPlaying] at [streamTimeUtcMs], clamped to its duration. */
    fun audiblePositionAtStreamTimeMs(
        nowPlaying: StarNowPlaying?,
        streamTimeUtcMs: Long,
        pdtCorrectionMs: Long = 0L,
    ): Long? {
        val raw = elapsedAtStreamTimeMs(nowPlaying, streamTimeUtcMs, pdtCorrectionMs) ?: return null
        val durationMs =
            nowPlaying?.durationSeconds
                ?.takeIf { it.isFinite() && it > 0.0 }
                ?.let { (it * 1000.0).roundToLong() }
        return if (durationMs != null) raw.coerceIn(0L, durationMs) else raw.coerceAtLeast(0L)
    }

    /**
     * How long the previous item is still heard after the feed has switched to [nowPlaying], in ms.
     *
     * `elapsedSeconds` is the new item's time on the station clock when the answer was built. While
     * it is shorter than the stream delay, the audio in the viewer's ears is still the end of the
     * previous item.
     */
    fun switchHoldMs(
        nowPlaying: StarNowPlaying?,
        delayMs: Long = StarRadioConfig.STREAM_DELAY_MS,
    ): Long {
        val elapsedMs = nowPlaying?.elapsedSeconds?.let { (it * 1000.0).roundToLong() } ?: 0L
        return (delayMs - elapsedMs).coerceAtLeast(0L)
    }

    /**
     * The previous item's position while the feed is already on the new item but the viewer still
     * hears the old one.
     */
    fun previousPositionDuringHold(
        previous: StarNowPlaying?,
        next: StarNowPlaying?,
        nextFetchedAtMs: Long,
        nowMs: Long,
        delayMs: Long = StarRadioConfig.STREAM_DELAY_MS,
    ): Long {
        val durationMs =
            previous?.durationSeconds
                ?.takeIf { it.isFinite() && it > 0.0 }
                ?.let { (it * 1000.0).roundToLong() } ?: return 0L
        val elapsedMs = next?.elapsedSeconds?.let { (it * 1000.0).roundToLong() } ?: 0L
        val sinceFetchMs = (nowMs - nextFetchedAtMs).coerceAtLeast(0L)
        val remainingHoldMs = (delayMs - elapsedMs - sinceFetchMs).coerceAtLeast(0L)
        return (durationMs - remainingHoldMs).coerceIn(0L, durationMs)
    }
}

/** The item the listener is actually hearing, and its position in that item. */
data class AudibleRadioItem(
    val nowPlaying: StarNowPlaying,
    val positionMs: Long,
)

/**
 * Which item the ears are hearing at a given clock, for surfaces other than the Music tab.
 *
 * The station feed switches to the next song when the station clock reaches its start. The audio
 * in the room is behind that clock, so right after a switch the listener still hears the end of
 * the previous song. With a stream clock (HLS programme date time) the boundary is exact: the
 * next item's raw elapsed time is negative until its first sample is audible. Without one, the
 * same hold is measured with the fallback stream delay.
 */
object StarRadioTimeline {
    fun audibleAtStreamTimeMs(
        feed: StarNowPlaying?,
        previous: StarNowPlaying?,
        streamTimeUtcMs: Long,
    ): AudibleRadioItem? {
        if (feed == null) return null
        val raw = StarRadioPosition.elapsedAtStreamTimeMs(feed, streamTimeUtcMs) ?: return null
        if (raw >= 0L) {
            val position = StarRadioPosition.audiblePositionAtStreamTimeMs(feed, streamTimeUtcMs) ?: return null
            return AudibleRadioItem(feed, position)
        }
        if (previous == null) return AudibleRadioItem(feed, 0L)
        val durationMs = durationMs(previous)
        val position =
            if (durationMs != null) {
                (durationMs + raw).coerceIn(0L, durationMs)
            } else {
                0L
            }
        return AudibleRadioItem(previous, position)
    }

    fun audibleAtElapsedTimeMs(
        feed: StarNowPlaying?,
        previous: StarNowPlaying?,
        fetchedAtMs: Long,
        nowElapsedMs: Long,
        delayMs: Long,
    ): AudibleRadioItem? {
        if (feed == null) return null
        val delay = delayMs.coerceAtLeast(0L)
        val elapsedAtFetchMs = (feed.elapsedSeconds * 1000.0).roundToLong().coerceAtLeast(0L)
        val sinceFetchMs = (nowElapsedMs - fetchedAtMs).coerceAtLeast(0L)
        if (elapsedAtFetchMs + sinceFetchMs >= delay) {
            return AudibleRadioItem(
                feed,
                StarRadioPosition.audiblePositionMs(feed, fetchedAtMs, nowElapsedMs, delay),
            )
        }
        if (previous == null) return AudibleRadioItem(feed, 0L)
        val position =
            StarRadioPosition.previousPositionDuringHold(
                previous = previous,
                next = feed,
                nextFetchedAtMs = fetchedAtMs,
                nowMs = nowElapsedMs,
                delayMs = delay,
            )
        return AudibleRadioItem(previous, position)
    }

    private fun durationMs(item: StarNowPlaying): Long? =
        item.durationSeconds
            ?.takeIf { it.isFinite() && it > 0.0 }
            ?.let { (it * 1000.0).roundToLong() }
}

/**
 * One segment of the station's HLS playlist.
 *
 * [key] identifies the segment across playlist refreshes (media sequence plus its index in the
 * playlist, or the URI when the playlist has no media sequence). [pdtStartMs] and [pdtEndMs]
 * are the station's printed `EXT-X-PROGRAM-DATE-TIME` times in Unix ms, when present.
 */
data class StarHlsSegment(
    val key: String,
    val pdtStartMs: Long?,
    val durationMs: Long,
) {
    val pdtEndMs: Long? get() = pdtStartMs?.let { it + durationMs }
}

/** Parses the newest segment out of the station's HLS media playlist. */
internal object StarHlsPlaylist {
    private val pdtFormatter: DateTimeFormatter = DateTimeFormatter.ISO_OFFSET_DATE_TIME

    fun newestSegment(body: String): StarHlsSegment? {
        if (body.isBlank()) return null
        var mediaSequence: Long? = null
        var pdtStartMs: Long? = null
        var nextPdtMs: Long? = null
        var durationMs: Long? = null
        var index = 0
        var newest: StarHlsSegment? = null
        for (raw in body.lineSequence()) {
            val line = raw.trim()
            when {
                line.startsWith("#EXT-X-MEDIA-SEQUENCE:") ->
                    mediaSequence = line.substringAfter(':').trim().toLongOrNull()
                line.startsWith("#EXT-X-PROGRAM-DATE-TIME:") -> {
                    val pdt = parseProgramDateTime(line.substringAfter(':').trim())
                    pdtStartMs = pdt
                    if (pdt != null) nextPdtMs = pdt
                }
                line.startsWith("#EXTINF:") ->
                    durationMs =
                        line.substringAfter(':').substringBefore(',').trim().toDoubleOrNull()
                            ?.takeIf { it.isFinite() && it > 0.0 }
                            ?.let { (it * 1000.0).roundToLong() }
                line.isNotEmpty() && !line.startsWith('#') -> {
                    val duration = durationMs
                    if (duration != null) {
                        val start = pdtStartMs ?: nextPdtMs
                        val key = mediaSequence?.let { (it + index).toString() } ?: line
                        newest = StarHlsSegment(key, start, duration)
                        if (start != null) nextPdtMs = start + duration
                    }
                    pdtStartMs = null
                    durationMs = null
                    index += 1
                }
            }
        }
        return newest
    }

    internal fun parseProgramDateTime(raw: String): Long? {
        if (raw.isEmpty()) return null
        // The station writes the offset as +0000; java.time wants +00:00.
        val normalized =
            if (raw.length >= 5) {
                val tail = raw.takeLast(5)
                if ((tail[0] == '+' || tail[0] == '-') && tail.drop(1).all { it.isDigit() }) {
                    raw.dropLast(2) + ":" + raw.takeLast(2)
                } else {
                    raw
                }
            } else {
                raw
            }
        return runCatching {
            OffsetDateTime.parse(normalized, pdtFormatter).toInstant().toEpochMilli()
        }.getOrNull()
    }
}

/**
 * Measures how far the station's HLS `EXT-X-PROGRAM-DATE-TIME` labels run behind the real time
 * of the audio in the segments.
 *
 * A station whose ffmpeg HLS encoder prints a PDT that drifts behind wall clock makes the
 * player's `windowStartTimeMs + currentPosition` later than the real time of the heard audio.
 * Each new segment appears in the playlist shortly after its audio has played out on the
 * station. The midpoint between the poll that did not see the segment and the poll that did is
 * compared with the segment's PDT end; the correction is the median of the recent estimates.
 * A station whose PDT matches its audio (the server fixed in December 2026 publishes within
 * about 0.15 s) therefore gives about zero correction, and a station that regresses to a
 * lagging PDT still gives a positive correction. [serverEpochOffsetMs] converts the client's
 * elapsed-realtime clock to station Unix time (`serverTimeMs - fetchedAtMs` from the
 * now-playing feed), so a client/server wall-clock difference does not leak into the
 * correction.
 */
class StarHlsClockTracker(
    private val windowSize: Int = 5,
    private val maxPollGapMs: Long = 2_000L,
) {
    data class State(
        val lastPollElapsedMs: Long? = null,
        val newestKey: String? = null,
        val estimatesMs: List<Long> = emptyList(),
        val correctionMs: Long? = null,
    )

    fun onPlaylist(
        state: State,
        body: String,
        polledAtElapsedMs: Long,
        serverEpochOffsetMs: Long?,
    ): State {
        val newest = StarHlsPlaylist.newestSegment(body)
        val pdtEndMs = newest?.pdtEndMs
        if (newest == null || pdtEndMs == null || serverEpochOffsetMs == null) {
            return State(lastPollElapsedMs = polledAtElapsedMs)
        }
        val lastPoll = state.lastPollElapsedMs
        val previousKey = state.newestKey
        if (previousKey == null) {
            return State(
                lastPollElapsedMs = polledAtElapsedMs,
                newestKey = newest.key,
            )
        }
        if (previousKey == newest.key) {
            return state.copy(lastPollElapsedMs = polledAtElapsedMs)
        }
        val raw =
            if (lastPoll != null && polledAtElapsedMs - lastPoll in 0L..maxPollGapMs) {
                val seenServerMs = (lastPoll + polledAtElapsedMs) / 2 + serverEpochOffsetMs
                seenServerMs - pdtEndMs
            } else {
                null
            }
        if (raw == null || raw !in -10_000L..120_000L) {
            return state.copy(
                lastPollElapsedMs = polledAtElapsedMs,
                newestKey = newest.key,
            )
        }
        val previousCorrection = state.correctionMs
        val estimates =
            if (previousCorrection != null && abs(raw - previousCorrection) > 1_500L) {
                // An encoder restart or clock jump: start a fresh window at once.
                listOf(raw)
            } else {
                (state.estimatesMs + raw).takeLast(windowSize)
            }
        val sorted = estimates.sorted()
        val median =
            if (sorted.size % 2 == 0) {
                (sorted[sorted.size / 2 - 1] + sorted[sorted.size / 2]) / 2
            } else {
                sorted[sorted.size / 2]
            }
        return State(
            lastPollElapsedMs = polledAtElapsedMs,
            newestKey = newest.key,
            estimatesMs = estimates,
            correctionMs = median,
        )
    }
}

/** Whether a new now-playing answer describes a different item than the previous one. */
fun starRadioTrackChanged(
    previous: StarNowPlaying?,
    next: StarNowPlaying?,
): Boolean = previous?.trackKey != next?.trackKey

/** Pick the lyric target for a now-playing answer: a song's Jellyfin item, never a jingle. */
fun starRadioLyricTarget(nowPlaying: StarNowPlaying?): UUID? = nowPlaying?.lyricItemId

/** State shared by every surface that shows the station's live now-playing line. */
data class StarRadioState(
    val nowPlaying: StarNowPlaying? = null,
    val fetchedAtMs: Long = 0L,
    /** null before the first answer, true after success, false when the last fetch failed. */
    val reachable: Boolean? = null,
    /**
     * Measured ms to add to the player's HLS PDT clock to get the real time of the heard
     * audio; null until the playlist clock has been observed (the caller then falls back).
     */
    val hlsCorrectionMs: Long? = null,
)

/**
 * Timing for the now-playing feed poll.
 *
 * A fixed interval cannot see a short item: a jingle that is on air for 3 s can start and end
 * between two 12 s polls, and Now Playing keeps the previous song. Instead the poll is slow
 * (the full [StarRadioConfig.POLL_INTERVAL_MS]) while the current item has time left, and
 * switches to [StarRadioConfig.FAST_POLL_INTERVAL_MS] as the listed end approaches and while a
 * jingle is on air. When an item stays unchanged deep into the fast phase (a jingle running past
 * its listed length, or a stale feed), the fast interval backs off step by step so the endpoint
 * is still not hammered. A new track resets the fast budget.
 */
object StarRadioPoll {
    /** True while the poll should run at the fast interval (end of item, jingle, unknown length). */
    fun isFastPhase(state: StarRadioState): Boolean {
        if (state.reachable != true) return false
        val nowPlaying = state.nowPlaying ?: return false
        if (nowPlaying.kind == StarItemKind.JINGLE) return true
        val durationMs = durationMs(nowPlaying) ?: return true
        val positionMs = positionMs(nowPlaying, state.fetchedAtMs)
        return durationMs - positionMs <= StarRadioConfig.END_POLL_WINDOW_MS
    }

    /**
     * Wait before the next now-playing fetch.
     *
     * [fastPollsWithoutChange] is how many consecutive polls have already run at the fast
     * interval for the same item; pass 0 after a track change.
     */
    fun nextDelayMs(
        state: StarRadioState,
        fastPollsWithoutChange: Int,
    ): Long {
        if (!isFastPhase(state)) {
            val nowPlaying = state.nowPlaying
            val durationMs = nowPlaying?.let { durationMs(it) }
            if (state.reachable == true && nowPlaying != null && durationMs != null) {
                val positionMs = positionMs(nowPlaying, state.fetchedAtMs)
                val untilWindow = durationMs - positionMs - StarRadioConfig.END_POLL_WINDOW_MS
                return untilWindow.coerceIn(
                    StarRadioConfig.FAST_POLL_INTERVAL_MS,
                    StarRadioConfig.POLL_INTERVAL_MS,
                )
            }
            // Unreachable (or no answer yet): retry slowly, do not hammer a down station.
            return StarRadioConfig.POLL_INTERVAL_MS
        }
        return fastDelayMs(fastPollsWithoutChange)
    }

    internal fun fastDelayMs(fastPollsWithoutChange: Int): Long =
        when {
            fastPollsWithoutChange < StarRadioConfig.FAST_POLL_BUDGET -> StarRadioConfig.FAST_POLL_INTERVAL_MS
            fastPollsWithoutChange < StarRadioConfig.FAST_POLL_BUDGET + 4 -> 3_000L
            fastPollsWithoutChange < StarRadioConfig.FAST_POLL_BUDGET + 8 -> 6_000L
            else -> StarRadioConfig.POLL_INTERVAL_MS
        }

    private fun durationMs(nowPlaying: StarNowPlaying): Long? =
        nowPlaying.durationSeconds
            ?.takeIf { it.isFinite() && it > 0.0 }
            ?.let { (it * 1000.0).roundToLong() }

    private fun positionMs(
        nowPlaying: StarNowPlaying,
        fetchedAtMs: Long,
    ): Long = StarRadioPosition.positionMs(nowPlaying, fetchedAtMs, fetchedAtMs)
}
