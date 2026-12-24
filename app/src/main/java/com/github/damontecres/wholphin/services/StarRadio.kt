package com.github.damontecres.wholphin.services

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.jellyfin.sdk.model.serializer.toUUID
import java.util.UUID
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
