package com.github.damontecres.wholphin.ui.playback

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.BuildConfig
import com.github.damontecres.wholphin.services.StarNowPlaying
import com.github.damontecres.wholphin.services.StarRadioConfig
import com.github.damontecres.wholphin.services.StarRadioPosition
import com.github.damontecres.wholphin.services.StarRadioService
import com.github.damontecres.wholphin.services.StarRadioTimeline
import com.github.damontecres.wholphin.services.hilt.StandardOkHttpClient
import com.github.damontecres.wholphin.ui.detail.music.ArchiveTuneTtmlFetcher
import com.github.damontecres.wholphin.ui.detail.music.JellyfinLyricsTransport
import com.github.damontecres.wholphin.ui.detail.music.LyricOutcome
import com.github.damontecres.wholphin.ui.detail.music.LyricScroller
import com.github.damontecres.wholphin.ui.detail.music.LyricSheet
import com.github.damontecres.wholphin.ui.detail.music.LyricsContent
import com.github.damontecres.wholphin.ui.detail.music.LyricsLoader
import com.github.damontecres.wholphin.ui.detail.music.RadioLyricsCache
import com.github.damontecres.wholphin.ui.detail.music.TtmlQuery
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.GlassPanel
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.jellyfin.sdk.api.client.ApiClient
import timber.log.Timber
import javax.inject.Inject
import java.util.UUID

/**
 * The synced lyric sheet for a Star 102.5 Live TV channel.
 *
 * The Live TV player is a video player, so it has no Music-tab Now Playing page. This view model
 * follows the same station feed and uses the video player's own stream clock (HLS
 * `EXT-X-PROGRAM-DATE-TIME` + `currentPosition`, see [PlaybackPageContent]) to place the
 * highlight at the audio the room hears. The fallback for a relay without a programme date time
 * is the station's measured [StarRadioConfig.STREAM_DELAY_MS]; Jellyfin's own relay playlist does
 * not carry `EXT-X-PROGRAM-DATE-TIME`, so that path is approximate until the server includes it.
 * The provider-direct path used on the home LAN has the clock and is exact.
 *
 * The UI calls [tick] on its 150 ms loop with the player's stream time; the view model is the
 * only place the audible item, position and lyric index are chosen.
 */
@HiltViewModel
internal class LiveTvRadioLyricsViewModel
    @Inject
    constructor(
        api: ApiClient,
        private val starRadioService: StarRadioService,
        @param:StandardOkHttpClient standardOkHttpClient: OkHttpClient,
    ) : ViewModel() {
        data class State(
            val stationBaseUrl: String? = null,
            /** The item the listener is hearing right now. */
            val nowPlaying: StarNowPlaying? = null,
            val lyrics: LyricSheet? = null,
            val positionMs: Long? = null,
            val currentLyricIndex: Int? = null,
            /** null before the first answer, true after success, false when the last fetch failed. */
            val reachable: Boolean? = null,
        )

        internal val state = MutableStateFlow(State())

        private val lyricSheetFormat =
            Json {
                ignoreUnknownKeys = true
                explicitNulls = false
                coerceInputValues = true
            }
        private val lyricLoader = LyricsLoader(JellyfinLyricsTransport(api), lyricSheetFormat)
        private val radioTtmlFetcher = ArchiveTuneTtmlFetcher(standardOkHttpClient, lyricSheetFormat)

        private var boundBaseUrl: String? = null
        private var stationJob: Job? = null
        private var feed: StarNowPlaying? = null
        private var previous: StarNowPlaying? = null
        private var fetchedAtMs: Long = 0L

        /** Lyric sheets already looked up, by track key; null means the lookup found none. */
        private val lyricSheets = mutableMapOf<String, LyricSheet?>()
        private val loadingTracks = mutableSetOf<String>()
        private var lastLogAtMs = 0L

        /** Start following the station whose stream URL the Live TV player is showing. */
        fun bind(baseUrl: String) {
            if (boundBaseUrl == baseUrl && stationJob?.isActive == true) return
            unbind()
            boundBaseUrl = baseUrl
            state.value = State(stationBaseUrl = baseUrl)
            stationJob =
                viewModelScope.launch {
                    starRadioService.acquire(baseUrl)
                    try {
                        starRadioService.state.collect { snapshot ->
                            val next = snapshot.nowPlaying
                            val old = feed
                            if (next == null) {
                                previous = null
                            } else if (old != null && old.trackKey != next.trackKey) {
                                previous = old
                            }
                            feed = next
                            fetchedAtMs = snapshot.fetchedAtMs
                            if (state.value.reachable != snapshot.reachable) {
                                state.update { it.copy(reachable = snapshot.reachable) }
                            }
                        }
                    } finally {
                        starRadioService.release()
                    }
                }
        }

        /** Stop following the station and release the feed poll. Safe to call more than once. */
        fun unbind() {
            stationJob?.cancel()
            stationJob = null
            boundBaseUrl = null
            feed = null
            previous = null
            fetchedAtMs = 0L
            lyricSheets.clear()
            loadingTracks.clear()
            lastLogAtMs = 0L
            state.value = State()
        }

        /**
         * Advance the highlight to [streamTimeUtcMs] (wall-clock time of the audio the player is
         * rendering). Pass null when the player has no programme date time; the measured relay
         * delay is used then.
         */
        fun tick(streamTimeUtcMs: Long?, playerPositionMs: Long? = null) {
            val currentFeed = feed ?: return
            val nowElapsedMs = SystemClock.elapsedRealtime()
            val fromClock =
                streamTimeUtcMs?.let {
                    StarRadioTimeline.audibleAtStreamTimeMs(currentFeed, previous, it)
                }
            val audible =
                fromClock
                    ?: StarRadioTimeline.audibleAtElapsedTimeMs(
                        feed = currentFeed,
                        previous = previous,
                        fetchedAtMs = fetchedAtMs,
                        nowElapsedMs = nowElapsedMs,
                        delayMs = StarRadioConfig.STREAM_DELAY_MS,
                    ) ?: return
            val item = audible.nowPlaying
            val trackKey = item.trackKey
            val itemId = item.lyricItemId
            if (itemId != null && trackKey !in lyricSheets && trackKey !in loadingTracks) {
                loadingTracks += trackKey
                viewModelScope.launch {
                    val outcome =
                        RadioLyricsCache.load(
                            itemId = itemId,
                            radio = item,
                            loadBase = { lyricLoader.load(itemId) },
                            upgrade = { radio -> TtmlQuery.from(radio)?.let { radioTtmlFetcher.fetch(it) } },
                        )
                    lyricSheets[trackKey] = (outcome as? LyricOutcome.Loaded)?.sheet
                    loadingTracks -= trackKey
                }
            }
            val lyrics = if (itemId != null) lyricSheets[trackKey] else null
            val index = lyrics?.let { LyricScroller.indexAt(it.lyrics, it.offsetMs + audible.positionMs) }
            val updated =
                state.value.copy(
                    nowPlaying = item,
                    lyrics = lyrics,
                    positionMs = audible.positionMs,
                    currentLyricIndex = index,
                )
            if (updated != state.value) state.value = updated

            // One debug line per half second lets the sync be measured on a device without
            // guessing: streamUtc and item are compared with the station's now-playing clock.
            val wallNow = System.currentTimeMillis()
            if (wallNow - lastLogAtMs >= 500L) {
                lastLogAtMs = wallNow
                if (BuildConfig.DEBUG) {
                    val raw =
                        streamTimeUtcMs?.let { StarRadioPosition.elapsedAtStreamTimeMs(item, it) }
                    Timber.d(
                        "StarTvSync item=%s streamUtc=%s posMs=%d lyricIndex=%s rawElapsed=%s playerPos=%s",
                        item.itemId?.toString() ?: "-",
                        streamTimeUtcMs?.toString() ?: "none",
                        audible.positionMs,
                        index?.toString() ?: "-",
                        raw?.toString() ?: "none",
                        playerPositionMs?.toString() ?: "none",
                    )
                }
            }
        }
    }

/**
 * A quiet glass pane on the right of the Live TV picture with the Current line and word
 * highlight. It takes no focus and does not touch the video surface, so the remote keeps working.
 */
@Composable
internal fun LiveTvRadioLyricsPane(
    lyrics: LyricSheet,
    currentLyricPosition: Int?,
    positionMs: Long?,
    modifier: Modifier = Modifier,
) {
    if (LocalLiquidGlass.current) {
        GlassPanel(
            modifier = modifier,
            scrim = 1f,
            shape = RoundedCornerShape(GlassTokens.panelRadius),
        ) {
            LyricsContent(
                lyrics = lyrics,
                currentLyricPosition = currentLyricPosition,
                positionMs = positionMs,
                glass = true,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
            )
        }
    } else {
        val expressive = LocalMaterialExpressive.current
        val shape = if (expressive) ExpressiveTokens.panelShape else RoundedCornerShape(GlassTokens.panelRadius)
        Box(
            modifier =
                modifier
                    .clip(shape)
                    .background(Color.Black.copy(alpha = 0.62f)),
        ) {
            LyricsContent(
                lyrics = lyrics,
                currentLyricPosition = currentLyricPosition,
                positionMs = positionMs,
                glass = false,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
            )
        }
    }
}
