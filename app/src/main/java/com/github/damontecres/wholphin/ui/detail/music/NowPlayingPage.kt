package com.github.damontecres.wholphin.ui.detail.music

import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.expressiveEffectsSpec
import com.github.damontecres.wholphin.ui.theme.expressiveSpatialSpec
import android.Manifest
import android.view.Gravity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.state.rememberCurrentMediaItemState
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.AudioItem
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.preferences.AppThemeColors
import com.github.damontecres.wholphin.preferences.BackdropStyle
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.ui.components.BasicDialog
import com.github.damontecres.wholphin.ui.components.Button as WholphinButton
import com.github.damontecres.wholphin.ui.components.ContextMenu
import com.github.damontecres.wholphin.ui.components.ContextMenuDialog
import com.github.damontecres.wholphin.ui.components.LoadingPage
import com.github.damontecres.wholphin.ui.components.QueueContextActions
import com.github.damontecres.wholphin.ui.findActivity
import com.github.damontecres.wholphin.ui.main.christmasSubtitle
import com.github.damontecres.wholphin.ui.nav.Backdrop
import com.github.damontecres.wholphin.ui.playback.PlaybackKeyHandler
import com.github.damontecres.wholphin.ui.playback.overlay.BottomDialog
import com.github.damontecres.wholphin.ui.playback.overlay.BottomDialogItem
import com.github.damontecres.wholphin.ui.theme.ChristmasLights
import com.github.damontecres.wholphin.ui.theme.ChristmasMode
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalTheme
import com.github.damontecres.wholphin.ui.theme.Snowfall
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.LoadingState
import kotlinx.coroutines.delay
import java.time.LocalDate
import kotlin.time.Duration.Companion.seconds

/**
 * The now-playing page: the record cover, the season's line under it in December, the lyric sheet
 * and the deck.
 *
 * The shape is a music page, not a video player that happens to carry audio. The cover sits at the
 * left on its shadow, the song's name beside it, the lyric sheet takes the right half and follows
 * the song line by line, and the transport lives under the cover where a hand reaches for it. The
 * video player's controls are not reused here: a seek bar and a volume slider are a film's
 * furniture.
 *
 * Up opens the deck (the buttons and the queue); Back closes it again. The remote is never held by
 * the lyrics, so the page never hands focus to a poem.
 */
@OptIn(UnstableApi::class)
@Composable
fun NowPlayingPage(
    modifier: Modifier = Modifier,
    viewModel: NowPlayingViewModel =
        hiltViewModel<NowPlayingViewModel, NowPlayingViewModel.Factory>(
            creationCallback = { it.create() },
        ),
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsState()
    val player = viewModel.player
    val currentMediaItem = rememberCurrentMediaItemState(player)
    val current = (currentMediaItem.mediaItem?.localConfiguration?.tag as? AudioItem)
    val isRadio = current?.isRadio == true || state.currentMediaItem?.isRadio == true
    LifecycleResumeEffect(isRadio) {
        if (isRadio) viewModel.setScreenVisible(true)
        onPauseOrDispose { if (isRadio) viewModel.setScreenVisible(false) }
    }

    val controllerViewState = viewModel.controllerViewState
    val preferences =
        viewModel.userPreferencesService.flow
            .collectAsState(
                UserPreferences(
                    AppPreferences.getDefaultInstance(),
                    null,
                ),
            ).value.appPreferences
    val musicPrefs = preferences.musicPreferences

    // The season's line, from the same calendar every other surface uses: the Christmas theme
    // only, in the season, and gone the rest of the year.
    val today = remember { LocalDate.now() }
    val season = ChristmasMode.season(today)
    val christmas = LocalTheme.current == AppThemeColors.CHRISTMAS && season != null
    val seasonCaption = season?.let { if (christmas) christmasSubtitle(it) else null }

    // A clock the page reads for itself: the cover's transport and the deck follow the same one,
    // so the two cannot disagree by the moment between two reads of the player.
    var position by remember { mutableStateOf(player.currentPosition) }
    var duration by remember { mutableStateOf(player.duration) }
    var playing by remember { mutableStateOf(player.isPlaying) }
    LaunchedEffect(player) {
        while (true) {
            position = player.currentPosition
            duration = player.duration
            playing = player.isPlaying
            delay(500)
        }
    }
    val radioDurationMs =
        state.radioNowPlaying?.durationSeconds
            ?.takeIf { it > 0.0 }
            ?.let { (it * 1000.0).toLong() } ?: 0L
    val displayPosition = if (isRadio) state.radioPositionMs ?: 0L else position
    val displayDuration = if (isRadio) radioDurationMs else duration

    val keyHandler =
        remember(preferences) {
            PlaybackKeyHandler(
                player = player,
                controlsEnabled = true,
                skipWithLeftRight = false,
                seekForward = 30.seconds,
                seekBack = 10.seconds,
                controllerViewState = controllerViewState,
                updateSkipIndicator = {},
                clearSkipIndicator = {},
                skipBackOnResume = null,
                onInteraction = viewModel::reportInteraction,
                oneClickPause = preferences.playbackPreferences.oneClickPause,
                onStop = {
                    viewModel.stop()
                },
                onPlaybackDialogTypeClick = { },
                getDurationMs = { player.duration },
                dpadSeekMode = preferences.playbackPreferences.dpadSeekMode,
                onSeekToNext = {
                    if (player.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT)) player.seekToNext()
                },
                onPSeekToPrevious = {
                    if (player.isCommandAvailable(Player.COMMAND_SEEK_TO_PREVIOUS)) player.seekToPrevious()
                },
            )
        }

    var showViewOptionsDialog by remember { mutableStateOf(false) }
    var showContextMenu by remember { mutableStateOf<ContextMenu.ForQueue?>(null) }

    // Up from the page opens the deck. This is the page's only key of its own; every other press
    // stays the player's, so pause, skip and stop behave exactly as they do in a film.
    var deckRequested by remember { mutableStateOf(false) }
    val pageFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { pageFocus.tryRequestFocus() }

    var showRationaleDialog by remember { mutableStateOf(false) }
    val launcher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) { isGranted ->
            viewModel.startVisualizer(isGranted, true)
        }

    Box(modifier) {
        Backdrop(
            backdrop = state.backdropResult,
            drawerIsOpen = false,
            backdropStyle = BackdropStyle.BACKDROP_DYNAMIC_COLOR,
            modifier = Modifier.fillMaxSize(),
            enableTopScrim = false,
            useExistingImageAsPlaceholder = true,
            crossfadeDuration = 1.5.seconds,
        )
        // A dark wash over the whole page: the palette wash is a colour, and copy over a bright
        // frame cannot be read from a sofa.
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.24f),
                            Color.Black.copy(alpha = 0.10f),
                            Color.Black.copy(alpha = 0.52f),
                        ),
                    ),
                ),
        )
        // The string of bulbs along the top of the page, in the season: the room the record is
        // playing in is decorated. Two short strings over the top bar's height, so the glass bar
        // still reads as glass and the lights hang under it like a mantelpiece.
        if (christmas) {
            ChristmasLights(
                modifier =
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                bulbCount = 22,
                height = 46.dp,
            )
        }
        // Snow across the page in the season, not only in a band: the record is playing in the
        // room the window looks into. Faint enough to read the lyrics through.
        if (christmas) {
            Snowfall(
                modifier = Modifier.fillMaxSize(),
                count = 70,
                alpha = 0.45f,
            )
        }
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .onPreviewKeyEvent { key ->
                        // Back is caught on the preview pass, before the player's key handler can
                        // pulse the deck open: a Back with the deck closed leaves the page on the
                        // first press, and a Back with the deck open closes only the deck.
                        if (key.type == KeyEventType.KeyDown && key.key == Key.Back) {
                            if (controllerViewState.controlsVisible || deckRequested) {
                                deckRequested = false
                                controllerViewState.hideControls()
                            } else {
                                viewModel.onBack()
                            }
                            true
                        } else {
                            keyHandler.onKeyEvent(key)
                        }
                    }.focusRequester(pageFocus)
                    .focusable(),
        )
        val deckVisible = controllerViewState.controlsVisible || deckRequested
        // The deck is a sheet over the bottom of the page. Leaving the body underneath put the
        // cover, the big track title and the page's transport behind the sheet's own clock,
        // buttons and queue, so the two sets of text read through each other. Fade the body out
        // while the deck is up; the backdrop, lights and snow stay.
        AnimatedVisibility(
            visible = !deckVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            NowPlayingBody(
                current = current,
                state = state,
                isRadio = isRadio,
                seasonCaption = seasonCaption,
                showLyrics = musicPrefs.showLyrics && state.hasLyrics,
                playing = playing,
                position = displayPosition,
                duration = displayDuration,
                onPrevious = {
                    if (player.isCommandAvailable(Player.COMMAND_SEEK_TO_PREVIOUS)) player.seekToPrevious()
                },
                onNext = {
                    if (player.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT)) player.seekToNext()
                },
                onPlayPause = viewModel::togglePlayPause,
                onOpenDeck = { deckRequested = true },
                modifier = Modifier.fillMaxSize(),
            )
        }

        val showContextForItem =
            remember {
                { fromLongClick: Boolean, index: Int, song: AudioItem ->
                    showContextMenu =
                        ContextMenu.ForQueue(
                            fromLongClick = fromLongClick,
                            item = song,
                            index = index,
                            actions =
                                QueueContextActions(
                                    onNavigate = { viewModel.navigationManager.navigateTo(it) },
                                    onClickPlay = { index, _ -> viewModel.play(index) },
                                    onClickPlayNext = { index, _ -> viewModel.playNext(index) },
                                    onClickRemoveFromQueue = { index, _ ->
                                        viewModel.removeFromQueue(
                                            index,
                                        )
                                    },
                                ),
                        )
                }
            }

        // Fallback when focus sits outside the page box (for example on a dialog's scrim).
        BackHandler {
            if (deckVisible) {
                deckRequested = false
                controllerViewState.hideControls()
            } else {
                viewModel.onBack()
            }
        }
        AnimatedVisibility(
            visible = deckVisible,
            enter =
                if (LocalMaterialExpressive.current) {
                    slideInVertically(animationSpec = expressiveSpatialSpec()) { it } +
                        fadeIn(animationSpec = expressiveEffectsSpec())
                } else {
                    slideInVertically { it } + fadeIn()
                },
            exit =
                if (LocalMaterialExpressive.current) {
                    slideOutVertically(animationSpec = expressiveSpatialSpec()) { it } +
                        fadeOut(animationSpec = expressiveEffectsSpec())
                } else {
                    slideOutVertically { it } + fadeOut()
                },
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
        ) {
            NowPlayingOverlay(
                state = state,
                player = player,
                current = current,
                controllerViewState = controllerViewState,
                onMoveQueue = { index, direction -> viewModel.moveQueue(index, direction) },
                onClickMore = { showViewOptionsDialog = true },
                onClickSong = { index, _ -> viewModel.play(index) },
                onClickMoreItem = { index, song -> showContextForItem.invoke(false, index, song) },
                onLongClickSong = { index, song -> showContextForItem.invoke(true, index, song) },
                onClickStop = { viewModel.stop() },
                // The line above the clock is the season's caption, not an "up next" label:
                // the old label only appeared at Christmas and drew over the cover art.
                kicker = seasonCaption,
                radioPositionMs = if (isRadio) state.radioPositionMs else null,
                radioDurationMs = if (isRadio) radioDurationMs else null,
                isRadio = isRadio,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (state.musicServiceState.loadingState is LoadingState.Loading) {
            LoadingPage(focusEnabled = false)
        }
    }
    showContextMenu?.let { contextMenu ->
        ContextMenuDialog(
            onDismissRequest = { showContextMenu = null },
            getMediaSource = null,
            contextMenu = contextMenu,
            preferredSubtitleLanguage = null,
        )
    }
    if (showViewOptionsDialog) {
        MusicViewOptionsDialog(
            appPreferences = preferences,
            onDismissRequest = { showViewOptionsDialog = false },
            onViewOptionsChange = { viewModel.updatePreferences(it) },
            onEnableVisualizer = {
                val showRationale =
                    context
                        .findActivity()
                        ?.shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO) == true
                when {
                    !state.visualizerPermissions && showRationale -> {
                        showRationaleDialog = true
                    }

                    !state.visualizerPermissions -> {
                        launcher.launch(Manifest.permission.RECORD_AUDIO)
                    }

                    else -> {
                        viewModel.startVisualizer(true, true)
                    }
                }
            },
        )
    }
    if (showRationaleDialog) {
        RecordAudioRationaleDialog(
            onDismissRequest = { showRationaleDialog = false },
            onClick = {
                showRationaleDialog = false
                launcher.launch(Manifest.permission.RECORD_AUDIO)
            },
        )
    }
}

/**
 * The page's body, above the deck.
 *
 * Two halves: the record on the left with its song and its transport, the lyric sheet on the
 * right. Without lyrics the cover takes the middle of the frame, so an unlyricked song is not a
 * lopsided page with an empty half.
 */
@OptIn(UnstableApi::class)
@Composable
private fun NowPlayingBody(
    current: AudioItem?,
    state: NowPlayingState,
    isRadio: Boolean,
    seasonCaption: String?,
    showLyrics: Boolean,
    playing: Boolean,
    position: Long,
    duration: Long,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onPlayPause: () -> Unit,
    onOpenDeck: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // A 1080p television is only 540dp tall. The roomy layout (250dp cover, 168dp bottom
    // gutter for the deck) is taller than that, which clipped the track heading in half and
    // pushed the page's transport off screen. Tighten the cover and the gutters when the page
    // is short; large panels keep the original proportions.
    BoxWithConstraints(modifier) {
        val compact = maxHeight < 600.dp
        val gap = if (compact) 10.dp else 16.dp
        val coverSize =
            when {
                showLyrics -> if (compact) 210.dp else 250.dp
                compact -> 250.dp
                else -> 300.dp
            }
        Row(
            horizontalArrangement = Arrangement.spacedBy(if (compact) 32.dp else 40.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(
                        start = 56.dp,
                        end = 56.dp,
                        top = if (compact) 36.dp else 64.dp,
                        bottom = if (compact) 32.dp else 168.dp,
                    ),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(gap),
                modifier = Modifier.width(if (showLyrics) 400.dp else 520.dp),
            ) {
                if (isRadio) {
                    // The station's image is a wide wordmark, not a sleeve: fitted into the square
                    // cover it shrank to a smudge on a black tile. Show it on a proportional plate.
                    StarRadioLogo(
                        width = if (showLyrics) 340.dp else 400.dp,
                        height = if (showLyrics) 64.dp else 76.dp,
                        corner = 14.dp,
                    )
                } else {
                    AlbumCover(
                        current = current,
                        size = coverSize,
                    )
                }
            if (seasonCaption != null) {
                SeasonCaption(seasonCaption)
            }
            TrackHeading(
                current = current,
                radio = state.radioNowPlaying,
                unavailable = state.musicServiceState.radioUnavailable,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TransportStrip(
                    playing = playing,
                    positionMs = position.takeIf { it > 0 },
                    durationMs = duration.takeIf { it > 0 },
                    canSkipPrevious = !isRadio,
                    canSkipNext = !isRadio,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    showSkip = !isRadio,
                )
                DeckKey(onClick = onOpenDeck)
            }
        }
        if (showLyrics) {
            LyricsPane(
                lyrics = state.lyrics,
                currentLyricPosition = state.currentLyricIndex,
                positionMs = position.takeIf { it > 0 },
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(),
            )
        } else {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                horizontalAlignment = Alignment.Start,
            ) {
                Spacer(Modifier.height(2.dp))
                // One quiet state for the half of the page beside the cover. The now-playing line
                // already sits beside the cover, so radio repeats the station's own message here
                // only when there is nothing else to say (no stream, no feed, no words).
                when {
                    state.hasLyrics -> {
                        MusicKicker(stringResource(R.string.music_lyrics_off_kicker))
                        Text(
                            text = stringResource(R.string.music_lyrics_off),
                            style = GlassType.meta,
                            color = Color.White.copy(alpha = 0.6f),
                        )
                    }

                    state.lyricOutcome == LyricOutcome.Loading -> {
                        Text(
                            text = stringResource(R.string.music_lyrics_loading),
                            style = GlassType.meta,
                            color = Color.White.copy(alpha = 0.5f),
                        )
                    }

                    state.lyricOutcome == LyricOutcome.Unavailable -> {
                        MusicKicker(stringResource(R.string.music_lyrics_unavailable_kicker))
                        Text(
                            text = stringResource(R.string.music_lyrics_unavailable),
                            style = GlassType.meta,
                            color = Color.White.copy(alpha = 0.6f),
                        )
                    }

                    state.lyricOutcome == LyricOutcome.PermissionRequired -> {
                        MusicKicker(stringResource(R.string.music_lyrics_permission_kicker))
                        Text(
                            text = stringResource(R.string.music_lyrics_permission),
                            style = GlassType.meta,
                            color = Color.White.copy(alpha = 0.6f),
                        )
                    }

                    isRadio && state.musicServiceState.radioUnavailable -> {
                        MusicKicker(stringResource(R.string.star_radio_name))
                        Text(
                            text = stringResource(R.string.star_radio_stream_unavailable),
                            style = GlassType.meta,
                            color = Color.White.copy(alpha = 0.6f),
                        )
                    }

                    isRadio && state.radioNowPlaying == null && state.radioReachable == false -> {
                        MusicKicker(stringResource(R.string.star_radio_name))
                        Text(
                            text = stringResource(R.string.star_radio_info_unavailable),
                            style = GlassType.meta,
                            color = Color.White.copy(alpha = 0.6f),
                        )
                    }

                    isRadio -> {
                        MusicKicker(stringResource(R.string.star_radio_name))
                        Text(
                            text = stringResource(R.string.music_no_lyrics),
                            style = GlassType.meta,
                            color = Color.White.copy(alpha = 0.6f),
                        )
                    }

                    else -> MusicKicker(stringResource(R.string.music_no_lyrics))
                }
            }
        }
    }
    }
}

/** The one key that opens the queue: a capsule, so it reads as a door and not as a control. */
@Composable
private fun DeckKey(onClick: () -> Unit) {
    if (LocalLiquidGlass.current) {
        WholphinButton(
            onClick = onClick,
            glassFilled = true,
        ) {
            Text(text = stringResource(R.string.queue))
        }
    } else {
        Button(
            onClick = onClick,
        ) {
            Text(text = stringResource(R.string.queue))
        }
    }
}

@Composable
fun NowPlayingBottomDialog(
    showDebugInfo: Boolean,
    lyricsActive: Boolean,
    songHasLyrics: Boolean,
    onDismissRequest: () -> Unit,
    onClickShowDebug: () -> Unit,
    onClickLyrics: () -> Unit,
) {
    val choices =
        mapOf(
            BottomDialogItem(
                data = 0,
                headline = stringResource(if (showDebugInfo) R.string.hide_debug_info else R.string.show_debug_info),
                supporting = null,
            ) to onClickShowDebug,
            BottomDialogItem(
                data = 0,
                headline = stringResource(if (lyricsActive) R.string.hide_lyrics else R.string.show_lyrics),
                supporting = if (songHasLyrics) stringResource(R.string.song_has_lyrics) else null,
            ) to onClickLyrics,
        )

    BottomDialog(
        choices = choices.keys.toList(),
        onDismissRequest = {
            onDismissRequest.invoke()
        },
        onSelectChoice = { _, choice ->
            choices[choice]?.invoke()
            onDismissRequest.invoke()
        },
        gravity = Gravity.START,
    )
}

@Composable
private fun RecordAudioRationaleDialog(
    onDismissRequest: () -> Unit,
    onClick: () -> Unit,
) {
    BasicDialog(
        onDismissRequest = onDismissRequest,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(16.dp),
        ) {
            Text(
                text = stringResource(R.string.visualizer_rationale),
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (LocalLiquidGlass.current) {
                WholphinButton(
                    onClick = onClick,
                    glassFilled = true,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    Text(text = stringResource(R.string.continue_string))
                }
            } else {
                Button(
                    onClick = onClick,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    Text(
                        text = stringResource(R.string.continue_string),
                    )
                }
            }
        }
    }
}
