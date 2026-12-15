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
 * The wall's streaming policy: small transcoded tiles only when the house allows transcoding,
 * direct play or remux when it does not, and an honest reason when neither is possible.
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
    fun `allowed transcoding asks for a small transcode per tile`() {
        val dto = SplitGameStreamPolicy.playbackInfo(profile, allowTranscoding = true)
        assertSame(profile, dto.deviceProfile)
        assertNull(dto.startTimeTicks)
        assertNull(dto.audioStreamIndex)
        assertNull(dto.subtitleStreamIndex)
        assertNull(dto.mediaSourceId)
        assertEquals(false, dto.alwaysBurnInSubtitleWhenTranscoding)
        assertEquals(false, dto.enableDirectPlay)
        assertEquals(false, dto.enableDirectStream)
        assertEquals(false, dto.allowVideoStreamCopy)
        assertEquals(false, dto.allowAudioStreamCopy)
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
        assertEquals(true, dto.autoOpenLiveStream)
        assertEquals(UNLIMITED_BITRATE, dto.maxStreamingBitrate)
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
