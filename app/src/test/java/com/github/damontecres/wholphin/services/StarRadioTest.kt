package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.ui.detail.music.LyricOutcome
import com.github.damontecres.wholphin.ui.detail.music.LyricsHttpResponse
import com.github.damontecres.wholphin.ui.detail.music.LyricsLoader
import com.github.damontecres.wholphin.ui.detail.music.LyricsTransport
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

/** Star 102.5: the now-playing feed, station position, track changes and fallbacks. */
class StarRadioTest {
    private val songJson =
        """
        {"station":"Star 102.5","kind":"song","title":"My Little Drum","durationSeconds":189.09,
         "elapsedSeconds":47.1,"startedAt":"2026-12-23T23:48:59Z","nextKind":"song","queueAhead":2,
         "artist":"Vince Guaraldi Trio","album":"Christmas","itemId":"6a155def451d0a99b7d113e539106bc3"}
        """.trimIndent()

    private val jingleJson =
        """
        {"station":"Star 102.5","kind":"jingle","title":"Snow Day Jingle","durationSeconds":8,
         "elapsedSeconds":3.5,"startedAt":"2026-12-23T23:52:01Z","nextKind":"song","queueAhead":1}
        """.trimIndent()

    @Test
    fun `parser reads a song with artist, duration, elapsed and Jellyfin item id`() {
        val song = StarNowPlayingParser.parse(songJson)
        assertNotNull(song)
        song!!
        assertTrue(song.isSong)
        assertEquals(StarItemKind.SONG, song.kind)
        assertEquals("Star 102.5", song.station)
        assertEquals("My Little Drum", song.title)
        assertEquals("Vince Guaraldi Trio", song.artist)
        assertEquals("Christmas", song.album)
        assertEquals("6a155def-451d-0a99-b7d1-13e539106bc3", song.itemId.toString())
        assertEquals(189.09, song.durationSeconds!!, 0.0001)
        assertEquals(47.1, song.elapsedSeconds, 0.0001)
        assertEquals("Now playing: My Little Drum by Vince Guaraldi Trio", song.nowPlayingLine)
        assertEquals(UUID.fromString("6a155def-451d-0a99-b7d1-13e539106bc3"), song.lyricItemId)
    }

    @Test
    fun `parser reads a jingle with no artist or item id`() {
        val jingle = StarNowPlayingParser.parse(jingleJson)
        assertNotNull(jingle)
        jingle!!
        assertFalse(jingle.isSong)
        assertEquals(StarItemKind.JINGLE, jingle.kind)
        assertEquals("Snow Day Jingle", jingle.title)
        assertNull(jingle.artist)
        assertNull(jingle.itemId)
        assertNull(jingle.lyricItemId)
        assertEquals("Now playing: Snow Day Jingle", jingle.nowPlayingLine)
    }

    @Test
    fun `parser rejects malformed and incomplete answers without throwing`() {
        assertNull(StarNowPlayingParser.parse(""))
        assertNull(StarNowPlayingParser.parse("not json"))
        assertNull(StarNowPlayingParser.parse("{}"))
        assertNull(StarNowPlayingParser.parse("""{"kind":"advert","title":"x"}"""))
        assertNull(StarNowPlayingParser.parse("""{"kind":"song"}"""))
        // A bad item id does not drop the song; it just has no lyric target.
        val badId = StarNowPlayingParser.parse("""{"kind":"song","title":"Song","itemId":"nope"}""")
        assertNotNull(badId)
        assertNull(badId!!.itemId)
        assertNull(badId.lyricItemId)
    }

    @Test
    fun `station position adds time since fetch and clamps to the item duration`() {
        val song = StarNowPlayingParser.parse(songJson)!!
        // 47.1 s elapsed at fetch, 5 s later -> 52.1 s
        assertEquals(52_100L, StarRadioPosition.positionMs(song, fetchedAtMs = 1_000L, nowMs = 6_000L))
        // A clock that goes backwards adds nothing.
        assertEquals(47_100L, StarRadioPosition.positionMs(song, fetchedAtMs = 6_000L, nowMs = 1_000L))
        // Past the end of the item, the position stays at the duration.
        assertEquals(189_090L, StarRadioPosition.positionMs(song, fetchedAtMs = 0L, nowMs = 500_000L))
        // No now-playing yet, or no duration: 0 / unclamped.
        assertEquals(0L, StarRadioPosition.positionMs(null, 0L, 5_000L))
        val openEnded = song.copy(durationSeconds = null)
        assertEquals(52_100L, StarRadioPosition.positionMs(openEnded, 1_000L, 6_000L))
        // A jingle is clamped to its own short duration too.
        val jingle = StarNowPlayingParser.parse(jingleJson)!!
        assertEquals(8_000L, StarRadioPosition.positionMs(jingle, 0L, 20_000L))
    }

    @Test
    fun `audible position subtracts the HLS stream delay from the station clock`() {
        val song = StarNowPlayingParser.parse(songJson)!!
        // 47.1 s at fetch, 5 s later -> station 52.1 s; heard audio is 6.3 s behind -> 45.8 s.
        assertEquals(45_800L, StarRadioPosition.audiblePositionMs(song, 1_000L, 6_000L))
        // Early in the item the heard position has not started yet.
        val early = song.copy(elapsedSeconds = 1.0)
        assertEquals(0L, StarRadioPosition.audiblePositionMs(early, 1_000L, 6_000L))
        // A custom delay is honoured (e.g. measuring a different stream).
        assertEquals(47_100L, StarRadioPosition.audiblePositionMs(song, 1_000L, 6_000L, delayMs = 5_000L))
        // No now-playing yet -> zero.
        assertEquals(0L, StarRadioPosition.audiblePositionMs(null, 0L, 5_000L))
    }

    @Test
    fun `parser reads the station server timestamp when present`() {
        val song = StarNowPlayingParser.parse(songJson.replace("\"queueAhead\":2", "\"queueAhead\":2,\"serverTimeMs\":1798156776379"))
        assertNotNull(song)
        assertEquals(1798156776379L, song!!.serverTimeMs)
        assertNull(StarNowPlayingParser.parse(songJson)!!.serverTimeMs)
    }

    @Test
    fun `stream time maps the station clock exactly and exposes the track boundary`() {
        val song = StarNowPlayingParser.parse(songJson)!!
        // The station was 47.1 s in when it answered at server time 1000000.
        val timed = song.copy(serverTimeMs = 1_000_000L)
        // 3 s later the rendered audio is 50.1 s into the song, whatever the HLS window is.
        assertEquals(50_100L, StarRadioPosition.elapsedAtStreamTimeMs(timed, 1_003_000L))
        assertEquals(50_100L, StarRadioPosition.audiblePositionAtStreamTimeMs(timed, 1_003_000L))
        // A measured PDT correction moves the rendered audio forward by that correction.
        assertEquals(57_600L, StarRadioPosition.elapsedAtStreamTimeMs(timed, 1_003_000L, pdtCorrectionMs = 7_500L))
        assertEquals(57_600L, StarRadioPosition.audiblePositionAtStreamTimeMs(timed, 1_003_000L, pdtCorrectionMs = 7_500L))
        // A stream time before the item begins is negative: the previous item is still heard.
        val fresh = timed.copy(elapsedSeconds = 2.0)
        assertEquals(-1_000L, StarRadioPosition.elapsedAtStreamTimeMs(fresh, 997_000L))
        assertEquals(0L, StarRadioPosition.audiblePositionAtStreamTimeMs(fresh, 997_000L))
        // Past the end it clamps to the duration.
        assertEquals(189_090L, StarRadioPosition.audiblePositionAtStreamTimeMs(timed, 5_000_000L))
        // Without a server timestamp the stream-time path is unavailable (fixed fallback).
        assertNull(StarRadioPosition.elapsedAtStreamTimeMs(song, 1_000_000L))
        assertNull(StarRadioPosition.audiblePositionAtStreamTimeMs(song, 1_000_000L))
    }

    @Test
    fun `track switch holds the previous item for the stream delay`() {
        val next = StarNowPlayingParser.parse(songJson)!!
        val previous = next.copy(durationSeconds = 200.0, startedAt = "2026-12-23T23:45:00Z")
        // Feed says the new song is 2 s in: 4.3 s of stream delay still separates us from it.
        assertEquals(4_300L, StarRadioPosition.switchHoldMs(next.copy(elapsedSeconds = 2.0)))
        // Feed is already past the delay: no hold.
        assertEquals(0L, StarRadioPosition.switchHoldMs(next.copy(elapsedSeconds = 10.0)))
        // At fetch, the previous item is heard at (duration - remaining hold) = 200 - 4.3 = 195.7 s.
        assertEquals(
            195_700L,
            StarRadioPosition.previousPositionDuringHold(
                previous = previous,
                next = next.copy(elapsedSeconds = 2.0),
                nextFetchedAtMs = 1_000L,
                nowMs = 1_000L,
            ),
        )
        // Six seconds later the new song has reached the ears, and the previous one has ended.
        assertEquals(
            200_000L,
            StarRadioPosition.previousPositionDuringHold(
                previous = previous,
                next = next.copy(elapsedSeconds = 2.0),
                nextFetchedAtMs = 1_000L,
                nowMs = 7_000L,
            ),
        )
        // A jingle past the delay has no hold, so the previous song sits at its end.
        assertEquals(
            200_000L,
            StarRadioPosition.previousPositionDuringHold(
                previous = previous,
                next = next.copy(elapsedSeconds = 7.3),
                nextFetchedAtMs = 0L,
                nowMs = 0L,
            ),
        )
    }

    private val playlistWithPdt =
        """
        #EXTM3U
        #EXT-X-VERSION:3
        #EXT-X-TARGETDURATION:2
        #EXT-X-MEDIA-SEQUENCE:1234
        #EXT-X-PROGRAM-DATE-TIME:2026-12-25T19:00:00.000+0000
        #EXTINF:2.000,
        seg1234.ts
        #EXT-X-PROGRAM-DATE-TIME:2026-12-25T19:00:02.000+0000
        #EXTINF:2.000,
        seg1235.ts
        #EXT-X-PROGRAM-DATE-TIME:2026-12-25T19:00:04.000+0000
        #EXTINF:2.000,
        seg1236.ts
        """.trimIndent()

    @Test
    fun `playlist parser reads the newest segment key, duration and PDT`() {
        val newest = StarHlsPlaylist.newestSegment(playlistWithPdt)!!
        assertEquals("1236", newest.key)
        assertEquals(2_000L, newest.durationMs)
        val expectedStart = java.time.Instant.parse("2026-12-25T19:00:04Z").toEpochMilli()
        assertEquals(expectedStart, newest.pdtStartMs)
        assertEquals(expectedStart + 2_000L, newest.pdtEndMs)
        assertEquals(expectedStart, StarHlsPlaylist.parseProgramDateTime("2026-12-25T19:00:04.000+0000"))
        assertEquals(
            java.time.Instant.parse("2026-12-25T19:00:04Z").toEpochMilli(),
            StarHlsPlaylist.parseProgramDateTime("2026-12-25T19:00:04Z"),
        )
        assertNull(StarHlsPlaylist.parseProgramDateTime("not a time"))
        assertNull(StarHlsPlaylist.newestSegment(""))
        assertNull(StarHlsPlaylist.newestSegment("#EXTM3U\n#EXT-X-ENDLIST"))
    }

    @Test
    fun `playlist parser carries one PDT tag forward across following segments`() {
        val body =
            """
            #EXTM3U
            #EXT-X-MEDIA-SEQUENCE:10
            #EXT-X-PROGRAM-DATE-TIME:2026-12-25T19:00:00.000Z
            #EXTINF:2.000,
            a.ts
            #EXTINF:2.000,
            b.ts
            """.trimIndent()
        val newest = StarHlsPlaylist.newestSegment(body)!!
        assertEquals("11", newest.key)
        val start = java.time.Instant.parse("2026-12-25T19:00:02Z").toEpochMilli()
        assertEquals(start, newest.pdtStartMs)
        assertEquals(start + 2_000L, newest.pdtEndMs)
    }

    private fun oneSegmentPlaylist(key: Int, pdtStartMs: Long): String =
        "#EXTM3U\n#EXT-X-MEDIA-SEQUENCE:$key\n" +
            "#EXT-X-PROGRAM-DATE-TIME:${java.time.Instant.ofEpochMilli(pdtStartMs)}\n" +
            "#EXTINF:2.000,\ns$key.ts\n"

    /** PDT start that makes [key]'s estimated correction equal [rawCorrectionMs] for a poll pair. */
    private fun pdtStartFor(rawCorrectionMs: Long, fromElapsedMs: Long, toElapsedMs: Long, epochOffsetMs: Long): Long {
        val seenMidMs = (fromElapsedMs + toElapsedMs) / 2
        val pdtEndMs = seenMidMs + epochOffsetMs - rawCorrectionMs
        return pdtEndMs - 2_000L
    }

    @Test
    fun `hls clock tracker gives about zero correction for a zero-drift playlist`() {
        val tracker = StarHlsClockTracker()
        val epochOffset = 1_000_000L
        val base = java.time.Instant.parse("2026-12-25T19:00:00Z").toEpochMilli()
        var state =
            tracker.onPlaylist(StarHlsClockTracker.State(), oneSegmentPlaylist(10, base), 10_000L, epochOffset)
        // The segment appears in the playlist right at its printed PDT end: the station is correct.
        state =
            tracker.onPlaylist(
                state,
                oneSegmentPlaylist(11, pdtStartFor(0L, 10_000L, 10_400L, epochOffset)),
                10_400L,
                epochOffset,
            )
        assertEquals(0L, state.correctionMs)
        // A small fixed publication latency (about 0.15 s) still counts as zero-ish correction.
        state =
            tracker.onPlaylist(
                state,
                oneSegmentPlaylist(12, pdtStartFor(150L, 10_400L, 10_800L, epochOffset)),
                10_800L,
                epochOffset,
            )
        assertEquals(75L, state.correctionMs)
        // A station that regresses to a lagging PDT is corrected again, not hidden by the old
        // zero estimate: the jump resets the window at once.
        state =
            tracker.onPlaylist(
                state,
                oneSegmentPlaylist(13, pdtStartFor(7_800L, 10_800L, 11_200L, epochOffset)),
                11_200L,
                epochOffset,
            )
        assertEquals(listOf(7_800L), state.estimatesMs)
        assertEquals(7_800L, state.correctionMs)
    }

    @Test
    fun `hls clock tracker measures the PDT lag from when a new segment first appears`() {
        val tracker = StarHlsClockTracker()
        val epochOffset = 1_000_000L
        val base = java.time.Instant.parse("2026-12-25T19:00:00Z").toEpochMilli()
        // First poll is only a baseline: no estimate yet.
        var state =
            tracker.onPlaylist(StarHlsClockTracker.State(), oneSegmentPlaylist(10, base), 10_000L, epochOffset)
        assertNull(state.correctionMs)
        // Same newest segment: still no estimate.
        state = tracker.onPlaylist(state, oneSegmentPlaylist(10, base), 10_400L, epochOffset)
        assertNull(state.correctionMs)
        // A new segment appears between 10_400 and 10_600. It is first seen 7.5 s after its
        // printed PDT end, so the correction is +7,500 ms.
        val start = pdtStartFor(7_500L, 10_400L, 10_600L, epochOffset)
        state = tracker.onPlaylist(state, oneSegmentPlaylist(11, start), 10_600L, epochOffset)
        assertEquals(7_500L, state.correctionMs)
        // Without a server clock offset the measurement is unavailable.
        val cold = tracker.onPlaylist(StarHlsClockTracker.State(), oneSegmentPlaylist(10, base), 20_000L, null)
        assertNull(cold.correctionMs)
        // A long gap between polls is not a usable bracket.
        var gap = tracker.onPlaylist(StarHlsClockTracker.State(), oneSegmentPlaylist(10, base), 30_000L, epochOffset)
        gap =
            tracker.onPlaylist(
                gap,
                oneSegmentPlaylist(11, pdtStartFor(7_500L, 30_000L, 35_000L, epochOffset)),
                35_000L,
                epochOffset,
            )
        assertEquals("11", gap.newestKey)
        assertNull(gap.correctionMs)
    }

    @Test
    fun `hls clock tracker takes the median of recent estimates and restarts on a jump`() {
        val tracker = StarHlsClockTracker()
        val epochOffset = 1_000_000L
        val base = java.time.Instant.parse("2026-12-25T19:00:00Z").toEpochMilli()
        var state =
            tracker.onPlaylist(StarHlsClockTracker.State(), oneSegmentPlaylist(10, base), 10_000L, epochOffset)
        // Three estimates: 7,000; 8,000; 7,200. The median is 7,200.
        state =
            tracker.onPlaylist(
                state,
                oneSegmentPlaylist(11, pdtStartFor(7_000L, 10_000L, 10_400L, epochOffset)),
                10_400L,
                epochOffset,
            )
        assertEquals(7_000L, state.correctionMs)
        state =
            tracker.onPlaylist(
                state,
                oneSegmentPlaylist(12, pdtStartFor(8_000L, 10_400L, 10_800L, epochOffset)),
                10_800L,
                epochOffset,
            )
        assertEquals(7_500L, state.correctionMs)
        state =
            tracker.onPlaylist(
                state,
                oneSegmentPlaylist(13, pdtStartFor(7_200L, 10_800L, 11_200L, epochOffset)),
                11_200L,
                epochOffset,
            )
        assertEquals(7_200L, state.correctionMs)
        assertEquals(listOf(7_000L, 8_000L, 7_200L), state.estimatesMs)
        // A jump of more than 1.5 s (an encoder restart) discards the old window at once.
        state =
            tracker.onPlaylist(
                state,
                oneSegmentPlaylist(14, pdtStartFor(9_500L, 11_200L, 11_600L, epochOffset)),
                11_600L,
                epochOffset,
            )
        assertEquals(listOf(9_500L), state.estimatesMs)
        assertEquals(9_500L, state.correctionMs)
    }

    @Test
    fun `track change detection sees new items, replays and song to jingle switches`() {
        val song = StarNowPlayingParser.parse(songJson)!!
        val jingle = StarNowPlayingParser.parse(jingleJson)!!
        assertFalse(starRadioTrackChanged(song, song.copy()))
        assertTrue(starRadioTrackChanged(song, jingle))
        assertTrue(starRadioTrackChanged(jingle, song))
        assertTrue(starRadioTrackChanged(null, song))
        assertTrue(starRadioTrackChanged(song, null))
        assertFalse(starRadioTrackChanged(null, null))
        // Same song played again later is a new track and re-syncs the lyrics.
        val replay = song.copy(startedAt = "2026-12-24T00:10:00Z", elapsedSeconds = 0.0)
        assertTrue(starRadioTrackChanged(song, replay))
        // A different song id with the same title is also a change.
        val other = song.copy(itemId = UUID.fromString("6a155def-451d-0a99-b7d1-13e539106bc4"))
        assertTrue(starRadioTrackChanged(song, other))
    }

    @Test
    fun `lyric target is a song item id and never a jingle`() {
        val song = StarNowPlayingParser.parse(songJson)!!
        val jingle = StarNowPlayingParser.parse(jingleJson)!!
        assertEquals(song.itemId, starRadioLyricTarget(song))
        assertNull(starRadioLyricTarget(jingle))
        assertNull(starRadioLyricTarget(null))
    }

    @Test
    fun `station state starts unknown and becomes unreachable without losing the last song`() {
        val initial = StarRadioState()
        assertNull(initial.nowPlaying)
        assertNull(initial.reachable)
        val song = StarNowPlayingParser.parse(songJson)!!
        val unreachable = initial.copy(nowPlaying = song, reachable = false)
        assertFalse(unreachable.reachable!!)
        // The last now-playing line is still shown while the feed is down.
        assertEquals("Now playing: My Little Drum by Vince Guaraldi Trio", unreachable.nowPlaying!!.nowPlayingLine)
    }

    private fun radioState(
        song: StarNowPlaying,
        fetchedAtMs: Long = 0L,
        reachable: Boolean? = true,
    ) = StarRadioState(nowPlaying = song, fetchedAtMs = fetchedAtMs, reachable = reachable)

    @Test
    fun `poll is slow during a song and fast near its end and during a jingle`() {
        val song = StarNowPlayingParser.parse(songJson)!!
        // 47.1 s into a 189.09 s song: a long way from the end, so the slow interval.
        val early = radioState(song)
        assertFalse(StarRadioPoll.isFastPhase(early))
        assertEquals(StarRadioConfig.POLL_INTERVAL_MS, StarRadioPoll.nextDelayMs(early, 0))
        // 12 s before the end the wait shrinks so the next poll lands inside the fast window.
        val approaching = radioState(song.copy(elapsedSeconds = 177.09))
        assertEquals(4_000L, StarRadioPoll.nextDelayMs(approaching, 0))
        // 6 s before the end: fast polling starts.
        val ending = radioState(song.copy(elapsedSeconds = 183.09))
        assertTrue(StarRadioPoll.isFastPhase(ending))
        assertEquals(StarRadioConfig.FAST_POLL_INTERVAL_MS, StarRadioPoll.nextDelayMs(ending, 0))
        // A jingle is always in the fast phase so the next song is seen when it starts.
        val jingle = radioState(StarNowPlayingParser.parse(jingleJson)!!)
        assertTrue(StarRadioPoll.isFastPhase(jingle))
        assertEquals(StarRadioConfig.FAST_POLL_INTERVAL_MS, StarRadioPoll.nextDelayMs(jingle, 5))
    }

    @Test
    fun `fast polling backs off when an item runs past its listed end and resets on a new track`() {
        val jingle = radioState(StarNowPlayingParser.parse(jingleJson)!!)
        // Six fast polls cover a normal jingle; after that the interval steps back up.
        assertEquals(StarRadioConfig.FAST_POLL_INTERVAL_MS, StarRadioPoll.nextDelayMs(jingle, 0))
        assertEquals(StarRadioConfig.FAST_POLL_INTERVAL_MS, StarRadioPoll.nextDelayMs(jingle, 5))
        assertEquals(3_000L, StarRadioPoll.nextDelayMs(jingle, 6))
        assertEquals(3_000L, StarRadioPoll.nextDelayMs(jingle, 9))
        assertEquals(6_000L, StarRadioPoll.nextDelayMs(jingle, 10))
        assertEquals(6_000L, StarRadioPoll.nextDelayMs(jingle, 13))
        assertEquals(StarRadioConfig.POLL_INTERVAL_MS, StarRadioPoll.nextDelayMs(jingle, 14))
        // Unreachable station waits the slow interval; unknown duration stays cautious and fast.
        val unreachable = radioState(jingle.nowPlaying!!, reachable = false)
        assertFalse(StarRadioPoll.isFastPhase(unreachable))
        assertEquals(StarRadioConfig.POLL_INTERVAL_MS, StarRadioPoll.nextDelayMs(unreachable, 0))
        val noDuration = radioState(jingle.nowPlaying!!.copy(kind = StarItemKind.SONG, durationSeconds = null))
        assertTrue(StarRadioPoll.isFastPhase(noDuration))
        assertEquals(StarRadioConfig.FAST_POLL_INTERVAL_MS, StarRadioPoll.nextDelayMs(noDuration, 0))
    }

    private class FailingTransport(
        private val status: Int,
    ) : LyricsTransport {
        override suspend fun get(
            path: String,
            pathParameters: Map<String, String>,
        ): LyricsHttpResponse = LyricsHttpResponse(status, null)

        override suspend fun post(
            path: String,
            pathParameters: Map<String, String>,
        ): LyricsHttpResponse = LyricsHttpResponse(status, null)
    }

    @Test
    fun `unavailable station lyrics report unavailable`() =
        runBlocking {
            val format = Json { ignoreUnknownKeys = true; explicitNulls = false }
            val itemId = UUID.fromString("6a155def-451d-0a99-b7d1-13e539106bc3")
            val outcome = LyricsLoader(FailingTransport(500), format).load(itemId)
            assertEquals(LyricOutcome.Unavailable, outcome)

            // A song with no saved lyric and an empty remote search falls back to no lyrics,
            // so the Now Playing sheet keeps the station text instead of failing.
            val noLyricsTransport =
                object : LyricsTransport {
                    override suspend fun get(
                        path: String,
                        pathParameters: Map<String, String>,
                    ): LyricsHttpResponse =
                        if (path == "/Audio/{itemId}/Lyrics") {
                            LyricsHttpResponse(404, null)
                        } else {
                            LyricsHttpResponse(404, null)
                        }

                    override suspend fun post(
                        path: String,
                        pathParameters: Map<String, String>,
                    ): LyricsHttpResponse = LyricsHttpResponse(404, null)
                }
            assertEquals(LyricOutcome.NoLyrics, LyricsLoader(noLyricsTransport, format).load(itemId))
        }

    @Test
    fun `stream delay is kept separate for the HLS stream and the direct MP3 fallback`() {
        assertEquals(
            StarRadioConfig.STREAM_DELAY_MS,
            StarRadioConfig.streamDelayMs("http://192.168.1.88:8102/star1025/index.m3u8"),
        )
        assertEquals(
            StarRadioConfig.DIRECT_STREAM_DELAY_MS,
            StarRadioConfig.streamDelayMs("http://192.168.1.88:8102/star1025/direct.mp3"),
        )
        assertEquals(
            StarRadioConfig.DIRECT_STREAM_DELAY_MS,
            StarRadioConfig.streamDelayMs("http://192.168.1.88:8102/star1025/direct.mp3?token=abc"),
        )
        // No stream URL yet falls back to the HLS delay.
        assertEquals(StarRadioConfig.STREAM_DELAY_MS, StarRadioConfig.streamDelayMs(null))
        // The direct MP3 delay is the measured 1.3-1.5 s, not the HLS live-edge delay.
        assertTrue(StarRadioConfig.DIRECT_STREAM_DELAY_MS in 1_300L..1_500L)
    }

    @Test
    fun `station config builds every URL from one base`() {
        assertEquals(
            "http://192.168.1.88:8102/star1025/index.m3u8",
            StarRadioConfig.hlsUrl(),
        )
        assertEquals(
            "http://192.168.1.88:8102/star1025/direct.mp3",
            StarRadioConfig.directUrl(),
        )
        assertEquals(
            "http://192.168.1.88:8102/star1025/now-playing.json",
            StarRadioConfig.nowPlayingUrl(),
        )
        assertEquals(
            "http://192.168.1.88:8102/star1025/icon.png",
            StarRadioConfig.iconUrl(),
        )
        // A base that already includes the station path is not doubled.
        assertEquals(
            "http://example.local:9000/star1025/index.m3u8",
            StarRadioConfig.hlsUrl("http://example.local:9000/star1025/"),
        )
        assertEquals(
            "http://example.local:9000/star1025/direct.mp3",
            StarRadioConfig.directUrl("http://example.local:9000"),
        )
    }
}
