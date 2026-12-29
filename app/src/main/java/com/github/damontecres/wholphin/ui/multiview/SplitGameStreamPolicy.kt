package com.github.damontecres.wholphin.ui.multiview

import com.github.damontecres.wholphin.services.UNLIMITED_BITRATE
import com.github.damontecres.wholphin.ui.playback.PlaybackSourcePolicy
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.DeviceProfile
import org.jellyfin.sdk.model.api.DlnaProfileType
import org.jellyfin.sdk.model.api.MediaSourceInfo
import org.jellyfin.sdk.model.api.ProfileCondition
import org.jellyfin.sdk.model.api.ProfileConditionType
import org.jellyfin.sdk.model.api.ProfileConditionValue
import org.jellyfin.sdk.model.api.PlayMethod
import org.jellyfin.sdk.model.api.PlaybackInfoDto

/**
 * The playback decisions that make a tile on the split games wall.
 *
 * Kept out of the ViewModel so the stream request and the failure message can be tested without
 * a server or an ExoPlayer. A live tile opens the provider's own HTTP(S) playlist first: it starts
 * without waiting for the server's encoder and costs the server no tuner or transcode. If that
 * link is missing or fails, the tile falls back to the server while keeping the household's rule —
 * transcoding is off unless it is switched on. With transcoding allowed the fallback asks for a
 * small transcode (about 3 Mbps); with it off only direct play or remux is used, and a channel
 * that needs a conversion gets an honest "turn on transcoding" tile instead of a silent transcode.
 */
object SplitGameStreamPolicy {
    /** Four pictures share the household's uplink and the server's encoder. */
    const val WALL_BITRATE = 3_000_000

    /** Decode ceiling for one wall tile: a tile is much smaller than the television. */
    data class TileCaps(
        val maxWidth: Int,
        val maxHeight: Int,
        val maxBitrate: Int,
    )

    /**
     * Wall tiles decode well below full-screen resolution so several players fit the GPU budget.
     * The carousel shows one big picture and gets 720p; the grids ask for 540p or 360p so each
     * tile stays light and the feeds do not stutter.
     */
    fun tileCaps(
        mode: SplitGamesPlanner.WallMode,
        tileCount: Int = mode.capacity,
    ): TileCaps =
        when {
            mode == SplitGamesPlanner.WallMode.ONE_TO_TWO -> TileCaps(1280, 720, 3_000_000)
            tileCount <= 1 -> TileCaps(1280, 720, 3_000_000)
            tileCount <= 4 -> TileCaps(960, 540, 1_500_000)
            else -> TileCaps(640, 360, 1_000_000)
        }

    /**
     * Whether a grid tile should ask the server for a capped transcode before trying the
     * provider's own link.
     *
     * The provider serves one 720p variant, with no lower quality to choose. Left direct, a grid
     * would decode 720p on every tile. With transcoding allowed, a grid takes the server's
     * transcode at [tileCaps] instead; the provider link stays as fallback. The carousel keeps
     * the provider link first because one large picture does not need the server's encoder.
     */
    fun prefersServerTranscode(
        mode: SplitGamesPlanner.WallMode,
        allowTranscoding: Boolean,
    ): Boolean = allowTranscoding && mode != SplitGamesPlanner.WallMode.ONE_TO_TWO

    enum class StreamKind { DIRECT_PLAY, DIRECT_STREAM, TRANSCODE, UNAVAILABLE }

    /** What a tile should tell the viewer when no stream can be built. */
    enum class StreamFailure { NOT_STREAMING, NEEDS_TRANSCODING }

    /**
     * The provider's own playlist as this device has to open it, or null when the source has no
     * HTTP(S) provider link. The server's container hostnames are mapped to the server's address
     * by [PlaybackSourcePolicy.resolveProviderUrl].
     */
    fun providerDirectUrl(
        source: MediaSourceInfo?,
        serverUrl: String?,
    ): String? =
        PlaybackSourcePolicy.resolveProviderUrl(
            PlaybackSourcePolicy.directLiveUrl(source),
            serverUrl,
        )

    /**
     * A device profile for a grid tile that must be transcoded to the tile cap.
     *
     * The main profile advertises HEVC, 4K and direct play, so asking the server for a lower
     * bitrate alone still leaves a 4096-wide HEVC stream on every tile. A grid tile gets an empty
     * direct-play list (the server must transcode), an H.264-only transcode profile and a width
     * and height ceiling from [TileCaps].
     */
    fun wallProfile(
        deviceProfile: DeviceProfile,
        caps: TileCaps,
    ): DeviceProfile {
        val sizeConditions =
            listOf(
                ProfileCondition(
                    condition = ProfileConditionType.LESS_THAN_EQUAL,
                    property = ProfileConditionValue.WIDTH,
                    value = caps.maxWidth.toString(),
                    isRequired = true,
                ),
                ProfileCondition(
                    condition = ProfileConditionType.LESS_THAN_EQUAL,
                    property = ProfileConditionValue.HEIGHT,
                    value = caps.maxHeight.toString(),
                    isRequired = true,
                ),
                // 30 fps is plenty for a tile and halves the decoder work of a 60 fps feed.
                ProfileCondition(
                    condition = ProfileConditionType.LESS_THAN_EQUAL,
                    property = ProfileConditionValue.VIDEO_FRAMERATE,
                    value = "30",
                    isRequired = true,
                ),
            )
        val transcodingProfiles =
            deviceProfile.transcodingProfiles.map { profile ->
                if (profile.type == DlnaProfileType.VIDEO) {
                    profile.copy(
                        videoCodec = "h264",
                        audioCodec = "aac",
                        conditions =
                            profile.conditions.filterNot {
                                it.property == ProfileConditionValue.WIDTH ||
                                    it.property == ProfileConditionValue.HEIGHT ||
                                    it.property == ProfileConditionValue.VIDEO_FRAMERATE
                            } + sizeConditions,
                    )
                } else {
                    profile
                }
            }
        return deviceProfile.copy(
            maxStreamingBitrate = caps.maxBitrate,
            maxStaticBitrate = caps.maxBitrate,
            directPlayProfiles = emptyList(),
            transcodingProfiles = transcodingProfiles,
        )
    }

    /**
     * The PlaybackInfo request for one wall tile.
     *
     * The first request leaves the server's live stream closed ([openLiveStream] false): the wall
     * only needs the provider path, and leaving it closed keeps working tiles off the server's
     * tuners. If the provider link cannot play, a second request with [openLiveStream] true opens
     * the server stream for the fallback. Direct play and direct stream stay available either way;
     * with transcoding allowed the bitrate ceiling asks for a small transcode when no direct path
     * exists, and with transcoding off it matches the main player's unlimited ceiling.
     */
    fun playbackInfo(
        deviceProfile: DeviceProfile,
        allowTranscoding: Boolean,
        openLiveStream: Boolean = false,
        maxBitrate: Int = WALL_BITRATE,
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
                if (allowTranscoding) maxBitrate else UNLIMITED_BITRATE,
            enableDirectPlay = true,
            enableDirectStream = true,
            allowVideoStreamCopy = true,
            allowAudioStreamCopy = true,
            enableTranscoding = allowTranscoding,
            autoOpenLiveStream = openLiveStream,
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

    /** A provider answers 404 or 410 when the game is not on the air. */
    fun isProviderGone(statusCode: Int?): Boolean = statusCode == 404 || statusCode == 410

    /** A provider answers 2xx when the game is on the air. */
    fun isProviderLive(statusCode: Int?): Boolean = statusCode != null && statusCode in 200..299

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
