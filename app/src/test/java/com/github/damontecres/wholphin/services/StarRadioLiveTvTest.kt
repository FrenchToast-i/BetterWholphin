package com.github.damontecres.wholphin.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.UUID

/**
 * The Live TV rule for Star 102.5: recognizing the station from the channel's provider URL and
 * choosing the item the ears actually hear at the player's stream time (including the switch hold
 * and the no-clock fallback for a Jellyfin relay).
 */
class StarRadioLiveTvTest {
    private fun song(
        elapsedSeconds: Double = 47.1,
        itemId: String = "6a155def-451d-0a99-b7d1-13e539106bc3",
        startedAt: String = "2026-12-23T23:48:59Z",
        durationSeconds: Double? = 189.09,
        serverTimeMs: Long? = 1_000_000L,
    ): StarNowPlaying =
        StarNowPlaying(
            kind = StarItemKind.SONG,
            title = "My Little Drum",
            artist = "Vince Guaraldi Trio",
            itemId = UUID.fromString(itemId),
            durationSeconds = durationSeconds,
            elapsedSeconds = elapsedSeconds,
            startedAt = startedAt,
            serverTimeMs = serverTimeMs,
        )

    @Test
    fun `a star provider stream URL names the station base`() {
        assertEquals(
            "http://192.168.1.88:8102",
            StarRadioConfig.baseUrlForStream("http://192.168.1.88:8102/star1025/index.m3u8"),
        )
        assertEquals(
            "http://192.168.1.88:8102",
            StarRadioConfig.baseUrlForStream("http://192.168.1.88:8102/star1025/direct.mp3"),
        )
        assertEquals(
            "http://media.local:9000",
            StarRadioConfig.baseUrlForStream("http://media.local:9000/STAR1025/index.m3u8?token=abc"),
        )
        // A stream URL that carries the station base also builds the same now-playing endpoint.
        val base = StarRadioConfig.baseUrlForStream("http://192.168.1.88:8102/star1025/index.m3u8")!!
        assertEquals(
            "http://192.168.1.88:8102/star1025/now-playing.json",
            StarRadioConfig.nowPlayingUrl(base),
        )
        // Other channels and lookalike paths are not the station.
        assertNull(StarRadioConfig.baseUrlForStream("http://192.168.1.88:8102/other/index.m3u8"))
        assertNull(StarRadioConfig.baseUrlForStream("http://192.168.1.88:8102/star10250/index.m3u8"))
        assertNull(StarRadioConfig.baseUrlForStream("http://192.168.1.88:8096/Videos/400d38a4/live.m3u8"))
        assertNull(StarRadioConfig.baseUrlForStream(null))
        assertNull(StarRadioConfig.baseUrlForStream(""))
    }

    @Test
    fun `at stream time the audible item follows the station clock, not the feed alone`() {
        val previous = song(durationSeconds = 200.0)
        val next =
            song(
                elapsedSeconds = 1.0,
                itemId = "aaa99d43-7b87-98ff-e751-31a789c2d002",
                startedAt = "2026-12-23T23:52:00Z",
                durationSeconds = 180.0,
                serverTimeMs = 2_000_000L,
            )
        // While the stream time is before the new song's first sample, the previous song is heard.
        val hold = StarRadioTimeline.audibleAtStreamTimeMs(next, previous, 1_998_000L)!!
        assertEquals(previous.trackKey, hold.nowPlaying.trackKey)
        assertEquals(199_000L, hold.positionMs)
        // At the boundary the new song starts at 0.
        val boundary = StarRadioTimeline.audibleAtStreamTimeMs(next, previous, 1_999_000L)!!
        assertEquals(next.trackKey, boundary.nowPlaying.trackKey)
        assertEquals(0L, boundary.positionMs)
        // Later in the song the player's stream time maps the station clock exactly.
        val later = StarRadioTimeline.audibleAtStreamTimeMs(next, previous, 2_004_000L)!!
        assertEquals(next.trackKey, later.nowPlaying.trackKey)
        assertEquals(5_000L, later.positionMs)
        // With no previous item the new item is held at its start, never at a negative position.
        val noPrevious = StarRadioTimeline.audibleAtStreamTimeMs(next, null, 1_998_000L)!!
        assertEquals(next.trackKey, noPrevious.nowPlaying.trackKey)
        assertEquals(0L, noPrevious.positionMs)
        // The raw next-item elapsed is exposed for measurement and boundary checks.
        assertEquals(5_000L, StarRadioPosition.elapsedAtStreamTimeMs(next, 2_004_000L))
        // Without serverTimeMs there is no stream clock, so the caller must use the fallback.
        assertNull(StarRadioTimeline.audibleAtStreamTimeMs(song(serverTimeMs = null), previous, 1_003_000L))
        // No feed at all means no audible item.
        assertNull(StarRadioTimeline.audibleAtStreamTimeMs(null, previous, 1_003_000L))
    }

    @Test
    fun `without a stream clock the relay delay holds the previous item until it is heard`() {
        val previous = song(elapsedSeconds = 190.0, durationSeconds = 200.0)
        val next =
            song(
                elapsedSeconds = 2.0,
                itemId = "aaa99d43-7b87-98ff-e751-31a789c2d002",
                startedAt = "2026-12-23T23:52:00Z",
                durationSeconds = 180.0,
                serverTimeMs = 2_000_000L,
            )
        val delayMs = 7_300L
        // The feed is 2 s into the new song; with a 7.3 s delay the ears are 5.3 s from it.
        val hold =
            StarRadioTimeline.audibleAtElapsedTimeMs(
                feed = next,
                previous = previous,
                fetchedAtMs = 10_000L,
                nowElapsedMs = 10_000L,
                delayMs = delayMs,
            )!!
        assertEquals(previous.trackKey, hold.nowPlaying.trackKey)
        assertEquals(194_700L, hold.positionMs)
        // Six seconds later the new song is heard at 0.7 s.
        val heard =
            StarRadioTimeline.audibleAtElapsedTimeMs(
                feed = next,
                previous = previous,
                fetchedAtMs = 10_000L,
                nowElapsedMs = 16_000L,
                delayMs = delayMs,
            )!!
        assertEquals(next.trackKey, heard.nowPlaying.trackKey)
        assertEquals(700L, heard.positionMs)
        // With no previous item the new one waits at its start.
        val noPrevious =
            StarRadioTimeline.audibleAtElapsedTimeMs(
                feed = next,
                previous = null,
                fetchedAtMs = 10_000L,
                nowElapsedMs = 10_000L,
                delayMs = delayMs,
            )!!
        assertEquals(next.trackKey, noPrevious.nowPlaying.trackKey)
        assertEquals(0L, noPrevious.positionMs)
        assertNull(
            StarRadioTimeline.audibleAtElapsedTimeMs(
                feed = null,
                previous = previous,
                fetchedAtMs = 10_000L,
                nowElapsedMs = 10_000L,
                delayMs = delayMs,
            ),
        )
    }
}
