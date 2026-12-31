package com.github.damontecres.wholphin.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamRankingTest {
    private fun candidate(
        index: Int,
        key: String,
        width: Int? = 1920,
        bitrate: Long? = 4_500_000,
        sourceType: SourceType = SourceType.WEB_DL,
        providerName: String = "Primary",
        audio: Set<String> = setOf("eng"),
        yearMatches: Boolean? = null,
        episodeMatches: Boolean? = null,
        titleMatches: Boolean? = null,
        imdbId: String? = null,
        junk: Boolean = false,
        camera: Boolean = false,
        group: String? = null,
        size: Long? = null,
        seeders: Int? = null,
        health: Float? = null,
    ) = StreamCandidate(
        index = index,
        url = "http://stream/api/proxy?url=$key",
        sourceKey = key,
        upstreamUrl = "https://$key.example/movie/$key/master.m3u8",
        provider = key.substringBefore('|'),
        providerName = providerName,
        protocol = "hls",
        width = width,
        bitrateBps = bitrate,
        sourceType = sourceType,
        audioLanguages = audio,
        releaseGroup = group,
        fileSizeBytes = size,
        seeders = seeders,
        health = health,
        titleMatches = titleMatches,
        yearMatches = yearMatches,
        episodeMatches = episodeMatches,
        imdbId = imdbId,
        isJunk = junk,
        isCameraRecording = camera,
    )

    @Test
    fun `higher resolution and bitrate wins`() {
        val low = candidate(0, "n01|low", width = 1280, bitrate = 1_800_000)
        val high = candidate(1, "n06|high", width = 1920, bitrate = 5_000_000)
        val ranked = StreamRanker.rank(listOf(low, high))
        assertEquals("n06|high", ranked.first().candidate.sourceKey)
        assertTrue(ranked.first().score > ranked.last().score)
    }

    @Test
    fun `a 1080p label with a tiny bitrate is penalized`() {
        val fake = candidate(0, "n01|fake", width = 1920, bitrate = 600_000, sourceType = SourceType.UNKNOWN)
        val real = candidate(1, "n06|real", width = 1920, bitrate = 4_500_000)
        assertEquals("n06|real", StreamRanker.pick(listOf(fake, real)).first().candidate.sourceKey)
    }

    @Test
    fun `release types rank remux above web-dl above webrip above hdtv above cam`() {
        val types =
            listOf(
                SourceType.CAM,
                SourceType.HDTV,
                SourceType.WEB_RIP,
                SourceType.WEB_DL,
                SourceType.REMUX,
            )
        val ranked =
            StreamRanker.rank(
                types.mapIndexed { index, type ->
                    candidate(index, "p$index|host", sourceType = type, width = 1920, bitrate = 4_500_000)
                },
            ).map { it.candidate.sourceType }
        assertEquals(
            listOf(SourceType.REMUX, SourceType.WEB_DL, SourceType.WEB_RIP, SourceType.HDTV, SourceType.CAM),
            ranked,
        )
    }

    @Test
    fun `a trusted release group adds score`() {
        val trusted = candidate(0, "n01|trusted", group = "FLUX")
        val unknown = candidate(1, "n06|unknown", group = "RandomGroup")
        assertTrue(
            StreamRanker.evaluate(trusted).score > StreamRanker.evaluate(unknown).score,
        )
    }

    @Test
    fun `a tiny file per minute loses to a healthy one`() {
        val tiny = candidate(0, "n01|tiny", size = 40L * 1_048_576, bitrate = 4_500_000)
        val healthy = candidate(1, "n06|healthy", size = 900L * 1_048_576, bitrate = 4_500_000)
        val context = StreamTitleContext(durationMinutes = 120)
        assertTrue(
            StreamRanker.evaluate(healthy, context).score > StreamRanker.evaluate(tiny, context).score,
        )
    }

    @Test
    fun `seeders and health lift a source`() {
        val healthy = candidate(0, "n01|seeded", seeders = 80, health = 1f)
        val dead = candidate(1, "n06|dead", seeders = 0, health = 0f)
        assertTrue(StreamRanker.evaluate(healthy).score > StreamRanker.evaluate(dead).score)
    }

    @Test
    fun `English audio wins over a foreign-only source`() {
        val english = candidate(0, "n01|eng", audio = setOf("eng"))
        val italian = candidate(1, "n04|ita", audio = setOf("Italian"))
        assertTrue(StreamRanker.evaluate(english).score > StreamRanker.evaluate(italian).score)
    }

    @Test
    fun `junk clips trailers and news are rejected`() {
        val good = candidate(0, "n01|good")
        val trailer = candidate(1, "n06|trailer", junk = true)
        val picked = StreamRanker.pick(listOf(trailer, good))
        assertEquals(listOf("n01|good"), picked.map { it.candidate.sourceKey })
        assertTrue(StreamRanker.evaluate(trailer).rejected)
    }

    @Test
    fun `wrong year wrong episode and wrong imdb id are rejected`() {
        val wrongYear = candidate(0, "n01|year", yearMatches = false)
        val wrongEpisode = candidate(1, "n06|episode", episodeMatches = false)
        val wrongImdb = candidate(2, "n09|imdb", imdbId = "tt0000001")
        val good = candidate(3, "n11|good", yearMatches = true, episodeMatches = true, imdbId = "TT0137523")
        val context = StreamTitleContext(year = "1999", season = 1, episode = 1, imdbId = "tt0137523")
        val picked = StreamRanker.pick(listOf(wrongYear, wrongEpisode, wrongImdb, good), context)
        assertEquals(listOf("n11|good"), picked.map { it.candidate.sourceKey })
    }

    @Test
    fun `a camera recording ranks below a real release`() {
        val cam = candidate(0, "n01|cam", sourceType = SourceType.CAM, camera = true)
        val release = candidate(1, "n06|release", sourceType = SourceType.WEB_DL)
        assertEquals("n06|release", StreamRanker.pick(listOf(cam, release)).first().candidate.sourceKey)
    }

    @Test
    fun `a picked source moves to the front next time`() {
        val picked = candidate(0, "n01|picked", width = 1280, bitrate = 2_000_000)
        val better = candidate(1, "n06|better", width = 1920, bitrate = 5_000_000)
        val history = StreamHistory(titleChoice = mapOf("movie_1" to "n01"))
        val ranked = StreamRanker.pick(listOf(better, picked), titleKey = "movie_1", history = history)
        assertEquals("n01|picked", ranked.first().candidate.sourceKey)
    }

    @Test
    fun `a failed source is demoted even below a lower quality one`() {
        val failed = candidate(0, "n01|failed")
        val backup = candidate(1, "n06|backup", width = 1280, bitrate = 2_000_000)
        val history =
            StreamHistory(
                titleChoice = mapOf("movie_1" to "n01"),
                records = listOf(StreamPickRecord(sourceKey = "n01", titleKey = "movie_1", failed = 1)),
            )
        val ranked = StreamRanker.pick(listOf(failed, backup), titleKey = "movie_1", history = history)
        assertEquals("n06|backup", ranked.first().candidate.sourceKey)
    }

    @Test
    fun `a source that played gets a small positive nudge`() {
        val played = candidate(0, "n01|played", width = 1920, bitrate = 4_000_000)
        val other = candidate(1, "n06|other", width = 1920, bitrate = 4_200_000)
        val history =
            StreamHistory(
                records = listOf(StreamPickRecord(sourceKey = "n01", titleKey = "", played = 3)),
            )
        val ranked = StreamRanker.pick(listOf(played, other), titleKey = "movie_1", history = history)
        assertEquals("n01|played", ranked.first().candidate.sourceKey)
    }

    @Test
    fun `the order is stable and independent of the server order for distinct sources`() {
        val candidates =
            listOf(
                candidate(0, "n04|a", width = 1920, bitrate = 4_000_000),
                candidate(1, "n06|b", width = 1920, bitrate = 4_000_000),
                candidate(2, "n09|c", width = 1280, bitrate = 2_000_000),
            )
        val first = StreamRanker.rank(candidates).map { it.candidate.sourceKey }
        val second = StreamRanker.rank(candidates.reversed()).map { it.candidate.sourceKey }
        assertEquals(first, second)
        assertEquals(first, StreamRanker.rank(candidates).map { it.candidate.sourceKey })
    }

    @Test
    fun `HLS master parsing picks the best variant and reads foreign audio`() {
        val text =
            """
            #EXTM3U
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="audio",NAME="Italian",LANGUAGE="it",DEFAULT=YES
            #EXT-X-STREAM-INF:BANDWIDTH=800000,RESOLUTION=1280x720,CODECS="avc1.64001f"
            low.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=4615608,RESOLUTION=1920x1080,CODECS="avc1.640028,mp4a.40.2"
            high.m3u8
            """.trimIndent()
        val probe = parseHlsMaster(text)!!
        assertEquals(1920, probe.width)
        assertEquals(1080, probe.height)
        assertEquals(4_615_608L, probe.bitrateBps)
        assertTrue(probe.audioLanguages.contains("it"))
        assertTrue(probe.audioLanguages.contains("italian"))
    }

    @Test
    fun `parsing helpers catch wrong episode, junk and release facts`() {
        assertEquals(1 to 1, parseEpisodeCode("/tv/tt9253284/1/1/master.m3u8"))
        assertEquals(2 to 5, parseEpisodeCode("Show.S02E05.1080p.WEB-DL.FLUX.mkv"))
        assertTrue(looksLikeJunk("https://cdn.example/trailer/film.m3u8"))
        assertTrue(looksLikeJunk("https://cdn.example/news-clip.m3u8"))
        assertFalse(looksLikeJunk("https://cdn.example/movie/tt0137523/master.m3u8"))
        assertEquals(SourceType.WEB_DL, parseSourceType("Doomsday.2026.1080p.WEB-DL.FLUX"))
        assertEquals(SourceType.CAM, parseSourceType("Doomsday.2026.HDCAM.x264"))
        assertEquals("FLUX", parseReleaseGroup("Doomsday.2026.1080p.WEB-DL-FLUX.mkv"))
        assertEquals(1920, qualityWidth("1080p"))
        assertNull(qualityWidth("unknown"))
    }

    private fun assertNull(value: Any?) = org.junit.Assert.assertNull(value)
}
