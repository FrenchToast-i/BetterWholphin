package com.github.damontecres.wholphin.ui.multiview

import com.github.damontecres.wholphin.services.UNLIMITED_BITRATE
import com.github.damontecres.wholphin.ui.playback.PlaybackSourcePolicy
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.DeviceProfile
import org.jellyfin.sdk.model.api.MediaSourceInfo
import org.jellyfin.sdk.model.api.PlayMethod
import org.jellyfin.sdk.model.api.PlaybackInfoDto

/**
 * The playback decisions that make a tile on the split games wall.
 *
 * Kept out of the ViewModel so the stream request and the failure message can be tested without
 * a server or an ExoPlayer. The wall follows the household's rule — transcoding is off unless it
 * is switched on. With transcoding allowed the wall deliberately asks for a small transcode per
 * tile, because four full streams are four times the server's encoder work. With transcoding off
 * the wall uses direct play or remux like the main player, and a channel that would need a
 * conversion gets an honest "turn on transcoding" tile instead of a silent transcode.
 */
object SplitGameStreamPolicy {
    /** Four pictures share the household's uplink and the server's encoder. */
    const val WALL_BITRATE = 3_000_000

    enum class StreamKind { DIRECT_PLAY, DIRECT_STREAM, TRANSCODE, UNAVAILABLE }

    /** What a tile should tell the viewer when no stream can be built. */
    enum class StreamFailure { NOT_STREAMING, NEEDS_TRANSCODING }

    /**
     * The PlaybackInfo request for one wall tile.
     *
     * With transcoding allowed the request disables direct play and direct stream, so the server
     * returns a low-bitrate transcode. With it off the flags match the main player's channel tune,
     * including the unlimited bitrate ceiling, so the server never chooses a conversion the
     * household disallowed.
     */
    fun playbackInfo(
        deviceProfile: DeviceProfile,
        allowTranscoding: Boolean,
    ): PlaybackInfoDto =
        PlaybackInfoDto(
            startTimeTicks = null,
            deviceProfile = deviceProfile,
            maxAudioChannels = null,
            audioStreamIndex = null,
            subtitleStreamIndex = null,
            mediaSourceId = null,
            alwaysBurnInSubtitleWhenTranscoding = false,
            maxStreamingBitrate =
                if (allowTranscoding) WALL_BITRATE else UNLIMITED_BITRATE,
            enableDirectPlay = !allowTranscoding,
            enableDirectStream = !allowTranscoding,
            allowVideoStreamCopy = !allowTranscoding,
            allowAudioStreamCopy = !allowTranscoding,
            enableTranscoding = allowTranscoding,
            autoOpenLiveStream = true,
        )

    /**
     * Which playback path the server's answer describes, or [StreamKind.UNAVAILABLE].
     *
     * Direct play wins, then a remux with its own URL. Transcoding is chosen only when the
     * household allowed it; the wall never widens that rule on its own.
     */
    fun streamKind(
        source: MediaSourceInfo?,
        allowTranscoding: Boolean,
    ): StreamKind {
        if (source == null) return StreamKind.UNAVAILABLE
        if (source.supportsDirectPlay == true) return StreamKind.DIRECT_PLAY
        val hasUrl = !source.transcodingUrl.isNullOrBlank()
        if (source.supportsDirectStream == true && hasUrl) return StreamKind.DIRECT_STREAM
        if (allowTranscoding && source.supportsTranscoding == true && hasUrl) {
            return StreamKind.TRANSCODE
        }
        return StreamKind.UNAVAILABLE
    }

    fun toPlayMethod(kind: StreamKind): PlayMethod? =
        when (kind) {
            StreamKind.DIRECT_PLAY -> PlayMethod.DIRECT_PLAY
            StreamKind.DIRECT_STREAM -> PlayMethod.DIRECT_STREAM
            StreamKind.TRANSCODE -> PlayMethod.TRANSCODE
            StreamKind.UNAVAILABLE -> null
        }

    /** The server's encoder has no first segment yet while it starts, and answers 5xx. */
    fun isBadHttpStatus(statusCode: Int?): Boolean = statusCode != null && statusCode in 500..599

    /**
     * Whether a tile that answered with a bad status is still starting rather than off air.
     *
     * Reuses the main player's live retry budget and its rule that a direct play has no encoder
     * to wait for.
     */
    fun shouldRetry(
        badHttpStatus: Boolean,
        playMethod: PlayMethod,
        attempts: Int,
    ): Boolean =
        PlaybackSourcePolicy.retriesLiveStream(
            type = BaseItemKind.TV_CHANNEL,
            badHttpStatus = badHttpStatus,
            playMethod = playMethod,
            attempts = attempts,
        )

    /**
     * Why a tile has no stream. A runtime error on an existing stream is not a policy problem, so
     * it maps to [StreamFailure.NOT_STREAMING]; only a refused conversion names the setting.
     */
    fun failureFor(
        kind: StreamKind,
        allowTranscoding: Boolean,
        source: MediaSourceInfo?,
    ): StreamFailure? =
        when {
            kind != StreamKind.UNAVAILABLE -> null
            !allowTranscoding && source != null && source.supportsTranscoding == true ->
                StreamFailure.NEEDS_TRANSCODING

            else -> StreamFailure.NOT_STREAMING
        }
}
