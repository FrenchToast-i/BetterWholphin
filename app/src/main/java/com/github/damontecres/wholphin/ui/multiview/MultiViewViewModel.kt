@file:OptIn(markerClass = [UnstableApi::class])

package com.github.damontecres.wholphin.ui.multiview

import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.runtime.Immutable
import androidx.media3.common.C
import androidx.datastore.core.DataStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.services.DeviceProfileService
import com.github.damontecres.wholphin.services.LiveSportsService
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.PlayerFactory
import com.github.damontecres.wholphin.services.ScreensaverService
import com.github.damontecres.wholphin.services.hilt.StandardOkHttpClient
import com.github.damontecres.wholphin.ui.multiview.SplitGamesPlanner.WallMode
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.playback.PlaybackSourcePolicy
import com.github.damontecres.wholphin.ui.playback.liveEdge
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.profile.Codec
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.mediaInfoApi
import org.jellyfin.sdk.api.client.extensions.playStateApi
import org.jellyfin.sdk.api.client.extensions.videosApi
import org.jellyfin.sdk.model.api.MediaSourceInfo
import org.jellyfin.sdk.model.api.PlayMethod
import org.jellyfin.sdk.model.api.PlaybackInfoResponse
import org.jellyfin.sdk.model.api.PlaybackStopInfo
import timber.log.Timber
import java.time.LocalDateTime
import java.util.UUID
import javax.inject.Inject

/**
 * Split games: several live channels at once.
 *
 * Each tile is its own player, muted except the tile the viewer is on. A tile plays the provider's
 * own HTTP(S) HLS link first: that path starts at once, needs no server encoder and holds no
 * server tuner. If the provider link is missing or fails with anything other than "not live", the
 * tile retries through the server's PlaybackInfo answer:
 *
 * - With transcoding allowed, that fallback asks for a small picture (about 3 Mbps), because a
 *   wall of full streams would be more than the server's encoder should carry.
 * - With transcoding off, the fallback asks for direct play or direct stream, exactly like the
 *   main player. A channel that would need a conversion is reported as
 *   [WallFailure.NEEDS_TRANSCODING] rather than converted behind the viewer's back.
 *
 * The wall shows its tiles immediately and opens each stream independently, so a slow channel
 * never holds the others behind a spinner. A tile that is auto-picked and never reaches Playing is
 * replaced by the next live game not already on the wall, so an EPG entry whose provider is off
 * air does not leave a dead tile on the wall. All player work runs on the main thread; network
 * calls run on IO. Every player is owned by a [TileSession] with a token, so callbacks from a
 * replaced, retried or released tile are ignored.
 */
@HiltViewModel
class MultiViewViewModel
    @Inject
    constructor(
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
        private val preferences: DataStore<AppPreferences>,
        private val deviceProfileService: DeviceProfileService,
        private val playerFactory: PlayerFactory,
        private val screensaverService: ScreensaverService,
        private val liveSportsService: LiveSportsService,
        @param:StandardOkHttpClient private val okHttpClient: OkHttpClient,
        val navigationManager: NavigationManager,
    ) : ViewModel() {
        enum class WallFailure {
            NOT_STREAMING,
            NEEDS_TRANSCODING,
        }

        enum class EmptyReason {
            NO_LIVE_GAMES,
            LOAD_FAILED,

            /** Real games are on air, but none of their streams answered. */
            STREAMS_UNAVAILABLE,
        }

        sealed interface TileStatus {
            /** Nothing is open yet; the carousel opens a tile when it comes near the highlight. */
            data object Idle : TileStatus

            data object Connecting : TileStatus

            data object Playing : TileStatus

            data class Failed(
                val reason: WallFailure,
            ) : TileStatus
        }

        data class WallGame(
            val channelId: UUID,
            val title: String,
            val channelName: String?,
            val channelNumber: String?,
            val start: LocalDateTime,
            val end: LocalDateTime,
        )

        @Immutable
        data class WallTile(
            val channelId: UUID,
            val title: String,
            val channelName: String?,
            val channelNumber: String?,
            val start: LocalDateTime,
            val end: LocalDateTime,
            val status: TileStatus = TileStatus.Connecting,
            val player: ExoPlayer? = null,
            val retrying: Boolean = false,
            /** Auto-picked tiles may be replaced when they never start; picks are kept as chosen. */
            val autoPicked: Boolean = true,
        )

        data class WallState(
            val loading: Boolean = true,
            val mode: WallMode = WallMode.TWO_BY_TWO,
            val tiles: List<WallTile> = emptyList(),
            val focusedChannelId: UUID? = null,
            val availableGames: List<WallGame> = emptyList(),
            val emptyReason: EmptyReason? = null,
        )

        private data class StreamCandidate(
            val url: String,
            val playMethod: PlayMethod,
            val isProvider: Boolean,
            val isHls: Boolean,
        )

        private val _state = MutableStateFlow(WallState())
        val state: StateFlow<WallState> = _state.asStateFlow()

        /** One live stream and its player. Removed from [sessions] as soon as it is torn down. */
        private inner class TileSession(
            val channelId: UUID,
        ) : Player.Listener {
            var job: Job? = null
            var retryJob: Job? = null
            var player: ExoPlayer? = null
            var playMethod: PlayMethod? = null
            var playSessionId: String? = null
            var liveStreamId: String? = null
            var candidates: List<StreamCandidate> = emptyList()
            var candidateIndex: Int = 0
            var attempts: Int = 0
            var liveEdgeRetries: Int = 0
            var stabilityJob: Job? = null
            var hasPlayed: Boolean = false
            var fallbackFailure: WallFailure = WallFailure.NOT_STREAMING
            /** The provider link kept in reserve for a grid that starts on the server transcode. */
            var providerFallback: StreamCandidate? = null
            var closed: Boolean = false

            val currentCandidate: StreamCandidate?
                get() = candidates.getOrNull(candidateIndex)

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (!isCurrent(this)) return
                when (playbackState) {
                    Player.STATE_READY -> {
                        hasPlayed = true
                        if (liveEdgeRetries > 0 && stabilityJob?.isActive != true) {
                            // Once the rejoin has played without a new error for a while, the
                            // retry budget is fresh again for later hiccups.
                            stabilityJob =
                                viewModelScope.launch {
                                    delay(STABLE_PLAYBACK_RESET_MS)
                                    if (isCurrent(this@TileSession) &&
                                        player?.playbackState == Player.STATE_READY
                                    ) {
                                        liveEdgeRetries = 0
                                    }
                                }
                        }
                        val candidate = currentCandidate
                        Timber.i(
                            "Split games tile %s playing via %s %s",
                            channelId,
                            if (candidate?.isProvider == true) "provider" else "server",
                            candidate?.playMethod,
                        )
                        updateTile(channelId) {
                            it.copy(status = TileStatus.Playing, retrying = false)
                        }
                    }

                    Player.STATE_ENDED -> {
                        failTile(this, fallbackFailure)
                    }
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isCurrent(this) && hasPlayed) {
                    Timber.d("Split games tile %s isPlaying=%s", channelId, isPlaying)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (!isCurrent(this)) return
                handlePlayerError(this, error)
            }
        }

        private var loadJob: Job? = null
        private var loadGeneration: Int = 0
        private val sessions = mutableMapOf<UUID, TileSession>()
        private var selectedGames: List<LiveSportsService.SportsGame> = emptyList()
        private var availableSportsGames: List<LiveSportsService.SportsGame> = emptyList()
        private var rememberedSelection: List<UUID> = emptyList()
        private var rememberedFocus: UUID? = null
        private var requestedSelection: List<UUID> = emptyList()
        private var screenKeptOn: Boolean = false
        private val deadChannels = mutableSetOf<UUID>()
        private var autoReplaceCount: Int = 0

        /** Short-lived live checks per channel, so switching wall views does not re-probe. */
        private val liveProbeCache = mutableMapOf<UUID, Pair<Long, Boolean>>()

        /**
         * Build the wall from the live sport snapshot.
         *
         * The snapshot is read through [LiveSportsService.refreshIfStale] so opening the wall
         * right after the Sports page costs no network wait. Tiles are placed in the state before
         * any stream is opened, and each stream then opens in its own coroutine. The grid modes
         * open every tile; the 1-2 carousel opens only the highlighted tile and its neighbours.
         */
        fun load(
            mode: WallMode,
            selectedChannelIds: List<UUID> = emptyList(),
        ) {
            if (loadJob?.isActive == true) return
            val requested =
                if (mode == WallMode.ONE_TO_TWO) {
                    selectedChannelIds
                        .distinct()
                        .take(SplitGamesPlanner.HORIZONTAL_PICK_LIMIT)
                } else {
                    emptyList()
                }
            val current = _state.value
            if (!current.loading &&
                current.mode == mode &&
                current.tiles.isNotEmpty() &&
                requested == requestedSelection
            ) {
                return
            }
            val selectionChanged = requested != requestedSelection
            if (current.tiles.isNotEmpty() && (current.mode != mode || selectionChanged)) {
                releaseAllSessions()
                selectedGames = emptyList()
                rememberedSelection = emptyList()
                rememberedFocus = null
            }
            requestedSelection = requested
            val generation = ++loadGeneration
            deadChannels.clear()
            autoReplaceCount = 0
            _state.value = WallState(loading = true, mode = mode, availableGames = current.availableGames)
            loadJob =
                viewModelScope.launch {
                    try {
                        val snapshot = liveSportsService.refreshIfStale()
                        if (generation != loadGeneration) return@launch
                        val now = LocalDateTime.now()
                        val live =
                            SplitGamesPlanner
                                .liveGames(snapshot.games, now)
                                // A multi-hour filler block is on air but is not a game; the
                                // wall is for live games only.
                                .filterNot { it.isPlaceholder }
                        // The guide lists channels that have no stream right now, so a tile is only
                        // given to a game whose source answers as live. A wall of dead tiles is
                        // worse than a wall with fewer pictures.
                        val appPreferences = preferences.data.first()
                        val allowTranscoding = appPreferences.playbackPreferences.allowTranscoding
                        val verified =
                            verifyLiveGames(
                                live,
                                appPreferences,
                                allowTranscoding,
                                SplitGameStreamPolicy.tileCaps(mode).maxBitrate,
                            )
                        // The horizontal view is a viewer-picked list: never fill its empty slots
                        // from the rest of the verified pool. Grids keep their auto-filled wall.
                        val selection =
                            when {
                                mode == WallMode.ONE_TO_TWO && requested.isNotEmpty() &&
                                    (selectionChanged || rememberedSelection.isEmpty()) ->
                                    SplitGamesPlanner.pickedWall(requested, verified, limit = mode.capacity)

                                rememberedSelection.isNotEmpty() && mode == WallMode.ONE_TO_TWO ->
                                    SplitGamesPlanner.pickedWall(
                                        rememberedSelection,
                                        verified,
                                        limit = mode.capacity,
                                    )

                                rememberedSelection.isNotEmpty() ->
                                    SplitGamesPlanner.restoreWall(
                                        rememberedSelection,
                                        verified,
                                        limit = mode.capacity,
                                    )

                                mode == WallMode.ONE_TO_TWO && requested.isNotEmpty() ->
                                    SplitGamesPlanner.pickedWall(requested, verified, limit = mode.capacity)

                                else -> SplitGamesPlanner.initialWall(verified, limit = mode.capacity)
                            }
                        val userPicked =
                            mode == WallMode.ONE_TO_TWO &&
                                (requested.isNotEmpty() || rememberedSelection.isNotEmpty())
                        val available = verified.map { it.toWallGame() }
                        availableSportsGames = verified
                        selectedGames = selection
                        if (selection.isEmpty()) {
                            _state.value =
                                WallState(
                                    loading = false,
                                    mode = mode,
                                    availableGames = available,
                                    emptyReason =
                                        when {
                                            snapshot.failed && live.isEmpty() -> EmptyReason.LOAD_FAILED
                                            // Games are on air but no stream answered: saying
                                            // "no live games" here contradicts a Sports page
                                            // that is listing them.
                                            live.isNotEmpty() -> EmptyReason.STREAMS_UNAVAILABLE
                                            else -> EmptyReason.NO_LIVE_GAMES
                                        },
                                )
                            return@launch
                        }

                        val focus =
                            rememberedFocus?.takeIf { id ->
                                selection.any { it.channelId == id }
                            } ?: selection.first().channelId
                        rememberedSelection = selection.map { it.channelId }
                        rememberedFocus = focus
                        val initialStatus =
                            if (mode == WallMode.ONE_TO_TWO) {
                                TileStatus.Idle
                            } else {
                                TileStatus.Connecting
                            }
                        _state.value =
                            WallState(
                                loading = false,
                                mode = mode,
                                tiles =
                                    selection.map {
                                        it.toWallTile(
                                            initialStatus = initialStatus,
                                            autoPicked = !userPicked,
                                        )
                                    },
                                focusedChannelId = focus,
                                availableGames = available,
                            )
                        ensureScreenKeptOn()
                        if (mode == WallMode.ONE_TO_TWO) {
                            ensureOneToTwoWindow(focus)
                        } else {
                            // The focused stream starts at once; the other tiles follow a beat
                            // apart so several decoders do not all initialize on the same frame.
                            val ordered =
                                selection.sortedBy { if (it.channelId == focus) 0 else 1 }
                            ordered.forEachIndexed { index, game ->
                                startTile(
                                    game,
                                    startDelayMs = if (index == 0) 0L else index * WALL_START_STAGGER_MS,
                                )
                            }
                        }
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        if (generation != loadGeneration) return@launch
                        Timber.w("Could not load split games: %s", ex.javaClass.simpleName)
                        _state.value =
                            WallState(
                                loading = false,
                                mode = mode,
                                availableGames = _state.value.availableGames,
                                emptyReason = EmptyReason.LOAD_FAILED,
                            )
                        releaseScreenKeepOn()
                    }
                }
        }

        /**
         * Open one tile's stream. The tile is already in the state in [TileStatus.Connecting].
         *
         * The first PlaybackInfo call does not open a server live stream; it only tells us whether
         * the channel has a provider URL this device can open. A provider URL becomes the first
         * candidate and is played straight away. Only when no provider URL exists is the server
         * live stream opened before the player starts.
         */
        private fun startTile(
            game: LiveSportsService.SportsGame,
            startDelayMs: Long = 0L,
        ) {
            sessions[game.channelId]?.let { existing -> cancelSession(existing) }
            val session = TileSession(game.channelId)
            sessions[game.channelId] = session
            session.job =
                viewModelScope.launch {
                    try {
                        if (startDelayMs > 0L) delay(startDelayMs)
                        val appPreferences = preferences.data.first()
                        val allowTranscoding = appPreferences.playbackPreferences.allowTranscoding
                        val response =
                            requestPlaybackInfo(game.channelId, appPreferences, allowTranscoding, openLiveStream = false)
                        if (!isCurrent(session)) {
                            // The tile was cancelled while PlaybackInfo was in flight. No server
                            // stream was opened by this request, but release defensively if the
                            // answer still carries ids from another path.
                            reportStreamStopped(
                                channelId = game.channelId,
                                playSessionId = response.playSessionId,
                                liveStreamId = response.mediaSources.firstOrNull()?.liveStreamId,
                            )
                            return@launch
                        }
                        session.playSessionId = response.playSessionId
                        if (response.errorCode != null) {
                            failTile(session, WallFailure.NOT_STREAMING)
                            return@launch
                        }
                        val source = response.mediaSources.firstOrNull()
                        session.liveStreamId = source?.liveStreamId
                        val providerUrl = SplitGameStreamPolicy.providerDirectUrl(source, api.baseUrl)
                        if (!providerUrl.isNullOrBlank()) {
                            val isHls =
                                providerUrl.contains(".m3u8", ignoreCase = true) ||
                                    source?.container == Codec.Container.HLS
                            val providerCandidate =
                                StreamCandidate(
                                    url = providerUrl,
                                    playMethod = PlayMethod.DIRECT_PLAY,
                                    isProvider = true,
                                    isHls = isHls,
                                )
                            // The provider only serves one 720p variant. On a grid tile that is too
                            // much decoder work for a weak box, so ask the server for a small
                            // transcode at the wall's cap and keep the provider link as fallback.
                            if (SplitGameStreamPolicy.prefersServerTranscode(
                                    _state.value.mode,
                                    allowTranscoding,
                                )
                            ) {
                                session.providerFallback = providerCandidate
                                Timber.i(
                                    "Split games tile %s trying capped server transcode",
                                    game.channelId,
                                )
                                startServerStream(session, game.channelId, appPreferences, allowTranscoding)
                                return@launch
                            }
                            session.candidates = listOf(providerCandidate)
                            session.candidateIndex = 0
                            session.fallbackFailure =
                                SplitGameStreamPolicy
                                    .failureFor(
                                        SplitGameStreamPolicy.StreamKind.UNAVAILABLE,
                                        allowTranscoding,
                                        source,
                                    ).toWallFailure()
                            Timber.i("Split games tile %s trying provider stream", game.channelId)
                            attachPlayer(session, game.channelId)
                            return@launch
                        }
                        startServerStream(session, game.channelId, appPreferences, allowTranscoding)
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        if (isCurrent(session)) {
                            Timber.w(
                                "Could not start split games tile: %s",
                                ex.javaClass.simpleName,
                            )
                            failTile(session, WallFailure.NOT_STREAMING)
                        }
                    }
                }
        }

        /**
         * Open a server live stream and play it. Used at once when the source has no provider URL,
         * and as the fallback when a provider URL fails partway.
         */
        private suspend fun startServerStream(
            session: TileSession,
            channelId: UUID,
            appPreferences: AppPreferences,
            allowTranscoding: Boolean,
        ) {
            val response =
                requestPlaybackInfo(
                    channelId,
                    appPreferences,
                    allowTranscoding,
                    openLiveStream = true,
                    forceWallTranscode = allowTranscoding,
                )
            if (!isCurrent(session)) {
                reportStreamStopped(
                    channelId = channelId,
                    playSessionId = response.playSessionId,
                    liveStreamId = response.mediaSources.firstOrNull()?.liveStreamId,
                )
                return
            }
            session.playSessionId = response.playSessionId
            val source = response.mediaSources.firstOrNull()
            session.liveStreamId = source?.liveStreamId
            if (response.errorCode != null || source == null) {
                if (!fallbackToProvider(session)) {
                    failTile(session, WallFailure.NOT_STREAMING)
                }
                return
            }
            val kind = SplitGameStreamPolicy.streamKind(source, allowTranscoding)
            val url =
                if (kind == SplitGameStreamPolicy.StreamKind.UNAVAILABLE) {
                    null
                } else {
                    withContext(WholphinDispatchers.IO) {
                        buildServerUrl(channelId, source, kind, response.playSessionId)
                    }
                }
            if (!isCurrent(session)) return
            if (kind == SplitGameStreamPolicy.StreamKind.UNAVAILABLE || url.isNullOrBlank()) {
                val failure =
                    SplitGameStreamPolicy.failureFor(
                        SplitGameStreamPolicy.StreamKind.UNAVAILABLE,
                        allowTranscoding,
                        source,
                    ).toWallFailure()
                if (!fallbackToProvider(session)) {
                    failTile(session, failure)
                }
                return
            }
            val isHls =
                url.contains(".m3u8", ignoreCase = true) ||
                    source.container == Codec.Container.HLS
            val candidate =
                StreamCandidate(
                    url = url,
                    playMethod =
                        SplitGameStreamPolicy.toPlayMethod(kind) ?: PlayMethod.DIRECT_PLAY,
                    isProvider = false,
                    isHls = isHls,
                )
            session.candidates = listOf(candidate)
            session.candidateIndex = 0
            session.attempts = 0
            session.liveEdgeRetries = 0
            session.stabilityJob?.cancel()
            session.stabilityJob = null
            session.fallbackFailure = WallFailure.NOT_STREAMING
            session.playMethod = candidate.playMethod
            Timber.i(
                "Split games tile %s trying server stream (%s)",
                channelId,
                candidate.playMethod,
            )
            if (session.player == null) {
                attachPlayer(session, channelId)
            } else {
                val player = session.player
                withContext(WholphinDispatchers.Main) {
                    if (!isCurrent(session)) return@withContext
                    runCatching {
                        player?.stop()
                        playCandidate(session, reset = false)
                    }.onFailure { ex ->
                        Timber.w(
                            "Could not switch split games tile to server: %s",
                            ex.javaClass.simpleName,
                        )
                        failTile(session, WallFailure.NOT_STREAMING)
                    }
                }
            }
        }

        private suspend fun requestPlaybackInfo(
            channelId: UUID,
            appPreferences: AppPreferences,
            allowTranscoding: Boolean,
            openLiveStream: Boolean,
            maxBitrate: Int = currentTileCaps().maxBitrate,
            forceWallTranscode: Boolean = false,
        ): PlaybackInfoResponse =
            withContext(WholphinDispatchers.IO) {
                val baseProfile =
                    deviceProfileService.getOrCreateDeviceProfile(
                        appPreferences,
                        serverRepository.currentServer?.serverVersion,
                    )
                val profile =
                    if (forceWallTranscode) {
                        SplitGameStreamPolicy.wallProfile(baseProfile, currentTileCaps())
                    } else {
                        baseProfile
                    }
                val request =
                    SplitGameStreamPolicy.playbackInfo(
                        profile,
                        allowTranscoding,
                        openLiveStream = openLiveStream,
                        maxBitrate = maxBitrate,
                    )
                api.mediaInfoApi
                    .getPostedPlaybackInfo(channelId, request)
                    .content
            }

        private fun currentTileCaps(): SplitGameStreamPolicy.TileCaps {
            val current = _state.value
            val count = current.tiles.size.takeIf { it > 0 } ?: current.mode.capacity
            return SplitGameStreamPolicy.tileCaps(current.mode, count)
        }

        /**
         * Keep only the games the provider (or server) can really stream right now.
         *
         * Every candidate is checked in parallel: one PlaybackInfo without opening a live stream
         * gives the source's provider link, and a HEAD on that link answers 200 when the game is on
         * the air and 404/410 when it is not. Non-provider channels count as live when the server
         * itself can build a stream for them.
         */
        private suspend fun verifyLiveGames(
            games: List<LiveSportsService.SportsGame>,
            appPreferences: AppPreferences,
            allowTranscoding: Boolean,
            maxBitrate: Int,
        ): List<LiveSportsService.SportsGame> =
            coroutineScope {
                games
                    .map { game ->
                        async(WholphinDispatchers.IO) {
                            val cached =
                                synchronized(liveProbeCache) { liveProbeCache[game.channelId] }
                            val live =
                                if (cached != null &&
                                    System.currentTimeMillis() - cached.first < LIVE_PROBE_CACHE_MS
                                ) {
                                    cached.second
                                } else {
                                    val check =
                                        hasLiveStream(
                                            game.channelId,
                                            appPreferences,
                                            allowTranscoding,
                                            maxBitrate,
                                        )
                                    synchronized(liveProbeCache) {
                                        liveProbeCache[game.channelId] =
                                            System.currentTimeMillis() to check
                                    }
                                    check
                                }
                            game.takeIf { live }
                        }
                    }.awaitAll()
                    .filterNotNull()
            }

        private suspend fun hasLiveStream(
            channelId: UUID,
            appPreferences: AppPreferences,
            allowTranscoding: Boolean,
            maxBitrate: Int,
        ): Boolean =
            try {
                val response =
                    requestPlaybackInfo(
                        channelId,
                        appPreferences,
                        allowTranscoding,
                        openLiveStream = false,
                        maxBitrate = maxBitrate,
                    )
                if (response.errorCode != null) return false
                val source = response.mediaSources.firstOrNull() ?: return false
                val providerUrl = SplitGameStreamPolicy.providerDirectUrl(source, api.baseUrl)
                if (!providerUrl.isNullOrBlank()) {
                    probeProvider(providerUrl)
                } else {
                    SplitGameStreamPolicy.streamKind(source, allowTranscoding) !=
                        SplitGameStreamPolicy.StreamKind.UNAVAILABLE
                }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.v(
                    "Split games live check failed for %s: %s",
                    channelId,
                    ex.javaClass.simpleName,
                )
                false
            }

        private fun probeProvider(url: String): Boolean =
            try {
                val request =
                    Request
                        .Builder()
                        .url(url)
                        .head()
                        .header("Accept", "*/*")
                        .build()
                okHttpClient.newCall(request).execute().use { response ->
                    SplitGameStreamPolicy.isProviderLive(response.code)
                }
            } catch (ex: Exception) {
                Timber.v("Split games provider live check failed: %s", ex.javaClass.simpleName)
                false
            }

        /** Switch a grid tile from the server transcode back to the provider link, once. */
        private fun fallbackToProvider(session: TileSession): Boolean {
            if (!isCurrent(session)) return false
            val fallback = session.providerFallback ?: return false
            session.providerFallback = null
            session.candidates = listOf(fallback)
            session.candidateIndex = 0
            session.attempts = 0
            session.liveEdgeRetries = 0
            session.stabilityJob?.cancel()
            session.stabilityJob = null
            session.fallbackFailure = WallFailure.NOT_STREAMING
            Timber.w(
                "Split games tile %s server stream unavailable; trying provider stream",
                session.channelId,
            )
            updateTile(session.channelId) {
                it.copy(status = TileStatus.Connecting, retrying = true)
            }
            if (session.player == null) {
                viewModelScope.launch { attachPlayer(session, session.channelId) }
            } else {
                runCatching {
                    playCandidate(session, reset = true)
                }.onFailure { ex ->
                    Timber.w(
                        "Split games provider fallback failed: %s",
                        ex.javaClass.simpleName,
                    )
                    failTile(session, WallFailure.NOT_STREAMING)
                }
            }
            return true
        }

        private suspend fun buildServerUrl(
            channelId: UUID,
            source: MediaSourceInfo,
            kind: SplitGameStreamPolicy.StreamKind,
            playSessionId: String?,
        ): String? =
            when (kind) {
                SplitGameStreamPolicy.StreamKind.DIRECT_PLAY -> {
                    if (source.isRemote && !source.path.isNullOrBlank()) {
                        PlaybackSourcePolicy.resolveProviderUrl(source.path, api.baseUrl) ?: source.path
                    } else {
                        api.videosApi.getVideoStreamUrl(
                            itemId = channelId,
                            mediaSourceId = source.id,
                            liveStreamId = source.liveStreamId,
                            static = true,
                            tag = source.eTag,
                            playSessionId = playSessionId,
                        )
                    }
                }

                SplitGameStreamPolicy.StreamKind.DIRECT_STREAM,
                SplitGameStreamPolicy.StreamKind.TRANSCODE,
                -> source.transcodingUrl
                    ?.takeIf { it.isNotBlank() }
                    ?.let(api::createUrl)

                SplitGameStreamPolicy.StreamKind.UNAVAILABLE -> null
            }

        private suspend fun attachPlayer(
            session: TileSession,
            channelId: UUID,
        ) {
            withContext(WholphinDispatchers.Main) {
                if (!isCurrent(session)) return@withContext
                val caps = currentTileCaps()
                val player =
                    playerFactory.createStandaloneVideoPlayer(
                        maxWidth = caps.maxWidth,
                        maxHeight = caps.maxHeight,
                        maxBitrate = caps.maxBitrate,
                    )
                session.player = player
                // Wall tiles never show captions: their text tracks would add a cue decoder and
                // layout pass per tile for a label that is not part of the wall design.
                runCatching {
                    player.trackSelectionParameters =
                        player.trackSelectionParameters
                            .buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                            .build()
                }
                updateTile(channelId) { it.copy(player = player, status = TileStatus.Connecting, retrying = false) }
                player.addListener(session)
                playCandidate(session, reset = false)
            }
        }

        private fun playCandidate(
            session: TileSession,
            reset: Boolean,
        ) {
            if (!isCurrent(session)) return
            val player = session.player ?: return
            val candidate = session.currentCandidate ?: return
            session.playMethod = candidate.playMethod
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
                if (reset) player.stop()
                player.setMediaItem(builder.build())
                applyTileAudio(player, focused = _state.value.focusedChannelId == session.channelId)
                player.prepare()
                player.play()
            }.onFailure { ex ->
                Timber.w("Could not start split games tile: %s", ex.javaClass.simpleName)
                failTile(session, WallFailure.NOT_STREAMING)
            }
        }

        private fun handlePlayerError(
            session: TileSession,
            error: PlaybackException,
        ) {
            val code = httpStatusCode(error)
            if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW &&
                session.liveEdgeRetries < MAX_LIVE_EDGE_RETRIES
            ) {
                session.stabilityJob?.cancel()
                session.stabilityJob = null
                session.liveEdgeRetries++
                Timber.w(
                    "Split games tile %s fell behind the live window; rejoining at live edge (%s)",
                    session.channelId,
                    session.liveEdgeRetries,
                )
                updateTile(session.channelId) {
                    it.copy(status = TileStatus.Connecting, retrying = true)
                }
                session.retryJob?.cancel()
                session.retryJob =
                    viewModelScope.launch {
                        delay(LIVE_EDGE_RETRY_DELAY_MS)
                        withContext(WholphinDispatchers.Main) {
                            if (!isCurrent(session)) return@withContext
                            val currentPlayer = session.player
                            if (currentPlayer == null) {
                                failTile(session, session.fallbackFailure)
                                return@withContext
                            }
                            runCatching {
                                currentPlayer.seekToDefaultPosition()
                                currentPlayer.prepare()
                                currentPlayer.play()
                            }.onFailure { ex ->
                                Timber.w(
                                    "Split games live-edge rejoin failed: %s",
                                    ex.javaClass.simpleName,
                                )
                                failTile(session, session.fallbackFailure)
                            }
                        }
                    }
                return
            }
            val candidate = session.currentCandidate
            if (candidate?.isProvider == true) {
                if (SplitGameStreamPolicy.isProviderGone(code)) {
                    Timber.w(
                        "Split games provider stream for %s is not live (HTTP %s)",
                        session.channelId,
                        code,
                    )
                    failTile(session, WallFailure.NOT_STREAMING, allowAutoReplace = true)
                    return
                }
                Timber.w(
                    "Split games provider stream for %s failed (HTTP %s, %s); trying server fallback",
                    session.channelId,
                    code,
                    error.errorCodeName,
                )
                retryOnServer(session)
                return
            }
            // A provider channel that is off the air answers 404/410: move on at once instead
            // of spending the server retry budget on a game that is not on.
            if (SplitGameStreamPolicy.isProviderGone(code)) {
                Timber.w(
                    "Split games server stream for %s is not live (HTTP %s)",
                    session.channelId,
                    code,
                )
                if (!fallbackToProvider(session)) {
                    failTile(session, WallFailure.NOT_STREAMING, allowAutoReplace = true)
                }
                return
            }
            val badHttpStatus = SplitGameStreamPolicy.isBadHttpStatus(code)
            val method = session.playMethod
            if (method != null &&
                SplitGameStreamPolicy.shouldRetry(badHttpStatus, method, session.attempts)
            ) {
                session.attempts++
                Timber.w(
                    "Split games tile %s answered HTTP %s while starting, retry %s",
                    session.channelId,
                    code,
                    session.attempts,
                )
                updateTile(session.channelId) {
                    it.copy(status = TileStatus.Connecting, retrying = true)
                }
                session.retryJob?.cancel()
                session.retryJob =
                    viewModelScope.launch {
                        delay(LIVE_RETRY_DELAY_MS)
                        withContext(WholphinDispatchers.Main) {
                            if (!isCurrent(session)) return@withContext
                            val currentPlayer = session.player ?: return@withContext
                            runCatching {
                                currentPlayer.prepare()
                                currentPlayer.play()
                            }.onFailure { ex ->
                                Timber.w(
                                    "Split games retry failed: %s",
                                    ex.javaClass.simpleName,
                                )
                            }
                        }
                    }
                return
            }
            Timber.w(
                "Split games tile failed (%s, HTTP %s)",
                error.javaClass.simpleName,
                code,
            )
            if (fallbackToProvider(session)) return
            failTile(
                session,
                WallFailure.NOT_STREAMING,
                allowAutoReplace = code == 404 || code == 410,
            )
        }

        /** Swap a failing provider link for the server's own live stream, once. */
        private fun retryOnServer(session: TileSession) {
            if (!isCurrent(session)) return
            if (session.retryJob?.isActive == true) return
            updateTile(session.channelId) {
                it.copy(status = TileStatus.Connecting, retrying = true)
            }
            session.retryJob =
                viewModelScope.launch {
                    try {
                        val appPreferences = preferences.data.first()
                        val allowTranscoding = appPreferences.playbackPreferences.allowTranscoding
                        startServerStream(session, session.channelId, appPreferences, allowTranscoding)
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        if (isCurrent(session)) {
                            Timber.w(
                                "Split games server fallback failed: %s",
                                ex.javaClass.simpleName,
                            )
                            failTile(session, WallFailure.NOT_STREAMING)
                        }
                    }
                }
        }

        /**
         * Keep at most three carousel tiles open: the highlighted one and its neighbours. The
         * next game is already rolling when the viewer scrolls to it, while tiles farther away
         * release their players and tuners.
         */
        private fun ensureOneToTwoWindow(focusedChannelId: UUID?) {
            val current = _state.value
            if (current.mode != WallMode.ONE_TO_TWO) return
            val tiles = current.tiles
            if (tiles.isEmpty()) return
            val focusIndex =
                tiles.indexOfFirst { it.channelId == focusedChannelId }.let { if (it < 0) 0 else it }
            val window = (focusIndex - 1..focusIndex + 1).filter { it in tiles.indices }.toSet()
            tiles.forEachIndexed { index, tile ->
                if (index !in window) {
                    val existing = sessions[tile.channelId]
                    if (existing != null) {
                        cancelSession(existing)
                        updateTile(tile.channelId) {
                            it.copy(status = TileStatus.Idle, player = null, retrying = false)
                        }
                    }
                }
            }
            window.forEach { index ->
                val tileId = tiles[index].channelId
                val latest = _state.value.tiles.firstOrNull { it.channelId == tileId } ?: return@forEach
                if (sessions[tileId] == null &&
                    latest.status !is TileStatus.Failed &&
                    latest.status !is TileStatus.Playing
                ) {
                    val game =
                        selectedGames.firstOrNull { it.channelId == tileId } ?: return@forEach
                    updateTile(tileId) {
                        it.copy(status = TileStatus.Connecting, player = null, retrying = false)
                    }
                    startTile(game)
                }
            }
        }

        /** Sound follows the highlighted tile; the other tiles stay muted. */
        fun focusTile(channelId: UUID) {
            val current = _state.value
            if (current.tiles.none { it.channelId == channelId }) return
            if (current.focusedChannelId != channelId) {
                _state.update { it.copy(focusedChannelId = channelId) }
            }
            rememberedFocus = channelId
            if (current.mode == WallMode.ONE_TO_TWO) {
                ensureOneToTwoWindow(channelId)
            }
            applyVolumes(channelId)
        }

        /** Retry a failed tile in place, with a fresh stream and a fresh retry count. */
        fun retryTile(channelId: UUID) {
            val tile = _state.value.tiles.firstOrNull { it.channelId == channelId } ?: return
            if (tile.status !is TileStatus.Failed) return
            val game = selectedGames.firstOrNull { it.channelId == channelId } ?: return
            sessions[channelId]?.let { cancelSession(it) }
            updateTile(channelId) {
                it.copy(
                    status = TileStatus.Connecting,
                    player = null,
                    retrying = false,
                    autoPicked = false,
                )
            }
            startTile(game)
        }

        /**
         * Put another live game in the slot showing [slotChannelId].
         *
         * A game already on the wall is exchanged with the slot rather than duplicated: its
         * player moves to the slot and the old game takes its place, so no picture restarts. A
         * new game replaces the slot's stream.
         */
        fun replaceTile(
            slotChannelId: UUID,
            newChannelId: UUID,
        ) {
            replaceTileInternal(slotChannelId, newChannelId, autoPicked = false, focusNew = true)
        }

        private fun replaceTileInternal(
            slotChannelId: UUID,
            newChannelId: UUID,
            autoPicked: Boolean,
            focusNew: Boolean,
        ): Boolean {
            val newGame =
                availableSportsGames.firstOrNull { it.channelId == newChannelId } ?: return false
            val current = _state.value
            val currentTiles = current.tiles
            if (currentTiles.none { it.channelId == slotChannelId }) return false
            val wasFocused = current.focusedChannelId == slotChannelId
            val updated = SplitGamesPlanner.swap(selectedGames, slotChannelId, newGame)
            if (updated == selectedGames) return false
            selectedGames = updated
            rememberedSelection = updated.map { it.channelId }
            val newFocus =
                if (focusNew || wasFocused) {
                    newChannelId
                } else {
                    current.focusedChannelId
                }
            if (newFocus != null) rememberedFocus = newFocus

            val alreadyOnWall = currentTiles.any { it.channelId == newChannelId }
            if (alreadyOnWall) {
                val byChannel = currentTiles.associateBy { it.channelId }
                val reordered = updated.mapNotNull { byChannel[it.channelId] }
                if (reordered.size == currentTiles.size) {
                    _state.update { it.copy(tiles = reordered, focusedChannelId = newFocus) }
                    if (current.mode == WallMode.ONE_TO_TWO) {
                        ensureOneToTwoWindow(newFocus)
                    }
                    applyVolumes(newFocus)
                    return true
                }
            }

            val slotIndex = currentTiles.indexOfFirst { it.channelId == slotChannelId }
            if (slotIndex < 0) return false
            sessions[slotChannelId]?.let { cancelSession(it) }
            val replacement =
                newGame.toWallTile(
                    initialStatus =
                        if (current.mode == WallMode.ONE_TO_TWO) {
                            TileStatus.Idle
                        } else {
                            TileStatus.Connecting
                        },
                    autoPicked = autoPicked,
                )
            val newTiles = currentTiles.toMutableList().also { it[slotIndex] = replacement }
            _state.update { it.copy(tiles = newTiles, focusedChannelId = newFocus) }
            if (current.mode == WallMode.ONE_TO_TWO) {
                ensureOneToTwoWindow(newFocus)
            } else {
                startTile(newGame)
            }
            applyVolumes(newFocus)
            return true
        }

        /**
         * Replace a tile that never started with the next live game that is not on the wall and
         * has not already failed here. A manually picked game is left alone so a viewer can see
         * why it did not open and retry it.
         */
        private fun autoReplaceTile(slotChannelId: UUID): Boolean {
            val current = _state.value
            val onWall = current.tiles.map { it.channelId }.toSet()
            if (autoReplaceCount >= availableSportsGames.size) return false
            val replacement =
                availableSportsGames.firstOrNull {
                    it.channelId !in onWall && it.channelId !in deadChannels
                } ?: return false
            deadChannels += slotChannelId
            autoReplaceCount++
            val replaced =
                replaceTileInternal(
                    slotChannelId,
                    replacement.channelId,
                    autoPicked = true,
                    focusNew = current.focusedChannelId == slotChannelId,
                )
            if (replaced) {
                Timber.i(
                    "Split games tile %s is not streaming; replaced with %s",
                    slotChannelId,
                    replacement.title,
                )
            }
            return replaced
        }

        /**
         * Go full screen on one tile. The wall's players and server streams are released; the
         * chosen games and the focused slot are remembered so coming back rebuilds the same wall.
         */
        fun openFullscreen(channelId: UUID) {
            rememberedFocus = channelId
            loadGeneration++
            loadJob?.cancel()
            loadJob = null
            val available = _state.value.availableGames
            val mode = _state.value.mode
            releaseAllSessions()
            releaseScreenKeepOn()
            selectedGames = emptyList()
            _state.value =
                WallState(
                    loading = true,
                    mode = mode,
                    availableGames = available,
                    focusedChannelId = channelId,
                )
            navigationManager.navigateTo(Destination.Playback(channelId, 0L))
        }

        /**
         * Release the wall's players and streams. The remembered selection and focus survive, so
         * the wall returns as it was after a trip to the television's home screen.
         */
        fun release() {
            loadGeneration++
            loadJob?.cancel()
            loadJob = null
            val mode = _state.value.mode
            releaseAllSessions()
            releaseScreenKeepOn()
            selectedGames = emptyList()
            deadChannels.clear()
            autoReplaceCount = 0
            // Keep the loading state so returning to the wall shows the spinner for the frame
            // before [load] runs, not a false "no live games" empty page.
            _state.value = WallState(loading = true, mode = mode)
        }

        override fun onCleared() {
            loadGeneration++
            loadJob?.cancel()
            loadJob = null
            releaseAllSessions()
            releaseScreenKeepOn()
            super.onCleared()
        }

        private fun updateTile(
            channelId: UUID,
            transform: (WallTile) -> WallTile,
        ) {
            _state.update { current ->
                val index = current.tiles.indexOfFirst { it.channelId == channelId }
                if (index < 0) {
                    current
                } else {
                    val updatedTile = transform(current.tiles[index])
                    current.copy(
                        tiles =
                            current.tiles.toMutableList().also {
                                it[index] = updatedTile
                            },
                    )
                }
            }
        }

        private fun applyVolumes(focusedChannelId: UUID?) {
            sessions.forEach { (channelId, session) ->
                val player = session.player ?: return@forEach
                runCatching {
                    applyTileAudio(player, focused = channelId == focusedChannelId)
                }.onFailure { ex ->
                    Timber.v("Could not set wall tile volume: %s", ex.javaClass.simpleName)
                }
            }
        }

        /**
         * Sound follows the focused tile, and the others turn their audio track off completely.
         *
         * Muting with volume 0 still decodes every tile's audio and feeds the mixer. On a
         * television running several streams at once that wasted audio work competes with the
         * video decoders for the same weak CPU, so an unfocused tile disables its audio track.
         * Focusing it selects a track again within a frame.
         */
        private fun applyTileAudio(
            player: ExoPlayer,
            focused: Boolean,
        ) {
            player.volume = if (focused) 1f else 0f
            player.trackSelectionParameters =
                player.trackSelectionParameters
                    .buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, !focused)
                    .build()
        }

        private fun isCurrent(session: TileSession): Boolean =
            !session.closed && sessions[session.channelId] === session

        /** Tear down a session and its player. Calling it twice is safe. */
        private fun cancelSession(session: TileSession) {
            if (session.closed) {
                if (sessions[session.channelId] === session) sessions.remove(session.channelId)
                return
            }
            session.closed = true
            if (sessions[session.channelId] === session) sessions.remove(session.channelId)
            session.job?.cancel()
            session.retryJob?.cancel()
            session.retryJob = null
            session.stabilityJob?.cancel()
            session.stabilityJob = null
            releasePlayer(session)
            reportSessionStopped(session)
        }

        /**
         * Stop a session because its stream failed; the player is released, the job is not.
         *
         * [allowAutoReplace] is true only when the source itself answered as off air. An API
         * error, a server outage or a transcoding policy refusal keeps the error tile with its
         * retry or settings hint instead of cycling through every game on the wall.
         */
        private fun failTile(
            session: TileSession,
            reason: WallFailure,
            allowAutoReplace: Boolean = false,
        ) {
            if (!isCurrent(session)) return
            session.closed = true
            sessions.remove(session.channelId)
            session.retryJob?.cancel()
            session.retryJob = null
            session.stabilityJob?.cancel()
            session.stabilityJob = null
            releasePlayer(session)
            reportSessionStopped(session)
            val tile = _state.value.tiles.firstOrNull { it.channelId == session.channelId }
            if (tile != null &&
                allowAutoReplace &&
                reason == WallFailure.NOT_STREAMING &&
                tile.autoPicked &&
                !session.hasPlayed &&
                autoReplaceTile(session.channelId)
            ) {
                return
            }
            updateTile(session.channelId) {
                it.copy(
                    status = TileStatus.Failed(reason),
                    player = null,
                    retrying = false,
                )
            }
        }

        private fun releasePlayer(session: TileSession) {
            val player = session.player
            session.player = null
            if (player != null) {
                runCatching {
                    player.removeListener(session)
                    player.stop()
                    player.release()
                }.onFailure { ex ->
                    Timber.v("Could not release wall player: %s", ex.javaClass.simpleName)
                }
            }
        }

        private fun releaseAllSessions() {
            val active = sessions.values.toList()
            sessions.clear()
            active.forEach { session -> cancelSession(session) }
        }

        /**
         * Tell the server this tile's stream is finished so its live session and tuner are freed.
         * This runs off the view model's scope: leaving the wall cancels that scope, and the
         * cleanup must still reach the server.
         */
        private fun reportSessionStopped(session: TileSession) {
            reportStreamStopped(session.channelId, session.playSessionId, session.liveStreamId)
        }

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
                        "Could not close split games stream: %s",
                        ex.javaClass.simpleName,
                    )
                }
            }
        }

        private fun ensureScreenKeptOn() {
            if (!screenKeptOn) {
                screensaverService.keepScreenOn(true)
                screenKeptOn = true
            }
        }

        private fun releaseScreenKeepOn() {
            if (screenKeptOn) {
                screensaverService.keepScreenOn(false)
                screenKeptOn = false
            }
        }

        private fun httpStatusCode(error: Throwable): Int? {
            var cause: Throwable? = error
            var depth = 0
            while (cause != null && depth < MAX_CAUSE_DEPTH) {
                if (cause is HttpDataSource.InvalidResponseCodeException) {
                    return cause.responseCode
                }
                cause = cause.cause
                depth++
            }
            return null
        }

        private fun SplitGameStreamPolicy.StreamFailure?.toWallFailure(): WallFailure =
            when (this) {
                SplitGameStreamPolicy.StreamFailure.NEEDS_TRANSCODING ->
                    WallFailure.NEEDS_TRANSCODING

                SplitGameStreamPolicy.StreamFailure.NOT_STREAMING,
                null,
                -> WallFailure.NOT_STREAMING
            }

        private fun LiveSportsService.SportsGame.toWallGame(): WallGame =
            WallGame(
                channelId = channelId,
                title = title,
                channelName = channelName,
                channelNumber = channelNumber,
                start = start,
                end = end,
            )

        private fun LiveSportsService.SportsGame.toWallTile(
            initialStatus: TileStatus = TileStatus.Connecting,
            autoPicked: Boolean = true,
        ): WallTile =
            WallTile(
                channelId = channelId,
                title = title,
                channelName = channelName,
                channelNumber = channelNumber,
                start = start,
                end = end,
                status = initialStatus,
                autoPicked = autoPicked,
            )

        private companion object {
            const val LIVE_RETRY_DELAY_MS = 1_500L
            const val LIVE_EDGE_RETRY_DELAY_MS = 350L
            const val MAX_LIVE_EDGE_RETRIES = 4
            const val STABLE_PLAYBACK_RESET_MS = 15_000L
            const val WALL_START_STAGGER_MS = 120L
            const val LIVE_PROBE_CACHE_MS = 20_000L
            const val MAX_CAUSE_DEPTH = 16
        }
    }
