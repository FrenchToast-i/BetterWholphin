@file:OptIn(markerClass = [UnstableApi::class])

package com.github.damontecres.wholphin.ui.multiview

import android.net.Uri
import androidx.annotation.OptIn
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
import com.github.damontecres.wholphin.ui.nav.Destination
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
import org.jellyfin.sdk.api.client.extensions.videosApi
import org.jellyfin.sdk.model.api.PlayMethod
import org.jellyfin.sdk.model.api.PlaybackStopInfo
import timber.log.Timber
import java.time.LocalDateTime
import java.util.UUID
import javax.inject.Inject

/**
 * Split games: up to four live channels at once.
 *
 * Each tile is its own player, muted except the tile the viewer is on. Players are built from the
 * server's own PlaybackInfo answer, so the wall follows the household's transcoding rule:
 *
 * - With transcoding allowed, every tile asks for a small transcoded picture (3 Mbps), because
 *   four full streams are four times the server encoder's work.
 * - With transcoding off, every tile asks for direct play or direct stream, exactly like the main
 *   player. A channel that would need a conversion is reported as [WallFailure.NEEDS_TRANSCODING]
 *   rather than converted behind the viewer's back.
 *
 * The wall shows its tiles immediately and opens each stream independently, so a slow channel
 * never holds the other three behind a spinner. All player work runs on the main thread; network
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
        val navigationManager: NavigationManager,
    ) : ViewModel() {
        enum class WallFailure {
            NOT_STREAMING,
            NEEDS_TRANSCODING,
        }

        enum class EmptyReason {
            NEEDS_TWO_GAMES,
            LOAD_FAILED,
        }

        sealed interface TileStatus {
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
        )

        data class WallState(
            val loading: Boolean = true,
            val tiles: List<WallTile> = emptyList(),
            val focusedChannelId: UUID? = null,
            val availableGames: List<WallGame> = emptyList(),
            val emptyReason: EmptyReason? = null,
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
            var attempts: Int = 0
            var closed: Boolean = false

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (!isCurrent(this)) return
                when (playbackState) {
                    Player.STATE_READY -> {
                        updateTile(channelId) {
                            it.copy(status = TileStatus.Playing, retrying = false)
                        }
                    }

                    Player.STATE_ENDED -> {
                        failTile(this, WallFailure.NOT_STREAMING)
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (!isCurrent(this)) return
                val code = httpStatusCode(error)
                val badHttpStatus = SplitGameStreamPolicy.isBadHttpStatus(code)
                val method = playMethod
                if (method != null &&
                    SplitGameStreamPolicy.shouldRetry(badHttpStatus, method, attempts)
                ) {
                    attempts++
                    Timber.w(
                        "Split games tile %s answered HTTP %s while starting, retry %s",
                        channelId,
                        code,
                        attempts,
                    )
                    updateTile(channelId) {
                        it.copy(status = TileStatus.Connecting, retrying = true)
                    }
                    retryJob?.cancel()
                    retryJob =
                        viewModelScope.launch {
                            delay(LIVE_RETRY_DELAY_MS)
                            withContext(WholphinDispatchers.Main) {
                                if (!isCurrent(this@TileSession)) return@withContext
                                val currentPlayer = player ?: return@withContext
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
                failTile(this, WallFailure.NOT_STREAMING)
            }
        }

        private var loadJob: Job? = null
        private var loadGeneration: Int = 0
        private val sessions = mutableMapOf<UUID, TileSession>()
        private var selectedGames: List<LiveSportsService.SportsGame> = emptyList()
        private var availableSportsGames: List<LiveSportsService.SportsGame> = emptyList()
        private var rememberedSelection: List<UUID> = emptyList()
        private var rememberedFocus: UUID? = null
        private var screenKeptOn: Boolean = false

        /**
         * Build the wall from the live sport snapshot.
         *
         * The snapshot is read through [LiveSportsService.refreshIfStale] so opening the wall
         * right after the Sports page costs no network wait. Tiles are placed in the state before
         * any stream is opened, and each stream then opens in its own coroutine.
         */
        fun load() {
            if (loadJob?.isActive == true || _state.value.tiles.isNotEmpty()) return
            val generation = ++loadGeneration
            _state.value = WallState(loading = true, availableGames = _state.value.availableGames)
            loadJob =
                viewModelScope.launch {
                    try {
                        val snapshot = liveSportsService.refreshIfStale()
                        if (generation != loadGeneration) return@launch
                        val now = LocalDateTime.now()
                        val live = SplitGamesPlanner.liveGames(snapshot.games, now)
                        val selection =
                            if (rememberedSelection.isNotEmpty()) {
                                SplitGamesPlanner.restoreWall(rememberedSelection, live)
                            } else {
                                SplitGamesPlanner.initialWall(live)
                            }
                        val available = live.map { it.toWallGame() }
                        availableSportsGames = live
                        selectedGames = selection
                        if (selection.size < 2) {
                            _state.value =
                                WallState(
                                    loading = false,
                                    availableGames = available,
                                    emptyReason =
                                        if (snapshot.failed && live.isEmpty()) {
                                            EmptyReason.LOAD_FAILED
                                        } else {
                                            EmptyReason.NEEDS_TWO_GAMES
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
                        _state.value =
                            WallState(
                                loading = false,
                                tiles = selection.map { it.toWallTile() },
                                focusedChannelId = focus,
                                availableGames = available,
                            )
                        ensureScreenKeptOn()
                        selection.forEach { game -> startTile(game) }
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        if (generation != loadGeneration) return@launch
                        Timber.w("Could not load split games: %s", ex.javaClass.simpleName)
                        _state.value =
                            WallState(
                                loading = false,
                                availableGames = _state.value.availableGames,
                                emptyReason = EmptyReason.LOAD_FAILED,
                            )
                        releaseScreenKeepOn()
                    }
                }
        }

        /** Open one tile's stream. The tile is already in the state in [TileStatus.Connecting]. */
        private fun startTile(game: LiveSportsService.SportsGame) {
            sessions[game.channelId]?.let { existing -> cancelSession(existing) }
            val session = TileSession(game.channelId)
            sessions[game.channelId] = session
            session.job =
                viewModelScope.launch {
                    try {
                        val appPreferences = preferences.data.first()
                        val allowTranscoding = appPreferences.playbackPreferences.allowTranscoding
                        val response =
                            withContext(WholphinDispatchers.IO) {
                                val profile =
                                    deviceProfileService.getOrCreateDeviceProfile(
                                        appPreferences,
                                        serverRepository.currentServer?.serverVersion,
                                    )
                                val request =
                                    SplitGameStreamPolicy.playbackInfo(profile, allowTranscoding)
                                api.mediaInfoApi
                                    .getPostedPlaybackInfo(game.channelId, request)
                                    .content
                            }
                        if (!isCurrent(session)) {
                            // The tile was cancelled while PlaybackInfo was in flight. The
                            // server may already have opened its live stream, so release it with
                            // the ids the late answer carries.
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
                        val kind = SplitGameStreamPolicy.streamKind(source, allowTranscoding)
                        if (source == null || kind == SplitGameStreamPolicy.StreamKind.UNAVAILABLE) {
                            val failure =
                                SplitGameStreamPolicy.failureFor(kind, allowTranscoding, source)
                            failTile(session, failure.toWallFailure())
                            return@launch
                        }
                        val url =
                            withContext(WholphinDispatchers.IO) {
                                when (kind) {
                                    SplitGameStreamPolicy.StreamKind.DIRECT_PLAY -> {
                                        // A remote source is fetched from its own address first,
                                        // the same way the full-screen player does it.
                                        if (source.isRemote && !source.path.isNullOrBlank()) {
                                            source.path
                                        } else {
                                            api.videosApi.getVideoStreamUrl(
                                                itemId = game.channelId,
                                                mediaSourceId = source.id,
                                                liveStreamId = source.liveStreamId,
                                                static = true,
                                                tag = source.eTag,
                                                playSessionId = response.playSessionId,
                                            )
                                        }
                                    }

                                    SplitGameStreamPolicy.StreamKind.DIRECT_STREAM,
                                    SplitGameStreamPolicy.StreamKind.TRANSCODE,
                                    -> {
                                        source.transcodingUrl
                                            ?.takeIf { it.isNotBlank() }
                                            ?.let(api::createUrl)
                                    }

                                    SplitGameStreamPolicy.StreamKind.UNAVAILABLE -> null
                                }
                            }
                        if (!isCurrent(session)) return@launch
                        if (url.isNullOrBlank()) {
                            val failure =
                                SplitGameStreamPolicy.failureFor(
                                    SplitGameStreamPolicy.StreamKind.UNAVAILABLE,
                                    allowTranscoding,
                                    source,
                                )
                            failTile(session, failure.toWallFailure())
                            return@launch
                        }
                        session.playMethod = SplitGameStreamPolicy.toPlayMethod(kind)
                        val builder =
                            MediaItem
                                .Builder()
                                .setMediaId(game.channelId.toString())
                                .setUri(Uri.parse(url))
                        if (url.contains(".m3u8", ignoreCase = true) ||
                            source.container == Codec.Container.HLS
                        ) {
                            builder.setMimeType(MimeTypes.APPLICATION_M3U8)
                        }
                        val mediaItem = builder.build()
                        withContext(WholphinDispatchers.Main) {
                            if (!isCurrent(session)) return@withContext
                            val player = playerFactory.createStandaloneVideoPlayer()
                            session.player = player
                            updateTile(game.channelId) { it.copy(player = player) }
                            player.addListener(session)
                            player.setMediaItem(mediaItem)
                            player.volume =
                                if (_state.value.focusedChannelId == game.channelId) 1f else 0f
                            player.prepare()
                            player.play()
                        }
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

        /** Sound follows the highlighted tile; the other tiles stay muted. */
        fun focusTile(channelId: UUID) {
            val current = _state.value
            if (current.tiles.none { it.channelId == channelId }) return
            if (current.focusedChannelId != channelId) {
                _state.update { it.copy(focusedChannelId = channelId) }
            }
            rememberedFocus = channelId
            applyVolumes(channelId)
        }

        /** Retry a failed tile in place, with a fresh stream and a fresh retry count. */
        fun retryTile(channelId: UUID) {
            val tile = _state.value.tiles.firstOrNull { it.channelId == channelId } ?: return
            if (tile.status !is TileStatus.Failed) return
            val game = selectedGames.firstOrNull { it.channelId == channelId } ?: return
            sessions[channelId]?.let { cancelSession(it) }
            updateTile(channelId) {
                it.copy(status = TileStatus.Connecting, player = null, retrying = false)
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
            val newGame =
                availableSportsGames.firstOrNull { it.channelId == newChannelId } ?: return
            val currentTiles = _state.value.tiles
            if (currentTiles.none { it.channelId == slotChannelId }) return
            val updated = SplitGamesPlanner.swap(selectedGames, slotChannelId, newGame)
            if (updated == selectedGames) return
            selectedGames = updated
            rememberedSelection = updated.map { it.channelId }
            rememberedFocus = newChannelId

            val alreadyOnWall = currentTiles.any { it.channelId == newChannelId }
            if (alreadyOnWall) {
                val byChannel = currentTiles.associateBy { it.channelId }
                val reordered = updated.mapNotNull { byChannel[it.channelId] }
                if (reordered.size == currentTiles.size) {
                    _state.update { it.copy(tiles = reordered, focusedChannelId = newChannelId) }
                    applyVolumes(newChannelId)
                    return
                }
            }

            val slotIndex = currentTiles.indexOfFirst { it.channelId == slotChannelId }
            if (slotIndex < 0) return
            sessions[slotChannelId]?.let { cancelSession(it) }
            val replacement = newGame.toWallTile()
            val newTiles = currentTiles.toMutableList().also { it[slotIndex] = replacement }
            _state.update { it.copy(tiles = newTiles, focusedChannelId = newChannelId) }
            applyVolumes(newChannelId)
            startTile(newGame)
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
            releaseAllSessions()
            releaseScreenKeepOn()
            selectedGames = emptyList()
            _state.value =
                WallState(
                    loading = true,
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
            releaseAllSessions()
            releaseScreenKeepOn()
            selectedGames = emptyList()
            // Keep the loading state so returning to the wall shows the spinner for the frame
            // before [load] runs, not a false "no live games" empty page.
            _state.value = WallState(loading = true)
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
                    player.volume = if (channelId == focusedChannelId) 1f else 0f
                }.onFailure { ex ->
                    Timber.v("Could not set wall tile volume: %s", ex.javaClass.simpleName)
                }
            }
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
            releasePlayer(session)
            reportSessionStopped(session)
        }

        /** Stop a session because its stream failed; the player is released, the job is not. */
        private fun failTile(
            session: TileSession,
            reason: WallFailure,
        ) {
            if (!isCurrent(session)) return
            session.closed = true
            sessions.remove(session.channelId)
            session.retryJob?.cancel()
            session.retryJob = null
            releasePlayer(session)
            reportSessionStopped(session)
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

        private fun LiveSportsService.SportsGame.toWallTile(): WallTile =
            WallTile(
                channelId = channelId,
                title = title,
                channelName = channelName,
                channelNumber = channelNumber,
                start = start,
                end = end,
            )

        private companion object {
            const val LIVE_RETRY_DELAY_MS = 1_500L
            const val MAX_CAUSE_DEPTH = 16
        }
    }
