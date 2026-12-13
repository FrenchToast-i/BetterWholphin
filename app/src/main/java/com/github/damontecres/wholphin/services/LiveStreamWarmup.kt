package com.github.damontecres.wholphin.services

import android.os.SystemClock
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.util.WholphinDispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.mediaInfoApi
import org.jellyfin.sdk.model.api.PlaybackInfoDto
import org.jellyfin.sdk.model.api.PlaybackInfoResponse
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** How long a warmed channel is worth using. A tuner stream must not be held for minutes. */
private const val LIVE_WARM_TTL_MS = 30_000L

/**
 * Opens a live channel's stream before the viewer presses play.
 *
 * Measured against the household server on 13 December 2026: the PlaybackInfo answer takes 0.08s
 * and the master playlist 0.02s, but the first HLS segment does not exist for about ten seconds
 * while the server's tuner and encoder start. That ten seconds sits between the press and the
 * picture on every tune and on every channel step.
 *
 * The wait cannot be removed, only moved: this asks the server to open the stream while the
 * viewer is still looking at the sports card or the guide row, so the encoder is already running
 * by the time the player asks for the playlist. Focus is the signal, and one channel is held at a
 * time, because a tuner is a scarce device and browsing must not exhaust it.
 */
@Singleton
class LiveStreamWarmup
    @Inject
    constructor(
        private val api: ApiClient,
        private val deviceProfileService: DeviceProfileService,
        private val serverRepository: ServerRepository,
        private val userPreferencesService: UserPreferencesService,
    ) {
        /**
         * The playback information the server already answered for one channel.
         *
         * The flags are kept with it: a warmed answer is only valid for the request the player
         * would have made. Serving a direct-play source to a request that asked for a transcode
         * (or the other way round) would put a wrong stream on the screen.
         */
        private data class Warm(
            val channelId: UUID,
            val response: PlaybackInfoResponse,
            val startedAtMs: Long,
            val allowTranscoding: Boolean,
            val maxBitrate: Long,
        )

        private val mutex = Mutex()
        private var current: Warm? = null

        /**
         * The channel a request is open for right now.
         *
         * Two focus callbacks for one guide row arrive in the same frame, and without this both
         * saw an empty cache and asked the server to open the same channel twice. The second
         * stream would then replace the first, leaving a tuner tuned to a game nobody watches.
         */
        private var warming: UUID? = null

        /** Open [channelId] now, unless the same channel is already open and still fresh. */
        suspend fun warm(channelId: UUID): Unit =
            withContext(WholphinDispatchers.IO) {
                val alreadyWarm =
                    mutex.withLock {
                        val existing = current
                        val fresh =
                            existing != null &&
                                existing.channelId == channelId &&
                                SystemClock.elapsedRealtime() - existing.startedAtMs < LIVE_WARM_TTL_MS
                        fresh || warming == channelId
                    }
                if (alreadyWarm) return@withContext

                mutex.withLock { warming = channelId }
                try {
                    val preferences = userPreferencesService.getCurrent()
                    val playback = preferences.appPreferences.playbackPreferences
                    // The same rule the player applies: transcoding needs the switch, and with it
                    // off the bitrate cap is meaningless.
                    val allowTranscoding = playback.allowTranscoding
                    val maxBitrate =
                        if (allowTranscoding) playback.maxBitrate else UNLIMITED_BITRATE.toLong()
                    val profile =
                        deviceProfileService.getOrCreateDeviceProfile(
                            preferences.appPreferences,
                            serverRepository.currentServer?.serverVersion,
                        )
                    val response =
                        try {
                            api.mediaInfoApi
                                .getPostedPlaybackInfo(
                                    channelId,
                                    PlaybackInfoDto(
                                        startTimeTicks = null,
                                        deviceProfile = profile,
                                        maxAudioChannels = null,
                                        audioStreamIndex = null,
                                        subtitleStreamIndex = null,
                                        mediaSourceId = null,
                                        alwaysBurnInSubtitleWhenTranscoding = false,
                                        maxStreamingBitrate = maxBitrate.toInt(),
                                        enableDirectPlay = true,
                                        enableDirectStream = true,
                                        allowVideoStreamCopy = true,
                                        allowAudioStreamCopy = true,
                                        enableTranscoding = allowTranscoding,
                                        autoOpenLiveStream = true,
                                    ),
                                ).content
                        } catch (ex: CancellationException) {
                            throw ex
                        } catch (ex: Exception) {
                            // A player with no warm stream is still a player; the tune opens its
                            // own.
                            Timber.w(ex, "Could not open the live stream ahead of the press")
                            return@withContext
                        }
                    mutex.withLock {
                        current =
                            Warm(
                                channelId = channelId,
                                response = response,
                                startedAtMs = SystemClock.elapsedRealtime(),
                                allowTranscoding = allowTranscoding,
                                maxBitrate = maxBitrate,
                            )
                    }
                    Timber.v("Warmed live channel %s", channelId)
                } finally {
                    mutex.withLock { if (warming == channelId) warming = null }
                }
            }

        /**
         * Take the warmed answer for [channelId], and only if it matches this request.
         *
         * Taking clears the entry: a channel is opened once and consumed once. A mismatch or an
         * expired entry returns null and the player asks the server itself.
         */
        suspend fun take(
            channelId: UUID,
            allowTranscoding: Boolean,
            maxBitrate: Long,
        ): PlaybackInfoResponse? {
            val taken =
                mutex.withLock {
                    val warm = current
                    current = null
                    warm
                        ?.takeIf {
                            it.channelId == channelId &&
                                it.allowTranscoding == allowTranscoding &&
                                it.maxBitrate == maxBitrate &&
                                SystemClock.elapsedRealtime() - it.startedAtMs < LIVE_WARM_TTL_MS
                        }
                        ?.response
                }
            if (taken != null) {
                Timber.i("Using the warmed live stream for %s", channelId)
            } else {
                Timber.v("No warm live stream for %s; opening it now", channelId)
            }
            return taken
        }

        /** Drop the warmed channel, so a stream is not left open for a viewer who went elsewhere. */
        suspend fun forget() {
            mutex.withLock { current = null }
        }
    }
