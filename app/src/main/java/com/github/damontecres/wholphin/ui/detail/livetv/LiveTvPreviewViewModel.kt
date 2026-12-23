@file:OptIn(markerClass = [UnstableApi::class])

package com.github.damontecres.wholphin.ui.detail.livetv

import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.services.DeviceProfileService
import com.github.damontecres.wholphin.services.PlayerFactory
import com.github.damontecres.wholphin.ui.multiview.SplitGameStreamPolicy
import com.github.damontecres.wholphin.ui.playback.liveEdge
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.profile.Codec
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.mediaInfoApi
import org.jellyfin.sdk.api.client.extensions.playStateApi
import org.jellyfin.sdk.model.api.PlaybackInfoResponse
import org.jellyfin.sdk.model.api.PlaybackStopInfo
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject

/** Wait for D-pad focus to rest before opening a stream while the viewer moves through the grid. */
private const val SWITCH_DEBOUNCE_MS = 450L

/** How many times a live preview may jump back to the live edge before it gives up to the still. */
private const val MAX_LIVE_EDGE_RECOVERIES = 3

/**
 * The muted live stream shown in the guide masthead.
 *
 * One channel is previewed at a time. A new focus starts after a short debounce, so moving across
 * the grid does not open a stream for every cell. The preview plays only the provider's own
 * HTTP(S) link, asked for without opening a server live stream: browsing the guide therefore never
 * takes a tuner or server encoder away from a real tune. If the channel has no provider link, or
 * the link fails, the preview reports FAILED and the guide shows the programme still instead. The
 * player runs muted at a low resolution and is released — and the stream reported stopped — when
 * the channel changes or the guide closes.
 */
@HiltViewModel
class LiveTvPreviewViewModel
    @Inject
    constructor(
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
        private val preferences: DataStore<AppPreferences>,
        private val deviceProfileService: DeviceProfileService,
        private val playerFactory: PlayerFactory,
    ) : ViewModel() {
        enum class Status { IDLE, CONNECTING, PLAYING, FAILED }

        data class PreviewState(
            val channelId: UUID? = null,
            val status: Status = Status.IDLE,
            val player: ExoPlayer? = null,
        )

        private class StreamCandidate(
            val url: String,
            val isHls: Boolean,
        )

        private val _state = MutableStateFlow(PreviewState())
        val state: StateFlow<PreviewState> = _state.asStateFlow()

        private inner class PreviewSession(
            val channelId: UUID,
        ) : Player.Listener {
            var job: Job? = null
            var player: ExoPlayer? = null
            var playSessionId: String? = null
            var liveStreamId: String? = null
            var candidate: StreamCandidate? = null
            var liveEdgeRecoveries: Int = 0
            var wasReady: Boolean = false
            var closed: Boolean = false

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (!isCurrent(this)) return
                when (playbackState) {
                    Player.STATE_READY -> {
                        wasReady = true
                        _state.update { current ->
                            if (current.channelId == channelId) {
                                current.copy(status = Status.PLAYING)
                            } else {
                                current
                            }
                        }
                    }

                    Player.STATE_ENDED -> fail(this)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (!isCurrent(this)) return
                // A muted preview is the first thing to lose ground when the television is busy:
                // the playlist moves on and the player is left behind the live window, or asks
                // for a segment that has already slid out of the short provider window. Once the
                // channel has shown a picture that is a stale position, not a dead stream, so
                // jump back to the live edge and play on; only a stream that never starts, or
                // keeps failing, gives way to the still.
                val recoverable =
                    error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW ||
                        (
                            wasReady &&
                                error.errorCode in
                                setOf(
                                    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                                    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                                    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
                                    PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
                                )
                        )
                if (recoverable && liveEdgeRecoveries < MAX_LIVE_EDGE_RECOVERIES) {
                    liveEdgeRecoveries++
                    Timber.w(
                        "Live TV preview fell behind the live window, rejoining (%s/%s)",
                        liveEdgeRecoveries,
                        MAX_LIVE_EDGE_RECOVERIES,
                    )
                    runCatching {
                        player?.seekToDefaultPosition()
                        player?.prepare()
                        player?.play()
                    }.onFailure {
                        Timber.w("Could not rejoin live TV preview: %s", it.javaClass.simpleName)
                        fail(this)
                    }
                    return
                }
                Timber.w("Live TV preview failed: %s", error.errorCodeName)
                fail(this)
            }
        }

        private var requestedChannel: UUID? = null
        private var debounceJob: Job? = null
        private var activeSession: PreviewSession? = null

        /** Preview [channelId], or clear the preview when it is null. Repeated calls are ignored. */
        fun show(channelId: UUID?) {
            val sameChannel =
                requestedChannel == channelId &&
                    (
                        debounceJob?.isActive == true ||
                            activeSession?.let { it.channelId == channelId && !it.closed } == true ||
                            _state.value.channelId == channelId && _state.value.status == Status.FAILED
                    )
            if (sameChannel) return

            debounceJob?.cancel()
            debounceJob = null
            cancelSession()
            requestedChannel = channelId
            if (channelId == null) {
                _state.value = PreviewState()
                return
            }
            _state.value = PreviewState(channelId = channelId, status = Status.CONNECTING)
            debounceJob =
                viewModelScope.launch {
                    delay(SWITCH_DEBOUNCE_MS)
                    startChannel(channelId)
                }
        }

        /** Release the preview player and stop the stream. */
        fun stop() {
            debounceJob?.cancel()
            debounceJob = null
            requestedChannel = null
            cancelSession()
            _state.value = PreviewState()
        }

        private fun startChannel(channelId: UUID) {
            cancelSession()
            val session = PreviewSession(channelId)
            activeSession = session
            session.job =
                viewModelScope.launch {
                    try {
                        val appPreferences = preferences.data.first()
                        val allowTranscoding = appPreferences.playbackPreferences.allowTranscoding
                        val response =
                            requestPlaybackInfo(
                                channelId = channelId,
                                appPreferences = appPreferences,
                                allowTranscoding = allowTranscoding,
                            )
                        if (!isCurrent(session)) {
                            reportStreamStopped(
                                channelId = channelId,
                                playSessionId = response.playSessionId,
                                liveStreamId = response.mediaSources.firstOrNull()?.liveStreamId,
                            )
                            return@launch
                        }
                        session.playSessionId = response.playSessionId
                        val source = response.mediaSources.firstOrNull()
                        session.liveStreamId = source?.liveStreamId
                        val providerUrl =
                            if (response.errorCode != null) {
                                null
                            } else {
                                SplitGameStreamPolicy.providerDirectUrl(source, api.baseUrl)
                            }
                        if (providerUrl.isNullOrBlank()) {
                            fail(session)
                            return@launch
                        }
                        val isHls =
                            providerUrl.contains(".m3u8", ignoreCase = true) ||
                                source?.container == Codec.Container.HLS
                        session.candidate = StreamCandidate(url = providerUrl, isHls = isHls)
                        attachAndPlay(session)
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        if (isCurrent(session)) {
                            Timber.w(
                                "Could not start live TV preview: %s",
                                ex.javaClass.simpleName,
                            )
                            fail(session)
                        }
                    }
                }
        }

        /** Ask for playback info without opening a server live stream (never uses a tuner). */
        private suspend fun requestPlaybackInfo(
            channelId: UUID,
            appPreferences: AppPreferences,
            allowTranscoding: Boolean,
        ): PlaybackInfoResponse =
            withContext(WholphinDispatchers.IO) {
                val profile =
                    deviceProfileService.getOrCreateDeviceProfile(
                        appPreferences,
                        serverRepository.currentServer?.serverVersion,
                    )
                val request =
                    SplitGameStreamPolicy.playbackInfo(
                        deviceProfile = profile,
                        allowTranscoding = allowTranscoding,
                        openLiveStream = false,
                        maxBitrate = 1_500_000,
                    )
                api.mediaInfoApi
                    .getPostedPlaybackInfo(channelId, request)
                    .content
            }

        private suspend fun attachAndPlay(session: PreviewSession) {
            withContext(WholphinDispatchers.Main) {
                if (!isCurrent(session)) return@withContext
                if (session.player == null) {
                    val created =
                        playerFactory
                            .createStandaloneVideoPlayer(
                                maxWidth = 640,
                                maxHeight = 360,
                                maxBitrate = 1_500_000,
                            ).also {
                                it.volume = 0f
                                // The preview is a silent picture: do not fetch a subtitle
                                // playlist or draw captions over a thumbnail-sized box.
                                it.trackSelectionParameters =
                                    it.trackSelectionParameters
                                        .buildUpon()
                                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                                        .build()
                                it.addListener(session)
                            }
                    session.player = created
                    _state.update { current ->
                        if (current.channelId == session.channelId) {
                            current.copy(status = Status.CONNECTING, player = created)
                        } else {
                            current
                        }
                    }
                }
                playCandidate(session)
            }
        }

        private fun playCandidate(session: PreviewSession) {
            val player = session.player ?: return
            val candidate = session.candidate ?: return
            val builder =
                MediaItem
                    .Builder()
                    .setMediaId(session.channelId.toString())
                    .setUri(Uri.parse(candidate.url))
                    .liveEdge()
            if (candidate.isHls) {
                builder.setMimeType(MimeTypes.APPLICATION_M3U8)
            }
            runCatching {
                player.volume = 0f
                player.setMediaItem(builder.build())
                player.prepare()
                player.play()
            }.onFailure { ex ->
                Timber.w("Could not start live TV preview: %s", ex.javaClass.simpleName)
                fail(session)
            }
        }

        private fun isCurrent(session: PreviewSession): Boolean =
            !session.closed && activeSession === session

        private fun cancelSession() {
            val session = activeSession ?: return
            activeSession = null
            session.closed = true
            session.job?.cancel()
            session.job = null
            releasePlayer(session)
            reportSessionStopped(session)
        }

        private fun fail(session: PreviewSession) {
            if (!isCurrent(session)) return
            session.closed = true
            if (activeSession === session) activeSession = null
            releasePlayer(session)
            reportSessionStopped(session)
            _state.update { current ->
                if (current.channelId == session.channelId) {
                    PreviewState(channelId = session.channelId, status = Status.FAILED, player = null)
                } else {
                    current
                }
            }
        }

        private fun releasePlayer(session: PreviewSession) {
            val player = session.player
            session.player = null
            if (player != null) {
                runCatching {
                    player.removeListener(session)
                    player.stop()
                    player.release()
                }.onFailure { ex ->
                    Timber.v("Could not release live TV preview player: %s", ex.javaClass.simpleName)
                }
            }
        }

        private fun reportSessionStopped(session: PreviewSession) {
            reportStreamStopped(session.channelId, session.playSessionId, session.liveStreamId)
        }

        /**
         * Tell the server the preview stream is finished so any live session it recorded is freed.
         * This runs outside the view model scope so cleanup still reaches the server on clear.
         */
        private fun reportStreamStopped(
            channelId: UUID,
            playSessionId: String?,
            liveStreamId: String?,
        ) {
            if (playSessionId.isNullOrBlank() && liveStreamId.isNullOrBlank()) return
            CoroutineScope(WholphinDispatchers.IO).launch {
                runCatching {
                    api.playStateApi.reportPlaybackStopped(
                        PlaybackStopInfo(
                            itemId = channelId,
                            positionTicks = null,
                            failed = false,
                            playSessionId = playSessionId,
                            liveStreamId = liveStreamId,
                        ),
                    )
                }.onFailure { ex ->
                    Timber.v(
                        "Could not close live TV preview stream: %s",
                        ex.javaClass.simpleName,
                    )
                }
            }
        }

        override fun onCleared() {
            debounceJob?.cancel()
            debounceJob = null
            requestedChannel = null
            cancelSession()
            super.onCleared()
        }
    }
