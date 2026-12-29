package com.github.damontecres.wholphin.services

import android.os.SystemClock
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.ui.playback.PlaybackSourcePolicy
import com.github.damontecres.wholphin.util.WholphinDispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.mediaInfoApi
import org.jellyfin.sdk.api.client.extensions.playStateApi
import org.jellyfin.sdk.model.api.PlaybackInfoDto
import org.jellyfin.sdk.model.api.PlaybackInfoResponse
import org.jellyfin.sdk.model.api.PlaybackStopInfo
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
 *
 * A channel that has a provider link of its own is warmed without opening a server stream: the
 * player opens that link directly, so starting a server tuner or encoder for it only costs the
 * server and leaves a stream running that nobody will use. The provider answer is kept instead
 * and handed to the player, which saves the PlaybackInfo round trip between the press and the
 * picture.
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
         * (or the other way round) would put a wrong stream on the screen. [openedLiveStream]
         * records whether the answer came from a request that started a server stream, so a
         * provider-only answer is never handed to the server-relay path (and the other way round).
         */
        private data class Warm(
            val channelId: UUID,
            val response: PlaybackInfoResponse,
            val startedAtMs: Long,
            val allowTranscoding: Boolean,
            val maxBitrate: Long,
            val openedLiveStream: Boolean,
        ) {
            fun isFresh(now: Long = SystemClock.elapsedRealtime()): Boolean =
                now - startedAtMs < LIVE_WARM_TTL_MS
        }

        private val mutex = Mutex()
        private val scope = CoroutineScope(SupervisorJob() + WholphinDispatchers.IO)
        private var current: Warm? = null

        /** Stops a warmed stream if the viewer never tunes it. */
        private var expiryJob: Job? = null

        /**
         * The channel a request is open for right now.
         *
         * Two focus callbacks for one guide row arrive in the same frame, and without this both
         * saw an empty cache and asked the server to open the same channel twice. The second
         * stream would then replace the first, leaving a tuner tuned to a game nobody watches.
         */
        private var warming: UUID? = null

        /** The channel most recently asked for. An older in-flight request stops its stream. */
        private var wanted: UUID? = null

        /** Open [channelId] now, unless the same channel is already open and still fresh. */
        suspend fun warm(channelId: UUID): Unit =
            withContext(WholphinDispatchers.IO) {
                val previous =
                    mutex.withLock {
                        val existing = current
                        if (existing != null &&
                            existing.channelId == channelId &&
                            existing.isFresh()
                        ) {
                            return@withContext
                        }
                        if (warming == channelId && wanted == channelId) {
                            return@withContext
                        }
                        wanted = channelId
                        warming = channelId
                        val old = current
                        current = null
                        expiryJob?.cancel()
                        expiryJob = null
                        old
                    }
                // The stream for the previous channel belongs to nobody now.
                previous?.let(::stopOpenedStream)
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
                    suspend fun request(openLiveStream: Boolean): PlaybackInfoResponse =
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
                                    autoOpenLiveStream = openLiveStream,
                                ),
                            ).content
                    val info =
                        try {
                            // First ask for the source description only. This opens no tuner and
                            // no encoder, and tells us whether the channel has a provider link
                            // the television can open itself.
                            request(openLiveStream = false)
                        } catch (ex: CancellationException) {
                            throw ex
                        } catch (ex: Exception) {
                            // A player with no warm stream is still a player; the tune opens its
                            // own.
                            Timber.w(ex, "Could not open the live stream ahead of the press")
                            return@withContext
                        }
                    if (!isWanted(channelId)) return@withContext
                    val source = info.mediaSources.firstOrNull()
                    val providerUrl =
                        PlaybackSourcePolicy.resolveProviderUrl(
                            PlaybackSourcePolicy.directLiveUrl(source),
                            api.baseUrl,
                        )
                    val hasProvider = !providerUrl.isNullOrBlank()
                    val response =
                        if (hasProvider) {
                            // The player opens the provider link directly; opening a server
                            // stream here would hold a tuner for a stream nobody plays.
                            info
                        } else {
                            try {
                                request(openLiveStream = true)
                            } catch (ex: CancellationException) {
                                throw ex
                            } catch (ex: Exception) {
                                Timber.w(ex, "Could not open the live stream ahead of the press")
                                return@withContext
                            }
                        }
                    val warm =
                        Warm(
                            channelId = channelId,
                            response = response,
                            startedAtMs = SystemClock.elapsedRealtime(),
                            allowTranscoding = allowTranscoding,
                            maxBitrate = maxBitrate,
                            openedLiveStream = !hasProvider,
                        )
                    val keep =
                        mutex.withLock {
                            if (wanted == channelId) {
                                current = warm
                                expiryJob?.cancel()
                                expiryJob =
                                    scope.launch {
                                        delay(LIVE_WARM_TTL_MS)
                                        val expired =
                                            mutex.withLock {
                                                if (current === warm) {
                                                    current = null
                                                    if (wanted == channelId) wanted = null
                                                    expiryJob = null
                                                    warm
                                                } else {
                                                    null
                                                }
                                            }
                                        expired?.let(::stopOpenedStream)
                                    }
                                true
                            } else {
                                false
                            }
                        }
                    if (!keep) {
                        // A newer channel took over while this one was in flight.
                        stopOpenedStream(warm)
                        return@withContext
                    }
                    Timber.v(
                        "Warmed live channel %s (%s)",
                        channelId,
                        if (hasProvider) "provider" else "server stream",
                    )
                } finally {
                    mutex.withLock { if (warming == channelId) warming = null }
                }
            }

        private suspend fun isWanted(channelId: UUID): Boolean =
            mutex.withLock { wanted == channelId }

        /**
         * Take the warmed server stream for [channelId], and only if it matches this request.
         *
         * Taking clears the entry: a channel is opened once and consumed once. A mismatch or an
         * expired entry returns null and the player asks the server itself.
         */
        suspend fun take(
            channelId: UUID,
            allowTranscoding: Boolean,
            maxBitrate: Long,
        ): PlaybackInfoResponse? =
            takeMatching(
                channelId = channelId,
                allowTranscoding = allowTranscoding,
                maxBitrate = maxBitrate,
                openedLiveStream = true,
                kind = "live stream",
            )

        /**
         * Take the warmed provider source description for [channelId]. The stream was not opened
         * on the server; the player uses this answer's provider URL directly.
         */
        suspend fun takeProvider(
            channelId: UUID,
            allowTranscoding: Boolean,
            maxBitrate: Long,
        ): PlaybackInfoResponse? =
            takeMatching(
                channelId = channelId,
                allowTranscoding = allowTranscoding,
                maxBitrate = maxBitrate,
                openedLiveStream = false,
                kind = "provider link",
            )

        private suspend fun takeMatching(
            channelId: UUID,
            allowTranscoding: Boolean,
            maxBitrate: Long,
            openedLiveStream: Boolean,
            kind: String,
        ): PlaybackInfoResponse? {
            // With transcoding off the request carries the unlimited ceiling whatever the
            // preference's bitrate cap says, so match on the value the server saw.
            val effectiveBitrate =
                if (allowTranscoding) maxBitrate else UNLIMITED_BITRATE.toLong()
            val taken =
                mutex.withLock {
                    val warm = current ?: return@withLock null
                    val matches =
                        warm.channelId == channelId &&
                            warm.allowTranscoding == allowTranscoding &&
                            warm.maxBitrate == effectiveBitrate &&
                            warm.openedLiveStream == openedLiveStream &&
                            warm.isFresh()
                    if (matches) {
                        current = null
                        expiryJob?.cancel()
                        expiryJob = null
                        warm.response
                    } else {
                        null
                    }
                }
            if (taken != null) {
                Timber.i("Using the warmed %s for %s", kind, channelId)
            } else {
                Timber.v("No warm %s for %s; opening it now", kind, channelId)
            }
            return taken
        }

        /** True when a fresh server stream is already open for this exact request. */
        suspend fun hasServerWarm(
            channelId: UUID,
            allowTranscoding: Boolean,
            maxBitrate: Long,
        ): Boolean {
            val effectiveBitrate =
                if (allowTranscoding) maxBitrate else UNLIMITED_BITRATE.toLong()
            return mutex.withLock {
                val warm = current ?: return@withLock false
                warm.channelId == channelId &&
                    warm.allowTranscoding == allowTranscoding &&
                    warm.maxBitrate == effectiveBitrate &&
                    warm.openedLiveStream &&
                    warm.isFresh()
            }
        }

        /** Drop the warmed channel, so a stream is not left open for a viewer who went elsewhere. */
        suspend fun forget() {
            val old = mutex.withLock {
                val existing = current
                current = null
                wanted = null
                expiryJob?.cancel()
                expiryJob = null
                existing
            }
            old?.let(::stopOpenedStream)
        }

        /**
         * Close the server live stream a discarded warm answer started, best effort, off any
         * caller's scope so leaving the page cannot cancel the cleanup.
         */
        private fun stopOpenedStream(warm: Warm) {
            if (!warm.openedLiveStream) return
            val playSessionId = warm.response.playSessionId
            val liveStreamId = warm.response.mediaSources.firstOrNull()?.liveStreamId
            if (playSessionId.isNullOrBlank() && liveStreamId.isNullOrBlank()) return
            scope.launch {
                runCatching {
                    api.playStateApi.reportPlaybackStopped(
                        PlaybackStopInfo(
                            itemId = warm.channelId,
                            positionTicks = null,
                            failed = false,
                            playSessionId = playSessionId,
                            liveStreamId = liveStreamId,
                        ),
                    )
                }.onFailure { ex ->
                    Timber.v(
                        "Could not close the warmed live stream: %s",
                        ex.javaClass.simpleName,
                    )
                }
            }
        }
    }
