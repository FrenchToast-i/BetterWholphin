package com.github.damontecres.wholphin.ui.playback

import androidx.compose.ui.platform.LocalContext

import androidx.compose.runtime.DisposableEffect

import android.provider.Settings

import android.content.pm.ActivityInfo

import android.content.ContextWrapper

import android.content.Context

import android.app.Activity

import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.expandIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.children
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.SubtitleView
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_SURFACE_VIEW
import androidx.media3.ui.compose.modifiers.resizeWithContentScale
import androidx.media3.ui.compose.state.rememberPlayPauseButtonState
import androidx.media3.ui.compose.state.rememberPresentationState
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.surfaceColorAtElevation
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.mpv.MpvPlayer
import com.github.damontecres.wholphin.preferences.AssPlaybackMode
import com.github.damontecres.wholphin.preferences.DpadSeekMode
import com.github.damontecres.wholphin.preferences.PlayerBackend
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.preferences.skipBackOnResume
import com.github.damontecres.wholphin.services.StarRadioConfig
import com.github.damontecres.wholphin.ui.AppColors
import com.github.damontecres.wholphin.ui.AspectRatios
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.components.BasicDialog
import com.github.damontecres.wholphin.ui.components.LoadingPage
import com.github.damontecres.wholphin.ui.components.isPhoneLayout
import com.github.damontecres.wholphin.ui.components.isPhonePortrait
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.playback.overlay.DpadSeekOverlay
import com.github.damontecres.wholphin.ui.playback.overlay.PauseIndicator
import com.github.damontecres.wholphin.ui.playback.overlay.PlaybackAction
import com.github.damontecres.wholphin.ui.playback.overlay.PlaybackOverlay
import com.github.damontecres.wholphin.ui.playback.overlay.SkipIndicator
import com.github.damontecres.wholphin.ui.playback.overlay.SkipSegmentButton
import com.github.damontecres.wholphin.ui.playback.overlay.rememberSeekBarState
import com.github.damontecres.wholphin.ui.preferences.subtitle.SubtitleSettings.applyTo
import com.github.damontecres.wholphin.ui.preferences.subtitle.SubtitleSettings.calculateEdgeSize
import com.github.damontecres.wholphin.ui.seasonEpisode
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.LocalReduceMotion
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.expressiveEffectsSpec
import com.github.damontecres.wholphin.ui.theme.expressiveSpatialSpec
import com.github.damontecres.wholphin.ui.watchparty.WatchPartyDialog
import com.github.damontecres.wholphin.util.ExceptionHandler
import com.github.damontecres.wholphin.util.LoadingState
import com.github.damontecres.wholphin.util.Media3SubtitleOverride
import io.github.peerless2012.ass.media.widget.AssSubtitleView
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.extensions.ticks
import timber.log.Timber
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * The actual playback page which shows media & playback controls
 */
@OptIn(UnstableApi::class)
@Composable
fun PlaybackPage(
    preferences: UserPreferences,
    destination: Destination,
    modifier: Modifier = Modifier,
    viewModel: PlaybackViewModel =
        hiltViewModel<PlaybackViewModel, PlaybackViewModel.Factory>(
            creationCallback = { it.create(destination) },
        ),
) {
    // Phones watch video in landscape. Auto-rotate off (locked portrait) keeps the current
    // orientation, which is the way to stay portrait if that is what the viewer wants.
    val rotationContext = LocalContext.current
    val rotationPhone = com.github.damontecres.wholphin.ui.components.isPhoneLayout()
    val rotationActivity = remember(rotationContext) { rotationContext.findActivity() }
    DisposableEffect(rotationActivity, rotationPhone) {
        val previous = rotationActivity?.requestedOrientation
        val autoRotate =
            Settings.System.getInt(rotationContext.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 1) == 1
        val rotate = rotationActivity != null && rotationPhone && autoRotate
        if (rotate) {
            rotationActivity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
        onDispose {
            if (rotationActivity != null && previous != null && previous != ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) {
                rotationActivity.requestedOrientation = previous
            } else if (rotate) {
                rotationActivity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }
    // Phones watch the film full-screen: the clock, battery and gesture pill over the picture
    // are not part of the film. The bars come back when the player closes.
    DisposableEffect(rotationActivity, rotationPhone) {
        val window = rotationActivity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        if (rotationPhone && controller != null) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (rotationPhone && controller != null) {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }
    LifecycleStartEffect(destination) {
        onStopOrDispose {
            // A streamed title whose library copy has landed re-opens that copy in its place, so
            // leaving the player picks up where the picture was rather than asking for the
            // stream again. The stream page pops itself first; the copy is pushed on top of the
            // page the viewer came from, at the stream's timestamp. After a hand-over the page is
            // already the library's copy, and re-opening it would restart the film.
            viewModel.leaveStreamForLibrary()?.let { resume ->
                viewModel.release()
                viewModel.navigationManager.goBack()
                viewModel.navigationManager.navigateTo(Destination.Playback(resume.itemId, resume.positionMs))
                return@onStopOrDispose
            }
            viewModel.release()
        }
    }
    val state by viewModel.state.collectAsState()
    when (val st = state.loading) {
        is LoadingState.Error -> {
            PlaybackErrorPage(
                error = st,
                onPlayWithTranscoding = viewModel::retryWithTranscoding,
                onBack = { viewModel.navigationManager.goBack() },
                modifier = modifier,
            )
        }

        LoadingState.Pending,
        LoadingState.Loading,
        -> {
            LoadingPage(modifier.background(Color.Black))
        }

        LoadingState.Success -> {
            val playerState by viewModel.currentPlayer.collectAsState()
            PlaybackPageContent(
                playerInstance = playerState!!,
                preferences = preferences,
                destination = destination,
                viewModel = viewModel,
                modifier = modifier,
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun PlaybackPageContent(
    playerInstance: PlayerInstance,
    preferences: UserPreferences,
    destination: Destination,
    modifier: Modifier = Modifier,
    viewModel: PlaybackViewModel,
) {
    val state by viewModel.state.collectAsState()
    val subtitleSearchState by viewModel.subtitleSearchState.collectAsState()
    val player = playerInstance.player
    val playerBackend = playerInstance.backend
    val phone = isPhoneLayout()
    val phonePortrait = isPhonePortrait()
    // Measured height of the player deck, used to lift subtitles clear of the controls.
    var controllerHeight by remember { mutableStateOf(0.dp) }
    // The end-of-video picks show during the last seconds or credits as well as at STATE_ENDED,
    // but never while the playlist still has a next episode to offer.
    val nearEnd by
        produceState(
            initialValue = false,
            key1 = player,
            key2 = state.endPicks,
            key3 = state.hasNext,
        ) {
            while (true) {
                val duration = player.duration
                val position = player.currentPosition
                value = duration > 0L && position >= duration - END_PICKS_LEAD_MS
                delay(400)
            }
        }
    val endPicksVisible =
        !state.isLiveTv &&
            state.endPicks.isNotEmpty() &&
            !state.hasNext &&
            state.nextUp == null &&
            !state.endPicksDismissed &&
            (state.endScreen || state.creditsReached || nearEnd)

    // A Star 102.5 Live TV channel is the radio station behind a logo video: show the same
    // synced lyric sheet as the Music tab, on the video player's own programme-date-time clock.
    val liveRadioLyricsViewModel: LiveTvRadioLyricsViewModel = hiltViewModel()
    val liveRadioBaseUrl =
        remember(state.isLiveTv, state.currentPlayback?.mediaSourceInfo?.path) {
            if (state.isLiveTv) {
                StarRadioConfig.baseUrlForStream(state.currentPlayback?.mediaSourceInfo?.path)
            } else {
                null
            }
        }
    LaunchedEffect(liveRadioBaseUrl, player) {
        if (liveRadioBaseUrl == null) {
            liveRadioLyricsViewModel.unbind()
            return@LaunchedEffect
        }
        liveRadioLyricsViewModel.bind(liveRadioBaseUrl)
        try {
            while (isActive) {
                liveRadioLyricsViewModel.tick(playerStreamTimeMs(player), player.currentPosition)
                delay(150.milliseconds)
            }
        } finally {
            liveRadioLyricsViewModel.unbind()
        }
    }
    val liveRadioLyrics by liveRadioLyricsViewModel.state.collectAsState()

    val prefs = preferences.appPreferences.playbackPreferences
    val scope = rememberCoroutineScope()
    val reduceMotion = LocalReduceMotion.current
    val liveGames by viewModel.liveGames.collectAsState()
    // The strip is built from the games that are on, so it is loaded once the channel is up
    // rather than held from the page that opened it: the player can be reached from the guide,
    // the sports tab or the Now board, and only the first of those had a list at hand.
    LaunchedEffect(state.isLiveTv) {
        if (state.isLiveTv) {
            viewModel.refreshLiveGames()
            viewModel.refreshLiveChannels()
        }
    }
    val density = LocalDensity.current
    LaunchedEffect(density) { viewModel.updateDensity(density) }
    val userDto by viewModel.currentUserDto.collectAsState()

    var showDebugInfo by remember { mutableStateOf(prefs.showDebugInfo) }
    // The game strip is a place inside the overlay, so it is opened either by its ball key on the
    // transport or by Up from fullscreen; the page owns the flag so the key handler outside the
    // overlay can reach it.
    var gamesDeck by remember { mutableStateOf(false) }

    var playbackDialog by remember { mutableStateOf<PlaybackDialogType?>(null) }

    // The sleep timer lives in the ViewModel, but its picker is a page-level dialog like the
    // caption and audio sheets, so the deck only has to raise a flag.
    var sleepTimerDialog by remember { mutableStateOf(false) }
    val sleepTimer by viewModel.sleepTimer.collectAsState()

    // Watch together: the deck's party capsule opens the same dialog the detail pages use, and a
    // guest's queue target is opened here so a host changing title moves the other television.
    val watchParty by viewModel.watchParty.collectAsState()
    val watchPartyJoin by viewModel.watchPartyJoinTarget.collectAsState()
    var watchPartyDialog by remember { mutableStateOf(false) }
    // The target can arrive before the page has resolved its title (the group's queue lands while
    // the player is still loading), so the current item is a key: the effect waits for it rather
    // than comparing against a `lateinit` that is not set yet.
    val watchPartyItemId = state.currentPlayback?.item?.id
    LaunchedEffect(watchPartyJoin, watchPartyDialog, watchPartyItemId) {
        if (watchPartyDialog) return@LaunchedEffect
        val target = watchPartyJoin ?: return@LaunchedEffect
        val currentId = watchPartyItemId ?: return@LaunchedEffect
        viewModel.consumeWatchPartyJoin()
        if (target.itemId != currentId) {
            viewModel.navigationManager.goBack()
            viewModel.navigationManager.navigateTo(Destination.Playback(target.itemId, target.positionMs))
        } else {
            viewModel.applyWatchPartyJoin(target)
        }
    }

    // The channel list over the game. Opening it does not touch the player, which is the point:
    // the viewer can look around without losing the channel they are on.
    val liveChannels by viewModel.liveChannels.collectAsState()
    var channelGuide by remember { mutableStateOf(false) }

    var contentScale by remember(playerBackend) {
        mutableStateOf(
            if (playerBackend == PlayerBackend.MPV) {
                ContentScale.FillBounds
            } else {
                prefs.globalContentScale.scale
            },
        )
    }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    LaunchedEffect(player, playbackSpeed) { player.setPlaybackSpeed(playbackSpeed) }

    LaunchedEffect(state.currentPlayback?.subtitleDelay) {
        (player as? MpvPlayer)?.subtitleDelay =
            state.currentPlayback?.subtitleDelay ?: Duration.ZERO
    }

    val presentationState = rememberPresentationState(player, false)
    val playbackState by rememberPlayerState(player)
    var showBuffering by remember { mutableStateOf(false) }
    LaunchedEffect(playbackState) {
        if (playbackState == PlayerState.BUFFERING) {
            // Delay before showing the loading indicator
            // So if buffering is quick, the UI won't flash
            delay(250)
            showBuffering = true
        } else {
            showBuffering = false
        }
    }
    val scaledModifier =
        Modifier.resizeWithContentScale(contentScale, presentationState.videoSizeDp)
    val focusRequester = remember { FocusRequester() }
    val playPauseState = rememberPlayPauseButtonState(player)
    val seekBarState = rememberSeekBarState(player, scope)

    LaunchedEffect(Unit) {
        focusRequester.tryRequestFocus()
    }
    val controllerViewState = remember { viewModel.controllerViewState }

    var skipIndicatorDuration by remember { mutableLongStateOf(0L) }
    LaunchedEffect(controllerViewState.controlsVisible) {
        // If controller shows/hides, immediately cancel the skip indicator
        skipIndicatorDuration = 0L
    }
    var skipPosition by remember { mutableLongStateOf(0L) }
    val updateSkipIndicator = { delta: Long ->
        if ((skipIndicatorDuration > 0 && delta < 0) || (skipIndicatorDuration < 0 && delta > 0)) {
            skipIndicatorDuration = 0
        }
        skipIndicatorDuration += delta
        skipPosition = player.currentPosition
    }
    val onDpadSeek: (Long) -> Unit = { deltaMs ->
        if (skipIndicatorDuration == 0L) {
            skipPosition = player.currentPosition
        }
        if ((skipIndicatorDuration > 0 && deltaMs < 0) ||
            (skipIndicatorDuration < 0 && deltaMs > 0)
        ) {
            skipIndicatorDuration = 0L
        }
        skipIndicatorDuration += deltaMs
        skipPosition =
            (skipPosition + deltaMs).coerceIn(
                minimumValue = 0L,
                maximumValue = player.duration.coerceAtLeast(0L),
            )
        seekBarState.onValueChange(skipPosition)
    }
    val keyHandler =
        remember(preferences, player, state.nextUp == null, state.isLiveTv, endPicksVisible) {
            PlaybackKeyHandler(
                player = player,
                controlsEnabled = state.nextUp == null && !endPicksVisible,
                skipWithLeftRight = true,
                seekForward = preferences.appPreferences.playbackPreferences.skipForwardMs.milliseconds,
                seekBack = preferences.appPreferences.playbackPreferences.skipBackMs.milliseconds,
                getDurationMs = { player.duration.coerceAtLeast(0L) },
                controllerViewState = controllerViewState,
                updateSkipIndicator = updateSkipIndicator,
                clearSkipIndicator = { skipIndicatorDuration = 0 },
                skipBackOnResume = preferences.appPreferences.playbackPreferences.skipBackOnResume,
                onInteraction = viewModel::reportInteraction,
                oneClickPause = preferences.appPreferences.playbackPreferences.oneClickPause,
                onStop = {
                    player.stop()
                    viewModel.navigationManager.goBack()
                },
                onPlaybackDialogTypeClick = { playbackDialog = it },
                isDpadSeekVisible = {
                    prefs.dpadSeekMode == DpadSeekMode.SEEKBAR_TRICKPLAY && skipIndicatorDuration != 0L
                },
                onDpadSeek = onDpadSeek,
                dpadSeekMode = prefs.dpadSeekMode,
                onSeekToNext = viewModel::playNextUp,
                onPSeekToPrevious = viewModel::playPrevious,
                onShowGames = {
                    val hasGames = viewModel.liveGames.value.size > 1
                    if (hasGames) {
                        gamesDeck = true
                        controllerViewState.showControls(Long.MAX_VALUE)
                    } else if (state.isLiveTv) {
                        // The first Up on a channel can land before the guide has answered.
                        viewModel.refreshLiveGames()
                    }
                    hasGames
                },
                onChannelStep = { step -> viewModel.stepChannel(step) },
                nextEpisodeAvailable = {
                    val s = viewModel.state.value
                    !s.isLiveTv && (s.hasNext || s.nextUp != null || s.endPicks.isNotEmpty())
                },
            )
        }

    val onPlaybackActionClick: (PlaybackAction) -> Unit = {
        when (it) {
            is PlaybackAction.PlaybackSpeed -> {
                playbackSpeed = it.value
            }

            is PlaybackAction.Scale -> {
                contentScale = it.scale
            }

            PlaybackAction.ShowDebug -> {
                showDebugInfo = !showDebugInfo
            }

            PlaybackAction.ShowPlaylist -> {
                TODO()
            }

            PlaybackAction.ShowVideoFilterDialog -> {
                TODO()
            }

            is PlaybackAction.ToggleAudio -> {
                viewModel.changeAudioStream(it.index)
            }

            is PlaybackAction.ToggleCaptions -> {
                viewModel.changeSubtitleStream(it.index)
            }

            PlaybackAction.SearchCaptions -> {
                controllerViewState.hideControls()
                viewModel.searchForSubtitles()
            }

            PlaybackAction.Next -> {
                // TODO focus is lost
                viewModel.playNextUp()
            }

            PlaybackAction.Previous -> {
                val pos = player.currentPosition
                if (pos < player.maxSeekToPreviousPosition && state.hasPrevious) {
                    viewModel.playPrevious()
                } else {
                    player.seekToPrevious()
                }
            }

            is PlaybackAction.ChangeBitrate -> {
                viewModel.changeMaxBitrate(it.maxBitrate)
            }

            is PlaybackAction.SetLiveSource -> {
                viewModel.setLiveSource(it.direct)
            }
        }
    }

    val showSegment =
        state.currentSegment?.interacted == false &&
            state.nextUp == null && !endPicksVisible && !controllerViewState.controlsVisible && skipIndicatorDuration == 0L
    BackHandler(showSegment) {
        viewModel.updateSegment(state.currentSegment?.segment?.id, true)
    }

    Box(
        modifier
            .background(
                if (state.nextUp == null && !endPicksVisible) {
                    Color.Black
                } else {
                    MaterialTheme.colorScheme.background
                },
            ),
    ) {
        val expressive = LocalMaterialExpressive.current
        val playerSize by
            animateFloatAsState(
                targetValue = if (state.nextUp == null && !endPicksVisible) 1f else .6f,
                animationSpec =
                    if (expressive) {
                        expressiveSpatialSpec()
                    } else {
                        androidx.compose.animation.core.spring()
                    },
                label = "playerSize",
            )
        Box(
            modifier =
                Modifier
                    .fillMaxSize(playerSize)
                    .align(Alignment.TopCenter)
                    .onKeyEvent(keyHandler::onKeyEvent)
                    .focusRequester(focusRequester)
                    .focusable(),
        ) {
            var playerSurfaceSize by remember { mutableStateOf(IntSize.Zero) }
            PlayerSurface(
                player = player,
                surfaceType = SURFACE_TYPE_SURFACE_VIEW,
                modifier =
                    scaledModifier.onSizeChanged {
                        playerSurfaceSize = it
                    },
            )
            if (presentationState.coverSurface) {
                Box(
                    Modifier
                        .matchParentSize()
                        .background(Color.Black),
                ) {
                    LoadingPage(focusEnabled = false)
                }
            } else {
                AnimatedVisibility(
                    visible = showBuffering,
                    enter =
                        if (expressive) {
                            fadeIn(animationSpec = expressiveEffectsSpec())
                        } else {
                            fadeIn(tween(easing = LinearEasing))
                        },
                    exit =
                        if (expressive) {
                            fadeOut(animationSpec = expressiveEffectsSpec())
                        } else {
                            fadeOut(tween(easing = LinearEasing))
                        },
                    modifier = Modifier.matchParentSize(),
                ) {
                    LoadingPage(
                        focusEnabled = false,
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .background(AppColors.TransparentBlack25),
                    )
                }
            }

            val expressiveOverlay = LocalMaterialExpressive.current
            AnimatedVisibility(
                visible =
                    !controllerViewState.controlsVisible &&
                        skipIndicatorDuration != 0L &&
                        prefs.dpadSeekMode == DpadSeekMode.SEEKBAR_TRICKPLAY,
                enter =
                    if (expressiveOverlay) {
                        fadeIn(animationSpec = expressiveEffectsSpec()) +
                            slideInVertically(animationSpec = expressiveSpatialSpec()) { it / 2 }
                    } else {
                        fadeIn() + slideInVertically { it / 2 }
                    },
                exit =
                    if (expressiveOverlay) {
                        fadeOut(animationSpec = expressiveEffectsSpec()) +
                            slideOutVertically(animationSpec = expressiveSpatialSpec()) { it }
                    } else {
                        fadeOut() + slideOutVertically { it }
                    },
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter),
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    DpadSeekOverlay(
                        player = player,
                        seekPositionMs = skipPosition,
                        trickplayInfo = state.currentMediaInfo.trickPlayInfo,
                        trickplayUrlFor = viewModel::getTrickplayUrl,
                        modifier =
                            Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 16.dp)
                                .fillMaxWidth(.95f),
                    )
                }
                // Clear the overlay after a delay
                LaunchedEffect(skipIndicatorDuration) {
                    delay(1.5.seconds)
                    skipIndicatorDuration = 0L
                }
            }

            // If D-pad skipping, show the amount skipped in an animation
            if (!controllerViewState.controlsVisible && skipIndicatorDuration != 0L &&
                prefs.dpadSeekMode != DpadSeekMode.SEEKBAR_TRICKPLAY
            ) {
                // Skip time mode: show seek distance indicator
                SkipIndicator(
                    durationMs = skipIndicatorDuration,
                    onFinish = {
                        skipIndicatorDuration = 0L
                    },
                    modifier =
                        Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 70.dp),
                )
                // Show a small progress bar along the bottom of the screen
                if (prefs.dpadSeekMode == DpadSeekMode.SEEKBAR_MINIMAL) {
                    val percent = skipPosition.toFloat() / player.duration.toFloat()
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .align(Alignment.BottomCenter),
                        ) {
                            Box(
                                modifier =
                                    Modifier
                                        .align(Alignment.BottomStart)
                                        .background(MaterialTheme.colorScheme.border)
                                        .clip(RectangleShape)
                                        .height(3.dp)
                                        .fillMaxWidth(percent),
                            )
                        }
                    }
                }
            }

            val controlsVisible =
                remember(controllerViewState.controlsVisible, playbackDialog, subtitleSearchState, sleepTimerDialog) {
                    controllerViewState.controlsVisible ||
                        playbackDialog != null ||
                        sleepTimerDialog ||
                        subtitleSearchState.status != SubtitleSearchStatus.Inactive
                }
            if (!controlsVisible && skipIndicatorDuration == 0L) {
                PauseIndicator(
                    player = player,
                    modifier =
                        Modifier
                            .align(Alignment.Center),
                )
            }

            var subtitleStyleAppliedForHdr by remember { mutableStateOf(state.currentMediaInfo.videoStream?.hdr == true) }
            val subtitleSettings =
                remember(state.currentMediaInfo) {
                    Timber.v("subtitle choice: ${state.currentMediaInfo.videoStream?.hdr}")
                    val useSeparate =
                        preferences.appPreferences.interfacePreferences.subtitlesPreferences.useSeparateHdr
                    if (useSeparate && state.currentMediaInfo.videoStream?.hdr == true) {
                        preferences.appPreferences.interfacePreferences.hdrSubtitlesPreferences
                    } else {
                        preferences.appPreferences.interfacePreferences.subtitlesPreferences
                    }
                }
            val subtitleImageOpacity =
                remember(subtitleSettings) { subtitleSettings.imageSubtitleOpacity / 100f }

            // Subtitles
            val subtitleMaxSize by
                animateFloatAsState(
                    // Phone subtitles stay at full height and shift up above the open deck below;
                    // shrinking the view instead put them behind the deck in landscape.
                    targetValue = if (phone) 1f else if (controllerViewState.controlsVisible) .7f else 1f,
                    animationSpec =
                        if (LocalMaterialExpressive.current) {
                            expressiveSpatialSpec<Float>()
                        } else {
                            androidx.compose.animation.core.spring()
                        },
                    label = "subtitleMaxSize",
                )
            val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val subtitleBottomPadding by
                animateDpAsState(
                    targetValue =
                        if (phone && controllerViewState.controlsVisible) {
                            controllerHeight + navBottom + 16.dp
                        } else {
                            0.dp
                        },
                    animationSpec = tween(if (reduceMotion) 0 else 180),
                    label = "subtitleBottomPadding",
                )
            val isImageSubtitles =
                remember(state.subtitleCues) { state.subtitleCues.firstOrNull()?.bitmap != null }

            // Reset cueCount when density changes to force re-applying subtitle style
            var cueCount by remember(density) { mutableIntStateOf(0) }

            val subtitleVisible =
                skipIndicatorDuration == 0L &&
                    state.currentPlayback?.subtitleIndexEnabled == true &&
                    !presentationState.coverSurface

            AndroidView(
                factory = { context ->
                    SubtitleView(context).apply {
                        subtitleSettings.applyTo(this)
                        playerInstance.assHandler?.let { assHandler ->
                            if (prefs.overrides.assPlaybackMode == AssPlaybackMode.ASS_LIBASS) {
                                Timber.v("Adding AssSubtitleView")
                                addView(
                                    AssSubtitleView(context, assHandler).apply {
                                        layoutParams =
                                            FrameLayout
                                                .LayoutParams(
                                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                                ).apply { gravity = Gravity.CENTER }
                                    },
                                )
                            }
                        }
                    }
                },
                update = { subtitleView ->
                    if (subtitleStyleAppliedForHdr != state.currentMediaInfo.videoStream?.hdr) {
                        // If the media has switched between SDR & HDR, reapply subtitle settings
                        Timber.v("Switching SDR/HDR, reapplying subtitle style")
                        subtitleSettings.applyTo(subtitleView)
                    }
                    subtitleView.setCues(state.subtitleCues)
                    if (state.subtitleCues.size > cueCount) {
                        Timber.i("Applying subtitle style to SubtitleView")
                        // The output creates a painter for each cue, so need to apply the changes when the number of cues increases
                        Media3SubtitleOverride(subtitleSettings.calculateEdgeSize(density))
                            .apply(subtitleView)
                        cueCount = state.subtitleCues.size
                    }
                    subtitleView.children.firstOrNull { it is AssSubtitleView }?.let {
                        (it as? AssSubtitleView)?.apply {
                            val resized =
                                layoutParams.let { it.width != playerSurfaceSize.width || it.height != playerSurfaceSize.height }

                            if (resized && playerSurfaceSize.width > 0 && playerSurfaceSize.height > 0) {
                                Timber.v("Resizing AssSubtitleView: %s", playerSurfaceSize)
                                layoutParams =
                                    FrameLayout
                                        .LayoutParams(
                                            playerSurfaceSize.width,
                                            playerSurfaceSize.height,
                                        ).apply { gravity = Gravity.CENTER }
                            }
                        }
                    }
                },
                onReset = {
                    it.setCues(null)
                },
                modifier =
                    Modifier
                        .fillMaxSize(subtitleMaxSize)
                        .padding(bottom = subtitleBottomPadding)
                        .align(Alignment.TopCenter)
                        .background(Color.Transparent)
                        .graphicsLayer {
                            alpha =
                                if (!subtitleVisible) {
                                    0f
                                } else if (isImageSubtitles) {
                                    subtitleImageOpacity
                                } else {
                                    1f
                                }
                        },
            )
            // Touch background for showing/hiding controls on phones. It sits above the video
            // and subtitles but below the controls, so a tap on a control never also toggles the
            // overlay (which used to dismiss the Remote dialog the moment it opened).
            if (phone) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectTapGestures {
                                    if (controllerViewState.controlsVisible) {
                                        controllerViewState.hideControls()
                                    } else {
                                        controllerViewState.showControls()
                                    }
                                }
                            },
                )
            }

            // The radio lyric sheet for a Star 102.5 Live TV channel. Drawn under the player
            // controls so the transport stays on top; it takes no focus.
            val liveLyricsSheet = liveRadioLyrics.lyrics
            if (liveLyricsSheet != null) {
                LiveTvRadioLyricsPane(
                    lyrics = liveLyricsSheet,
                    currentLyricPosition = liveRadioLyrics.currentLyricIndex,
                    positionMs = liveRadioLyrics.positionMs,
                    modifier =
                        Modifier
                            .align(Alignment.CenterEnd)
                            .padding(WindowInsets.systemBars.asPaddingValues())
                            .padding(horizontal = 24.dp, vertical = 32.dp)
                            .width(340.dp)
                            .fillMaxHeight(0.78f),
                )
            }

            // The playback controls

            PlaybackOverlay(
                modifier =
                    Modifier
                        .padding(WindowInsets.safeDrawing.asPaddingValues())
                        .fillMaxSize()
                        .background(Color.Transparent),
                item = state.currentPlayback?.item,
                player = player,
                controllerViewState = controllerViewState,
                showPlay = playPauseState.showPlay,
                previousEnabled = true,
                nextEnabled = state.hasNext,
                seekEnabled = true,
                seekForward = preferences.appPreferences.playbackPreferences.skipForwardMs.milliseconds,
                seekBack = preferences.appPreferences.playbackPreferences.skipBackMs.milliseconds,
                skipBackOnResume = preferences.appPreferences.playbackPreferences.skipBackOnResume,
                onPlaybackActionClick = onPlaybackActionClick,
                onClickPlaybackDialogType = { playbackDialog = it },
                onSeekBarChange = seekBarState::onValueChange,
                showDebugInfo = showDebugInfo,
                currentPlayback = state.currentPlayback,
                chapters = state.currentMediaInfo.chapters,
                trickplayInfo = state.currentMediaInfo.trickPlayInfo,
                trickplayUrlFor = viewModel::getTrickplayUrl,
                queue = remember(state.playlistIndex, state.playlist) { state.upcomingItems },
                onClickPlaylist = viewModel::playItemInPlaylist,
                currentSegment = state.currentSegment?.segment,
                showClock = preferences.appPreferences.interfacePreferences.showClock,
                analyticsState = state.analyticsState,
                sleepTimerRemainingSeconds = sleepTimer?.remainingSeconds,
                onSleepTimerClick = { sleepTimerDialog = true },
                watchParty = watchParty,
                onWatchPartyClick = { watchPartyDialog = true },
                isLive = state.isLiveTv,
                games = liveGames,
                currentChannelId = state.currentPlayback?.item?.id,
                gamesOpen = gamesDeck,
                onGamesOpenChange = { gamesDeck = it },
                onSelectGame = { viewModel.switchToChannel(it.channelId) },
                showRecord = state.isLiveTv,
                onRecord = viewModel::recordCurrentProgram,
                onShowChannelGuide = { channelGuide = true },
                onControllerHeightChange = { controllerHeight = it },
            )

            if (channelGuide) {
                LiveChannelGuideDialog(
                    channels = liveChannels,
                    currentChannelId = state.currentPlayback?.item?.id,
                    onSelect = { channel ->
                        channelGuide = false
                        viewModel.switchToChannel(channel.id)
                    },
                    onDismissRequest = { channelGuide = false },
                )
            }

            if (watchPartyDialog) {
                WatchPartyDialog(
                    title = state.currentPlayback?.item?.title,
                    onDismissRequest = { watchPartyDialog = false },
                    onStartParty = {
                        watchPartyDialog = false
                        viewModel.startWatchPartyNow()
                    },
                    onJoined = { target ->
                        watchPartyDialog = false
                        if (watchPartyItemId != null && target.itemId != watchPartyItemId) {
                            viewModel.navigationManager.goBack()
                            viewModel.navigationManager.navigateTo(
                                Destination.Playback(target.itemId, target.positionMs),
                            )
                        } else {
                            viewModel.applyWatchPartyJoin(target)
                        }
                    },
                )
            }

        }

        // Ask to skip intros, etc button
        val expressiveSkip = LocalMaterialExpressive.current
        AnimatedVisibility(
            visible = showSegment,
            enter =
                when {
                    reduceMotion -> fadeIn(tween(120))
                    expressiveSkip ->
                        fadeIn(animationSpec = expressiveEffectsSpec()) +
                            scaleIn(animationSpec = expressiveSpatialSpec(), initialScale = 0.92f)
                    else -> fadeIn() + expandIn()
                },
            exit =
                when {
                    reduceMotion -> fadeOut(tween(120))
                    expressiveSkip ->
                        fadeOut(animationSpec = expressiveEffectsSpec()) +
                            scaleOut(animationSpec = expressiveSpatialSpec(), targetScale = 0.92f)
                    else -> shrinkOut() + fadeOut()
                },
            modifier =
                Modifier
                    .then(
                        if (phone) {
                            Modifier
                                .padding(WindowInsets.safeDrawing.asPaddingValues())
                                .padding(16.dp)
                        } else {
                            Modifier.padding(40.dp)
                        },
                    ).align(Alignment.BottomEnd),
        ) {
            state.currentSegment?.let { segment ->
                val focusRequester = remember { FocusRequester() }
                LaunchedEffect(Unit) {
                    focusRequester.tryRequestFocus()
                    delay(10.seconds)
                    viewModel.updateSegment(segment.segment.id, true)
                }
                SkipSegmentButton(
                    type = segment.segment.type,
                    onClick = {
                        viewModel.updateSegment(segment.segment.id, false)
                    },
                    modifier = Modifier.focusRequester(focusRequester),
                )
            }
        }

        // End-of-video picks: three learned suggestions, first card focused.
        BackHandler(endPicksVisible) {
            if (player.isPlaying) {
                viewModel.dismissEndPicks()
            } else {
                viewModel.navigationManager.goBack()
            }
        }
        AnimatedVisibility(
            visible = endPicksVisible,
            enter = if (reduceMotion) fadeIn(tween(120)) else fadeIn(tween(180)) + expandIn(),
            exit = if (reduceMotion) fadeOut(tween(120)) else shrinkOut() + fadeOut(),
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(1 - playerSize),
        ) {
            EndPicksOverlay(
                picks = state.endPicks,
                onPick = { pick ->
                    viewModel.reportInteraction()
                    controllerViewState.hideControls()
                    viewModel.playPick(pick)
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Next up episode
        BackHandler(state.nextUp != null) {
            if (player.isPlaying) {
                scope.launch(ExceptionHandler()) {
                    viewModel.cancelUpNextEpisode()
                }
            } else {
                viewModel.navigationManager.goBack()
            }
        }
        AnimatedVisibility(
            visible = state.nextUp != null,
            enter =
                when {
                    reduceMotion -> fadeIn(tween(120))
                    expressiveSkip ->
                        fadeIn(animationSpec = expressiveEffectsSpec()) +
                            scaleIn(animationSpec = expressiveSpatialSpec(), initialScale = 0.92f)
                    else -> fadeIn() + expandIn()
                },
            exit =
                when {
                    reduceMotion -> fadeOut(tween(120))
                    expressiveSkip ->
                        fadeOut(animationSpec = expressiveEffectsSpec()) +
                            scaleOut(animationSpec = expressiveSpatialSpec(), targetScale = 0.92f)
                    else -> shrinkOut() + fadeOut()
                },
            modifier =
                Modifier
                    .align(Alignment.BottomCenter),
        ) {
            state.nextUp?.let {
                // A sleep timer is an instruction to stop, not to roll into another episode:
                // the next-up card waits for the viewer instead of starting one the timer would
                // cut in half.
                var autoPlayEnabled by remember { mutableStateOf(viewModel.shouldAutoPlayNextUp() && sleepTimer == null) }
                var timeLeft by remember {
                    mutableLongStateOf(
                        preferences.appPreferences.playbackPreferences.autoPlayNextDelaySeconds,
                    )
                }
                BackHandler(timeLeft > 0 && autoPlayEnabled) {
                    timeLeft = -1
                    autoPlayEnabled = false
                }
                if (autoPlayEnabled) {
                    LaunchedEffect(Unit) {
                        if (timeLeft == 0L) {
                            viewModel.playNextUp()
                        } else {
                            while (timeLeft > 0) {
                                delay(1.seconds)
                                timeLeft--
                            }
                            if (timeLeft == 0L && autoPlayEnabled) {
                                viewModel.playNextUp()
                            }
                        }
                    }
                }
                NextUpEpisode(
                    title =
                        listOfNotNull(
                            it.data.seasonEpisode,
                            it.name,
                        ).joinToString(" - "),
                    description = it.data.overview,
                    imageUrl = LocalImageUrlService.current.rememberImageUrl(it),
                    aspectRatio = it.aspectRatio ?: AspectRatios.WIDE,
                    onClick = {
                        viewModel.reportInteraction()
                        controllerViewState.hideControls()
                        viewModel.playNextUp()
                    },
                    timeLeft = if (autoPlayEnabled) timeLeft.seconds else null,
                    // The Next key starts the episode now, so the card says so instead of leaving
                    // the viewer to find the one key that skips their own countdown. Phones have
                    // no Next key, so the hint is for televisions only.
                    hint = if (phone) null else stringResource(R.string.playback_next_up_hint),
                    runtime = it.data.runTimeTicks?.ticks,
                    modifier =
                        Modifier
                            .padding(8.dp)
                            // Portrait phones wrap the next-up prompt around its content so the
                            // card and text stay close together instead of floating in a tall panel.
                            .then(
                                if (phonePortrait) {
                                    Modifier.wrapContentHeight()
                                } else {
                                    Modifier.fillMaxHeight(1 - playerSize)
                                },
                            )
                            .fillMaxWidth(
                                if (phone) {
                                    if (phonePortrait) .94f else .86f
                                } else {
                                    .66f
                                },
                            ).align(Alignment.BottomCenter)
                            .background(
                                // Over video there is nothing to refract, so glass mode uses the
                                // player's smoked tint instead of the theme's opaque surface.
                                if (LocalLiquidGlass.current) {
                                    Color.Black.copy(alpha = 0.62f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceColorAtElevation(2.dp)
                                },
                                shape =
                                    if (LocalMaterialExpressive.current) {
                                        ExpressiveTokens.cardShape
                                    } else {
                                        RoundedCornerShape(if (LocalLiquidGlass.current) 16.dp else 8.dp)
                                    },
                            ),
                )
            }
        }
    }

    if (subtitleSearchState.status != SubtitleSearchStatus.Inactive) {
        val wasPlaying = remember { player.isPlaying }
        LaunchedEffect(Unit) {
            player.pause()
        }
        val onDismissRequest = {
            if (wasPlaying) {
                player.play()
            }
            viewModel.cancelSubtitleSearch()
        }
        BasicDialog(
            onDismissRequest = onDismissRequest,
            properties =
                DialogProperties(
                    usePlatformDefaultWidth = false,
                ),
        ) {
            Box(modifier = Modifier.padding(24.dp)) {
                DownloadSubtitlesContent(
                    state = subtitleSearchState.status,
                    language = subtitleSearchState.language,
                    onSearch = { lang ->
                        viewModel.searchForSubtitles(lang)
                    },
                    onClickDownload = {
                        viewModel.downloadAndSwitchSubtitles(it.id, wasPlaying)
                    },
                    modifier =
                        Modifier
                            .widthIn(max = 640.dp)
                            .heightIn(max = 400.dp),
                )
            }
        }
    }

    if (sleepTimerDialog) {
        SleepTimerDialog(
            currentMinutes = sleepTimer?.minutes,
            onDismissRequest = {
                sleepTimerDialog = false
                if (controllerViewState.controlsVisible) {
                    controllerViewState.pulseControls()
                }
            },
            onSelect = { minutes ->
                sleepTimerDialog = false
                viewModel.setSleepTimer(minutes)
                controllerViewState.pulseControls()
            },
        )
    }

    playbackDialog?.let { type ->
        PlaybackDialog(
            type = type,
            settings =
                PlaybackSettings(
                    showDebugInfo = showDebugInfo,
                    audioIndex = state.currentPlayback?.audioIndex,
                    audioStreams = state.currentMediaInfo.audioStreams,
                    subtitleIndex = state.currentPlayback?.subtitleIndex,
                    subtitleStreams = state.currentMediaInfo.subtitleStreams,
                    playbackSpeed = playbackSpeed,
                    contentScale = contentScale,
                    subtitleDelay = state.currentPlayback?.subtitleDelay ?: Duration.ZERO,
                    hasSubtitleDownloadPermission =
                        remember(userDto) { userDto?.policy?.let { it.isAdministrator || it.enableSubtitleManagement } == true },
                    // TODO Passing through audio prevents changing playback speed
                    // See https://github.com/damontecres/Wholphin/issues/164
                    playbackSpeedEnabled = playerBackend == PlayerBackend.MPV || state.currentPlayback?.audioDecoder != null,
                    maxBitrate = state.maxBitrate,
                    isLiveTv = state.isLiveTv,
                    liveDirectSource = state.liveDirectSource,
                    liveDirectSourceAvailable = state.liveDirectSourceAvailable,
                    transcodingAllowed = state.transcodingAllowed,
                ),
            onDismissRequest = {
                playbackDialog =
                    when (type) {
                        // Go back to settings dialog
                        PlaybackDialogType.PLAYBACK_SPEED,
                        PlaybackDialogType.VIDEO_SCALE,
                        PlaybackDialogType.LIVE_SOURCE,
                        -> PlaybackDialogType.SETTINGS

                        else -> null
                    }
                if (controllerViewState.controlsVisible) {
                    controllerViewState.pulseControls()
                }
            },
            onControllerInteraction = {
                controllerViewState.pulseControls(Long.MAX_VALUE)
            },
            onClickPlaybackDialogType = {
                if (it == PlaybackDialogType.SUBTITLE_DELAY) {
                    // Hide controls so subtitles are fully visible
                    controllerViewState.hideControls()
                }
                playbackDialog = it
            },
            onPlaybackActionClick = onPlaybackActionClick,
            onChangeSubtitleDelay = { viewModel.updateSubtitleDelay(it) },
            enableSubtitleDelay = player is MpvPlayer,
            enableVideoScale = player !is MpvPlayer,
        )
    }
}


private fun Context.findActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

/**
 * The wall-clock time (Unix ms) of the audio the player is rendering right now, if its HLS
 * playlist carries `EXT-X-PROGRAM-DATE-TIME`. Media3 maps that date onto the live window, so
 * `windowStartTimeMs + currentPosition` follows the player's own stream exactly; null for a
 * playlist without a programme date time (the caller then uses the measured relay delay).
 */
private fun playerStreamTimeMs(player: Player): Long? {
    val timeline = player.currentTimeline
    if (timeline.isEmpty) return null
    val window = Timeline.Window()
    timeline.getWindow(player.currentMediaItemIndex, window)
    val windowStartMs = window.windowStartTimeMs
    if (windowStartMs == C.TIME_UNSET) return null
    return windowStartMs + player.currentPosition
}
