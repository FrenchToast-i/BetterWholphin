package com.github.damontecres.wholphin.ui.playback

import android.content.Context
import android.media.MediaCodecList
import android.os.Build
import android.os.SystemClock
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.annotation.VisibleForTesting
import androidx.compose.ui.unit.Density
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.Format
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.DecoderCounters
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.session.MediaSession
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.size.Size
import com.github.damontecres.wholphin.data.ItemPlaybackDao
import com.github.damontecres.wholphin.data.ItemPlaybackRepository
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.Chapter
import com.github.damontecres.wholphin.data.model.Playlist
import com.github.damontecres.wholphin.data.model.PlaylistItem
import com.github.damontecres.wholphin.data.model.WatchParty
import com.github.damontecres.wholphin.data.model.WatchPartyAction
import com.github.damontecres.wholphin.data.model.WatchPartyEvent
import com.github.damontecres.wholphin.data.model.WatchPartyJoin
import com.github.damontecres.wholphin.data.model.SeriesTrackChoiceType
import com.github.damontecres.wholphin.data.model.TrackIndex
import com.github.damontecres.wholphin.mpv.MpvPlayer
import com.github.damontecres.wholphin.preferences.AppPreference
import com.github.damontecres.wholphin.preferences.PlayerBackend
import com.github.damontecres.wholphin.preferences.ShowNextUpWhen
import com.github.damontecres.wholphin.preferences.SkipSegmentBehavior
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.preferences.enabled
import com.github.damontecres.wholphin.services.DatePlayedService
import com.github.damontecres.wholphin.services.EndPicksService
import com.github.damontecres.wholphin.services.DeviceProfileService
import com.github.damontecres.wholphin.services.ImageUrlService
import com.github.damontecres.wholphin.services.LiveStreamWarmup
import com.github.damontecres.wholphin.services.LiveTvService
import com.github.damontecres.wholphin.services.MusicService
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.PlayerFactory
import com.github.damontecres.wholphin.services.PlaylistCreationResult
import com.github.damontecres.wholphin.services.PlaylistCreator
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.services.PlaybackNetworkGateway
import com.github.damontecres.wholphin.services.pbs.PbsPlayback
import com.github.damontecres.wholphin.services.StreamServerService
import com.github.damontecres.wholphin.services.RefreshRateService
import com.github.damontecres.wholphin.services.ScreensaverService
import com.github.damontecres.wholphin.services.SleepTimerPlan
import com.github.damontecres.wholphin.services.STREAM_CODENAMES
import com.github.damontecres.wholphin.services.StreamChoiceService
import com.github.damontecres.wholphin.services.StreamResult
import com.github.damontecres.wholphin.services.streamTitleKey
import com.github.damontecres.wholphin.services.getPreferredLanguage
import com.github.damontecres.wholphin.services.UNLIMITED_BITRATE
import com.github.damontecres.wholphin.services.UserPreferencesService
import com.github.damontecres.wholphin.ui.formatBitrate
import com.github.damontecres.wholphin.ui.gt
import com.github.damontecres.wholphin.ui.isNotNullOrBlank
import com.github.damontecres.wholphin.ui.launchDefault
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.onMain
import com.github.damontecres.wholphin.ui.preferences.subtitle.SubtitleSettings.applyToMpv
import com.github.damontecres.wholphin.ui.seekBack
import com.github.damontecres.wholphin.ui.seekForward
import com.github.damontecres.wholphin.ui.showToast
import com.github.damontecres.wholphin.util.ExceptionHandler
import com.github.damontecres.wholphin.util.LoadingState
import com.github.damontecres.wholphin.services.WatchPartyService
import com.github.damontecres.wholphin.util.PlaybackItemState
import com.github.damontecres.wholphin.util.TrackActivityPlaybackListener
import com.github.damontecres.wholphin.util.WatchPartyProtocol
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.checkForSupport
import com.github.damontecres.wholphin.util.mpv.mpvDeviceProfile
import com.github.damontecres.wholphin.util.profile.Codec
import com.github.damontecres.wholphin.util.subtitleMimeTypes
import com.github.damontecres.wholphin.util.supportItemKinds
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.exception.InvalidStatusException
import org.jellyfin.sdk.api.client.extensions.liveTvApi
import org.jellyfin.sdk.api.client.extensions.mediaInfoApi
import org.jellyfin.sdk.api.client.extensions.mediaSegmentsApi
import org.jellyfin.sdk.api.client.extensions.sessionApi
import org.jellyfin.sdk.api.client.extensions.trickplayApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.api.client.extensions.videosApi
import org.jellyfin.sdk.api.sockets.subscribe
import org.jellyfin.sdk.model.DeviceInfo
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.request.GetLiveTvChannelsRequest
import org.jellyfin.sdk.model.api.GetProgramsDto
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.MediaSegmentType
import org.jellyfin.sdk.model.api.MediaProtocol
import org.jellyfin.sdk.model.api.MediaSourceInfo
import org.jellyfin.sdk.model.api.MediaSourceType
import org.jellyfin.sdk.model.api.MediaStreamProtocol
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.api.MediaType
import org.jellyfin.sdk.model.api.PlayMethod
import org.jellyfin.sdk.model.api.PlaybackInfoDto
import org.jellyfin.sdk.model.api.PlaybackInfoResponse
import org.jellyfin.sdk.model.api.PlaystateCommand
import org.jellyfin.sdk.model.api.PlaystateMessage
import org.jellyfin.sdk.model.api.PlaystateRequest
import org.jellyfin.sdk.model.api.TrickplayInfo
import org.jellyfin.sdk.model.api.VideoRange
import org.jellyfin.sdk.model.api.VideoRangeType
import org.jellyfin.sdk.model.extensions.inWholeTicks
import org.jellyfin.sdk.model.extensions.ticks
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import timber.log.Timber
import java.time.LocalDateTime
import java.util.Date
import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** How often the party follower compares the transport with the room. */
private const val PARTY_TICK_MS = 700L

/**
 * How far a pause/unpause position may differ before the player is corrected.
 *
 * Four seconds is deliberate: landing on the exact frame when the group resumes is worse than
 * starting naturally when the two clients are already within a few seconds of each other.
 */
private const val PARTY_POSITION_TOLERANCE_MS = 4_000L

/**
 * How far the local position may drift from the clock before it counts as the viewer seeking.
 *
 * A jump of more than two seconds cannot be playback (which advances in real time), but a slow
 * frame or a buffering stall easily costs less than one, so this never fires on its own.
 */
private const val PARTY_SEEK_TOLERANCE_MS = 2_000L

/**
 * How long to wait before asking a channel to start again.
 *
 * A remuxed or transcoded channel answers 5xx until the server's encoder has produced its first
 * segment; that is a second of startup, not a missing game.
 */
private const val LIVE_RETRY_DELAY_MS = 1_500L

/**
 * How often a streamed title asks whether the library has its copy yet.
 *
 * Short enough that the hand-over lands within a few seconds of the file being playable, and
 * still only two Seerr reads a minute.
 */
private const val STREAM_LIBRARY_POLL_MS = 15_000L

/** How long a hand-over may wait for the library's copy to open before going back to the stream. */
private const val STREAM_HANDOVER_GRACE_MS = 15_000L

/** How many live games the switcher asks the guide for. A dozen is a full Sunday. */
private const val LIVE_GAMES_LIMIT = 40

/** How far ahead the switcher looks for a game that has just started its pre-game show. */
private const val LIVE_GAMES_AHEAD_HOURS = 4L

/**
 * This [ViewModel] is responsible for playing media including moving through playlists (including next up episodes)
 */
@HiltViewModel(assistedFactory = PlaybackViewModel.Factory::class)
@OptIn(markerClass = [UnstableApi::class])
class PlaybackViewModel
    @AssistedInject
    constructor(
        @param:ApplicationContext internal val context: Context,
        internal val api: ApiClient,
        val navigationManager: NavigationManager,
        private val playlistCreator: PlaylistCreator,
        private val endPicksService: EndPicksService,
        private val itemPlaybackDao: ItemPlaybackDao,
        internal val serverRepository: ServerRepository,
        internal val itemPlaybackRepository: ItemPlaybackRepository,
        private val playerFactory: PlayerFactory,
        private val datePlayedService: DatePlayedService,
        private val deviceInfo: DeviceInfo,
        private val deviceProfileService: DeviceProfileService,
        private val refreshRateService: RefreshRateService,
        val streamChoiceService: StreamChoiceService,
        private val userPreferencesService: UserPreferencesService,
        private val imageUrlService: ImageUrlService,
        private val screensaverService: ScreensaverService,
        private val musicService: MusicService,
        private val liveTvService: LiveTvService,
        private val liveStreamWarmup: LiveStreamWarmup,
        private val watchPartyService: WatchPartyService,
        private val streamUpgradeService: StreamUpgradeService,
        private val streamServerService: StreamServerService,
        private val pbsLibraryMatcher: com.github.damontecres.wholphin.ui.kids.PbsLibraryMatcher,
        @Assisted private val destination: Destination,
    ) : ViewModel(),
        Player.Listener,
        AnalyticsListener {
        @AssistedFactory
        interface Factory {
            fun create(destination: Destination): PlaybackViewModel
        }

        val currentPlayer = MutableStateFlow<PlayerInstance?>(null)

        /** The party this session is in, if any; the deck shows it while the controls are up. */
        val watchParty = watchPartyService.party

        /** A guest's title to open, from the group's queue. The page consumes it. */
        val watchPartyJoinTarget = watchPartyService.joinTarget

        internal lateinit var player: Player

        private var mediaSession: MediaSession? = null

        /** The display-mode switch for the current stream, which must never hold up the picture. */
        private var displayModeJob: Job? = null

        private var endPicksJob: Job? = null

        // Mutex & Job for changing playlist index
        private val playlistMutex = Mutex()
        private var playlistJob: Job? = null

        val controllerViewState =
            ControllerViewState(
                AppPreference.ControllerTimeout.defaultValue,
                true,
            )

        private val _state = MutableStateFlow(PlaybackState())
        val state: StateFlow<PlaybackState> = _state

        internal lateinit var preferences: UserPreferences
        internal lateinit var itemId: UUID
        internal lateinit var currentItem: PlaylistItem
        internal var forceTranscoding: Boolean = false
        /** The provider URL behind the current live channel, when Jellyfin supplied one. */
        private var liveDirectUrl: String? = null

        /** Attempts already spent on this channel's not-yet-ready stream. */
        private var liveStreamRetries: Int = 0

        /** Failures that mean a live channel's own stream could not be reached at all. */
        private val liveConnectionErrors =
            setOf(
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            )

        /** When the current title was started, used to tell a failed open from a finished film. */
        private var playbackStartedAtMs: Long = 0L

        /** Transcoding needs the global switch or an explicit per-title override. */
        private val transcodingAllowed: Boolean
            get() =
                this::preferences.isInitialized &&
                    PlaybackSourcePolicy.allowsTranscoding(
                        forceTranscoding,
                        preferences.appPreferences.playbackPreferences.allowTranscoding,
                    )
        private var activityListener: TrackActivityPlaybackListener? = null
        private var trackChangeListener: TracksChangedListener? = null

        /** Player listener for a live provider stream's own text tracks (Jellysports captions). */
        private var liveCaptionListener: Player.Listener? = null
        private var liveCaptionTracks: List<LiveCaptionTrack> = emptyList()

        /** True once the viewer chose or turned off captions on this channel tune. */
        private var liveCaptionsChosenByViewer: Boolean = false
        private val jobs = mutableListOf<Job>()
        private var subscribeJob: Job? = null

        private val isPlaylist = destination is Destination.PlaybackList

        val subtitleSearchState = MutableStateFlow(SubtitleSearchState())

        /**
         * A running sleep timer, or null when there is none.
         *
         * Deliberately in the ViewModel rather than in the overlay: the controls hide themselves
         * after a few seconds and the overlay leaves the composition for the queue and chapter
         * decks, so a timer owned by the UI would quietly stop counting in exactly the moment it is
         * needed. This outlives all of them and is cancelled with the playback session.
         */
        val sleepTimer = MutableStateFlow<SleepTimerState?>(null)
        private var sleepTimerJob: Job? = null

        /**
         * True while the timer is stopping playback itself, so the end-of-media handler does not
         * also open the next-up card or pop the page. Two paths popping means two pages.
         */
        private var stoppingForSleepTimer = false

        val currentUserDto = serverRepository.currentUserDtoFlow

        /**
         * A requested title playing from the personal stream server, if this is one.
         *
         * Null for every ordinary session, which is what keeps the library's own playback path
         * untouched: the stream branch is entered only when the destination says so.
         */
        private val streamDestination: Destination.PlaybackStream? =
            destination as? Destination.PlaybackStream

        /** The handle this session holds on the player's network while the stream is on screen. */
        private var streamToken: Long? = null

        /** The source on screen out of the ranked list, and its own headers. */
        private var streamSource: StreamResult.Playable.Source? = null

        /** The ranked sources in the order the picker chose, best first. */
        private var streamSources: List<StreamResult.Playable.Source> = emptyList()

        /** Index into [streamSources] that is playing now. */
        private var streamSourceIndex = 0

        /** True once the current source reported that it actually started playing. */
        private var streamPlayedRecorded = false

        /** The library item the stream started on, so the hand-over knows when it has a new one. */
        private var streamEpisodeId: UUID? = null

        /** The library copy found for this stream, film or episode, once one is known. */
        private var libraryCopyId: UUID? = null

        /** Whether this session should hand over to the library copy when it lands. */
        private var followLibraryEnabled: Boolean = false

        /** True from the moment a hand-over starts, so it is made exactly once. */
        private var switchingToLibrary = false

        /** Where the stream was when the hand-over began, so a failed copy can resume there. */
        private var handoverPositionMs = 0L

        /** True once the library's copy is open and ready; a failed open goes back to the stream. */
        private var handoverReady = false

        /** The poll that asks whether the library has its copy yet. */
        private var streamUpgradeJob: Job? = null

        @VisibleForTesting
        val initJob: Job

        init {
            watchPartyService.notePlaybackSessionStart()
            // A party is followed from the same ViewModel that owns the player: the controls can
            // hide, the overlay can leave the composition, and the group's commands still have to
            // reach the transport.
            viewModelScope.launch {
                watchPartyService.actions.collect { action -> applyPartyAction(action) }
            }
            viewModelScope.launch {
                watchPartyService.events.collect { event -> showPartyEvent(event) }
            }
            viewModelScope.launch { followParty() }
            initJob =
                viewModelScope.launchIO {
                    addCloseable {
                        screensaverService.keepScreenOn(false)
                        disconnectPlayer()
                    }
                    init()
                }
        }

        /**
         * Start a timer for [minutes], or clear it with null.
         *
         * The countdown is wall-clock, not playback time: a viewer who pauses to answer the door
         * should not get their evening back, and the last [SleepTimerPlan.FADE_SECONDS] ramp the
         * volume down so the television does not fall silent mid-sentence.
         */
        fun setSleepTimer(minutes: Int?) {
            sleepTimerJob?.cancel()
            sleepTimerJob = null
            restoreVolume()
            if (minutes == null || minutes <= 0) {
                sleepTimer.value = null
                return
            }
            sleepTimerJob =
                viewModelScope.launch {
                    val total = minutes * 60
                    sleepTimer.value = SleepTimerState(minutes, total)
                    var remaining = total
                    while (remaining > 0 && isActive) {
                        delay(1_000)
                        remaining--
                        if (this@PlaybackViewModel::player.isInitialized) {
                            // A backend that cannot fade must not take the session down with it.
                            runCatching { player.volume = SleepTimerPlan.fadeVolume(remaining) }
                        }
                        sleepTimer.value = SleepTimerState(minutes, remaining)
                    }
                    if (!isActive) return@launch
                    stopForSleepTimer()
                }
        }

        private suspend fun stopForSleepTimer() {
            stoppingForSleepTimer = true
            if (this@PlaybackViewModel::player.isInitialized) {
                // Stop, then leave, rather than pausing in place: a paused frame at bedtime keeps
                // the panel lit on a still, and it would sit under the next-up card waiting to
                // auto-play another episode at 3 AM. Leaving returns the viewer to the page with
                // its Resume button, which is where they were.
                runCatching {
                    player.volume = 1f
                    player.stop()
                }
            }
            sleepTimer.value = null
            showToast(context, context.getString(R.string.sleep_timer_ended), Toast.LENGTH_LONG)
            navigationManager.goBack()
        }

        private fun restoreVolume() {
            if (this@PlaybackViewModel::player.isInitialized) {
                runCatching { player.volume = 1f }
            }
        }

        private fun disconnectPlayer() {
            if (this@PlaybackViewModel::player.isInitialized) {
                player.removeListener(this@PlaybackViewModel)
                (player as? ExoPlayer)?.removeAnalyticsListener(this@PlaybackViewModel)

                this@PlaybackViewModel.activityListener?.let {
                    it.release()
                    player.removeListener(it)
                }
                this@PlaybackViewModel.trackChangeListener?.let {
                    player.removeListener(it)
                }
                detachLiveCaptionListener()
                player.release()
                mediaSession?.release()
            }
            jobs.forEach { it.cancel() }
            displayModeJob?.cancel()
            displayModeJob = null
        }

        /**
         * Build the device profile while the item and the guide are still being fetched.
         *
         * Creating it probes every codec the device advertises, which on a cold start costs more
         * than a server round trip, and it used to run inside the tune between the channel press
         * and the stream request. mpv ignores the profile, so a forced mpv backend skips the work.
         */
        private fun warmDeviceProfile() {
            if (preferences.appPreferences.playbackPreferences.playerBackend == PlayerBackend.MPV) {
                return
            }
            viewModelScope.launchIO {
                runCatching {
                    deviceProfileService.getOrCreateDeviceProfile(
                        preferences.appPreferences,
                        serverRepository.currentServer?.serverVersion,
                    )
                }.onFailure { Timber.w(it, "Could not warm the device profile") }
            }
        }

        private suspend fun createPlayer(
            isHdr: Boolean,
            is4k: Boolean,
        ) {
            val softwareDecoding =
                !preferences.appPreferences.playbackPreferences.mpvOptions.enableHardwareDecoding
            val requestBackend =
                (destination as? Destination.Playback)?.backend
                    ?: preferences.appPreferences.playbackPreferences.playerBackend
            val playerBackend =
                when (requestBackend) {
                    PlayerBackend.UNRECOGNIZED,
                    PlayerBackend.EXO_PLAYER,
                    -> PlayerBackend.EXO_PLAYER

                    PlayerBackend.MPV -> PlayerBackend.MPV

                    PlayerBackend.PREFER_MPV -> if (isHdr || (is4k && softwareDecoding)) PlayerBackend.EXO_PLAYER else PlayerBackend.MPV

                    PlayerBackend.EXTERNAL_PLAYER -> throw IllegalStateException("Cannot use this for external playback")
                }

            Timber.d("Selected backend: %s", playerBackend)
            if (currentPlayer.value?.backend != playerBackend) {
                Timber.i("Switching player backend to %s", playerBackend)
                withContext(WholphinDispatchers.Main) {
                    disconnectPlayer()
                }

                val playerCreation =
                    playerFactory.createVideoPlayer(
                        playerBackend,
                        preferences.appPreferences,
                    )
                this.player = playerCreation.player
                currentPlayer.update {
                    PlayerInstance(playerCreation.player, playerBackend, playerCreation.assHandler)
                }
                configurePlayer()
            }
        }

        /**
         * Whether the picture is the personal server's stream rather than the library's copy.
         *
         * False from the moment a hand-over starts, because the library's request path takes over
         * and the stream's own switches (audio, subtitles, bitrate) have nothing left to act on.
         */
        private fun isStreamingSource(): Boolean = streamDestination != null && !switchingToLibrary

        private fun configurePlayer() {
            player.addListener(this)
            (player as? ExoPlayer)?.addAnalyticsListener(this)
            subscribeToWebSocket()
            jobs.add(listenForTranscodeReason())
            val sessionPlayer =
                MediaSessionPlayer(
                    player,
                    preferences.appPreferences.playbackPreferences,
                )
            mediaSession = playerFactory.createMediaSession(sessionPlayer)
        }

        /**
         * Initialize from the UI to start playback
         */
        private suspend fun init() {
            musicService.stop()
            this.preferences = userPreferencesService.getCurrent()
            val maxBitrate =
                preferences.appPreferences.playbackPreferences.maxBitrate
                    .takeIf { it > 0 } ?: AppPreference.DEFAULT_BITRATE
            _state.update {
                it.copy(
                    nextUp = null,
                    maxBitrate = maxBitrate,
                )
            }
            // Building the profile probes every codec on the device, which on a cold start costs
            // more than the item request. It is cached, so starting it here means the tune that
            // follows finds it ready instead of paying for it between the press and the stream.
            warmDeviceProfile()
            if (preferences.appPreferences.playbackPreferences.refreshRateSwitching) {
                addCloseable { refreshRateService.resetRefreshRate() }
            }
            controllerViewState.hideMilliseconds =
                preferences.appPreferences.playbackPreferences.controllerTimeoutMs
            if (streamDestination != null) {
                // The stream is not a library item: it is opened straight from the URL the
                // personal server answered with, and the shell's request for a copy of it in
                // the library is already on its way, so playback watches for the copy instead.
                warmDeviceProfile()
                playStream(streamDestination)
                return
            }
            this.forceTranscoding =
                (destination as? Destination.Playback)?.forceTranscoding ?: false
            val positionMs: Long
            val forceTranscoding: Boolean

            val itemId =
                when (val d = destination) {
                    is Destination.Playback -> {
                        positionMs = d.positionMs
                        forceTranscoding = d.forceTranscoding
                        d.itemId
                    }

                    is Destination.PlaybackList -> {
                        positionMs = 0
                        forceTranscoding = false
                        d.itemId
                    }

                    else -> {
                        throw IllegalArgumentException("Destination not supported: $destination")
                    }
                }
            this.itemId = itemId
            val queriedItem = api.userLibraryApi.getItem(itemId).content
            val playlistItem =
                if (queriedItem.type.playable) {
                    PlaylistItem.Media(BaseItem(queriedItem, false))
                } else {
                    val playlistResult =
                        if (destination is Destination.PlaybackList) {
                            playlistCreator.createFrom(
                                item = queriedItem,
                                startIndex = destination.startIndex ?: 0,
                                sortAndDirection = destination.sortAndDirection,
                                shuffled = destination.shuffle,
                                recursive = destination.recursive,
                                filter = destination.filter,
                            )
                        } else {
                            val shuffled =
                                if (destination is Destination.Playback) {
                                    destination.shuffle
                                } else {
                                    false
                                }
                            // Try to create a playlist
                            playlistCreator.createFrom(
                                item = queriedItem,
                                recursive = true,
                                shuffled = shuffled,
                            )
                        }
                    when (val r = playlistResult) {
                        is PlaylistCreationResult.Error -> {
                            _state.update { it.copy(loading = LoadingState.Error(r.message, r.ex)) }
                            return
                        }

                        is PlaylistCreationResult.Success -> {
                            if (r.playlist.items.isEmpty()) {
                                showToast(context, "Playlist is empty", Toast.LENGTH_SHORT)
                                navigationManager.goBack()
                                return
                            }
                            _state.update {
                                it.copy(playlist = r.playlist)
                            }
                            r.playlist.items.first()
                        }
                    }
                }

            viewModelScope.launch(ExceptionHandler()) { controllerViewState.observe() }

            val intros =
                // If not resuming playback & cinema mode is enabled, get potential intros
                if (
                    PlaybackSourcePolicy.wantsIntros(
                        queriedItem.type,
                        positionMs,
                        preferences.appPreferences.playbackPreferences.cinemaMode,
                    )
                ) {
                    api.userLibraryApi
                        .getIntros(
                            itemId = playlistItem.id,
                            userId = serverRepository.currentUser?.id,
                        ).content.items
                        .map {
                            PlaylistItem.Intro(BaseItem(it))
                        }
                } else {
                    emptyList()
                }
            val firstItem =
                if (intros.isNotEmpty()) {
                    Timber.v("Got %s intros", intros.size)
                    _state.update {
                        it.copy(playlist = Playlist(intros + it.playlist.items))
                    }
                    intros.first()
                } else {
                    playlistItem
                }

            val played =
                try {
                    play(
                        firstItem,
                        positionMs,
                        forceTranscoding,
                    )
                } catch (ex: InvalidStatusException) {
                    // A live channel whose stream does not exist yet is a normal state, not a
                    // failure: a sports tuner lists a game days before it starts serving it, so
                    // the channel is real and the picture is not. Left unhandled this leaves the
                    // page on its spinner forever, which reads as a crash.
                    if (firstItem.item.type == BaseItemKind.TV_CHANNEL && ex.status == 404) {
                        showToast(
                            context,
                            context.getString(R.string.live_tv_channel_not_streaming),
                            Toast.LENGTH_LONG,
                        )
                        navigationManager.goBack()
                        return
                    }
                    throw ex
                }
            if (!played) {
                playNextUp()
            }

            if (!isPlaylist && queriedItem.type != BaseItemKind.TV_CHANNEL) {
                val result = playlistCreator.createFrom(queriedItem)
                if (result is PlaylistCreationResult.Success && result.playlist.items.isNotEmpty()) {
                    _state.update {
                        it.copy(
                            playlist = Playlist(it.playlist.items + result.playlist.items),
                        )
                    }
                }
            }
        }

        /**
         * Play a requested title from the personal stream server.
         *
         * The URL is played as it was given. It is not logged and not written to the continuity
         * store (a player is not a place), and the player's network is told this host while the
         * stream owns the screen so no request to it carries the library's credential.
         *
         * @param startPositionMs where to begin, for a stream resumed after a failed hand-over.
         * @param follow whether to keep watching for the library's copy; false when resuming,
         * because the copy was just found unplayable and the next poll is left to a later session.
         */
        /**
         * The source's own headers, when it named any.
         *
         * A requested title's source can need a header of its own (the server hands one out with
         * each source). It travels in [Destination.PlaybackStream.headers] as `name=value` for
         * the first source and, for the rest, as [Destination.PlaybackStream.fallbackUrls]' own
         * index in [Source.urls]. It is sent only to that source's URL, by media3 itself.
         */
        private fun streamHeaders(
            d: Destination.PlaybackStream,
            headers: List<Pair<String, String>>,
        ): MediaItem.RequestMetadata? =
            requestHeaders(headers)

        private fun requestHeaders(headers: List<Pair<String, String>>): MediaItem.RequestMetadata? =
            if (headers.isEmpty()) {
                null
            } else {
                MediaItem.RequestMetadata
                    .Builder()
                    .setExtras(
                        Bundle().apply {
                            putStringArray(
                                "androidx.media3.exoplayer.Renderer.requestHeaders",
                                headers.map { (name, value) -> "$name=$value" }.toTypedArray(),
                            )
                        },
                    ).build()
            }

        /**
         * The sources a stream destination lists, the first one first.
         *
         * The destination carries its first source's headers in [Destination.PlaybackStream.headers]
         * and the rest as plain URLs; this puts them back in the order the server gave.
         */
        private fun Destination.PlaybackStream.sources(): List<StreamResult.Playable.Source> {
            val pairs =
                headers
                    .mapNotNull { header ->
                        val name = header.substringBefore('=', missingDelimiterValue = "")
                        if (name.isBlank()) null else name to header.substringAfter('=')
                    }
            return listOf(
                StreamResult.Playable.Source(
                    url = url,
                    headers = pairs,
                    label = sourceLabels.getOrElse(0) { "" },
                    sourceKey = sourceKeys.getOrElse(0) { "" },
                ),
            ) + fallbackUrls.mapIndexed { index, fallback ->
                StreamResult.Playable.Source(
                    url = fallback,
                    label = sourceLabels.getOrElse(index + 1) { "" },
                    sourceKey = sourceKeys.getOrElse(index + 1) { "" },
                )
            }
        }

        /** The three best stream choices, codenamed alpha, bravo and charlie. */
        private fun streamOptions(
            sources: List<StreamResult.Playable.Source>,
            activeIndex: Int,
        ): List<StreamOption> =
            sources.take(STREAM_CODENAMES.size).mapIndexed { index, source ->
                StreamOption(
                    index = index,
                    codename = STREAM_CODENAMES[index],
                    label = source.label.ifBlank { "Stream ${index + 1}" },
                    active = index == activeIndex,
                )
            }

        /** The title key for learned stream hints, or null for a PBS video with no TMDB title. */
        private fun streamTitleKeyFor(d: Destination.PlaybackStream): String? =
            d.tmdbId?.let { streamTitleKey(it, d.season, d.episode) }

        private fun streamMediaItem(
            item: BaseItem,
            source: StreamResult.Playable.Source,
        ): MediaItem =
            MediaItem
                .Builder()
                .setMediaId(item.id.toString())
                .setMediaMetadata(item.toMediaMetadata(null))
                .setUri(source.url.toUri())
                .liveEdge()
                .apply {
                    // The server's playlists are HLS; a direct file is sniffed from its URL.
                    if (source.url.contains(".m3u8", ignoreCase = true)) {
                        setMimeType(MimeTypes.APPLICATION_M3U8)
                    }
                    requestHeaders(source.headers)?.let { setRequestMetadata(it) }
                }.build()

        /**
         * Switch to one of the ranked streams at the viewer's current place.
         *
         * The pick is remembered for this title and profile, so the next open starts on it.
         */
        fun selectStreamOption(index: Int) {
            val d = streamDestination ?: return
            if (switchingToLibrary || !this::player.isInitialized) return
            val sources = streamSources
            val source = sources.getOrNull(index) ?: return
            if (index == streamSourceIndex) return
            val item = runCatching { currentItem.item }.getOrNull() ?: return
            val position = runCatching { player.currentPosition }.getOrDefault(0L).coerceAtLeast(0L)
            streamSourceIndex = index
            streamSource = source
            streamPlayedRecorded = false
            streamTitleKeyFor(d)?.let { streamServerService.recordStreamChoice(it, source.sourceKey) }
            _state.update {
                it.copy(
                    streamOptions = streamOptions(sources, index),
                    activeStreamIndex = index,
                )
            }
            viewModelScope.launch(WholphinDispatchers.Main) {
                player.setMediaItem(streamMediaItem(item, source), position)
                player.prepare()
                player.play()
            }
        }

        private suspend fun playStream(
            d: Destination.PlaybackStream,
            startPositionMs: Long = 0L,
            follow: Boolean = true,
        ) {
            // A PBS video has no source list to re-resolve: navigation carried its address here,
            // and the origin it needs was already claimed by the Kids page. Asking for the
            // personal stream server's address instead failed every PBS video with a message
            // about a title that was never requested.
            val isPbs = d.pbsVideoId != null
            val base = PbsPlayback.streamBaseFor(d.pbsVideoId, if (isPbs) null else streamServerService.baseUrl())
            if (base == null && !isPbs) {
                _state.update {
                    it.copy(loading = LoadingState.Error(context.getString(R.string.tmdb_stream_unavailable)))
                }
                return
            }
            streamToken = base?.let(PlaybackNetworkGateway::beginStream)
            addCloseable {
                streamToken?.let(PlaybackNetworkGateway::endStream)
                streamToken = null
                streamUpgradeJob?.cancel()
            }
            // The library's metadata, when there is any yet: the page, its backdrop and its
            // controls are drawn from a real item, while the picture comes from the server.
            val libraryItem = streamLibraryItem(d)
            val item = libraryItem ?: streamPlaceholderItem(d)
            currentItem = PlaylistItem.Media(item)
            itemId = item.id
            libraryCopyId = libraryItem?.id
            streamEpisodeId = libraryItem?.id
            followLibraryEnabled = follow && d.followLibrary && d.tmdbId != null
            val sources = d.sources()
            val source = sources.firstOrNull()
            if (source == null) {
                _state.update {
                    it.copy(loading = LoadingState.Error(context.getString(R.string.tmdb_stream_unavailable)))
                }
                return
            }
            streamSources = sources
            streamSourceIndex = 0
            streamSource = source
            streamPlayedRecorded = false
            liveDirectUrl = source.url
            // A resumed stream keeps the player it already has: rebuilding it would cost the
            // whole setup again in the middle of a failed hand-over.
            createPlayer(false, false)
            // The session can be torn down while the library read above is in flight; there is
            // then no player to hand the stream to, and pretending otherwise used to crash.
            val backend = currentPlayer.value?.backend
            if (backend == null) {
                Timber.w("Stream started without a player, ignoring")
                return
            }
            val mediaItem = streamMediaItem(item, source)
            _state.update {
                it.copy(
                    loading = LoadingState.Success,
                    isLiveTv = false,
                    liveDirectSource = false,
                    liveDirectSourceAvailable = false,
                    streamOptions = streamOptions(sources, 0),
                    activeStreamIndex = 0,
                    currentPlayback =
                        CurrentPlayback(
                            item = item,
                            tracks = listOf(),
                            backend = backend,
                            playMethod = PlayMethod.DIRECT_PLAY,
                            playSessionId = null,
                            liveStreamId = null,
                            // A source carrying the stream server's URL, so anything that reads
                            // the session's source (the queue, the debug deck) describes the
                            // picture that is actually on screen. Its stream lists are empty on
                            // purpose: the server's tracks are not Jellyfin's to name or switch.
                            mediaSourceInfo = streamMediaSource(d, item),
                            audioIndex = TrackIndex.DISABLED,
                            subtitleIndex = TrackIndex.DISABLED,
                        ),
                )
            }
            playbackStartedAtMs = SystemClock.elapsedRealtime()
            withContext(WholphinDispatchers.Main) {
                player.setMediaItem(mediaItem)
                if (startPositionMs > 0L) player.seekTo(startPositionMs)
                player.prepare()
                player.play()
            }
            if (follow) followLibraryCopy(d)
        }

        /**
         * The session's view of the stream.
         *
         * The library item's own source when there is one — it names the title's run time and
         * tracks, which the overlay reads — and otherwise a bare remote source: a single URL
         * that is seen in one piece rather than a file the server can probe.
         */
        private fun streamMediaSource(
            d: Destination.PlaybackStream,
            item: BaseItem,
        ): MediaSourceInfo =
            item.data.mediaSources?.firstOrNull()
                ?: MediaSourceInfo(
                    protocol =
                        if (d.url.contains(".m3u8", ignoreCase = true)) {
                            MediaProtocol.HTTP
                        } else {
                            MediaProtocol.FILE
                        },
                    id = "stream",
                    path = d.url,
                    type = MediaSourceType.DEFAULT,
                    container = if (d.url.contains(".m3u8", ignoreCase = true)) "hls" else item.data.container,
                    size = null,
                    name = item.data.name,
                    isRemote = true,
                    eTag = null,
                    runTimeTicks = null,
                    readAtNativeFramerate = false,
                    ignoreDts = false,
                    ignoreIndex = false,
                    genPtsInput = false,
                    supportsTranscoding = false,
                    supportsDirectStream = false,
                    supportsDirectPlay = true,
                    isInfiniteStream = false,
                    requiresOpening = false,
                    requiresClosing = false,
                    requiresLooping = false,
                    supportsProbing = false,
                    transcodingSubProtocol = MediaStreamProtocol.HTTP,
                    hasSegments = false,
                )

        /**
         * The library's own metadata for the title being streamed.
         *
         * For a film that is the Jellyfin copy Seerr has already begun creating; for an episode
         * it is one episode of the show, found by season and number.
         */
        private suspend fun streamLibraryItem(d: Destination.PlaybackStream): BaseItem? =
            try {
                if (d.tmdbId == null) return libraryCopyForPbs(d)
                findLibraryItem(d)?.let { BaseItem(api.userLibraryApi.getItem(it).content) }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w("Could not load the library copy of a streamed title: %s", ex.javaClass.simpleName)
                null
            }

        /**
         * The library's episode for a PBS video, if the library has one.
         *
         * A PBS video is not a TMDB title, so there is nothing for Seerr to know about it: the
         * copy, when there is one, is found by the show and episode names in the library itself.
         */
        private suspend fun libraryCopyForPbs(d: Destination.PlaybackStream): BaseItem? =
            pbsLibraryMatcher.find(d.showTitle, d.title)?.let { BaseItem(api.userLibraryApi.getItem(it).content) }

        /** Where the library's file for this stream is, once there is one. */
        private suspend fun findLibraryItem(d: Destination.PlaybackStream): UUID? =
            streamUpgradeService
                .findLibraryItem(
                    tmdbId = d.tmdbId ?: return null,
                    isMovie = d.season == null && d.episode == null,
                    season = d.season,
                    episode = d.episode,
                ).also { if (it != null) libraryCopyId = it }

        /**
         * What the page draws when the library has nothing for this title yet.
         *
         * A requested film may have no Jellyfin item at all until the download creates one, but
         * the page still needs a title for its overlay, its media session and its notifications.
         * The item is in memory only: it is never written to the library or to the continuity
         * store.
         */
        private fun streamPlaceholderItem(d: Destination.PlaybackStream): BaseItem {
            val kind = if (d.season != null || d.episode != null) BaseItemKind.EPISODE else BaseItemKind.MOVIE
            val name =
                if (d.season != null && d.episode != null) {
                    "${d.title} · S${d.season}E${d.episode}"
                } else {
                    d.title
                }
            return BaseItem(
                BaseItemDto(
                    id = stableStreamId(d.tmdbId ?: 0, d.season, d.episode),
                    name = name,
                    type = kind,
                ),
            )
        }

        /**
         * Watch for the library copy and make the hand-over.
         *
         * The copy is found once when the stream starts (Seerr has usually created a stub by the
         * time a title is requested) and then re-checked once a minute while playing, because the
         * file landing is what makes it playable. The switch itself happens at 0:00 on the stream
         * (see [StreamUpgrade]): the library copy then begins exactly where the viewer is.
         */
        private fun followLibraryCopy(d: Destination.PlaybackStream) {
            // A PBS video is not in Seerr, so there is no copy to wait for.
            val tmdbId = d.tmdbId ?: return
            if (!d.followLibrary) return
            streamUpgradeJob =
                viewModelScope.launch(WholphinDispatchers.IO) {
                    while (isActive && !switchingToLibrary) {
                        delay(STREAM_LIBRARY_POLL_MS)
                        // The Seerr read is the one that costs a request, so it is asked first and
                        // only once there is a file to look for.
                        val isMovie = d.season == null && d.episode == null
                        val available = streamUpgradeService.availabilityFor(tmdbId, isMovie = isMovie)
                        if (available == SeerrAvailability.AVAILABLE) {
                            val id = findLibraryItem(d)
                            if (id != null && id != streamEpisodeId) {
                                maybeUpgradeToLibrary(id)
                            }
                        }
                    }
                }
        }

        /** Where a leaving stream page should reopen the library's copy, and from when. */
        data class LibraryResume(
            val itemId: UUID,
            val positionMs: Long,
        )

        /**
         * The library item a leaving stream page should reopen, once the library has its copy.
         *
         * The page calls this as it is disposed. Leaving a session that is still on the stream
         * re-opens the copy where the picture was, so the viewer comes back to the library's own
         * entry rather than to the stream. Returns null for an ordinary session, for a hand-over
         * that has already happened (the page is then the library's), and while there is no copy.
         */
        fun leaveStreamForLibrary(): LibraryResume? {
            if (streamDestination == null || switchingToLibrary || !followLibraryEnabled) return null
            val id = libraryCopyId ?: return null
            // A stub item exists long before its file does. Only a copy Seerr calls available is
            // reopened, so leaving the stream never lands on an unplayable page.
            if (streamUpgradeService.availability.value != SeerrAvailability.AVAILABLE) return null
            val position = runCatching { player.currentPosition }.getOrDefault(0L).coerceAtLeast(0L)
            return LibraryResume(id, position)
        }

        /** Where the picture is now, for carrying a session from one source to the other. */
        private suspend fun currentStreamPositionMs(): Long =
            runCatching { onMain { player.currentPosition } }.getOrDefault(0L).coerceAtLeast(0L)

        /**
         * Make the hand-over, once the library's copy is really there.
         *
         * Seerr calls a title available before its file is readable, and the Jellyfin item exists
         * from the moment the request created it, so both are checked and the copy must list a
         * source before anything switches: handing over to an empty item is what a black screen
         * looks like.
         */
        private suspend fun maybeUpgradeToLibrary(libraryId: UUID) {
            if (switchingToLibrary) return
            if (!StreamUpgrade.shouldUpgrade(streamUpgradeService.availability.value, libraryId, streamUpgradeService.isPlayable(libraryId))) {
                return
            }
            upgradeToLibrary(libraryId, position = StreamUpgrade.handoverPositionMs(currentStreamPositionMs()))
        }

        /**
         * Start the library's own copy, on top of the stream, from the moment both share.
         *
         * The library's file is opened at the stream's timestamp and prepared under the still
         * playing stream, so the serve of its first bytes happens while the old picture is up. If
         * it does not become ready within a few seconds it is given up and the stream resumes at
         * the same instant: a copy that never opens must not cost the viewer their film.
         */
        private fun upgradeToLibrary(
            libraryId: UUID,
            position: Long,
        ) {
            if (switchingToLibrary) return
            switchingToLibrary = true
            streamUpgradeJob?.cancel()
            handoverPositionMs = position
            handoverReady = false
            viewModelScope.launch(WholphinDispatchers.Main + ExceptionHandler()) {
                Timber.i("Handing a streamed title over to the library copy")
                // The Jellyfin item becomes the session's item, so its progress, its next-up and
                // its controls are the library's from here on.
                val saved = currentItem
                runCatching { api.userLibraryApi.getItem(libraryId) }.onSuccess { response ->
                    val libraryItem = BaseItem(response.content)
                    currentItem = PlaylistItem.Media(libraryItem)
                    itemId = libraryItem.id
                    _state.update {
                        it.copy(
                            currentPlayback = it.currentPlayback?.copy(item = libraryItem),
                            streamOptions = emptyList(),
                        )
                    }
                    changeStreams(
                        item = libraryItem,
                        sourceId = null,
                        audioIndex = null,
                        subtitleIndex = null,
                        positionMs = position,
                        enableDirectPlay = true,
                        enableDirectStream = true,
                        forceServer = true,
                    )
                    withContext(WholphinDispatchers.Main) {
                        player.prepare()
                        player.play()
                    }
                    viewModelScope.launch(WholphinDispatchers.Main) {
                        delay(STREAM_HANDOVER_GRACE_MS)
                        if (!handoverReady && switchingToLibrary) {
                            Timber.w("The library copy did not open, returning to the stream")
                            fallBackToStream()
                        }
                    }
                }.onFailure {
                    // Still streaming: the viewer has a picture. Keep polling, because a failed
                    // read of the library item is usually transient and the copy is still wanted.
                    currentItem = saved
                    switchingToLibrary = false
                    if (followLibraryEnabled) streamDestination?.let(::followLibraryCopy)
                }
            }
        }

        /**
         * Move to the next source the server offered, keeping the viewer's place.
         *
         * Returns whether there was one. Its own settings replaced the picture (the viewer chose
         * the library's stream or a direct provider link), so the source list is abandoned rather
         * than overruling that choice.
         */
        private fun advanceStreamSource(
            d: Destination.PlaybackStream,
            item: BaseItem,
        ): Boolean {
            if (state.value.liveDirectSource) return false
            // A PBS video has nothing else to try: its address was resolved just before it was
            // opened, and a second failure goes straight to the message.
            if (!PbsPlayback.mayAdvanceSource(d.pbsVideoId, hasAnotherSource = true)) return false
            val nextIndex = streamSourceIndex + 1
            val next = streamSources.getOrNull(nextIndex) ?: return false
            val position = runCatching { player.currentPosition }.getOrDefault(0L).coerceAtLeast(0L)
            streamSourceIndex = nextIndex
            streamSource = next
            streamPlayedRecorded = false
            Timber.w("Stream source failed, trying source %s of %s", nextIndex + 1, streamSources.size)
            _state.update {
                it.copy(
                    streamOptions = streamOptions(streamSources, nextIndex),
                    activeStreamIndex = nextIndex,
                )
            }
            player.setMediaItem(streamMediaItem(item, next), position)
            player.prepare()
            player.play()
            return true
        }

        /** Resume the personal server's stream, at the moment the failed hand-over left off. */
        private suspend fun fallBackToStream() {
            val stream = streamDestination ?: return
            switchingToLibrary = false
            handoverReady = false
            val resume = currentStreamPositionMs().takeIf { it > 0L } ?: handoverPositionMs
            playStream(stream, startPositionMs = resume, follow = false)
        }

        internal fun updateCurrentPlayback(block: (CurrentPlayback?) -> CurrentPlayback?) {
            _state.update {
                it.copy(currentPlayback = block.invoke(it.currentPlayback))
            }
        }

        /**
         * Play an item
         *
         * @param currentItem the item to play
         * @param positionMs the starting playback position in milliseconds
         * @param itemPlayback the parameters for playback such chosen subtitle or audio streams
         * @param forceTranscoding whether the user has requested to force playback via transcoding
         */
        private suspend fun play(
            playlistItem: PlaylistItem,
            positionMs: Long,
            forceTranscoding: Boolean = this.forceTranscoding,
        ): Boolean =
            withContext(WholphinDispatchers.IO) {
                val item =
                    when (playlistItem) {
                        is PlaylistItem.Intro -> playlistItem.item
                        is PlaylistItem.Media -> playlistItem.item
                    }

                Timber.i("Playing ${item.id}")

                // New item, so we can clear the media segment tracker & subtitle cues
                resetSegmentState()
                endPicksJob?.cancel()
                endPicksJob = null
                _state.update {
                    it.copy(
                        subtitleCues = emptyList(),
                        endPicks = emptyList(),
                        endScreen = false,
                        creditsReached = false,
                        endPicksDismissed = false,
                    )
                }

                viewModelScope.launchIO {
                    // Starting playback, so want to invalidate the last played timestamp for this item
                    datePlayedService.invalidate(item)
                }

                if (item.type !in supportItemKinds) {
                    showToast(
                        context,
                        "Unsupported type '${item.type}', skipping...",
                        Toast.LENGTH_SHORT,
                    )
                    return@withContext false
                }
                this@PlaybackViewModel.currentItem = playlistItem
                this@PlaybackViewModel.itemId = item.id

                val isLiveTv = item.type == BaseItemKind.TV_CHANNEL
                val base = item.data

                // Use the provided playback parameters or else check if the database has some
                val itemPlayback =
                    serverRepository.currentUser?.let { user ->
                        itemPlaybackDao.getItem(user, base.id)?.let {
                            Timber.v("Fetched itemPlayback from DB: %s", it)
                            if (it.sourceId != null) {
                                it
                            } else {
                                null
                            }
                        }
                    }
                val mediaSource =
                    if (!isLiveTv) {
                        streamChoiceService.chooseSource(base, itemPlayback)
                    } else {
                        null
                    }

                val audioStc =
                    streamChoiceService.getSeriesTrackChoices(
                        base,
                        SeriesTrackChoiceType.AUDIO,
                    )
                val subtitleStc =
                    streamChoiceService.getSeriesTrackChoices(
                        base,
                        SeriesTrackChoiceType.SUBTITLE,
                    )

                if (mediaSource == null && !isLiveTv) {
                    showToast(
                        context,
                        "Item has no media sources, skipping...",
                        Toast.LENGTH_SHORT,
                    )
                    return@withContext false
                }

                val videoStream =
                    mediaSource
                        ?.mediaStreams
                        ?.firstOrNull { it.type == MediaStreamType.VIDEO }
                        ?.let {
                            val isHdr =
                                it.videoRange == VideoRange.HDR ||
                                    (it.videoRangeType != VideoRangeType.SDR && it.videoRangeType != VideoRangeType.UNKNOWN)
                            // Often times 4k movies have a wider aspect ratio so the height is lower even though the width is still 3840
                            val is4k = (it.width ?: 0) > 2560 || (it.height ?: 0) > 1440
                            SimpleVideoStream(it.index, isHdr, is4k)
                        }

                // Create the correct player for the media
                createPlayer(videoStream?.hdr == true, videoStream?.is4k == true)

                val subtitleStreams = mediaSource?.let { getSubtitleStreams(mediaSource) }.orEmpty()
                val audioStreams = mediaSource?.let { getAudioStreams(mediaSource) }.orEmpty()
                val audioResult =
                    mediaSource?.let {
                        streamChoiceService
                            .chooseAudioStream(
                                source = mediaSource,
                                item = base,
                                itemPlayback = itemPlayback,
                                stc = audioStc,
                                prefs = preferences,
                            )
                    }
                val audioIndex = audioResult?.stream?.index

                val subtitleIndex =
                    mediaSource?.let {
                        streamChoiceService
                            .chooseSubtitleStream(
                                item = base,
                                source = mediaSource,
                                audioStream = audioResult?.stream,
                                itemPlayback = itemPlayback,
                                stc = subtitleStc,
                                prefs = preferences,
                            )?.stream
                            ?.index
                    }
                Timber.d(
                    "Selected mediaSource=%s, audioIndex=%s, subtitleIndex=%s",
                    mediaSource?.id,
                    audioIndex,
                    subtitleIndex,
                )

                val trickPlayInfo =
                    mediaSource?.id?.let { sourceId ->
                        item.data.trickplay
                            ?.get(sourceId)
                            ?.values
                            ?.firstOrNull()
                    }

                trickPlayInfo?.let { trickplayInfo ->
                    mediaSource.runTimeTicks?.ticks?.let { duration ->
                        viewModelScope.launchIO {
                            prefetchTrickplay(
                                duration,
                                trickplayInfo,
                                mediaSource.id?.toUUIDOrNull(),
                            )
                        }
                    }
                }

                val chapters = Chapter.fromDto(base)
                liveDirectUrl = null
                liveStreamRetries = 0
                detachLiveCaptionListener()
                liveCaptionsChosenByViewer = false
                _state.update {
                    it.copy(
                        currentItemPlayback = itemPlayback,
                        currentPlayback = null,
                        isLiveTv = isLiveTv,
                        liveDirectSource = false,
                        liveDirectSourceAvailable = false,
                        transcodingAllowed = transcodingAllowed,
                    )
                }
                updateCurrentMedia {
                    CurrentMediaInfo(
                        sourceId = mediaSource?.id,
                        videoStream = videoStream,
                        audioStreams = audioStreams,
                        subtitleStreams = subtitleStreams,
                        chapters = chapters,
                        trickPlayInfo = trickPlayInfo,
                    )
                }
                withContext(WholphinDispatchers.Main) {
                    changeStreams(
                        item = item,
                        audioIndex = audioIndex,
                        subtitleIndex = subtitleIndex,
                        positionMs = if (positionMs > 0) positionMs else C.TIME_UNSET,
                        sourceId = mediaSource?.id,
                        enableDirectPlay = !forceTranscoding,
                        enableDirectStream = !forceTranscoding,
                        // A live channel starts on the provider's own link when there is one,
                        // the same fast path the multi-view tiles use, with automatic fallback
                        // to the server relay if it fails.
                        preferProviderDirect = isLiveTv,
                    )
                    player.prepare()
                    playbackStartedAtMs = SystemClock.elapsedRealtime()
                    player.play()
                    // A guest opening the host's title must not resume a room that is paused:
                    // playing it and then pausing would broadcast the unpause first.
                    val party = watchPartyService.party.value
                    if (party != null && !party.isHost && !party.playing) {
                        player.pause()
                        partyTick = null
                    }
                }
                // A host publishes what it just started, so the other televisions open the same
                // title at the same position. A guest's call is ignored by the service.
                watchPartyService.onLocalPlaybackStarted(item.id, positionMs.coerceAtLeast(0L))
                // A live channel has no media segments: the analyser only runs over files, so this
                // was a server round trip on every tune whose answer was always empty.
                if (!isLiveTv) listenForSegments(item.id)
                loadEndPicks(item)
                return@withContext true
            }

        /**
         * Change which streams (ie audio or subtitle) are active
         */
        @OptIn(UnstableApi::class)
        internal suspend fun changeStreams(
            item: BaseItem,
            sourceId: String?,
            audioIndex: Int?,
            subtitleIndex: Int?,
            positionMs: Long = 0,
            enableDirectPlay: Boolean = !this.forceTranscoding,
            enableDirectStream: Boolean = !this.forceTranscoding,
            maxBitrate: Long = this.state.value.maxBitrate,
            forceServer: Boolean = false,
            allowTranscoding: Boolean = transcodingAllowed,
            preferProviderDirect: Boolean = false,
        ): Unit =
            withContext(WholphinDispatchers.IO) {
                val itemId = item.id
                // A stream change crosses network calls. If the session was released while one
                // was in flight there is no player left to receive the answer: stop quietly
                // instead of failing on a null player far below.
                val backend =
                    currentPlayer.value?.backend
                        ?: return@withContext

                trackChangeListener?.let { onMain { player.removeListener(it) } }
                trackChangeListener = null
                detachLiveCaptionListener()
                // A synthetic live-caption index is not a Jellyfin subtitle stream; the server
                // path starts with captions off so the server is not asked for a stream it does
                // not know.
                val serverSubtitleIndex =
                    if (LiveCaptionTracks.isLiveCaptionIndex(subtitleIndex)) TrackIndex.DISABLED else subtitleIndex

                state.value.currentPlayback?.let { currentPlayback ->
                    if (!forceServer &&
                        currentPlayback.item.id == item.id &&
                        currentPlayback.playMethod == PlayMethod.DIRECT_PLAY &&
                        enableDirectPlay &&
                        state.value.maxBitrate == maxBitrate
                    ) {
                        val wasSuccessful =
                            changeStreamsDirectPlay(
                                currentPlayback = currentPlayback,
                                audioIndex = audioIndex,
                                subtitleIndex = serverSubtitleIndex,
                            )
                        if (wasSuccessful) return@withContext
                    }
                }

                Timber.i(
                    "changeStreams (%s): audioIndex=%s, subtitleIndex=%s, enableDirectPlay=%s, enableDirectStream=%s, positionMs=%s, maxBitrate=%s",
                    itemId,
                    audioIndex,
                    serverSubtitleIndex,
                    enableDirectPlay,
                    enableDirectStream,
                    positionMs,
                    maxBitrate,
                )
                _state.update { it.copy(maxBitrate = maxBitrate) }

                // Live channels take the provider's own playlist first when this device can open
                // it. The multi-view tiles already do this, which is why they start so much
                // sooner than the big player: no server encoder has to start, and no tuner is
                // held by the relay. A failure falls back to the server relay in onPlayerError,
                // and the deck's "Via Jellyfin" choice still forces the server path.
                if (preferProviderDirect &&
                    item.type == BaseItemKind.TV_CHANNEL &&
                    enableDirectPlay &&
                    !forceServer &&
                    currentPlayer.value?.backend == PlayerBackend.EXO_PLAYER &&
                    tryPlayProviderDirect(
                        item = item,
                        itemId = itemId,
                        audioIndex = audioIndex,
                        subtitleIndex = serverSubtitleIndex,
                        sourceId = sourceId,
                        positionMs = positionMs,
                        enableDirectPlay = enableDirectPlay,
                        enableDirectStream = enableDirectStream,
                        allowTranscoding = allowTranscoding,
                        maxBitrate = maxBitrate,
                    )
                ) {
                    return@withContext
                }

                // A live channel that was opened while the viewer looked at it is already
                // running on the server: its first segments exist, so taking that answer removes
                // the encoder's start-up from between the press and the picture. The answer is
                // only reused when it matches this exact request.
                val liveWarm =
                    if (item.type == BaseItemKind.TV_CHANNEL &&
                        currentPlayer.value?.backend == PlayerBackend.EXO_PLAYER
                    ) {
                        liveStreamWarmup.take(itemId, allowTranscoding, maxBitrate)
                    } else {
                        null
                    }
                val response: PlaybackInfoResponse =
                    liveWarm
                        ?: api.mediaInfoApi
                            .getPostedPlaybackInfo(
                                itemId,
                                PlaybackInfoDto(
                                    startTimeTicks = null,
                                    deviceProfile =
                                        if (backend == PlayerBackend.EXO_PLAYER) {
                                            deviceProfileService.getOrCreateDeviceProfile(
                                                preferences.appPreferences,
                                                serverRepository.currentServer?.serverVersion,
                                            )
                                        } else {
                                            mpvDeviceProfile
                                        },
                                    maxAudioChannels = null,
                                    audioStreamIndex = audioIndex,
                                    subtitleStreamIndex = serverSubtitleIndex,
                                    mediaSourceId = sourceId,
                                    alwaysBurnInSubtitleWhenTranscoding = false,
                                    maxStreamingBitrate =
                                        if (allowTranscoding) maxBitrate.toInt() else UNLIMITED_BITRATE,
                                    enableDirectPlay = enableDirectPlay,
                                    enableDirectStream = enableDirectStream,
                                    allowVideoStreamCopy = enableDirectStream,
                                    allowAudioStreamCopy = enableDirectStream,
                                    enableTranscoding = allowTranscoding,
                                    autoOpenLiveStream = true,
                                ),
                            ).content
                if (response.errorCode != null) {
                    Timber.e("Error in PostedPlaybackInfo: %s", response.errorCode)
                    _state.update { it.copy(loading = LoadingState.Error(response.errorCode?.serialName)) }
                    return@withContext
                }
                val source = response.mediaSources.firstOrNull()
                source?.let { source ->
                    val directLiveUrl =
                        if (item.type == BaseItemKind.TV_CHANNEL) {
                            PlaybackSourcePolicy.resolveProviderUrl(
                                PlaybackSourcePolicy.directLiveUrl(source),
                                api.baseUrl,
                            )
                        } else {
                            null
                        }
                    liveDirectUrl = directLiveUrl
                    // Reaching this path means the server is serving again. A track change that
                    // could not be applied to the direct stream lands here, so the label has to
                    // follow the picture.
                    _state.update {
                        it.copy(
                            isLiveTv = item.type == BaseItemKind.TV_CHANNEL,
                            liveDirectSource = false,
                            liveDirectSourceAvailable = directLiveUrl != null,
                            transcodingAllowed = allowTranscoding,
                        )
                    }
                    if (!allowTranscoding &&
                        source.supportsDirectPlay != true &&
                        source.supportsDirectStream != true
                    ) {
                        _state.update {
                            it.copy(
                                loading =
                                    LoadingState.Error(
                                        context.getString(R.string.transcoding_disabled_error),
                                    ),
                            )
                        }
                        return@withContext
                    }
                    val mediaUrl =
                        if (source.supportsDirectPlay) {
                            if (source.isRemote && source.path.isNotNullOrBlank()) {
                                Timber.i("Playback is remote for source: %s", source.id)
                                source.path
                            } else {
                                api.videosApi.getVideoStreamUrl(
                                    itemId = itemId,
                                    mediaSourceId = source.id,
                                    // HDHomeRun Live TV needs the live stream id in the direct
                                    // play URL; without it the tune falls back or spins.
                                    liveStreamId = source.liveStreamId,
                                    static = true,
                                    tag = source.eTag,
                                    playSessionId = response.playSessionId,
                                )
                            }
                        } else if (source.supportsDirectStream) {
                            source.transcodingUrl?.let(api::createUrl)
                        } else {
                            source.transcodingUrl?.let(api::createUrl)
                        }
                    if (mediaUrl.isNullOrBlank()) {
                        _state.update {
                            it.copy(
                                loading =
                                    LoadingState.Error(
                                        "Unable to get media URL from the server. Do you have permission to view and/or transcode?",
                                    ),
                            )
                        }
                        return@withContext
                    }
                    val transcodeType =
                        when {
//                        playerBackend == PlayerBackend.MPV -> PlayMethod.DIRECT_PLAY
                            source.supportsDirectPlay -> PlayMethod.DIRECT_PLAY

                            source.supportsDirectStream -> PlayMethod.DIRECT_STREAM

                            source.supportsTranscoding -> PlayMethod.TRANSCODE

                            else -> throw Exception("No supported playback method")
                        }
                    Timber.i("Playback decision for $itemId: $transcodeType")

                    val externalSubtitleCount = source.externalSubtitlesCount

                    val externalSubtitle =
                        source.findExternalSubtitle(serverSubtitleIndex)?.let {
                            Timber.v("Using externally delivered subtitle tracks %s", serverSubtitleIndex)
                            it.deliveryUrl?.let { deliveryUrl ->
                                var flags = 0
                                if (it.isForced) flags = flags.or(C.SELECTION_FLAG_FORCED)
                                if (it.isDefault) flags = flags.or(C.SELECTION_FLAG_DEFAULT)
                                MediaItem.SubtitleConfiguration
                                    .Builder(
                                        api.createUrl(deliveryUrl).toUri(),
                                    ).setId("e:${it.index}")
                                    .setMimeType(subtitleMimeTypes[it.codec])
                                    .setLanguage(it.language)
                                    .setLabel(it.title)
                                    .setSelectionFlags(flags)
                                    .build()
                            }
                        }

                    Timber.v(
                        "subtitleIndex=$serverSubtitleIndex, externalSubtitleCount=$externalSubtitleCount, externalSubtitle=$externalSubtitle",
                    )

                    val mediaItem =
                        MediaItem
                            .Builder()
                            .setMediaId(itemId.toString())
                            .setMediaMetadata(
                                item.toMediaMetadata(
                                    imageUrlService.getItemImageUrl(
                                        item,
                                        ImageType.PRIMARY,
                                        useSeriesForPrimary = true,
                                    ),
                                ),
                            ).setUri(mediaUrl.toUri())
                            .setSubtitleConfigurations(listOfNotNull(externalSubtitle))
                            .apply {
                                when (source.container) {
                                    Codec.Container.HLS -> setMimeType(MimeTypes.APPLICATION_M3U8)
                                    Codec.Container.DASH -> setMimeType(MimeTypes.APPLICATION_MPD)
                                }
                            }.build()

                    val playback =
                        CurrentPlayback(
                            item = item,
                            tracks = listOf(),
                            backend = backend,
                            playMethod = transcodeType,
                            playSessionId = response.playSessionId,
                            liveStreamId = source.liveStreamId,
                            mediaSourceInfo = source,
                            audioIndex = audioIndex ?: TrackIndex.DISABLED,
                            subtitleIndex = serverSubtitleIndex ?: TrackIndex.DISABLED,
                        )

                    requestDisplayMode(source)
                    withContext(WholphinDispatchers.Main) {
                        // TODO, don't need to release & recreate when switching streams
                        this@PlaybackViewModel.activityListener?.let {
                            it.release()
                            player.removeListener(it)
                        }

                        val playbackItemState = PlaybackItemState(playback)
                        val activityListener =
                            TrackActivityPlaybackListener(
                                api = api,
                                player = player,
                                getState = { playbackItemState },
                            )
                        player.addListener(activityListener)
                        this@PlaybackViewModel.activityListener = activityListener

                        _state.update {
                            it.copy(
                                loading = LoadingState.Success,
                                currentPlayback = playback,
                            )
                        }
                        player.setMediaItem(
                            mediaItem,
                            positionMs,
                        )
                        val onFailure: () -> Unit = {
                            if (player is MpvPlayer && externalSubtitle != null) {
                                // MpvPlayer may change tracks more than once to add external subtitles
                                trackChangeListener?.let { player.addListener(it) }
                            } else {
                                viewModelScope.launchIO {
                                    changeStreams(
                                        item = item,
                                        sourceId = sourceId,
                                        audioIndex = audioIndex,
                                        subtitleIndex = subtitleIndex,
                                        positionMs = positionMs,
                                        enableDirectPlay = false,
                                        enableDirectStream = true,
                                    )
                                }
                            }
                        }
                        val onTracksChangedListener =
                            if (transcodeType == PlayMethod.DIRECT_PLAY && (audioIndex != null || serverSubtitleIndex != null)) {
                                TracksChangedListener(
                                    player = player,
                                    audioIndex = audioIndex,
                                    subtitleIndex = serverSubtitleIndex,
                                    source = source,
                                    onFailure = onFailure,
                                )
                            } else if (externalSubtitle != null) {
                                TracksChangedListener(
                                    player = player,
                                    audioIndex = null, // Do not manually activate audio
                                    subtitleIndex = serverSubtitleIndex,
                                    source = source,
                                    onFailure = onFailure,
                                )
                            } else {
                                null
                            }
                        onTracksChangedListener?.let {
                            player.addListener(it)
                            this@PlaybackViewModel.trackChangeListener = it
                        }

                        if (serverSubtitleIndex != null) {
                            viewModelScope.launchIO { loadSubtitleDelay() }
                        }
                    }
                }
            }

        /**
         * Ask the server what provider link a live channel has and start it directly.
         *
         * The request keeps the server's live stream closed (autoOpenLiveStream = false): the
         * tile-style fast path only needs the channel's source description. Returns false when
         * there is no HTTP(S) provider link, letting the caller run the normal server-relay
         * request that opens the stream. When true is returned the media item is already set on
         * the player and the session state names the direct source, so a later error uses the
         * existing automatic fallback to the relay.
         */
        private suspend fun tryPlayProviderDirect(
            item: BaseItem,
            itemId: UUID,
            audioIndex: Int?,
            subtitleIndex: Int?,
            sourceId: String?,
            positionMs: Long,
            enableDirectPlay: Boolean,
            enableDirectStream: Boolean,
            allowTranscoding: Boolean,
            maxBitrate: Long,
        ): Boolean {
            // The channel may already have been looked at on the guide or sports page: reuse the
            // provider source description it fetched so the click needs no PlaybackInfo round trip.
            val warmedProvider =
                liveStreamWarmup.takeProvider(itemId, allowTranscoding, maxBitrate)
            if (warmedProvider == null &&
                liveStreamWarmup.hasServerWarm(itemId, allowTranscoding, maxBitrate)
            ) {
                // The channel has no provider link and its server stream is already open; go
                // straight to the server path instead of asking the server for a source again.
                return false
            }
            val response =
                warmedProvider
                    ?: runCatching {
                        api.mediaInfoApi.getPostedPlaybackInfo(
                            itemId,
                            PlaybackInfoDto(
                                startTimeTicks = null,
                                deviceProfile =
                                    deviceProfileService.getOrCreateDeviceProfile(
                                        preferences.appPreferences,
                                        serverRepository.currentServer?.serverVersion,
                                    ),
                                maxAudioChannels = null,
                                audioStreamIndex = audioIndex,
                                subtitleStreamIndex = subtitleIndex,
                                mediaSourceId = sourceId,
                                alwaysBurnInSubtitleWhenTranscoding = false,
                                maxStreamingBitrate =
                                    if (allowTranscoding) maxBitrate.toInt() else UNLIMITED_BITRATE,
                                enableDirectPlay = enableDirectPlay,
                                enableDirectStream = enableDirectStream,
                                allowVideoStreamCopy = enableDirectStream,
                                allowAudioStreamCopy = enableDirectStream,
                                enableTranscoding = allowTranscoding,
                                autoOpenLiveStream = false,
                            ),
                        ).content
                    }.getOrNull() ?: return false
            if (response.errorCode != null) return false
            val source = response.mediaSources.firstOrNull() ?: return false
            // The session may have been released while the playback request was in flight.
            val backend = currentPlayer.value?.backend ?: return false
            val providerUrl =
                PlaybackSourcePolicy.resolveProviderUrl(
                    PlaybackSourcePolicy.directLiveUrl(source),
                    api.baseUrl,
                ) ?: return false
            Timber.i("Live channel %s playing provider link first", itemId)
            liveDirectUrl = providerUrl
            liveStreamRetries = 0
            _state.update {
                it.copy(
                    isLiveTv = true,
                    liveDirectSource = true,
                    liveDirectSourceAvailable = true,
                    transcodingAllowed = allowTranscoding,
                )
            }
            val mediaItem =
                MediaItem
                    .Builder()
                    .setMediaId(itemId.toString())
                    .setMediaMetadata(
                        item.toMediaMetadata(
                            imageUrlService.getItemImageUrl(
                                item,
                                ImageType.PRIMARY,
                                useSeriesForPrimary = true,
                            ),
                        ),
                    ).setUri(providerUrl.toUri())
                    .liveEdge()
                    .apply {
                        when {
                            providerUrl.contains(".m3u8", ignoreCase = true) ->
                                setMimeType(MimeTypes.APPLICATION_M3U8)

                            source.container == Codec.Container.HLS ->
                                setMimeType(MimeTypes.APPLICATION_M3U8)

                            source.container == Codec.Container.DASH ->
                                setMimeType(MimeTypes.APPLICATION_MPD)

                            source.container == Codec.Container.TS ->
                                setMimeType(MimeTypes.VIDEO_MP2T)
                        }
                    }.build()
            val playback =
                CurrentPlayback(
                    item = item,
                    tracks = listOf(),
                    backend = backend,
                    playMethod = PlayMethod.DIRECT_PLAY,
                    playSessionId = response.playSessionId,
                    liveStreamId = source.liveStreamId,
                    mediaSourceInfo = source,
                    audioIndex = audioIndex ?: TrackIndex.DISABLED,
                    subtitleIndex = subtitleIndex ?: TrackIndex.DISABLED,
                )
            requestDisplayMode(source)
            withContext(WholphinDispatchers.Main) {
                this@PlaybackViewModel.activityListener?.let {
                    it.release()
                    player.removeListener(it)
                }
                val playbackItemState = PlaybackItemState(playback)
                val activityListener =
                    TrackActivityPlaybackListener(
                        api = api,
                        player = player,
                        getState = { playbackItemState },
                    )
                player.addListener(activityListener)
                this@PlaybackViewModel.activityListener = activityListener
                _state.update {
                    it.copy(
                        loading = LoadingState.Success,
                        currentPlayback = playback,
                    )
                }
                player.setMediaItem(mediaItem, positionMs)
                attachLiveCaptionListener()
            }
            return true
        }

        /**
         * Ask for the display mode this stream wants, without waiting for the panel.
         *
         * The switch can block for up to five seconds on the display listener plus a two second
         * non-seamless settle, and it used to run between the server's answer and `setMediaItem`:
         * every tune waited on the television before the player was even given the stream. A 60fps
         * sports channel always wants another mode, so it paid the whole wait on every game. The
         * picture now starts while the display settles, and the switch is only ever cosmetic.
         */
        private fun requestDisplayMode(source: MediaSourceInfo) {
            val prefs = preferences.appPreferences.playbackPreferences
            if (!prefs.refreshRateSwitching && !prefs.resolutionSwitching) return
            val stream =
                source.mediaStreams
                    ?.firstOrNull { it.type == MediaStreamType.VIDEO }
                    ?: return
            displayModeJob?.cancel()
            displayModeJob =
                viewModelScope.launch(WholphinDispatchers.IO) {
                    runCatching {
                        refreshRateService.changeRefreshRate(
                            stream = stream,
                            switchRefreshRate = prefs.refreshRateSwitching,
                            switchResolution = prefs.resolutionSwitching,
                        )
                    }.onFailure { Timber.w(it, "Could not change the display mode") }
                }
        }

        /** Remove the live caption listener and forget the tracks it reported. */
        private fun detachLiveCaptionListener() {
            liveCaptionListener?.let { listener ->
                if (this::player.isInitialized) {
                    runCatching { player.removeListener(listener) }
                }
            }
            liveCaptionListener = null
            liveCaptionTracks = emptyList()
        }

        /**
         * Follow text tracks of a live provider stream (Jellysports' WebVTT captions).
         *
         * Jellyfin reports only video and audio for an M3U tuner channel, so the captions menu
         * would be empty even though ExoPlayer sees the HLS subtitle rendition. The found tracks
         * are published into the menu and a matching track is switched on automatically until
         * the viewer chooses otherwise.
         */
        private fun attachLiveCaptionListener() {
            detachLiveCaptionListener()
            if (!state.value.isLiveTv || currentPlayer.value?.backend != PlayerBackend.EXO_PLAYER) return
            val listener =
                object : Player.Listener {
                    override fun onTracksChanged(tracks: Tracks) {
                        handleLiveCaptionTracks(tracks)
                    }
                }
            liveCaptionListener = listener
            player.addListener(listener)
            handleLiveCaptionTracks(player.currentTracks)
        }

        private fun handleLiveCaptionTracks(tracks: Tracks) {
            if (!state.value.isLiveTv || !state.value.liveDirectSource) return
            val found = LiveCaptionTracks.fromTracks(tracks)
            if (found.isEmpty() || found == liveCaptionTracks) return
            liveCaptionTracks = found
            val streams = LiveCaptionTracks.toSimpleStreams(found)
            _state.update {
                it.copy(currentMediaInfo = it.currentMediaInfo.copy(subtitleStreams = streams))
            }
            val currentIndex = state.value.currentPlayback?.subtitleIndex
            val chosen = found.firstOrNull { it.index == currentIndex }
            if (chosen != null) {
                applyLiveCaptionTrack(tracks, chosen)
            } else if (!liveCaptionsChosenByViewer) {
                val preferred =
                    getPreferredLanguage(
                        MediaStreamType.SUBTITLE,
                        preferences,
                        serverRepository.currentUserDto?.configuration,
                    )
                LiveCaptionTracks.pickDefault(found, preferred)?.let { pick ->
                    applyLiveCaptionTrack(tracks, pick)
                }
            }
        }

        private fun applyLiveCaptionTrack(
            tracks: Tracks,
            track: LiveCaptionTrack?,
        ) {
            player.trackSelectionParameters =
                LiveCaptionTracks.applySelection(player.trackSelectionParameters, tracks, track)
            if (track != null) {
                Timber.i("Live captions: selected %s (%s)", track.displayTitle, track.language)
                _state.update {
                    it.copy(currentPlayback = it.currentPlayback?.copy(subtitleIndex = track.index))
                }
            }
        }

        /**
         * If direct playing, can try to switch tracks without playback restarting
         * Except for external subtitles
         */
        @OptIn(UnstableApi::class)
        private suspend fun changeStreamsDirectPlay(
            currentPlayback: CurrentPlayback,
            audioIndex: Int?,
            subtitleIndex: Int?,
        ): Boolean =
            withContext(WholphinDispatchers.IO) {
                Timber.v("changeStreams direct play")

                // TODO Better way to handle unsupported types in general is needed
                // This is a workaround for switching to a non AC3 track when the user wants audio transcoded to AC3
                if (preferences.appPreferences.experimentalPreferences.enabled { preferAc3Surround } && audioIndex != null) {
                    currentPlayback.mediaSourceInfo.mediaStreams
                        .orEmpty()
                        .firstOrNull { it.index == audioIndex }
                        ?.let {
                            if (it.channels.gt(2) && it.codec != Codec.Audio.AC3) {
                                // User wants to transcode audio into AC3
                                return@withContext false
                            }
                        }
                }

                val source = currentPlayback.mediaSourceInfo
                val externalSubtitle = source.findExternalSubtitle(subtitleIndex)

                if (externalSubtitle == null) {
                    val result =
                        withContext(WholphinDispatchers.Main) {
                            TrackSelectionUtils.createTrackSelections(
                                onMain { player.trackSelectionParameters },
                                onMain { player.currentTracks },
                                audioIndex,
                                subtitleIndex,
                                source,
                            )
                        }
                    if (result.bothSelected) {
                        onMain { player.trackSelectionParameters = result.trackSelectionParameters }
                        Timber.d("Changes tracks audio=$audioIndex, subtitle=$subtitleIndex")
                        _state.update {
                            it.copy(
                                currentPlayback =
                                    (it.currentPlayback ?: currentPlayback).copy(
                                        tracks = checkForSupport(onMain { player.currentTracks }),
                                    ),
                            )
                        }
                        loadSubtitleDelay()
                        return@withContext true
                    }
                } else {
                    Timber.v("changeStreams direct play, external subtitle was requested")
                }
                return@withContext false
            }

        fun changeAudioStream(index: Int) {
            // A stream has no Jellyfin session to re-negotiate tracks with.
            if (isStreamingSource()) return
            viewModelScope.launchIO {
                val currentPlayback = state.value.currentPlayback
                if (currentPlayback != null) {
                    Timber.d("Changing audio track to %s", index)
                    saveTrackSelection(index, MediaStreamType.AUDIO)
                    _state.update {
                        it.copy(
                            currentPlayback = it.currentPlayback?.copy(audioIndex = index),
                        )
                    }

                    // Resolve ONLY_FORCED to actual track based on new audio language
                    val resolvedSubtitleIndex =
                        streamChoiceService.resolveSubtitleIndex(
                            source = currentPlayback.mediaSourceInfo,
                            audioStreamIndex = index,
                            item = currentItem.item.data,
                            subtitleIndex = currentPlayback.subtitleIndex,
                            prefs = preferences,
                        )

                    changeStreams(
                        item = currentItem.item,
                        sourceId = currentPlayback.mediaSourceInfo.id,
                        audioIndex = index,
                        subtitleIndex = resolvedSubtitleIndex,
                        positionMs = onMain { player.currentPosition },
                        enableDirectPlay = true,
                    )
                } else {
                    Timber.w("Trying to change audio, but currentPlayback is null")
                }
            }
        }

        fun changeSubtitleStream(index: Int): Job =
            viewModelScope.launchIO {
                if (isStreamingSource()) return@launchIO
                val currentPlayback = state.value.currentPlayback
                if (currentPlayback != null) {
                    // Captions discovered in a live provider's own playlist are selected in the
                    // player directly: Jellyfin has no subtitle stream index for them.
                    if (state.value.isLiveTv && state.value.liveDirectSource) {
                        val liveTrack = liveCaptionTracks.firstOrNull { it.index == index }
                        if (liveTrack != null) {
                            liveCaptionsChosenByViewer = true
                            withContext(WholphinDispatchers.Main) {
                                applyLiveCaptionTrack(onMain { player.currentTracks }, liveTrack)
                            }
                            return@launchIO
                        }
                        if (index == TrackIndex.DISABLED || index == TrackIndex.ONLY_FORCED) {
                            liveCaptionsChosenByViewer = true
                            withContext(WholphinDispatchers.Main) {
                                applyLiveCaptionTrack(onMain { player.currentTracks }, null)
                            }
                            _state.update {
                                it.copy(
                                    currentPlayback = it.currentPlayback?.copy(subtitleIndex = index),
                                )
                            }
                            return@launchIO
                        }
                    }
                    Timber.d("Changing subtitle track to %s", index)
                    saveTrackSelection(index, MediaStreamType.SUBTITLE)
                    _state.update {
                        it.copy(
                            currentPlayback = it.currentPlayback?.copy(subtitleIndex = index),
                        )
                    }

                    // Resolve ONLY_FORCED to actual track index for playback
                    val resolvedIndex =
                        streamChoiceService.resolveSubtitleIndex(
                            source = currentPlayback.mediaSourceInfo,
                            audioStreamIndex = currentPlayback.audioIndex,
                            item = currentItem.item.data,
                            subtitleIndex = index,
                            prefs = preferences,
                        )

                    changeStreams(
                        item = currentItem.item,
                        sourceId = currentPlayback.mediaSourceInfo.id,
                        audioIndex = currentPlayback.audioIndex,
                        subtitleIndex = resolvedIndex,
                        positionMs = onMain { player.currentPosition },
                        enableDirectPlay = true,
                    )
                } else {
                    Timber.w("Trying to change subtitle, but currentPlayback is null")
                }
            }

        fun changeMaxBitrate(newMaxBitrate: Long) {
            viewModelScope.launchIO {
                if (isStreamingSource()) return@launchIO
                val currentPlayback = state.value.currentPlayback
                if (currentPlayback != null) {
                    Timber.d("Changing bitrate to %s", newMaxBitrate)
                    changeStreams(
                        item = currentItem.item,
                        sourceId = currentPlayback.mediaSourceInfo.id,
                        audioIndex = currentPlayback.audioIndex,
                        subtitleIndex = currentPlayback.subtitleIndex,
                        positionMs = onMain { player.currentPosition },
                        enableDirectPlay = true,
                        maxBitrate = newMaxBitrate,
                    )
                } else {
                    Timber.w("Trying to change bitrate, but currentPlayback is null")
                }
            }
        }

        /**
         * Switch a live channel between Jellyfin's relay and the provider link the server
         * reported.
         *
         * The direct path leaves the server out of the media path entirely: the television opens
         * the tuner/provider URL itself, so the picture follows this device's connection instead
         * of the server's route. Only the currently playing channel can switch; there is nothing
         * to switch for a file.
         */
        fun setLiveSource(direct: Boolean) {
            viewModelScope.launchIO {
                applyLiveSource(direct)
            }
        }

        internal suspend fun applyLiveSource(direct: Boolean): Boolean {
            val currentPlayback = state.value.currentPlayback ?: return false
            if (currentItem.item.type != BaseItemKind.TV_CHANNEL) return false
            if (direct) {
                val url =
                    liveDirectUrl
                        ?: PlaybackSourcePolicy.resolveProviderUrl(
                            PlaybackSourcePolicy.directLiveUrl(currentPlayback.mediaSourceInfo),
                            api.baseUrl,
                        )
                if (url == null) {
                    showToast(
                        context,
                        context.getString(R.string.live_source_unavailable),
                        Toast.LENGTH_LONG,
                    )
                    return false
                } else {
                    playDirectLive(currentPlayback, url)
                }
            } else {
                switchLiveToServer(currentPlayback)
            }
            return true
        }

        private suspend fun playDirectLive(
            currentPlayback: CurrentPlayback,
            url: String,
        ) {
            val item = currentItem.item
            val mediaItem =
                MediaItem
                    .Builder()
                    .setMediaId(item.id.toString())
                    .setMediaMetadata(
                        item.toMediaMetadata(
                            imageUrlService.getItemImageUrl(
                                item,
                                ImageType.PRIMARY,
                                useSeriesForPrimary = true,
                            ),
                        ),
                    ).setUri(url.toUri())
                    .liveEdge()
                    .apply {
                        when (currentPlayback.mediaSourceInfo.container) {
                            Codec.Container.HLS -> setMimeType(MimeTypes.APPLICATION_M3U8)
                            Codec.Container.DASH -> setMimeType(MimeTypes.APPLICATION_MPD)
                            Codec.Container.TS -> setMimeType(MimeTypes.VIDEO_MP2T)
                        }
                    }.build()
            // Mark the session before preparing: an error can arrive while the player is still
            // opening the URL, and the fallback has to know it was the direct stream that failed.
            detachLiveCaptionListener()
            liveCaptionsChosenByViewer = false
            _state.update {
                it.copy(
                    liveDirectSource = true,
                    currentPlayback =
                        currentPlayback.copy(
                            playMethod = PlayMethod.DIRECT_PLAY,
                            subtitleIndex = TrackIndex.DISABLED,
                        ),
                    currentMediaInfo = it.currentMediaInfo.copy(subtitleStreams = emptyList()),
                )
            }
            withContext(WholphinDispatchers.Main) {
                // The track listener belongs to the server stream we are leaving.
                trackChangeListener?.let { player.removeListener(it) }
                trackChangeListener = null
                player.setMediaItem(mediaItem)
                attachLiveCaptionListener()
                player.prepare()
                player.play()
            }
        }

        /**
         * Retry a failed direct play through the server, without changing the household switch.
         * The error screen offers this as the way out of a title whose own profile the television
         * cannot open, so the viewer does not have to leave the player and hunt for the title's
         * "Play with transcoding" action.
         */
        fun retryWithTranscoding() {
            viewModelScope.launch(WholphinDispatchers.Main + ExceptionHandler()) {
                // The server can reject a source before currentPlayback exists (it is built after
                // the compatibility check). The item is still known, so let the server choose the
                // streams for the transcoded version rather than making the button a no-op.
                val playback = state.value.currentPlayback
                Timber.i("Retrying %s with transcoding", currentItem.item.id)
                // The button is a decision for this page, not for one request: without this, the
                // next title opened from here (another game, the next episode) asked again and a
                // device that cannot direct-play went back to the error screen.
                forceTranscoding = true
                _state.update { it.copy(loading = LoadingState.Loading) }
                changeStreams(
                    item = currentItem.item,
                    sourceId = playback?.mediaSourceInfo?.id,
                    audioIndex = playback?.audioIndex,
                    subtitleIndex = playback?.subtitleIndex,
                    positionMs = playback?.let { player.currentPosition.coerceAtLeast(0L) } ?: 0L,
                    enableDirectPlay = false,
                    enableDirectStream = false,
                    forceServer = true,
                    allowTranscoding = true,
                )
                withContext(WholphinDispatchers.Main) {
                    player.prepare()
                    player.play()
                }
                // The first attempt failed before currentPlayback existed, so its picks job
                // finished with no item to attach to. Load the end picks again for the retried
                // playback, which now has its own currentPlayback.
                loadEndPicks(currentItem.item)
            }
        }

        private suspend fun switchLiveToServer(currentPlayback: CurrentPlayback) {
            _state.update { it.copy(liveDirectSource = false) }
            changeStreams(
                item = currentItem.item,
                sourceId = currentPlayback.mediaSourceInfo.id,
                audioIndex = currentPlayback.audioIndex,
                subtitleIndex = currentPlayback.subtitleIndex,
                positionMs = 0,
                enableDirectPlay = true,
                enableDirectStream = true,
                forceServer = true,
            )
            withContext(WholphinDispatchers.Main) {
                player.prepare()
                player.play()
            }
        }

        internal suspend fun saveTrackSelection(
            trackIndex: Int,
            type: MediaStreamType,
        ) {
            val itemPlayback =
                itemPlaybackRepository.saveTrackSelection(
                    item = currentItem.item,
                    itemPlayback = state.value.currentItemPlayback,
                    trackIndex = trackIndex,
                    type = type,
                )
            _state.update {
                it.copy(
                    currentItemPlayback = itemPlayback,
                )
            }
        }

        private suspend fun prefetchTrickplay(
            duration: Duration,
            trickplayInfo: TrickplayInfo,
            mediaSourceId: UUID?,
        ) {
            val tilesPerImage = trickplayInfo.tileWidth * trickplayInfo.tileHeight
            val totalCount =
                (duration.inWholeMilliseconds / trickplayInfo.interval).toInt() / tilesPerImage + 1
            (0..<totalCount).forEach {
                val url = getTrickplayUrl(it, trickplayInfo, mediaSourceId)
                context.imageLoader.enqueue(
                    ImageRequest
                        .Builder(context)
                        .data(url)
                        .size(Size.ORIGINAL)
                        .build(),
                )
            }
        }

        fun getTrickplayUrl(
            index: Int,
            trickPlayInfo: TrickplayInfo? = state.value.currentMediaInfo.trickPlayInfo,
            mediaSourceId: UUID? =
                state.value.currentPlayback
                    ?.mediaSourceInfo
                    ?.id
                    ?.toUUIDOrNull(),
        ): String? =
            trickPlayInfo?.let {
                val itemId = currentItem.id
                return api.trickplayApi.getTrickplayTileImageUrl(
                    itemId,
                    trickPlayInfo.width,
                    index,
                    mediaSourceId,
                )
            }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (stoppingForSleepTimer) return
            if (playbackState == Player.STATE_ENDED) {
                val playback = state.value.currentPlayback
                if (playback == null) {
                    // A freshly created player (or a stale listener) can report ENDED before a
                    // media item exists. The old code treated that as a finished film and popped
                    // the page, so the PlaybackInfo response arrived for a screen that was already
                    // gone and the viewer saw Play do nothing.
                    Timber.v("Ignoring STATE_ENDED before a media item was set")
                    return
                }
                // A direct stream the player cannot open (an unsupported profile, a codec the
                // television lacks) can end before a single frame is decoded. There is no
                // PlaybackException in that case, so the old path quietly went back to the
                // title, which from the sofa looks like Play did nothing at all. Say what
                // happened and point at the way out instead.
                val elapsedMs = SystemClock.elapsedRealtime() - playbackStartedAtMs
                val endedEarly =
                    player.duration <= 0L ||
                        (player.duration > 0L && player.currentPosition < player.duration - 1_000L)
                val endedBeforeStarting =
                    playback != null &&
                        playback.playMethod != PlayMethod.TRANSCODE &&
                        currentItem !is PlaylistItem.Intro &&
                        currentItem.item.type != BaseItemKind.TV_CHANNEL &&
                        !state.value.transcodingAllowed &&
                        elapsedMs in 1..5_000L &&
                        endedEarly
                if (endedBeforeStarting) {
                    Timber.w(
                        "Playback ended before it started: position=%s, duration=%s, elapsed=%s",
                        player.currentPosition,
                        player.duration,
                        elapsedMs,
                    )
                    _state.update {
                        it.copy(
                            loading =
                                LoadingState.Error(
                                    context.getString(R.string.transcoding_disabled_error),
                                ),
                        )
                    }
                    return
                }
                Timber.v("Playback state is STATE_ENDED")
                viewModelScope.launchDefault {
                    when (val nextItem = state.value.nextItem()) {
                        is PlaylistItem.Intro -> {
                            Timber.v("Next item is intro, so playing immediately")
                            playNextUp()
                        }

                        is PlaylistItem.Media -> {
                            val prefs = preferences.appPreferences.playbackPreferences
                            val hasPicks =
                                state.value.endPicks.isNotEmpty() &&
                                    !state.value.isLiveTv &&
                                    !state.value.endPicksDismissed
                            when {
                                currentItem is PlaylistItem.Intro -> {
                                    Timber.v("Current item is intro, so playing next up immediately")
                                    playNextUp()
                                }

                                !state.value.hasNext && hasPicks -> {
                                    Timber.v("Showing end picks")
                                    _state.update { it.copy(nextUp = null, endScreen = true) }
                                }

                                prefs.showNextUpWhen == ShowNextUpWhen.NEXT_UP_NEVER && !prefs.autoPlayNext -> {
                                    Timber.v("Never show or auto play next up, returning")
                                    navigationManager.goBack()
                                }

                                prefs.showNextUpWhen != ShowNextUpWhen.NEXT_UP_NEVER -> {
                                    Timber.v("Setting next up to ${nextItem.id}")
                                    _state.update { it.copy(nextUp = nextItem.item) }
                                }

                                else -> {
                                    controllerViewState.showControls()
                                }
                            }
                        }

                        null -> {
                            val hasPicks =
                                state.value.endPicks.isNotEmpty() &&
                                    !state.value.isLiveTv &&
                                    !state.value.endPicksDismissed
                            if (hasPicks) {
                                Timber.v("No next up; showing end picks")
                                _state.update { it.copy(nextUp = null, endScreen = true) }
                            } else {
                                Timber.v("No next up")
                                navigationManager.goBack()
                            }
                        }
                    }
                }
            }
        }

        // Variables for tracking segment state
        @VisibleForTesting
        internal var segmentJob: Job? = null
        private val autoSkippedSegments = mutableSetOf<UUID>()
        private val outroShownSegments = mutableSetOf<UUID>()

        /**
         * Cancels listening for segments and clears current segment state
         */
        private fun resetSegmentState() {
            segmentJob?.cancel()
            autoSkippedSegments.clear()
            outroShownSegments.clear()
            _state.update { it.copy(currentSegment = null) }
        }

        /**
         * This sets up a coroutine to periodically check whether the current playback progress is within a media segment (intro, outro, etc)
         */
        private fun listenForSegments(itemId: UUID) {
            segmentJob?.cancel()
            segmentJob =
                viewModelScope.launchIO {
                    val prefs = preferences.appPreferences.playbackPreferences
                    val segments by api.mediaSegmentsApi.getItemSegments(itemId)
                    if (segments.items.isNotEmpty()) {
                        while (isActive) {
                            delay(500L)
                            val currentTicks =
                                onMain { player.currentPosition.milliseconds.inWholeTicks }
                            val currentSegment =
                                segments.items
                                    .firstOrNull {
                                        it.type != MediaSegmentType.UNKNOWN && currentTicks >= it.startTicks && currentTicks < it.endTicks
                                    }
                            if (currentSegment != null &&
                                currentSegment.itemId == this@PlaybackViewModel.itemId
                            ) {
                                if (currentSegment.id !=
                                    state.value.currentSegment
                                        ?.segment
                                        ?.id
                                ) {
                                    Timber.d(
                                        "Found media segment for %s: %s, %s",
                                        currentSegment.itemId,
                                        currentSegment.id,
                                        currentSegment.type,
                                    )
                                }
                                val state = state.value

                                if (currentSegment.type == MediaSegmentType.OUTRO &&
                                    prefs.showNextUpWhen != ShowNextUpWhen.NEXT_UP_NEVER &&
                                    !state.hasNext &&
                                    state.endPicks.isNotEmpty() &&
                                    outroShownSegments.add(currentSegment.id)
                                ) {
                                    Timber.v("Showing end picks during outro")
                                    _state.update { it.copy(creditsReached = true) }
                                } else if (currentSegment.type == MediaSegmentType.OUTRO &&
                                    prefs.showNextUpWhen == ShowNextUpWhen.DURING_CREDITS &&
                                    state.hasNext &&
                                    outroShownSegments.add(currentSegment.id)
                                ) {
                                    val nextItem = state.nextItem()
                                    if (nextItem is PlaylistItem.Media) {
                                        Timber.v("Setting next up during outro to ${nextItem?.id}")
                                        _state.update { it.copy(nextUp = nextItem.item) }
                                    }
                                } else {
                                    val behavior =
                                        when (currentSegment.type) {
                                            MediaSegmentType.COMMERCIAL -> prefs.skipCommercials
                                            MediaSegmentType.PREVIEW -> prefs.skipPreviews
                                            MediaSegmentType.RECAP -> prefs.skipRecaps
                                            MediaSegmentType.OUTRO -> prefs.skipOutros
                                            MediaSegmentType.INTRO -> prefs.skipIntros
                                            MediaSegmentType.UNKNOWN -> SkipSegmentBehavior.IGNORE
                                        }
                                    withContext(WholphinDispatchers.Main) {
                                        val newSegment =
                                            when (behavior) {
                                                SkipSegmentBehavior.AUTO_SKIP -> {
                                                    if (autoSkippedSegments.add(currentSegment.id)) {
                                                        onMain { player.seekTo(currentSegment.endTicks.ticks.inWholeMilliseconds + 1) }
                                                    }
                                                    MediaSegmentState(currentSegment, true)
                                                }

                                                SkipSegmentBehavior.ASK_TO_SKIP -> {
                                                    MediaSegmentState(
                                                        currentSegment,
                                                        autoSkippedSegments.contains(currentSegment.id),
                                                    )
                                                }

                                                else -> {
                                                    null
                                                }
                                            }
                                        _state.update { it.copy(currentSegment = newSegment) }
                                    }
                                }
                            } else if (currentSegment == null) {
                                _state.update { it.copy(currentSegment = null) }
                            }
                        }
                    }
                }
        }

        fun updateSegment(
            segmentId: UUID?,
            dismissed: Boolean,
        ) {
            viewModelScope.launchDefault {
                val segment = state.value.currentSegment?.segment
                if (segment != null && segment.id == segmentId) {
                    autoSkippedSegments.add(segment.id)
                    if (dismissed) {
                        _state.update { it.copy(currentSegment = it.currentSegment?.copy(interacted = true)) }
                    } else {
                        _state.update { it.copy(currentSegment = null) }
                        onMain { player.seekTo(segment.endTicks.ticks.inWholeMilliseconds + 1) }
                    }
                }
            }
        }

        private fun listenForTranscodeReason(): Job =
            viewModelScope.launchIO {
                state.map { it.currentPlayback }.collectLatest {
                    if (it != null && it.playMethod == PlayMethod.TRANSCODE && it.transcodeInfo == null) {
                        try {
                            var transcodeInfo = it.transcodeInfo
                            while (isActive && transcodeInfo == null) {
                                delay(2.seconds)
                                transcodeInfo =
                                    api.sessionApi
                                        .getSessions(deviceId = deviceInfo.id)
                                        .content
                                        .firstOrNull()
                                        ?.transcodingInfo
                                if (transcodeInfo == null) delay(3.seconds)
                            }
                            Timber.v("transcodeInfo=$transcodeInfo")
                            updateCurrentPlayback { current ->
                                current?.copy(transcodeInfo = transcodeInfo)
                            }
                        } catch (ex: Exception) {
                            if (ex !is CancellationException) {
                                Timber.w(ex, "Exception trying to get session info")
                                updateCurrentPlayback { current ->
                                    current?.copy(transcodeInfo = null)
                                }
                            }
                        }
                    }
                }
            }

        private var lastInteractionDate: Date = Date()

        /**
         * Tracks interactions with the UI for passout protection
         */
        fun reportInteraction() {
//            Timber.v("reportInteraction")
            lastInteractionDate = Date()
        }

        fun shouldAutoPlayNextUp(): Boolean =
            preferences.appPreferences.playbackPreferences.let {
                it.autoPlayNext &&
                    if (it.passOutProtectionMs > 0) {
                        (Date().time - lastInteractionDate.time) < it.passOutProtectionMs
                    } else {
                        true
                    }
            }

        fun playNextUp() {
            viewModelScope.launchDefault {
                playlistMutex.withLock {
                    val state = state.value
                    // The next-up card can be on screen before the playlist index moves on (it is
                    // set from the outro, or on the last frame); the card's own state is the
                    // authority there, because it is the title the viewer is looking at.
                    val carded = state.nextUp
                    if (!state.hasNext && carded != null) {
                        cancelUpNextEpisode()
                        playlistJob?.cancel()
                        playlistJob = viewModelScope.launchDefault { play(PlaylistItem.Media(carded), 0) }
                        return@withLock
                    }
                    if (state.hasNext) {
                        cancelUpNextEpisode()
                        val nextIndex = state.playlistIndex + 1
                        val item = state.playlist.items[nextIndex]
                        _state.update { it.copy(playlistIndex = nextIndex) }
                        playlistJob?.cancel()
                        playlistJob =
                            viewModelScope.launchDefault {
                                val played = play(item, 0)
                                if (!played) {
                                    playNextUp()
                                }
                            }
                    } else if (state.endPicks.isNotEmpty()) {
                        cancelUpNextEpisode()
                        startPickQueue(state, state.endPicks.first().item)
                    } else {
                        Timber.w("Attempting to play next, but there are no more items")
                        return@launchDefault
                    }
                }
            }
        }

        /** Hide the end-of-video picks for this title without leaving the player. */
        fun dismissEndPicks() {
            _state.update { it.copy(endPicksDismissed = true) }
        }

        /** Play one of the end-of-video picks and queue the other picks after it. */
        fun playPick(item: BaseItem) {
            viewModelScope.launchDefault {
                playlistMutex.withLock {
                    startPickQueue(state.value, item)
                }
            }
        }

        /**
         * The "More Like This" queue: the chosen pick plays now and the other end-of-video picks
         * follow it, so the player keeps advancing through them like any playlist.
         */
        private fun startPickQueue(
            current: PlaybackState,
            item: BaseItem,
        ) {
            val ordered =
                (listOf(item) + current.endPicks.map { it.item }.filter { it.id != item.id })
                    .map { PlaylistItem.Media(it) }
            val insertAt = current.playlist.items.size
            _state.update {
                it.copy(
                    playlist = Playlist(current.playlist.items + ordered),
                    playlistIndex = insertAt,
                    nextUp = null,
                    endScreen = false,
                    creditsReached = false,
                    endPicksDismissed = false,
                )
            }
            playlistJob?.cancel()
            playlistJob =
                viewModelScope.launchDefault {
                    val played = play(PlaylistItem.Media(item), 0)
                    if (!played) {
                        playNextUp()
                    }
                }
        }

        /** Load the learned end-of-video picks in the background while the title plays. */
        private fun loadEndPicks(item: BaseItem) {
            endPicksJob?.cancel()
            endPicksJob = null
            if (item.type != BaseItemKind.MOVIE &&
                item.type != BaseItemKind.SERIES &&
                item.type != BaseItemKind.EPISODE
            ) {
                return
            }
            val userId = serverRepository.currentUser?.id ?: return
            val loadedForId = item.id
            endPicksJob =
                viewModelScope.launchIO {
                    val picks =
                        try {
                            endPicksService.picksFor(item, userId)
                        } catch (ex: CancellationException) {
                            throw ex
                        } catch (ex: Exception) {
                            Timber.w("Could not load end picks: %s", ex.javaClass.simpleName)
                            emptyList()
                        }
                    if (state.value.currentPlayback?.item?.id == loadedForId) {
                        _state.update { it.copy(endPicks = picks) }
                    }
                }
        }

        fun playPrevious() {
            viewModelScope.launchDefault {
                playlistMutex.withLock {
                    val state = state.value
                    if (state.hasPrevious) {
                        cancelUpNextEpisode()
                        val previousIndex = state.playlistIndex - 1
                        val item = state.playlist.items[previousIndex]
                        _state.update { it.copy(playlistIndex = previousIndex) }
                        playlistJob?.cancel()
                        playlistJob =
                            viewModelScope.launchDefault {
                                val played = play(item, 0)
                                if (!played) {
                                    playPrevious()
                                }
                            }
                    } else {
                        Timber.w("Attempting to play previous, but there is none")
                        return@launchDefault
                    }
                }
            }
        }

        suspend fun cancelUpNextEpisode() {
            _state.update { it.copy(nextUp = null) }
        }

        // The games on the air, for the player's own switcher.
        private val _liveGames = MutableStateFlow<List<LiveGame>>(emptyList())
        val liveGames: StateFlow<List<LiveGame>> = _liveGames

        // The tuner's channel list, for channel-up/down on a normal channel.
        private val _liveChannels = MutableStateFlow<List<LiveChannel>>(emptyList())
        val liveChannels: StateFlow<List<LiveChannel>> = _liveChannels
        private var liveChannelsLoaded = false

        /**
         * Load the tuner's channel order once, so a channel step does not fetch 48 rows on every press.
         *
         * The guide and the player must agree about what "next channel" means, so this uses the
         * same request and the same order as the Live TV page. A failure is silent: a player with
         * no channel list is still a player.
         */
        fun refreshLiveChannels() {
            if (!state.value.isLiveTv || liveChannelsLoaded) return
            viewModelScope.launchDefault {
                try {
                    val channels =
                        api.liveTvApi
                            .getLiveTvChannels(
                                GetLiveTvChannelsRequest(
                                    startIndex = 0,
                                    userId = serverRepository.currentUser?.id,
                                    // The in-player guide shows what is on each channel now.
                                    addCurrentProgram = true,
                                ),
                            ).content.items
                            .map { dto ->
                                LiveChannel(
                                    id = dto.id,
                                    number = dto.channelNumber,
                                    name = dto.channelName ?: dto.name.orEmpty(),
                                    now = dto.currentProgram?.let { it.seriesName ?: it.name },
                                )
                            }
                    _liveChannels.value = channels
                    liveChannelsLoaded = true
                    Timber.v("Got ${channels.size} channels for channel stepping")
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Could not load the live channels for channel stepping")
                }
            }
        }

        /**
         * Step one channel, or one game when the channel is carrying a set of them.
         *
         * Channel Up/Down is the remote's live-TV primitive. On a sports channel the strip's
         * games are the useful neighbours; on every other channel the tuner's own order is.
         */
        fun stepChannel(step: Int): Boolean {
            if (!state.value.isLiveTv || step == 0) return false
            val currentId = state.value.currentPlayback?.item?.id
            val forward = step > 0
            val currentGame =
                if (liveGames.value.size > 1) {
                    liveGames.value.firstOrNull { it.channelId == currentId }
                } else {
                    null
                }
            if (currentGame != null) {
                val next = LiveGameSwitch.neighbour(liveGames.value, currentId, forward) ?: return false
                val title = next.title
                viewModelScope.launchDefault {
                    showToast(context, "Tuning $title…", Toast.LENGTH_SHORT)
                }
                switchToChannel(next.channelId)
                return true
            }
            if (_liveChannels.value.isEmpty()) {
                refreshLiveChannels()
                return false
            }
            val channel = ChannelStep.neighbour(_liveChannels.value, currentId, forward) ?: return false
            val label = listOfNotNull(channel.number, channel.name).joinToString(" ")
            viewModelScope.launchDefault {
                showToast(context, "Tuning $label…", Toast.LENGTH_SHORT)
            }
            switchToChannel(channel.id)
            return true
        }

        /**
         * Record the programme on the channel that is playing.
         *
         * The deck's record key acts on the game in front of the viewer; the programme dialog is
         * still the place to record a future fixture or a whole series.
         */
        fun recordCurrentProgram() {
            if (!state.value.isLiveTv) return
            val channelId = state.value.currentPlayback?.item?.id ?: return
            viewModelScope.launchDefault {
                try {
                    val now = LocalDateTime.now()
                    val program =
                        api.liveTvApi
                            .getPrograms(
                                GetProgramsDto(
                                    channelIds = listOf(channelId),
                                    minEndDate = now,
                                    maxStartDate = now,
                                    limit = 1,
                                ),
                            ).content.items
                            .firstOrNull()
                    if (program == null) {
                        showToast(
                            context,
                            context.getString(R.string.live_tv_record_no_program),
                            Toast.LENGTH_SHORT,
                        )
                        return@launchDefault
                    }
                    liveTvService.record(program.id, series = false)
                    showToast(
                        context,
                        context.getString(R.string.live_tv_recording_started, program.name.orEmpty()),
                        Toast.LENGTH_SHORT,
                    )
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Could not start a recording")
                    showToast(
                        context,
                        context.getString(R.string.live_tv_record_failed),
                        Toast.LENGTH_SHORT,
                    )
                }
            }
        }

        /**
         * Ask the guide which other games are on right now.
         *
         * One query, not the whole guide: `isSports` plus a live window is a dozen rows on a
         * sports tuner, and the strip is only worth having if opening it is quicker than walking
         * back to the Sports tab. A failure is silent — the deck is an addition to a player that
         * is already showing a game, so it must never turn tuning into an error.
         */
        fun refreshLiveGames() {
            if (!state.value.isLiveTv) return
            viewModelScope.launchDefault {
                try {
                    val now = LocalDateTime.now()
                    val result =
                        api.liveTvApi.getPrograms(
                            GetProgramsDto(
                                userId = serverRepository.currentUser?.id,
                                isSports = true,
                                minEndDate = now.plusMinutes(1),
                                maxStartDate = now.plusHours(LIVE_GAMES_AHEAD_HOURS),
                                sortBy = listOf(ItemSortBy.START_DATE),
                                enableImages = true,
                                imageTypeLimit = 1,
                                limit = LIVE_GAMES_LIMIT,
                            ),
                        ).content.items
                    val games = result.mapNotNull { dto -> dto.toLiveGame() }
                    _liveGames.value =
                        LiveGameSwitch.withCurrent(
                            LiveGameSwitch.onAir(games, now),
                            currentLiveGame(games),
                        )
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Could not load the live games")
                }
            }
        }

        /**
         * Tune another channel without leaving the player.
         *
         * This is the whole point of the switcher: `play` reuses the player instance when the
         * backend has not changed, so a switch is one PlaybackInfo request and a `setMediaItem`
         * rather than a page teardown, a new player and a fresh display mode. Nothing about the
         * old channel is kept — a live stream has no position to carry over.
         */
        fun switchToChannel(channelId: UUID) {
            if (channelId == state.value.currentPlayback?.item?.id) return
            viewModelScope.launchDefault {
                try {
                    val item = BaseItem(api.userLibraryApi.getItem(channelId).content)
                    playlistJob?.cancel()
                    // Carry the picture's current decision: a device that had to transcode the
                    // channel it is on needs the same treatment for the next game, or every flip
                    // lands on the "turn on transcoding" page instead of the game.
                    val wasTranscoding = state.value.currentPlayback?.playMethod == PlayMethod.TRANSCODE
                    val played = play(PlaylistItem.Media(item), 0, forceTranscoding = forceTranscoding || wasTranscoding)
                    if (!played) {
                        showToast(
                            context,
                            context.getString(R.string.live_tv_channel_switch_failed),
                            Toast.LENGTH_SHORT,
                        )
                        return@launchDefault
                    }
                    // A channel is its own list of one: leaving the previous game's entry in the
                    // playlist would offer it as "next up" and auto-play it back.
                    _state.update {
                        it.copy(
                            playlist = Playlist(listOf(PlaylistItem.Media(item))),
                            playlistIndex = 0,
                            nextUp = null,
                        )
                    }
                    refreshLiveGames()
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Could not switch to another channel")
                    showToast(
                        context,
                        context.getString(R.string.live_tv_channel_switch_failed),
                        Toast.LENGTH_SHORT,
                    )
                }
            }
        }

        private fun BaseItemDto.toLiveGame(): LiveGame? {
            val channel = channelId ?: return null
            val start = startDate ?: return null
            val end = endDate ?: return null
            val title = (seriesName ?: name)?.replace(Regex("\\s+"), " ")?.trim()
            if (title.isNullOrBlank()) return null
            return LiveGame(
                channelId = channel,
                title = title,
                channelName = channelName,
                start = start,
                end = end,
                imageUrl =
                    imageUrlService.getItemImageUrl(
                        id,
                        ImageType.PRIMARY,
                        tag = imageTags?.get(ImageType.PRIMARY),
                    ),
            )
        }

        /**
         * The card for the channel on the screen, even when the guide did not call it sport.
         *
         * A tuner can carry a game its guide does not categorise — a pre-game show, an XMLTV feed
         * without a sports category — and without this card the strip would offer every other game
         * but no way back to the one the viewer just left.
         */
        private fun currentLiveGame(fetched: List<LiveGame>): LiveGame? {
            val item = state.value.currentPlayback?.item ?: return null
            if (item.type != BaseItemKind.TV_CHANNEL) return null
            fetched.firstOrNull { it.channelId == item.id }?.let { return it }
            val program = item.data.currentProgram
            val start = program?.startDate ?: LocalDateTime.now()
            val end = program?.endDate ?: start.plusHours(1)
            return LiveGame(
                channelId = item.id,
                title = program?.let { it.seriesName ?: it.name } ?: item.title.orEmpty(),
                channelName = item.data.name,
                start = start,
                end = end,
                imageUrl =
                    program?.let {
                        imageUrlService.getItemImageUrl(
                            it.id,
                            ImageType.PRIMARY,
                            tag = it.imageTags?.get(ImageType.PRIMARY),
                        )
                    },
            )
        }

        fun playItemInPlaylist(item: BaseItem) {
            viewModelScope.launchDefault {
                playlistMutex.withLock {
                    val state = state.value
                    val index = state.playlist.items.indexOfFirst { it.id == item.id }
                    if (index in state.playlist.items.indices) {
                        val toPlay = state.playlist.items[index]
                        _state.update { it.copy(playlistIndex = index) }
                        playlistJob?.cancel()
                        playlistJob =
                            viewModelScope.launchDefault {
                                val played = play(toPlay, 0)
                                if (!played) {
                                    playNextUp()
                                }
                            }
                    } else {
                        Timber.w("Item not found in playlist %s", item.id)
                        return@launchDefault
                    }
                }
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            updateCurrentPlayback {
                it?.copy(
                    tracks = checkForSupport(tracks),
                )
            }
        }

        override fun onCues(cueGroup: CueGroup) {
            _state.update { it.copy(subtitleCues = cueGroup.cues) }
        }

        override fun onPlayerError(error: PlaybackException) {
            Timber.e(error, "Playback error")
            val item = currentItem.item
            // A stream that fails to open before it shows a frame: if the library has already
            // made its copy, that copy is the next best thing and switching keeps the film on
            // the screen; nothing about the stream itself is retried.
            val streamed = streamDestination
            if (streamed != null && !switchingToLibrary) {
                // Remember that this source broke, so the next open of this title does not put
                // it first again.
                streamTitleKeyFor(streamed)?.let { titleKey ->
                    streamSource?.sourceKey?.let { key -> streamServerService.recordStreamFailure(titleKey, key) }
                }
                // The server offered more than one source and they are not equally alive. The
                // next one is tried before the viewer is told the title cannot be played.
                if (advanceStreamSource(streamed, item)) return
                viewModelScope.launch(WholphinDispatchers.IO) {
                    val id = if (streamed.pbsVideoId != null) null else findLibraryItem(streamed)
                    if (id != null) {
                        upgradeToLibrary(id, position = StreamUpgrade.handoverPositionMs(currentStreamPositionMs()))
                    } else {
                        Timber.w("Every stream source failed (%s tried)", streamed.handledUrls.size)
                        withContext(WholphinDispatchers.Main) {
                            val message =
                                if (streamed.pbsVideoId != null) {
                                    R.string.pbs_stream_failed
                                } else {
                                    R.string.tmdb_stream_unavailable
                                }
                            showToast(context, context.getString(message), Toast.LENGTH_LONG)
                            navigationManager.goBack()
                        }
                    }
                }
                return
            }
            // A direct provider stream failed. The server relay is the known-good path, so go
            // back to it rather than treating the channel as off air: a dead provider link and
            // a game that has not started are different problems.
            if (state.value.liveDirectSource) {
                viewModelScope.launch(WholphinDispatchers.Main + ExceptionHandler()) {
                    showToast(
                        context,
                        context.getString(R.string.live_source_direct_failed),
                        Toast.LENGTH_LONG,
                    )
                    state.value.currentPlayback?.let { switchLiveToServer(it) }
                }
                return
            }
            // A pre-placed channel is a real channel whose stream does not exist yet, so the
            // server rejects the segment (404/500) rather than the playback request. Falling
            // back to transcoding cannot help — there is nothing to transcode — and it ended
            // on the stack-trace page, which reads as the app breaking rather than as a game
            // that has not started. Say which it is and go back to the card.
            if (item.type == BaseItemKind.TV_CHANNEL &&
                (error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
                    error.errorCode in liveConnectionErrors)
            ) {
                val playback = state.value.currentPlayback
                // A channel the server is still starting answers 5xx until its encoder has made
                // the first segment. Leaving the player for that turned a one-second wait into a
                // re-tune; a direct play runs no encoder, so its bad status is a real answer.
                if (error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS &&
                    playback != null &&
                    PlaybackSourcePolicy.retriesLiveStream(
                        type = item.type,
                        badHttpStatus = true,
                        playMethod = playback.playMethod,
                        attempts = liveStreamRetries,
                    )
                ) {
                    liveStreamRetries++
                    Timber.w(
                        "Live stream answered %s while starting, retry %s/%s",
                        error.errorCode,
                        liveStreamRetries,
                        PlaybackSourcePolicy.MAX_LIVE_RETRIES,
                    )
                    viewModelScope.launch(WholphinDispatchers.Main + ExceptionHandler()) {
                        delay(LIVE_RETRY_DELAY_MS)
                        player.prepare()
                        player.play()
                    }
                    return
                }
                // A channel that could not be reached at all gets a message about the connection;
                // a server that answered badly is a channel that is not on the air.
                val message =
                    if (error.errorCode in liveConnectionErrors) {
                        R.string.live_tv_channel_unreachable
                    } else {
                        R.string.live_tv_channel_not_streaming
                    }
                viewModelScope.launch(WholphinDispatchers.Main + ExceptionHandler()) {
                    showToast(context, context.getString(message), Toast.LENGTH_LONG)
                    navigationManager.goBack()
                }
                return
            }
            viewModelScope.launch(WholphinDispatchers.Main + ExceptionHandler()) {
                state.value.currentPlayback?.let {
                    when (it.playMethod) {
                        PlayMethod.TRANSCODE -> {
                            _state.update {
                                it.copy(
                                    loading =
                                        LoadingState.Error(
                                            "Error during playback",
                                            error,
                                        ),
                                )
                            }
                        }

                        PlayMethod.DIRECT_STREAM, PlayMethod.DIRECT_PLAY -> {
                            if (!transcodingAllowed) {
                                _state.update {
                                    it.copy(
                                        loading =
                                            LoadingState.Error(
                                                context.getString(R.string.transcoding_disabled_error),
                                                error,
                                            ),
                                    )
                                }
                                return@launch
                            }
                            Timber.w("Playback error during ${it.playMethod}, falling back to transcoding")
                            val currentPlayback = state.value.currentPlayback
                            if (currentPlayback == null) {
                                Timber.w("Playback error, currentPlayback is null")
                            }
                            changeStreams(
                                item = currentItem.item,
                                sourceId = currentPlayback?.mediaSourceInfo?.id,
                                audioIndex = currentPlayback?.audioIndex,
                                subtitleIndex = currentPlayback?.subtitleIndex,
                                positionMs = player.currentPosition,
                                enableDirectPlay = false,
                                enableDirectStream = false,
                            )
                            withContext(WholphinDispatchers.Main) {
                                player.prepare()
                                player.play()
                            }
                        }
                    }
                }
            }
        }

        fun release() {
            Timber.v("release")
            disconnectPlayer()
            viewModelScope.launchIO { liveStreamWarmup.forget() }
            activityListener = null
            // Leaving the player is leaving the party (a host stops the room rather than leaving
            // the other televisions paused on a title nobody can restart). The service waits out
            // a page replacement so a guest opening the host's title does not leave on the way.
            if (watchPartyService.party.value != null) {
                watchPartyService.leaveIfSessionUnchanged()
            }
        }

        /**
         * Follow one of the group's commands.
         *
         * Echoes are harmless: a pause that lands on an already-paused player does nothing, and
         * the ticker re-baselines after each command so it does not report the change back as if
         * the viewer had pressed the key.
         */
        private suspend fun applyPartyAction(action: WatchPartyAction) =
            withContext(WholphinDispatchers.Main) {
                if (!::player.isInitialized) return@withContext
                val tolerance = PARTY_POSITION_TOLERANCE_MS
                partyCommandInFlight = true
                try {
                    when (action) {
                        is WatchPartyAction.Play -> {
                            action.positionMs?.let { position ->
                                if (WatchPartyProtocol.needsSeek(player.currentPosition, position, tolerance)) {
                                    player.seekTo(position)
                                }
                            }
                            player.play()
                        }

                        is WatchPartyAction.Pause -> {
                            action.positionMs?.let { position ->
                                if (WatchPartyProtocol.needsSeek(player.currentPosition, position, tolerance)) {
                                    player.seekTo(position)
                                }
                            }
                            player.pause()
                        }

                        is WatchPartyAction.Seek -> {
                            if (WatchPartyProtocol.needsSeek(player.currentPosition, action.positionMs)) {
                                player.seekTo(action.positionMs)
                            }
                        }

                        WatchPartyAction.Stop -> {
                            player.pause()
                            navigationManager.goBack()
                        }
                    }
                } finally {
                    partyCommandInFlight = false
                    partyTick = null
                }
            }

        /**
         * Report the viewer's own transport changes to the room.
         *
         * Reading the player instead of every button is deliberate: pause/seek reach the player
         * from the D-pad, the transport, media keys, headset buttons and the trickplay bar, and a
         * party that only listens to one of those is a party that silently desyncs. The ticker
         * compares intent (`playWhenReady`) and position against the previous tick, so a command
         * applied from the group is already reflected in the baseline and is not echoed back.
         */
        private suspend fun followParty() {
            // Only tick while a room exists: an idle playback session must not keep a timer
            // running (and a test holding the player must be able to finish). Membership, not
            // the party object, is what starts and stops the ticker — every member count and
            // state change is a new immutable party, and keying on those would restart the
            // clock on every command and never let it fire.
            watchPartyService.party
                .map { it != null }
                .distinctUntilChanged()
                .collectLatest { inParty ->
                    partyTick = null
                    if (!inParty) return@collectLatest
                    // Cancelled by collectLatest when the room ends.
                    while (true) {
                        delay(PARTY_TICK_MS)
                        tickParty()
                    }
                }
        }

        private fun tickParty() {
            val party = watchPartyService.party.value ?: return
            if (!::player.isInitialized || partyCommandInFlight || applyingPartyJoin || stoppingForSleepTimer) return
            val playingItem = if (::itemId.isInitialized) itemId else null
            if (party.itemId != null && playingItem != null && party.itemId != playingItem) return

            val now = SystemClock.elapsedRealtime()
            val tick =
                PartyTick(
                    at = now,
                    positionMs = player.currentPosition,
                    playing = player.playWhenReady,
                )
            val last = partyTick
            partyTick = tick
            if (last == null) return
            if (tick.playing != last.playing) {
                if (tick.playing) watchPartyService.requestUnpause() else watchPartyService.requestPause()
                return
            }
            if (tick.playing && !player.isPlaying) return // buffering: the clock is not the viewer
            val expected =
                if (tick.playing) last.positionMs + (now - last.at) else last.positionMs
            if (WatchPartyProtocol.needsSeek(tick.positionMs, expected, PARTY_SEEK_TOLERANCE_MS)) {
                watchPartyService.requestSeek(tick.positionMs)
            }
        }

        private suspend fun showPartyEvent(event: WatchPartyEvent) {
            val text =
                when (event) {
                    is WatchPartyEvent.UserJoined -> context.getString(R.string.watch_party_user_joined, event.name)
                    is WatchPartyEvent.UserLeft -> context.getString(R.string.watch_party_user_left, event.name)
                    WatchPartyEvent.Ended -> context.getString(R.string.watch_party_ended)
                    else -> return
                }
            showToast(context, text)
        }

        /** The player's dialog opened a room mid-playback: publish what is on screen now. */
        fun startWatchPartyNow() {
            if (::player.isInitialized && ::itemId.isInitialized) {
                watchPartyService.onLocalPlaybackStarted(itemId, player.currentPosition)
            }
        }

        /** A guest joined from inside the player; snap to the group's position. */
        fun applyWatchPartyJoin(target: WatchPartyJoin) {
            if (!::player.isInitialized) return
            applyingPartyJoin = true
            player.seekTo(target.positionMs)
            if (target.playing) player.play() else player.pause()
            applyingPartyJoin = false
            partyTick = null
        }

        fun consumeWatchPartyJoin() = watchPartyService.consumeJoinTarget()

        private data class PartyTick(
            val at: Long,
            val positionMs: Long,
            val playing: Boolean,
        )

        private var partyTick: PartyTick? = null
        private var partyCommandInFlight = false
        private var applyingPartyJoin = false

        fun subscribeToWebSocket() {
            subscribeJob?.cancel()
            try {
                subscribeJob =
                    viewModelScope.launch {
                        coroutineScope {
                            api.webSocket
                                .subscribe<PlaystateMessage>()
                                .onEach { message ->
                                    message.data?.let { request ->
                                        Timber.v("Received playstate request: %s", request)
                                        withContext(WholphinDispatchers.Main) {
                                            handlePlaystateRequest(request)
                                        }
                                    }
                                }.catch { ex ->
                                    Timber.e(ex, "Error in websocket subscription")
                                }.launchIn(this)
                        }
                    }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.e(ex, "Error in playback websocket subscription")
                if (viewModelScope.isActive) {
                    subscribeToWebSocket()
                }
            }
        }

        private suspend fun handlePlaystateRequest(request: PlaystateRequest) =
            withContext(WholphinDispatchers.Main) {
                when (request.command) {
                    PlaystateCommand.STOP -> {
                        release()
                        navigationManager.goBack()
                    }

                    PlaystateCommand.PAUSE -> {
                        player.pause()
                    }

                    PlaystateCommand.UNPAUSE -> {
                        player.play()
                    }

                    PlaystateCommand.NEXT_TRACK -> {
                        playNextUp()
                    }

                    PlaystateCommand.PREVIOUS_TRACK -> {
                        playPrevious()
                    }

                    PlaystateCommand.SEEK -> {
                        request.seekPositionTicks?.ticks?.let {
                            player.seekTo(it.inWholeMilliseconds)
                        }
                    }

                    PlaystateCommand.REWIND -> {
                        player.seekBack(
                            preferences.appPreferences.playbackPreferences.skipBackMs.milliseconds,
                        )
                    }

                    PlaystateCommand.FAST_FORWARD -> {
                        player.seekForward(
                            preferences.appPreferences.playbackPreferences.skipForwardMs.milliseconds,
                        )
                    }

                    PlaystateCommand.PLAY_PAUSE -> {
                        Util.handlePlayPauseButtonAction(player)
                    }
                }
            }

        /**
         * Atomically update [currentMediaInfo]
         */
        internal suspend fun updateCurrentMedia(block: (CurrentMediaInfo) -> CurrentMediaInfo) =
            withContext(WholphinDispatchers.Default) {
                _state.update {
                    it.copy(currentMediaInfo = block.invoke(it.currentMediaInfo))
                }
            }

        private fun updateDecoder(
            decoderName: String,
            type: MediaType,
        ) {
            viewModelScope.launchDefault {
                val codecInfo =
                    MediaCodecList(MediaCodecList.ALL_CODECS)
                        .codecInfos
                        .firstOrNull { !it.isEncoder && it.name == decoderName }
                val decoderString =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        if (codecInfo?.isHardwareAccelerated == true) {
                            "$decoderName (HW)"
                        } else {
                            decoderName
                        }
                    } else {
                        decoderName
                    }
                updateCurrentPlayback {
                    when (type) {
                        MediaType.VIDEO -> it?.copy(videoDecoder = decoderString)
                        MediaType.AUDIO -> it?.copy(audioDecoder = decoderString)
                        else -> throw IllegalArgumentException("Unsupported type: $type")
                    }
                }
            }
        }

        override fun onVideoDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long,
        ) {
            Timber.v("onVideoDecoderInitialized: decoder=$decoderName")
            updateDecoder(decoderName, MediaType.VIDEO)
        }

        override fun onVideoDisabled(
            eventTime: AnalyticsListener.EventTime,
            decoderCounters: DecoderCounters,
        ) {
            Timber.d("onVideoDisabled")
            updateCurrentPlayback { it?.copy(videoDecoder = null) }
        }

        override fun onVideoInputFormatChanged(
            eventTime: AnalyticsListener.EventTime,
            format: Format,
            decoderReuseEvaluation: DecoderReuseEvaluation?,
        ) {
            decoderReuseEvaluation?.let { decoder ->
                if (decoder.result != DecoderReuseEvaluation.REUSE_RESULT_NO) {
                    Timber.d("onVideoInputFormatChanged: decoder=${decoder.decoderName}")
                    updateDecoder(decoder.decoderName, MediaType.VIDEO)
                }
            }
        }

        override fun onAudioDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long,
        ) {
            Timber.d("decoder: onAudioDecoderInitialized: decoder=$decoderName")
            updateDecoder(decoderName, MediaType.AUDIO)
        }

        override fun onAudioInputFormatChanged(
            eventTime: AnalyticsListener.EventTime,
            format: Format,
            decoderReuseEvaluation: DecoderReuseEvaluation?,
        ) {
            decoderReuseEvaluation?.let { decoder ->
                if (decoder.result != DecoderReuseEvaluation.REUSE_RESULT_NO) {
                    Timber.d("decoder: onAudioInputFormatChanged: decoder=${decoder.decoderName}")
                    updateDecoder(decoder.decoderName, MediaType.AUDIO)
                }
            }
        }

        override fun onAudioDisabled(
            eventTime: AnalyticsListener.EventTime,
            decoderCounters: DecoderCounters,
        ) {
            Timber.d("decoder: onAudioDisabled")
            updateCurrentPlayback { it?.copy(audioDecoder = null) }
        }

        private var subtitleDelaySaveJob: Job? = null

        fun updateSubtitleDelay(delta: Duration) {
            subtitleDelaySaveJob?.cancel()
            updateCurrentPlayback {
                it?.let {
                    val newDelay = it.subtitleDelay + delta
                    val result = it.copy(subtitleDelay = it.subtitleDelay + delta)
                    subtitleDelaySaveJob =
                        viewModelScope.launchIO {
                            // Debounce & save
                            state.value.currentItemPlayback?.let { item ->
                                delay(1500)
                                itemPlaybackRepository.saveTrackModifications(
                                    item.itemId,
                                    item.subtitleIndex,
                                    newDelay,
                                )
                            }
                        }
                    result
                }
            }
        }

        suspend fun loadSubtitleDelay() {
            state.value.currentPlayback?.let {
                if (it.subtitleIndexEnabled) {
                    val result =
                        itemPlaybackRepository.getTrackModifications(it.item.id, it.subtitleIndex)
                    if (result != null) {
                        Timber.v(
                            "Loading subtitle delay %s for track=%s, itemId=%s",
                            result.delayMs,
                            it.subtitleIndex,
                            it.item.id,
                        )
                        updateCurrentPlayback { it?.copy(subtitleDelay = result.delayMs.milliseconds) }
                    }
                }
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            screensaverService.keepScreenOn(isPlaying)
            // The library's copy is open and running: the hand-over is done, and its page is
            // the library's from here on.
            if (isPlaying && switchingToLibrary) {
                handoverReady = true
            }
            if (isPlaying && isStreamingSource() && !streamPlayedRecorded) {
                streamPlayedRecorded = true
                val d = streamDestination
                val sourceKey = streamSource?.sourceKey
                if (d != null && !sourceKey.isNullOrBlank()) {
                    streamTitleKeyFor(d)?.let { streamServerService.recordStreamPlayed(it, sourceKey) }
                }
            }
        }

        override fun onAvailableCommandsChanged(availableCommands: Player.Commands) {
            val player = this@PlaybackViewModel.player
            if (availableCommands.contains(Player.COMMAND_PREPARE) && player is MpvPlayer) {
                // MpvPlayer is initialized, so configure subtitles
                Timber.i("Applying subtitle config to MPV")
                viewModelScope.launchDefault {
                    val configuration = context.resources.configuration
                    val density = Density(context.resources.displayMetrics.density)
                    preferences.appPreferences.interfacePreferences.subtitlesPreferences.applyToMpv(
                        configuration,
                        density,
                    )
                }
            }
        }

        fun updateDensity(density: Density) {
            Timber.d("Density changed")
            viewModelScope.launchDefault {
                val availableCommands = onMain { player.availableCommands }
                if (availableCommands.contains(Player.COMMAND_PREPARE) && player is MpvPlayer) {
                    Timber.i("Applying density change for subtitle config to MPV")
                    val configuration = context.resources.configuration
                    preferences.appPreferences.interfacePreferences.subtitlesPreferences.applyToMpv(
                        configuration,
                        density,
                    )
                }
            }
        }

        override fun onBandwidthEstimate(
            eventTime: AnalyticsListener.EventTime,
            totalLoadTimeMs: Int,
            totalBytesLoaded: Long,
            bitrateEstimate: Long,
        ) {
            Timber.v(
                "onBandwidthEstimate: totalLoadTimeMs=%s, totalBytesLoaded=%s, bitrateEstimate=%s",
                totalLoadTimeMs,
                totalBytesLoaded,
                bitrateEstimate,
            )
            if (totalLoadTimeMs > 0 && totalBytesLoaded > 0) {
                _state.update {
                    it.copy(
                        analyticsState =
                            it.analyticsState.copy(
                                bitrate = formatBitrate((totalBytesLoaded.toDouble() / (totalLoadTimeMs / 1000.0) * 8).roundToInt()),
                                bitrateEstimate = formatBitrate(bitrateEstimate.toInt()),
                            ),
                    )
                }
            }
        }

        override fun onDroppedVideoFrames(
            eventTime: AnalyticsListener.EventTime,
            droppedFrames: Int,
            elapsedMs: Long,
        ) {
            _state.update {
                it.copy(
                    analyticsState =
                        it.analyticsState.copy(
                            droppedFrames = it.analyticsState.droppedFrames + droppedFrames,
                        ),
                )
            }
        }
    }
