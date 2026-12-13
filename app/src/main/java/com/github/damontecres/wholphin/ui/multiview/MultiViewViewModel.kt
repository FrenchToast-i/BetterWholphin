package com.github.damontecres.wholphin.ui.multiview

import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.ExoPlayer
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.services.DeviceProfileService
import com.github.damontecres.wholphin.services.LiveSportsPick
import com.github.damontecres.wholphin.services.LiveSportsService
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.PlayerFactory
import com.github.damontecres.wholphin.services.ScreensaverService
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.util.WholphinDispatchers
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.mediaInfoApi
import org.jellyfin.sdk.api.client.extensions.videosApi
import org.jellyfin.sdk.model.api.PlaybackInfoDto
import timber.log.Timber
import java.time.LocalDateTime
import java.util.UUID
import javax.inject.Inject

/**
 * The game wall: four channels at once.
 *
 * Each tile is its own player, muted except the tile the viewer is on. The players are built from
 * the server's own PlaybackInfo answer, so the wall uses the same transcoding rules as the main
 * player; the only difference is a low bitrate ceiling, because four pictures are four times the
 * work and no one is watching a tile for its detail.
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
        data class WallTile(
            val channelId: UUID,
            val title: String,
            val channelName: String?,
            val player: ExoPlayer?,
            val failed: Boolean,
        )

        data class WallState(
            val loading: Boolean = true,
            val tiles: List<WallTile> = emptyList(),
            val message: String? = null,
        )

        private val _state = MutableStateFlow(WallState())
        val state: StateFlow<WallState> = _state.asStateFlow()

        private val players = mutableMapOf<UUID, ExoPlayer>()
        private var loading = false

        fun load() {
            if (loading || _state.value.tiles.isNotEmpty()) return
            loading = true
            _state.value = WallState(loading = true)
            viewModelScope.launch {
                try {
                    val snapshot = liveSportsService.refresh()
                    val now = LocalDateTime.now()
                    val games = LiveSportsPick.wall(snapshot.games, now, limit = 4)
                    if (games.size < 2) {
                        _state.value =
                            WallState(
                                loading = false,
                                message = "Two live games are needed for the wall",
                            )
                        return@launch
                    }
                    val appPreferences = preferences.data.first()
                    val tiles =
                        supervisorScope {
                            games
                                .map { game ->
                                    async {
                                        val player = runCatching { createTilePlayer(game.channelId, appPreferences) }.getOrNull()
                                        if (player != null) players[game.channelId] = player
                                        WallTile(
                                            channelId = game.channelId,
                                            title = game.title,
                                            channelName = game.channelName,
                                            player = player,
                                            failed = player == null,
                                        )
                                    }
                                }.awaitAll()
                        }
                    _state.value = WallState(loading = false, tiles = tiles)
                    players.values.forEachIndexed { index, player -> player.volume = if (index == 0) 1f else 0f }
                    // Four live pictures are playback: the screensaver must not dim them.
                    screensaverService.keepScreenOn(true)
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w("Could not build the game wall: %s", ex.javaClass.simpleName)
                    _state.value = WallState(loading = false, message = "Could not load the games")
                } finally {
                    loading = false
                }
            }
        }

        private suspend fun createTilePlayer(
            channelId: UUID,
            appPreferences: AppPreferences,
        ): ExoPlayer {
            val url =
                withContext(WholphinDispatchers.IO) {
                    val response by
                        api.mediaInfoApi.getPostedPlaybackInfo(
                            channelId,
                            PlaybackInfoDto(
                                deviceProfile =
                                    deviceProfileService.getOrCreateDeviceProfile(
                                        appPreferences,
                                        serverRepository.currentServer?.serverVersion,
                                    ),
                                maxStreamingBitrate = WALL_BITRATE,
                                enableDirectPlay = false,
                                enableDirectStream = false,
                                allowVideoStreamCopy = false,
                                allowAudioStreamCopy = false,
                                enableTranscoding = true,
                                autoOpenLiveStream = true,
                            ),
                        )
                    val source = response.mediaSources.firstOrNull() ?: error("No media source")
                    source.transcodingUrl?.let(api::createUrl)
                        ?: api.videosApi.getVideoStreamUrl(
                            itemId = channelId,
                            mediaSourceId = source.id,
                            liveStreamId = source.liveStreamId,
                            static = true,
                            tag = source.eTag,
                            playSessionId = response.playSessionId,
                        )
                }
            return withContext(WholphinDispatchers.Main) {
                val player = playerFactory.createStandaloneVideoPlayer()
                val builder =
                    MediaItem
                        .Builder()
                        .setMediaId(channelId.toString())
                        .setUri(Uri.parse(url))
                if (url.contains(".m3u8", ignoreCase = true)) {
                    builder.setMimeType(MimeTypes.APPLICATION_M3U8)
                }
                player.setMediaItem(builder.build())
                player.prepare()
                player.play()
                player.volume = 0f
                player
            }
        }

        fun setAudio(channelId: UUID) {
            players.forEach { (id, player) -> player.volume = if (id == channelId) 1f else 0f }
        }

        fun openFullscreen(channelId: UUID) {
            releasePlayers()
            navigationManager.navigateTo(Destination.Playback(channelId, 0L))
        }

        fun release() {
            releasePlayers()
            // Clear the tiles as well as the players. The page releases on stop and on dispose;
            // leaving the tiles in place made load() return early and the wall came back black
            // after fullscreen or a trip to the television's home screen.
            _state.value = WallState(loading = false)
        }

        private fun releasePlayers() {
            screensaverService.keepScreenOn(false)
            players.values.forEach { player ->
                runCatching {
                    player.stop()
                    player.release()
                }
            }
            players.clear()
        }

        override fun onCleared() {
            releasePlayers()
            super.onCleared()
        }

        private companion object {
            /** Four pictures share the household's uplink and the server's encoder. */
            const val WALL_BITRATE = 3_000_000
        }
    }
