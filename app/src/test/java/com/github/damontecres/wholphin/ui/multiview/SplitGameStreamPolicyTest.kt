package com.github.damontecres.wholphin.ui.multiview

import com.github.damontecres.wholphin.services.UNLIMITED_BITRATE
import com.github.damontecres.wholphin.test.TestTracks
import com.github.damontecres.wholphin.ui.playback.PlaybackSourcePolicy
import io.mockk.mockk
import org.jellyfin.sdk.model.api.DeviceProfile
import org.jellyfin.sdk.model.api.MediaSourceInfo
import org.jellyfin.sdk.model.api.PlayMethod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The wall's streaming policy: the provider link first, a server fallback with a small transcode
 * only when the house allows transcoding, direct play or remux when it does not, and an honest
 * reason when neither is possible.
 */
class SplitGameStreamPolicyTest {
    private val profile = mockk<DeviceProfile>()

    private fun source(
        directPlay: Boolean = false,
        directStream: Boolean = false,
        transcode: Boolean = false,
        transcodingUrl: String? = "http://server/videos/channel/master.m3u8",
    ): MediaSourceInfo =
        TestTracks
            .Builder()
            .addVideo()
            .buildMediaSourceInfo()
            .copy(
                supportsDirectPlay = directPlay,
                supportsDirectStream = directStream,
                supportsTranscoding = transcode,
                transcodingUrl = transcodingUrl,
            )

    @Test
    fun `first request leaves the server live stream closed and keeps direct paths open`() {
        val dto = SplitGameStreamPolicy.playbackInfo(profile, allowTranscoding = true)
        assertSame(profile, dto.deviceProfile)
        assertNull(dto.startTimeTicks)
        assertNull(dto.audioStreamIndex)
        assertNull(dto.subtitleStreamIndex)
        assertNull(dto.mediaSourceId)
        assertEquals(false, dto.alwaysBurnInSubtitleWhenTranscoding)
        assertEquals(true, dto.enableDirectPlay)
        assertEquals(true, dto.enableDirectStream)
        assertEquals(true, dto.allowVideoStreamCopy)
        assertEquals(true, dto.allowAudioStreamCopy)
        assertEquals(true, dto.enableTranscoding)
        assertEquals(false, dto.autoOpenLiveStream)
        assertEquals(SplitGameStreamPolicy.WALL_BITRATE, dto.maxStreamingBitrate)
    }

    @Test
    fun `server fallback opens the live stream and still prefers direct play`() {
        val dto =
            SplitGameStreamPolicy.playbackInfo(
                profile,
                allowTranscoding = true,
                openLiveStream = true,
            )
        assertEquals(true, dto.enableDirectPlay)
        assertEquals(true, dto.enableDirectStream)
        assertEquals(true, dto.enableTranscoding)
        assertEquals(true, dto.autoOpenLiveStream)
        assertEquals(SplitGameStreamPolicy.WALL_BITRATE, dto.maxStreamingBitrate)
    }

    @Test
    fun `disabled transcoding matches the main player's direct request and has no bitrate cap`() {
        val dto = SplitGameStreamPolicy.playbackInfo(profile, allowTranscoding = false)
        assertSame(profile, dto.deviceProfile)
        assertNull(dto.startTimeTicks)
        assertEquals(true, dto.enableDirectPlay)
        assertEquals(true, dto.enableDirectStream)
        assertEquals(true, dto.allowVideoStreamCopy)
        assertEquals(true, dto.allowAudioStreamCopy)
        assertEquals(false, dto.enableTranscoding)
        assertEquals(false, dto.autoOpenLiveStream)
        assertEquals(UNLIMITED_BITRATE, dto.maxStreamingBitrate)
    }

    @Test
    fun `provider direct url maps the server container host and keeps the provider port`() {
        val source =
            source().copy(
                path = "http://host.containers.internal:8101/stream/ncaa-football.m3u8",
            )
        assertEquals(
            "http://192.168.1.88:8101/stream/ncaa-football.m3u8",
            SplitGameStreamPolicy.providerDirectUrl(source, "http://192.168.1.88:8096"),
        )
        assertEquals(
            "http://192.168.1.88:8101/stream/ncaa-football.m3u8",
            SplitGameStreamPolicy.providerDirectUrl(
                source.copy(path = "http://192.168.1.88:8101/stream/ncaa-football.m3u8"),
                "http://192.168.1.88:8096",
            ),
        )
        assertNull(
            SplitGameStreamPolicy.providerDirectUrl(
                source.copy(path = "/dev/dvb/adapter0/frontend0"),
                "http://192.168.1.88:8096",
            ),
        )
        assertNull(SplitGameStreamPolicy.providerDirectUrl(null, "http://192.168.1.88:8096"))
    }

    @Test
    fun `provider 404 and 410 mean the game is not on the air`() {
        assertTrue(SplitGameStreamPolicy.isProviderGone(404))
        assertTrue(SplitGameStreamPolicy.isProviderGone(410))
        assertFalse(SplitGameStreamPolicy.isProviderGone(403))
        assertFalse(SplitGameStreamPolicy.isProviderGone(500))
        assertFalse(SplitGameStreamPolicy.isProviderGone(null))
    }

    @Test
    fun `stream kind prefers direct play then direct stream then allowed transcode`() {
        assertEquals(
            SplitGameStreamPolicy.StreamKind.DIRECT_PLAY,
            SplitGameStreamPolicy.streamKind(
                source(directPlay = true, directStream = true, transcode = true),
                allowTranscoding = false,
            ),
        )
        assertEquals(
            SplitGameStreamPolicy.StreamKind.DIRECT_STREAM,
            SplitGameStreamPolicy.streamKind(
                source(directPlay = false, directStream = true, transcode = true),
                allowTranscoding = false,
            ),
        )
        assertEquals(
            SplitGameStreamPolicy.StreamKind.TRANSCODE,
            SplitGameStreamPolicy.streamKind(
                source(directPlay = false, directStream = false, transcode = true),
                allowTranscoding = true,
            ),
        )
    }

    @Test
    fun `transcoding is never chosen when it is off`() {
        assertEquals(
            SplitGameStreamPolicy.StreamKind.UNAVAILABLE,
            SplitGameStreamPolicy.streamKind(
                source(directPlay = false, directStream = false, transcode = true),
                allowTranscoding = false,
            ),
        )
    }

    @Test
    fun `a missing url or source is unavailable`() {
        assertEquals(
            SplitGameStreamPolicy.StreamKind.UNAVAILABLE,
            SplitGameStreamPolicy.streamKind(null, allowTranscoding = true),
        )
        assertEquals(
            SplitGameStreamPolicy.StreamKind.UNAVAILABLE,
            SplitGameStreamPolicy.streamKind(
                source(directStream = true, transcode = true, transcodingUrl = " "),
                allowTranscoding = true,
            ),
        )
        assertEquals(
            SplitGameStreamPolicy.StreamKind.UNAVAILABLE,
            SplitGameStreamPolicy.streamKind(
                source(directPlay = false, directStream = false, transcode = false),
                allowTranscoding = true,
            ),
        )
    }

    @Test
    fun `stream kinds map to their playback methods`() {
        assertEquals(
            PlayMethod.DIRECT_PLAY,
            SplitGameStreamPolicy.toPlayMethod(SplitGameStreamPolicy.StreamKind.DIRECT_PLAY),
        )
        assertEquals(
            PlayMethod.DIRECT_STREAM,
            SplitGameStreamPolicy.toPlayMethod(SplitGameStreamPolicy.StreamKind.DIRECT_STREAM),
        )
        assertEquals(
            PlayMethod.TRANSCODE,
            SplitGameStreamPolicy.toPlayMethod(SplitGameStreamPolicy.StreamKind.TRANSCODE),
        )
        assertNull(SplitGameStreamPolicy.toPlayMethod(SplitGameStreamPolicy.StreamKind.UNAVAILABLE))
    }

    @Test
    fun `failure reasons name transcoding only when the setting refused it`() {
        assertNull(
            SplitGameStreamPolicy.failureFor(
                SplitGameStreamPolicy.StreamKind.TRANSCODE,
                allowTranscoding = true,
                source = source(transcode = true),
            ),
        )
        assertEquals(
            SplitGameStreamPolicy.StreamFailure.NEEDS_TRANSCODING,
            SplitGameStreamPolicy.failureFor(
                SplitGameStreamPolicy.StreamKind.UNAVAILABLE,
                allowTranscoding = false,
                source = source(transcode = true),
            ),
        )
        assertEquals(
            SplitGameStreamPolicy.StreamFailure.NOT_STREAMING,
            SplitGameStreamPolicy.failureFor(
                SplitGameStreamPolicy.StreamKind.UNAVAILABLE,
                allowTranscoding = true,
                source = source(transcode = false),
            ),
        )
        assertEquals(
            SplitGameStreamPolicy.StreamFailure.NOT_STREAMING,
            SplitGameStreamPolicy.failureFor(
                SplitGameStreamPolicy.StreamKind.UNAVAILABLE,
                allowTranscoding = false,
                source = null,
            ),
        )
        assertEquals(
            SplitGameStreamPolicy.StreamFailure.NOT_STREAMING,
            SplitGameStreamPolicy.failureFor(
                SplitGameStreamPolicy.StreamKind.UNAVAILABLE,
                allowTranscoding = false,
                source = source(transcode = false),
            ),
        )
    }

    @Test
    fun `only 5xx statuses count as an encoder starting`() {
        assertTrue(SplitGameStreamPolicy.isBadHttpStatus(500))
        assertTrue(SplitGameStreamPolicy.isBadHttpStatus(503))
        assertTrue(SplitGameStreamPolicy.isBadHttpStatus(599))
        assertFalse(SplitGameStreamPolicy.isBadHttpStatus(404))
        assertFalse(SplitGameStreamPolicy.isBadHttpStatus(302))
        assertFalse(SplitGameStreamPolicy.isBadHttpStatus(200))
        assertFalse(SplitGameStreamPolicy.isBadHttpStatus(null))
    }

    @Test
    fun `wall tiles cap decode size and bitrate lower as the wall grows`() {
        val carousel = SplitGameStreamPolicy.tileCaps(SplitGamesPlanner.WallMode.ONE_TO_TWO)
        val twoByTwo = SplitGameStreamPolicy.tileCaps(SplitGamesPlanner.WallMode.TWO_BY_TWO)
        val threeByThree = SplitGameStreamPolicy.tileCaps(SplitGamesPlanner.WallMode.THREE_BY_THREE)
        assertEquals(SplitGameStreamPolicy.TileCaps(1280, 720, 3_000_000), carousel)
        assertEquals(SplitGameStreamPolicy.TileCaps(960, 540, 1_500_000), twoByTwo)
        assertEquals(SplitGameStreamPolicy.TileCaps(640, 360, 1_000_000), threeByThree)
        assertTrue(threeByThree.maxWidth < twoByTwo.maxWidth && twoByTwo.maxWidth < carousel.maxWidth)
        assertTrue(threeByThree.maxBitrate < twoByTwo.maxBitrate && twoByTwo.maxBitrate < carousel.maxBitrate)
    }

    @Test
    fun `tile caps follow the number of live tiles on the wall`() {
        assertEquals(
            SplitGameStreamPolicy.TileCaps(1280, 720, 3_000_000),
            SplitGameStreamPolicy.tileCaps(SplitGamesPlanner.WallMode.THREE_BY_THREE, 1),
        )
        assertEquals(
            SplitGameStreamPolicy.TileCaps(960, 540, 1_500_000),
            SplitGameStreamPolicy.tileCaps(SplitGamesPlanner.WallMode.THREE_BY_THREE, 2),
        )
        assertEquals(
            SplitGameStreamPolicy.TileCaps(640, 360, 1_000_000),
            SplitGameStreamPolicy.tileCaps(SplitGamesPlanner.WallMode.THREE_BY_THREE, 9),
        )
        assertEquals(
            SplitGameStreamPolicy.TileCaps(1280, 720, 3_000_000),
            SplitGameStreamPolicy.tileCaps(SplitGamesPlanner.WallMode.ONE_TO_TWO, 1),
        )
    }

    @Test
    fun `grids prefer the capped server transcode when transcoding is allowed`() {
        assertTrue(SplitGameStreamPolicy.prefersServerTranscode(SplitGamesPlanner.WallMode.TWO_BY_TWO, true))
        assertTrue(SplitGameStreamPolicy.prefersServerTranscode(SplitGamesPlanner.WallMode.THREE_BY_THREE, true))
        assertFalse(SplitGameStreamPolicy.prefersServerTranscode(SplitGamesPlanner.WallMode.ONE_TO_TWO, true))
        assertFalse(SplitGameStreamPolicy.prefersServerTranscode(SplitGamesPlanner.WallMode.TWO_BY_TWO, false))
        assertFalse(SplitGameStreamPolicy.prefersServerTranscode(SplitGamesPlanner.WallMode.THREE_BY_THREE, false))
    }

    @Test
    fun `provider 2xx means the game is on the air`() {
        assertTrue(SplitGameStreamPolicy.isProviderLive(200))
        assertTrue(SplitGameStreamPolicy.isProviderLive(204))
        assertFalse(SplitGameStreamPolicy.isProviderLive(404))
        assertFalse(SplitGameStreamPolicy.isProviderLive(500))
        assertFalse(SplitGameStreamPolicy.isProviderLive(null))
    }

    @Test
    fun `wall profile removes direct play and caps the h264 transcode size`() {
        val base =
            org.jellyfin.sdk.model.api.DeviceProfile(
                name = "test",
                containerProfiles = emptyList(),
                codecProfiles = emptyList(),
                subtitleProfiles = emptyList(),
                directPlayProfiles =
                    listOf(
                        org.jellyfin.sdk.model.api.DirectPlayProfile(
                            container = "hls",
                            videoCodec = "h264,hevc",
                            audioCodec = "aac",
                            type = org.jellyfin.sdk.model.api.DlnaProfileType.VIDEO,
                        ),
                    ),
                transcodingProfiles =
                    listOf(
                        org.jellyfin.sdk.model.api.TranscodingProfile(
                            container = "ts",
                            type = org.jellyfin.sdk.model.api.DlnaProfileType.VIDEO,
                            videoCodec = "hevc,h264",
                            audioCodec = "aac",
                            protocol = org.jellyfin.sdk.model.api.MediaStreamProtocol.HLS,
                            estimateContentLength = false,
                            enableMpegtsM2TsMode = false,
                            transcodeSeekInfo =
                                org.jellyfin.sdk.model.api.TranscodeSeekInfo.AUTO,
                            copyTimestamps = false,
                            context = org.jellyfin.sdk.model.api.EncodingContext.STREAMING,
                            enableSubtitlesInManifest = false,
                            maxAudioChannels = null,
                            minSegments = 0,
                            segmentLength = 0,
                            breakOnNonKeyFrames = false,
                            conditions = emptyList(),
                            enableAudioVbrEncoding = false,
                        ),
                    ),
            )
        val caps = SplitGameStreamPolicy.TileCaps(640, 360, 1_000_000)
        val wall = SplitGameStreamPolicy.wallProfile(base, caps)
        assertTrue(wall.directPlayProfiles.isEmpty())
        assertEquals(caps.maxBitrate, wall.maxStreamingBitrate)
        val video = wall.transcodingProfiles.single()
        assertEquals("h264", video.videoCodec)
        assertEquals("aac", video.audioCodec)
        val conditions = video.conditions.associate { it.property to it.value }
        assertEquals("640", conditions[org.jellyfin.sdk.model.api.ProfileConditionValue.WIDTH])
        assertEquals("360", conditions[org.jellyfin.sdk.model.api.ProfileConditionValue.HEIGHT])
        assertEquals("30", conditions[org.jellyfin.sdk.model.api.ProfileConditionValue.VIDEO_FRAMERATE])
        assertEquals("h264,hevc", base.directPlayProfiles.single().videoCodec)
    }

    @Test
    fun `playback info uses the wall mode bitrate`() {
        val dto = SplitGameStreamPolicy.playbackInfo(profile, allowTranscoding = true, maxBitrate = 2_000_000)
        assertEquals(2_000_000, dto.maxStreamingBitrate)
        val noTranscode = SplitGameStreamPolicy.playbackInfo(profile, allowTranscoding = false, maxBitrate = 2_000_000)
        assertEquals(UNLIMITED_BITRATE, noTranscode.maxStreamingBitrate)
    }

    @Test
    fun `retry follows the main player's live retry rules`() {
        assertTrue(
            SplitGameStreamPolicy.shouldRetry(
                badHttpStatus = true,
                playMethod = PlayMethod.TRANSCODE,
                attempts = 0,
            ),
        )
        assertTrue(
            SplitGameStreamPolicy.shouldRetry(
                badHttpStatus = true,
                playMethod = PlayMethod.DIRECT_STREAM,
                attempts = PlaybackSourcePolicy.MAX_LIVE_RETRIES - 1,
            ),
        )
        assertFalse(
            SplitGameStreamPolicy.shouldRetry(
                badHttpStatus = true,
                playMethod = PlayMethod.TRANSCODE,
                attempts = PlaybackSourcePolicy.MAX_LIVE_RETRIES,
            ),
        )
        assertFalse(
            SplitGameStreamPolicy.shouldRetry(
                badHttpStatus = true,
                playMethod = PlayMethod.DIRECT_PLAY,
                attempts = 0,
            ),
        )
        assertFalse(
            SplitGameStreamPolicy.shouldRetry(
                badHttpStatus = false,
                playMethod = PlayMethod.TRANSCODE,
                attempts = 0,
            ),
        )
    }
}
