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
        // 47.1 s at fetch, 5 s later -> station 52.1 s; heard audio is 7.3 s behind -> 44.8 s.
        assertEquals(44_800L, StarRadioPosition.audiblePositionMs(song, 1_000L, 6_000L))
        // Early in the item the heard position has not started yet.
        val early = song.copy(elapsedSeconds = 2.0)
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
        // Feed says the new song is 2 s in: 5.3 s of stream delay still separates us from it.
        assertEquals(5_300L, StarRadioPosition.switchHoldMs(next.copy(elapsedSeconds = 2.0)))
        // Feed is already past the delay: no hold.
        assertEquals(0L, StarRadioPosition.switchHoldMs(next.copy(elapsedSeconds = 10.0)))
        // At fetch, the previous item is heard at (duration - remaining hold) = 200 - 5.3 = 194.7 s.
        assertEquals(
            194_700L,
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
