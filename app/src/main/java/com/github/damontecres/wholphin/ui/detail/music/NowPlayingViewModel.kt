package com.github.damontecres.wholphin.ui.detail.music

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.datastore.core.DataStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import com.github.damontecres.wholphin.data.model.AudioItem
import com.github.damontecres.wholphin.preferences.AppPreference
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.preferences.updateMusicPreferences
import com.github.damontecres.wholphin.services.BackdropResult
import com.github.damontecres.wholphin.services.BackdropService
import com.github.damontecres.wholphin.services.ExtractedColors
import com.github.damontecres.wholphin.services.ImageUrlService
import com.github.damontecres.wholphin.services.MusicService
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.NowPlayingStatus
import com.github.damontecres.wholphin.services.StarNowPlaying
import com.github.damontecres.wholphin.services.StarRadioConfig
import com.github.damontecres.wholphin.services.StarRadioPosition
import com.github.damontecres.wholphin.services.StarRadioService
import com.github.damontecres.wholphin.services.UserPreferencesService
import com.github.damontecres.wholphin.services.hilt.StandardOkHttpClient
import com.github.damontecres.wholphin.services.starRadioLyricTarget
import com.github.damontecres.wholphin.ui.combinePair
import com.github.damontecres.wholphin.ui.launchDefault
import com.github.damontecres.wholphin.ui.main.settings.MoveDirection
import com.github.damontecres.wholphin.ui.onMain
import com.github.damontecres.wholphin.ui.playback.ControllerViewState
import com.github.damontecres.wholphin.util.GetItemsRequestHandler
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.mayakapps.kache.InMemoryKache
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.exception.InvalidStatusException
import org.jellyfin.sdk.api.client.extensions.get
import org.jellyfin.sdk.api.client.extensions.post
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import org.jellyfin.sdk.model.extensions.ticks
import timber.log.Timber
import java.util.UUID
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

@UnstableApi
@HiltViewModel(assistedFactory = NowPlayingViewModel.Factory::class)
class NowPlayingViewModel
    @AssistedInject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val api: ApiClient,
        private val musicService: MusicService,
        private val backdropService: BackdropService,
        private val imageUrlService: ImageUrlService,
        private val preferencesDataStore: DataStore<AppPreferences>,
        val navigationManager: NavigationManager,
        val userPreferencesService: UserPreferencesService,
        private val starRadioService: StarRadioService,
        @param:StandardOkHttpClient private val standardOkHttpClient: OkHttpClient,
    ) : ViewModel(),
        Visualizer.OnDataCaptureListener,
        Player.Listener {
        @AssistedFactory
        interface Factory {
            fun create(): NowPlayingViewModel
        }

        private val visualizerMutex = Mutex()
        private var visualizer: Visualizer? = null

        val controllerViewState =
            ControllerViewState(
                AppPreference.ControllerTimeout.defaultValue,
                true,
            )

        internal val state = MutableStateFlow(NowPlayingState(musicService.state.value))
        val player get() = musicService.player
        private val screenVisible = MutableStateFlow(false)

        /** Lets the radio feed poll only while the Now Playing screen is actually visible. */
        fun setScreenVisible(visible: Boolean) {
            screenVisible.value = visible
        }

        val viz = MutableStateFlow<IntArray>(IntArray(0))

        /** The lyric answer's reader, shared with the tests: unknown keys are not an error. */
        internal val lyricSheetFormat: Json =
            Json {
                ignoreUnknownKeys = true
                explicitNulls = false
                coerceInputValues = true
            }

        private val lyricTransport =
            object : LyricsTransport {
                override suspend fun get(
                    path: String,
                    pathParameters: Map<String, String>,
                ): LyricsHttpResponse =
                    try {
                        val response = api.get<JsonElement>(path, pathParameters = pathParameters)
                        LyricsHttpResponse(response.status, response.content)
                    } catch (ex: InvalidStatusException) {
                        // The SDK throws on a non-2xx answer (the saved lyric's 404, remote search's
                        // 403); the loader decides from the status, so hand it over as data.
                        LyricsHttpResponse(ex.status, null)
                    }

                override suspend fun post(
                    path: String,
                    pathParameters: Map<String, String>,
                ): LyricsHttpResponse =
                    try {
                        val response = api.post<JsonElement>(path, pathParameters = pathParameters)
                        LyricsHttpResponse(response.status, response.content)
                    } catch (ex: InvalidStatusException) {
                        LyricsHttpResponse(ex.status, null)
                    }
            }

        private val lyricLoader = LyricsLoader(lyricTransport, lyricSheetFormat)

        /**
         * Fetches word-timed TTML from the ArchiveTune source APIs when the saved Jellyfin lyric is
         * line-only. It uses the plain HTTP client, never the Jellyfin auth client.
         */
        private val radioTtmlFetcher = ArchiveTuneTtmlFetcher(standardOkHttpClient, lyricSheetFormat)

        init {
            state.update {
                it.copy(currentMediaItem = player.currentMediaItem?.localConfiguration?.tag as? AudioItem)
            }
            player.addListener(this)
            addCloseable {
                player.removeListener(this)
                visualizer?.release()
            }
            val visualizerPermissions =
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO,
                ) == PackageManager.PERMISSION_GRANTED
            startVisualizer(visualizerPermissions, false)
            viewModelScope.launchDefault {
                musicService.state.collectLatest { musicServiceState ->
                    if (musicServiceState.status != NowPlayingStatus.IDLE) {
                        visualizer?.enabled = musicServiceState.status == NowPlayingStatus.PLAYING
                    }

                    state.update { it.copy(musicServiceState = musicServiceState) }
                }
            }
            viewModelScope.launchDefault {
                viewModelScope
                    .launchDefault {
                        controllerViewState.observe()
                    }.join()
                controllerViewState.pulseControls()
            }
            viewModelScope.launchDefault { backdropService.clearBackdrop() }
            listenForBackdrop()
            listenForLyrics()
            listenForRadioLyrics()
        }

        fun reportInteraction() {
            controllerViewState.pulseControls()
        }

        private fun listenForLyrics() {
            viewModelScope.launchDefault {
                state.map { it.currentMediaItem }.distinctUntilChanged().collectLatest { audio ->
                    if (audio == null || audio.isRadio) {
                        if (audio == null) {
                            state.update {
                                it.copy(
                                    lyrics = null,
                                    lyricOutcome = LyricOutcome.NoLyrics,
                                    currentLyricIndex = null,
                                )
                            }
                        }
                        // Radio has its own listener because its song comes from the station feed,
                        // not from the player's current MediaItem.
                        return@collectLatest
                    }
                    // The outcome (including "no lyrics" and "no permission") is cached per
                    // item, so moving between screens or tracks does not refetch or re-search.
                    val outcome = fetchLyrics(audio.id)
                    val lyrics = (outcome as? LyricOutcome.Loaded)?.sheet
                    Timber.d("Got lyrics for %s: %s", audio.id, outcome.javaClass.simpleName)
                    state.update {
                        it.copy(
                            lyrics = lyrics,
                            lyricOutcome = outcome,
                            currentLyricIndex = null,
                        )
                    }
                    while (lyrics != null && isActive) {
                        // A word-timed lyric moves its fill along the words, so its clock is
                        // read at the same cadence as the sheet's line: 150 ms is a syllable
                        // that a karaoke line cannot be late by. `WordHighlight` adds the
                        // file's offset itself; this loop only finds the line.
                        val positionMs =
                            onMain { player.currentPosition }
                        val offsetMs = lyrics.offsetMs
                        val lyricalPositionMs = offsetMs + positionMs
                        val lyricIndex = LyricScroller.indexAt(lyrics.lyrics, lyricalPositionMs)
                        state.update {
                            it.copy(currentLyricIndex = lyricIndex)
                        }
                        delay(150.milliseconds)
                    }
                }
            }
        }

        override fun onMediaItemTransition(
            mediaItem: MediaItem?,
            reason: Int,
        ) {
            val audio = mediaItem?.localConfiguration?.tag as? AudioItem
            Timber.v("onMediaItemTransition to %s", audio?.id)
            val radio = audio?.isRadio == true
            state.update {
                it.copy(
                    currentMediaItem = audio,
                    lyrics = null,
                    lyricOutcome = LyricOutcome.Loading,
                    currentLyricIndex = null,
                    radioNowPlaying = if (radio) it.radioNowPlaying else null,
                    radioPositionMs = if (radio) it.radioPositionMs else null,
                    radioReachable = if (radio) it.radioReachable else null,
                )
            }
        }

        /**
         * Follow the station's live now-playing feed while the station is the current item and
         * the page is visible: switch lyrics on a song change and drive the sheet from the
         * station's position (elapsed at fetch plus the time since).
         */
        private fun listenForRadioLyrics() {
            viewModelScope.launchDefault {
                combine(
                    state.map { it.currentMediaItem }.distinctUntilChanged(),
                    screenVisible,
                ) { audio, visible -> audio?.takeIf { it.isRadio && visible } }
                    .distinctUntilChanged()
                    .collectLatest { audio ->
                        if (audio == null) {
                            state.update {
                                it.copy(
                                    radioNowPlaying = null,
                                    radioPositionMs = null,
                                    radioReachable = null,
                                    lyrics = null,
                                    lyricOutcome = LyricOutcome.NoLyrics,
                                    currentLyricIndex = null,
                                )
                            }
                            return@collectLatest
                        }
                        val baseUrl = audio.radioBaseUrl ?: StarRadioConfig.DEFAULT_BASE_URL
                        starRadioService.acquire(baseUrl)
                        try {
                            starRadioService.state
                                .map { it.nowPlaying to it.reachable }
                                .distinctUntilChanged { old, new ->
                                    old.first?.trackKey == new.first?.trackKey && old.second == new.second
                                }.collectLatest { (nowPlaying, reachable) ->
                                    updateRadioTrack(nowPlaying, reachable)
                                }
                        } finally {
                            starRadioService.release()
                        }
                    }
            }
        }

        /**
         * The station's printed `EXT-X-PROGRAM-DATE-TIME` time (Unix ms) of the audio the player
         * is rendering right now. Media3 maps the playlist date onto the live window, so
         * `windowStartTimeMs + currentPosition` follows buffering, reconnects and the sliding
         * live playlist. This is the station's *printed* time, not the real audio time: the
         * station's PDT labels run behind the audio in the segments, so it must be corrected by
         * the measured [StarRadioState.hlsCorrectionMs]. Null when the player or station has no
         * programme-date-time.
         */
        private suspend fun playerPrintedStreamTimeMs(): Long? =
            onMain {
                val timeline = player.currentTimeline
                if (timeline.isEmpty) return@onMain null
                val window = Timeline.Window()
                timeline.getWindow(player.currentMediaItemIndex, window)
                val windowStartMs = window.windowStartTimeMs
                if (windowStartMs == C.TIME_UNSET) return@onMain null
                windowStartMs + player.currentPosition
            }

        /**
         * Real wall-clock time (Unix ms) of the audio being heard, or null when the HLS stream
         * clock or its measured correction is not available yet (the caller then uses the
         * fixed-delay fallback).
         */
        private suspend fun playerStreamTimeMs(): Long? {
            val printed = playerPrintedStreamTimeMs() ?: return null
            val correction = starRadioService.state.value.hlsCorrectionMs ?: return null
            return printed + correction
        }

        /** Audible song position from the player's stream time, or the fixed-delay estimate. */
        private suspend fun radioPositionMs(
            nowPlaying: StarNowPlaying?,
            fetchedAtMs: Long,
        ): Long {
            val streamTimeMs = playerStreamTimeMs()
            if (streamTimeMs != null) {
                StarRadioPosition.audiblePositionAtStreamTimeMs(nowPlaying, streamTimeMs)?.let { return it }
            }
            return StarRadioPosition.audiblePositionMs(nowPlaying, fetchedAtMs, SystemClock.elapsedRealtime())
        }

        private suspend fun updateRadioTrack(
            nowPlaying: StarNowPlaying?,
            reachable: Boolean?,
        ) {
            val snapshot = starRadioService.state.value
            val before = state.value
            if (nowPlaying == null) {
                state.update {
                    it.copy(
                        radioNowPlaying = null,
                        radioPositionMs = null,
                        radioReachable = reachable,
                        lyrics = null,
                        lyricOutcome = LyricOutcome.NoLyrics,
                        currentLyricIndex = null,
                    )
                }
                return
            }
            val previous = before.radioNowPlaying?.takeIf { it.trackKey != nowPlaying.trackKey }
            if (previous != null) {
                // The feed has changed item, but the audio in the viewer's ears can still be the
                // end of the previous item. With the player's stream time the boundary is exact:
                // the new item's raw position is negative until its first sample is audible.
                val lyrics = before.lyrics
                val previousOutcome = before.lyricOutcome
                while (currentCoroutineContext().isActive) {
                    val latest = starRadioService.state.value
                    val sameTrack = latest.nowPlaying?.trackKey == nowPlaying.trackKey
                    val next = if (sameTrack) latest.nowPlaying else nowPlaying
                    val nextFetchedAt = if (sameTrack) latest.fetchedAtMs else snapshot.fetchedAtMs
                    val streamTimeMs = playerStreamTimeMs()
                    val rawNext =
                        streamTimeMs?.let { StarRadioPosition.elapsedAtStreamTimeMs(next, it) }
                    val pos: Long
                    if (rawNext != null) {
                        if (rawNext >= 0L) break
                        val previousDurationMs =
                            previous.durationSeconds
                                ?.takeIf { it.isFinite() && it > 0.0 }
                                ?.let { (it * 1000.0).toLong() } ?: 0L
                        pos = (previousDurationMs + rawNext).coerceIn(0L, previousDurationMs)
                    } else {
                        // Fallback when the station or player has no programme-date-time.
                        val now = SystemClock.elapsedRealtime()
                        val remainingHold =
                            StarRadioPosition.switchHoldMs(next, StarRadioConfig.STREAM_DELAY_MS) -
                                (now - nextFetchedAt).coerceAtLeast(0L)
                        if (remainingHold <= 0L) break
                        pos =
                            StarRadioPosition.previousPositionDuringHold(
                                previous,
                                next,
                                nextFetchedAt,
                                now,
                                StarRadioConfig.STREAM_DELAY_MS,
                            )
                    }
                    val lyricIndex =
                        lyrics?.let { LyricScroller.indexAt(it.lyrics, it.offsetMs + pos) }
                    state.update {
                        it.copy(
                            radioNowPlaying = previous,
                            radioPositionMs = pos,
                            radioReachable = reachable,
                            lyrics = lyrics,
                            lyricOutcome = previousOutcome,
                            currentLyricIndex = lyricIndex,
                        )
                    }
                    delay(150.milliseconds)
                }
            }
            val position = radioPositionMs(nowPlaying, snapshot.fetchedAtMs)
            state.update {
                it.copy(
                    radioNowPlaying = nowPlaying,
                    radioPositionMs = position,
                    radioReachable = reachable,
                )
            }
            val lyricItemId = starRadioLyricTarget(nowPlaying)
            if (lyricItemId != null) {
                val outcome = fetchLyrics(lyricItemId, nowPlaying)
                val lyrics = (outcome as? LyricOutcome.Loaded)?.sheet
                Timber.d("Got radio lyrics for %s: %s", lyricItemId, outcome.javaClass.simpleName)
                val audiblePosition = radioPositionMs(nowPlaying, snapshot.fetchedAtMs)
                val lyricIndex =
                    lyrics?.let { LyricScroller.indexAt(it.lyrics, it.offsetMs + audiblePosition) }
                state.update {
                    it.copy(
                        lyrics = lyrics,
                        lyricOutcome = outcome,
                        radioPositionMs = audiblePosition,
                        currentLyricIndex = lyricIndex,
                    )
                }
                if (lyrics != null) {
                    while (currentCoroutineContext().isActive) {
                        val latest = starRadioService.state.value
                        val sameTrack = latest.nowPlaying?.trackKey == nowPlaying.trackKey
                        val current = if (sameTrack) latest.nowPlaying else nowPlaying
                        val fetchedAt = if (sameTrack) latest.fetchedAtMs else snapshot.fetchedAtMs
                        val streamTimeMs = playerStreamTimeMs()
                        val pos =
                            streamTimeMs?.let { StarRadioPosition.audiblePositionAtStreamTimeMs(current, it) }
                                ?: StarRadioPosition.audiblePositionMs(
                                    current,
                                    fetchedAt,
                                    SystemClock.elapsedRealtime(),
                                )
                        val index = LyricScroller.indexAt(lyrics.lyrics, lyrics.offsetMs + pos)
                        state.update {
                            it.copy(radioPositionMs = pos, currentLyricIndex = index)
                        }
                        delay(150.milliseconds)
                    }
                    return
                }
            } else {
                state.update {
                    it.copy(
                        lyrics = null,
                        lyricOutcome = LyricOutcome.NoLyrics,
                        currentLyricIndex = null,
                    )
                }
            }
            while (currentCoroutineContext().isActive) {
                val latest = starRadioService.state.value
                val sameTrack = latest.nowPlaying?.trackKey == nowPlaying.trackKey
                val current = if (sameTrack) latest.nowPlaying else nowPlaying
                val fetchedAt = if (sameTrack) latest.fetchedAtMs else snapshot.fetchedAtMs
                val pos =
                    playerStreamTimeMs()?.let { StarRadioPosition.audiblePositionAtStreamTimeMs(current, it) }
                        ?: StarRadioPosition.audiblePositionMs(
                            current,
                            fetchedAt,
                            SystemClock.elapsedRealtime(),
                        )
                state.update { it.copy(radioPositionMs = pos) }
                delay(500.milliseconds)
            }
        }

        private suspend fun fetchLyrics(
            itemId: UUID,
            radio: StarNowPlaying? = null,
        ): LyricOutcome {
            val base =
                lyricCache.getOrPut(itemId) {
                    lyricLoader.load(itemId)
                } ?: LyricOutcome.Unavailable
            if (radio == null || base !is LyricOutcome.Loaded || WordHighlight.hasCues(base.sheet.lyrics)) {
                return base
            }
            // The saved Jellyfin lyric is line-only (the household account cannot use the plugin's
            // Manage-lyrics routes). Look for word-timed TTML through the ArchiveTune source APIs
            // once per song; a failure keeps the saved line-timed lyric.
            return radioTtmlCache.getOrPut(itemId) {
                val query = TtmlQuery.from(radio)
                val upgraded = query?.let { radioTtmlFetcher.fetch(it) }
                if (upgraded != null) {
                    lyricCache.put(itemId, upgraded)
                    upgraded
                } else {
                    // Cache the line-only fallback too, so a song with no word source does not
                    // re-query every source on every reload.
                    base
                }
            } ?: base
        }

        companion object {
            /**
             * Per-item lyric answers, including "no lyrics" and "no permission".
             *
             * The cache lives on the class rather than the instance because leaving and
             * reopening Now Playing builds a new view model: the viewer's move between screens
             * must not refetch the lyric or repeat the remote search for the same song.
             */
            private val lyricCache =
                InMemoryKache<UUID, LyricOutcome>(20) {
                    creationScope = CoroutineScope(WholphinDispatchers.IO)
                }

            /** Per-song word-timed fallback answers, including a failed lookup. */
            private val radioTtmlCache =
                InMemoryKache<UUID, LyricOutcome>(20) {
                    creationScope = CoroutineScope(WholphinDispatchers.IO)
                }
        }

        private fun listenForBackdrop() {
            viewModelScope.launchDefault {
                userPreferencesService.flow
                    .map { it.appPreferences.musicPreferences.showBackdrop }
                    .combinePair(state.map { it.currentMediaItem })
                    .distinctUntilChanged()
                    .collectLatest { (showBackdrop, audio) ->
                        if (showBackdrop && audio != null) {
                            if (audio.isRadio) {
                                val url = audio.imageUrl
                                if (url != null) doUpdateBackdrop(audio.id, url) else clearBackdrop()
                                return@collectLatest
                            }
                            try {
                                val song =
                                    api.userLibraryApi
                                        .getItem(audio.id)
                                        .content
                                val songBackdrops = song.backdropImageUrls()

                                val artistIds = song.artistItems.orEmpty().map { it.id }
                                val artists =
                                    GetItemsRequestHandler
                                        .execute(
                                            api,
                                            GetItemsRequest(
                                                ids = artistIds,
                                                imageTypes = listOf(ImageType.BACKDROP),
                                                limit = 50,
                                                enableImages = true,
                                                enableImageTypes = listOf(ImageType.BACKDROP),
                                            ),
                                        ).content.items
                                val artistBackdrops =
                                    artists.flatMap { artist -> artist.backdropImageUrls() }

                                val list = songBackdrops.shuffled() + artistBackdrops.shuffled()
                                Timber.v("Got %s backdrops for %s", list.size, song.id)
                                if (list.isNotEmpty()) {
                                    val urls = generateSequence { list }.flatten()
                                    urls.forEach {
                                        val (position, duration) = onMain { player.currentPosition to player.duration }
                                        if (duration - position >= 15_000 || state.value.backdropResult == BackdropResult.NONE) {
                                            // Only change if there's backdrop currently, or at 15 seconds left to prevent quick changes
                                            doUpdateBackdrop(audio.id, it)
                                            delay(2.minutes)
                                        }
                                    }
                                } else {
                                    clearBackdrop()
                                }
                            } catch (ex: CancellationException) {
                                throw ex
                            } catch (ex: Exception) {
                                Timber.e(ex, "Error fetching backdrops for %s", audio.id)
                                clearBackdrop()
                            }
                        } else {
                            clearBackdrop()
                        }
                    }
            }
        }

        private fun BaseItemDto.backdropImageUrls() =
            backdropImageTags?.sorted().orEmpty().mapIndexedNotNull { index, tag ->
                imageUrlService.getItemImageUrl(
                    itemId = id,
                    imageType = ImageType.BACKDROP,
                    tag = tag,
                    imageIndex = index,
                )
            }

        private suspend fun doUpdateBackdrop(
            itemId: UUID,
            imageUrl: String,
        ) {
            val (primaryColor, secondaryColor, tertiaryColor) =
                backdropService.extractColorsFromBackdrop(
                    imageUrl,
                ) ?: ExtractedColors.DEFAULT
            val backdropResult =
                BackdropResult(
                    itemId = itemId.toString(),
                    imageUrl = imageUrl,
                    primaryColor = primaryColor,
                    secondaryColor = secondaryColor,
                    tertiaryColor = tertiaryColor,
                )
            state.update { it.copy(backdropResult = backdropResult) }
        }

        private fun clearBackdrop() {
            state.update { it.copy(backdropResult = BackdropResult.NONE) }
        }

        fun moveQueue(
            index: Int,
            direction: MoveDirection,
        ) = viewModelScope.launchDefault { musicService.moveQueue(index, direction) }

        fun play(index: Int) = viewModelScope.launchDefault { musicService.playIndex(index) }

        /**
         * Play/pause from the page's own transport.
         *
         * The deck already has a play button, but the page draws its keys under the cover while
         * the deck is closed, and that key has to work without the player's overlay being open.
         * Reading the player's own state first keeps the two buttons from disagreeing: whichever
         * one is pressed, the next frame shows the same intent.
         */
        fun togglePlayPause() =
            viewModelScope.launchDefault {
                val current = state.value
                if (current.currentMediaItem?.isRadio == true && current.musicServiceState.radioUnavailable) {
                    musicService.playRadio(
                        current.currentMediaItem.radioBaseUrl ?: StarRadioConfig.DEFAULT_BASE_URL,
                    )
                } else {
                    if (player.isPlaying) player.pause() else player.play()
                }
                controllerViewState.pulseControls()
            }

        fun onBack() {
            navigationManager.goBack()
        }

        fun playNext(index: Int) = viewModelScope.launchDefault { musicService.moveQueue(index, 1) }

        fun removeFromQueue(index: Int) = viewModelScope.launchDefault { musicService.removeFromQueue(index) }

        fun stop() {
            viewModelScope.launchDefault {
                musicService.stop()
                navigationManager.goBack()
            }
        }

        override fun onFftDataCapture(
            visualizer: Visualizer,
            fft: ByteArray,
            samplingRate: Int,
        ) {
        }

        override fun onWaveFormDataCapture(
            visualizer: Visualizer,
            waveform: ByteArray,
            samplingRate: Int,
        ) {
            val resolution = 96
            val captureSize =
                Visualizer.getCaptureSizeRange()[1]
            val groupSize = (captureSize / resolution.toFloat()).toInt()
            val processed =
                waveform
                    .toList()
                    .chunked(groupSize)
                    .map { it.average().toInt() + 128 }
                    .toIntArray()
            viz.update { processed }
        }

        fun updatePreferences(prefs: AppPreferences) {
            viewModelScope.launchDefault {
                preferencesDataStore.updateData {
                    prefs
                }
            }
        }

        private fun initVisualizer() {
            viewModelScope.launchDefault {
                visualizerMutex.withLock {
                    val prefs = preferencesDataStore.data.first()
                    if (visualizer == null &&
                        state.value.visualizerPermissions &&
                        prefs.musicPreferences.showVisualizer
                    ) {
                        Timber.v("Creating visualizer")
                        visualizer =
                            Visualizer(onMain { player.audioSessionId }).apply {
                                captureSize = Visualizer.getCaptureSizeRange()[1]
                                setDataCaptureListener(
                                    this@NowPlayingViewModel,
                                    Visualizer.getMaxCaptureRate() / 3,
                                    true,
                                    false,
                                )
                                enabled = true
                            }
                    }
                }
            }
        }

        fun startVisualizer(
            permissionGranted: Boolean,
            updatePreferences: Boolean,
        ) {
            Timber.v("startVisualizer: permissionGranted=%s", permissionGranted)
            state.update {
                it.copy(
                    visualizerPermissions = permissionGranted,
                )
            }
            viewModelScope.launchDefault {
                if (updatePreferences || !permissionGranted) {
                    preferencesDataStore.updateData {
                        it.updateMusicPreferences { showVisualizer = permissionGranted }
                    }
                }
                initVisualizer()
            }
        }
    }
