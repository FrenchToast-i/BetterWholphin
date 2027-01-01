package com.github.damontecres.wholphin.ui.playback.overlay

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOut
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.WatchParty
import com.github.damontecres.wholphin.data.model.Chapter
import com.github.damontecres.wholphin.data.model.PlaylistItem
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.components.TimeDisplay
import com.github.damontecres.wholphin.ui.isNotNullOrBlank
import com.github.damontecres.wholphin.ui.playback.AnalyticsState
import com.github.damontecres.wholphin.ui.playback.ControllerViewState
import com.github.damontecres.wholphin.ui.playback.CurrentPlayback
import com.github.damontecres.wholphin.ui.playback.LiveGame
import com.github.damontecres.wholphin.ui.playback.PlaybackDialogType
import com.github.damontecres.wholphin.ui.playback.StreamOption
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalReduceMotion
import com.github.damontecres.wholphin.ui.theme.glassPlayerDeck
import com.github.damontecres.wholphin.ui.theme.expressiveEffectsSpec
import com.github.damontecres.wholphin.ui.theme.expressiveSpatialSpec
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.MediaSegmentDto
import org.jellyfin.sdk.model.api.TrickplayInfo
import java.util.UUID
import kotlin.time.Duration

/**
 * The overlay during playback showing controls, seek preview image, debug info, etc
 */
@Composable
fun PlaybackOverlay(
    item: BaseItem?,
    chapters: List<Chapter>,
    player: Player,
    controllerViewState: ControllerViewState,
    showPlay: Boolean,
    showClock: Boolean,
    previousEnabled: Boolean,
    nextEnabled: Boolean,
    seekEnabled: Boolean,
    seekBack: Duration,
    skipBackOnResume: Duration?,
    seekForward: Duration,
    onPlaybackActionClick: (PlaybackAction) -> Unit,
    onClickPlaybackDialogType: (PlaybackDialogType) -> Unit,
    onSeekBarChange: (Long) -> Unit,
    showDebugInfo: Boolean,
    currentPlayback: CurrentPlayback?,
    /** The best few stream sources, best first; empty when not streaming. */
    streamOptions: List<StreamOption> = emptyList(),
    onSelectStream: (Int) -> Unit = {},
    currentSegment: MediaSegmentDto?,
    analyticsState: AnalyticsState,
    queue: List<PlaylistItem>,
    modifier: Modifier = Modifier,
    sleepTimerRemainingSeconds: Int? = null,
    onSleepTimerClick: () -> Unit = {},
    trickplayInfo: TrickplayInfo? = null,
    trickplayUrlFor: (Int) -> String? = { null },
    onClickPlaylist: (BaseItem) -> Unit = {},
    seekBarInteractionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    watchParty: WatchParty? = null,
    onWatchPartyClick: () -> Unit = {},
    games: List<LiveGame> = emptyList(),
    currentChannelId: UUID? = null,
    /** Set from outside when the player's Up key asks for the strip. */
    gamesOpen: Boolean = false,
    onGamesOpenChange: (Boolean) -> Unit = {},
    onSelectGame: (LiveGame) -> Unit = {},
    isLive: Boolean = false,
    showRecord: Boolean = false,
    onRecord: () -> Unit = {},
    onShowChannelGuide: () -> Unit = {},
) {
    val seekBarFocused by seekBarInteractionSource.collectIsFocusedAsState()
    // Will be used for preview/trick play images
    var seekProgressMs by remember(seekBarFocused) { mutableLongStateOf(player.currentPosition) }
    var seekProgressPercent = (seekProgressMs.toDouble() / player.duration).toFloat()

    val density = LocalDensity.current

    val titleHeight =
        remember(item?.title, density) {
            if (item?.title.isNotNullOrBlank()) with(density) { titleTextSize.toDp() } else 0.dp
        }
    val subtitleHeight =
        remember(item?.subtitleLong, density) {
            if (item?.subtitleLong.isNotNullOrBlank()) with(density) { subtitleTextSize.toDp() } else 0.dp
        }

    // This will be calculated after composition
    var controllerHeight by remember { mutableStateOf(0.dp) }
    // The deck's place is not a copy of controlsVisible: chapters, the queue and the game strip
    // are places inside the overlay, and coming back from one has to keep the transport on
    // screen. It follows visibility in both directions instead of being reset by it.
    var state by remember { mutableStateOf(OverlayViewState.HIDDEN) }
    val onChangeState = { newState: OverlayViewState ->
        state = newState
    }
    LaunchedEffect(controllerViewState.controlsVisible) {
        if (!controllerViewState.controlsVisible) {
            state = OverlayViewState.HIDDEN
        } else if (state == OverlayViewState.HIDDEN) {
            state = OverlayViewState.CONTROLLER
        }
    }
    LaunchedEffect(gamesOpen) {
        if (gamesOpen && games.isNotEmpty()) state = OverlayViewState.GAMES
    }
    // Back steps up one level inside the overlay instead of leaving the player: a chapter or
    // queue row returns to the transport, and the transport hides itself. Only a Back press on
    // the bare picture exits playback.
    val overlayShown =
        controllerViewState.controlsVisible ||
            state == OverlayViewState.CHAPTERS ||
            state == OverlayViewState.QUEUE
    // Fallback for when focus is outside the overlay (on the bare player).
    BackHandler(enabled = overlayShown) {
        when (state) {
            OverlayViewState.CHAPTERS, OverlayViewState.QUEUE, OverlayViewState.GAMES -> {
                controllerViewState.hideControls()
                state = OverlayViewState.HIDDEN
            }
            OverlayViewState.CONTROLLER -> controllerViewState.hideControls()
            else -> Unit
        }
    }
    LaunchedEffect(state) {
        if (state != OverlayViewState.GAMES) onGamesOpenChange(false)
    }

    // Material 3 Expressive motion: spring physics for every slide and the panel growth, and a
    // non-overshooting effects spring for fades. Classic keeps the original springs. Precomputed
    // here because transitionSpec lambdas are not composable.
    val expressive = LocalMaterialExpressive.current
    val reduceMotion = LocalReduceMotion.current
    val overlayFade: androidx.compose.animation.core.FiniteAnimationSpec<Float> =
        when {
            reduceMotion -> androidx.compose.animation.core.tween(120)
            expressive -> expressiveEffectsSpec()
            else -> spring(stiffness = Spring.StiffnessMediumLow)
        }
    val overlaySlide: androidx.compose.animation.core.FiniteAnimationSpec<IntOffset> =
        when {
            reduceMotion -> androidx.compose.animation.core.tween(120)
            expressive -> expressiveSpatialSpec()
            else -> spring(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = IntOffset.VisibilityThreshold)
        }
    val overlaySize: androidx.compose.animation.core.FiniteAnimationSpec<IntSize> =
        when {
            reduceMotion -> androidx.compose.animation.core.tween(120)
            expressive -> expressiveSpatialSpec()
            else -> spring(stiffness = Spring.StiffnessMedium, visibilityThreshold = IntSize.VisibilityThreshold)
        }

    // Back is caught on the preview pass so the first press always lands here, even while a
    // chapter or queue card owns focus. Without it the focused card swallowed the press and the
    // row only closed on the second Back.
    val handleBack: () -> Boolean = {
        when (state) {
            OverlayViewState.CHAPTERS, OverlayViewState.QUEUE, OverlayViewState.GAMES -> {
                controllerViewState.hideControls()
                state = OverlayViewState.HIDDEN
                true
            }
            OverlayViewState.CONTROLLER -> {
                controllerViewState.hideControls()
                true
            }
            else -> false
        }
    }
    Box(
        modifier =
            modifier.onPreviewKeyEvent { event ->
                event.type == KeyEventType.KeyDown &&
                    event.key == Key.Back &&
                    overlayShown &&
                    handleBack()
            },
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(
            visible = controllerViewState.controlsVisible && !showDebugInfo,
            enter = fadeIn(animationSpec = overlayFade),
            exit = fadeOut(animationSpec = overlayFade),
            modifier = Modifier.matchParentSize(),
        ) {
            // Background scrim for OSD readability
            val scrimBrush =
                remember {
                    Brush.verticalGradient(
                        colors =
                            listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.5f),
                                Color.Black.copy(alpha = 0.80f),
                            ),
                    )
                }
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(scrimBrush),
            )
        }

        AnimatedContent(
            targetState = state,
            label = "controls transition",
            transitionSpec = {
                if (targetState.ordinal > initialState.ordinal) {
                    // Moving down, so move content up
                    (slideInVertically(animationSpec = overlaySlide) { it / 2 } + fadeIn(animationSpec = overlayFade))
                        .togetherWith(
                            slideOutVertically(animationSpec = overlaySlide) { -it / 2 } + fadeOut(animationSpec = overlayFade),
                        )
                } else {
                    // Moving up
                    (slideInVertically(animationSpec = overlaySlide) { -it / 2 } + fadeIn(animationSpec = overlayFade))
                        .togetherWith(
                            slideOutVertically(animationSpec = overlaySlide) { it / 2 } + fadeOut(animationSpec = overlayFade),
                        )
                }
            },
        ) { targetState ->
            when (targetState) {
                OverlayViewState.HIDDEN -> {
                    // Necessary so the bounds for animation are full width
                    Box(Modifier.fillMaxWidth())
                }

                OverlayViewState.CONTROLLER -> {
                    if (seekBarFocused) {
                        LaunchedEffect(Unit) {
                            seekProgressPercent =
                                (player.currentPosition.toFloat() / player.duration)
                        }
                    }
                    val nextState =
                        remember(chapters, nextEnabled) {
                            if (chapters.isNotEmpty()) {
                                OverlayViewState.CHAPTERS
                            } else if (nextEnabled) {
                                OverlayViewState.QUEUE
                            } else {
                                null
                            }
                        }
                    PlaybackController(
                        item = item,
                        nextState = nextState,
                        isLive = isLive,
                        showGames = games.size > 1,
                        onShowGames = { onChangeState(OverlayViewState.GAMES) },
                        showRecord = showRecord,
                        onRecord = onRecord,
                        onShowChannelGuide = onShowChannelGuide,
                        player = player,
                        controllerViewState = controllerViewState,
                        showPlay = showPlay,
                        previousEnabled = previousEnabled,
                        nextEnabled = nextEnabled,
                        seekEnabled = seekEnabled,
                        seekBack = seekBack,
                        skipBackOnResume = skipBackOnResume,
                        seekForward = seekForward,
                        onPlaybackActionClick = onPlaybackActionClick,
                        onClickPlaybackDialogType = onClickPlaybackDialogType,
                        onSeekBarChange = {
                            onSeekBarChange(it)
                            seekProgressMs = it
                        },
                        currentSegment = currentSegment,
                        sleepTimerRemainingSeconds = sleepTimerRemainingSeconds,
                        onSleepTimerClick = onSleepTimerClick,
                        onChangeState = onChangeState,
                        modifier =
                            Modifier
                                .padding(bottom = 8.dp)
                                .onGloballyPositioned {
                                    controllerHeight = with(density) { it.size.height.toDp() }
                                },
                        seekBarInteractionSource = seekBarInteractionSource,
                        watchParty = watchParty,
                        onWatchPartyClick = onWatchPartyClick,
                        chapters = chapters,
                    )
                }

                OverlayViewState.CHAPTERS -> {
                    if (chapters.isNotEmpty()) {
                        ChapterRowOverlay(
                            player = player,
                            controllerViewState = controllerViewState,
                            chapters = chapters,
                            hasNext = nextEnabled,
                            onChangeState = onChangeState,
                            modifier =
                                Modifier
                                    .padding(horizontal = 8.dp)
                                    .fillMaxWidth(),
                        )
                    }
                }

                OverlayViewState.GAMES -> {
                    GamesOverlay(
                        games = games,
                        currentChannelId = currentChannelId,
                        onSelectGame = onSelectGame,
                        // Back from the strip puts the transport away rather than back up: the
                        // strip is reached from fullscreen, and a play button under a thumb that
                        // was flipping games is a control nobody asked for.
                        onClose = { controllerViewState.hideControls() },
                        controllerViewState = controllerViewState,
                        modifier =
                            Modifier
                                .padding(8.dp)
                                .fillMaxWidth(),
                    )
                }

                OverlayViewState.QUEUE -> {
                    if (nextEnabled) {
                        QueueRowOverlay(
                            queue = queue,
                            controllerViewState = controllerViewState,
                            nextState =
                                remember(chapters) {
                                    if (chapters.isNotEmpty()) {
                                        OverlayViewState.CHAPTERS
                                    } else {
                                        OverlayViewState.CONTROLLER
                                    }
                                },
                            onChangeState = onChangeState,
                            onClickPlaylist = onClickPlaylist,
                            modifier =
                                Modifier
                                    .padding(8.dp)
                                    .fillMaxWidth(),
                        )
                    }
                }
            }
        }

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            // Trickplay
            AnimatedVisibility(
                visible = controllerViewState.controlsVisible && seekProgressPercent >= 0 && seekBarFocused,
                enter =
                    expandVertically(animationSpec = overlaySize) + fadeIn(animationSpec = overlayFade),
                exit = shrinkVertically(animationSpec = overlaySize) + fadeOut(animationSpec = overlayFade),
            ) {
                // Anchored to the bottom of the screen and lifted to the top of the deck, so
                // the preview sits right above the seek bar (hugging the progress knob) instead
                // of floating mid-screen over the artwork. The title block fades while the
                // seek bar is focused, so the preview never covers text.
                Box(
                    modifier =
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth(.95f),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier =
                            Modifier
                                .offsetByPercent(
                                    xPercentage = seekProgressPercent.coerceIn(0f, 1f),
                                ).padding(
                                    bottom = (controllerHeight - titleHeight - subtitleHeight + 8.dp).coerceAtLeast(8.dp),
                                ),
                    ) {
                        TrickplayPreview(
                            seekProgressMs = seekProgressMs,
                            trickplayInfo = trickplayInfo,
                            trickplayUrlFor = trickplayUrlFor,
                        )
                    }
                }
            }
        }

        // Top
        val logoImageUrl = LocalImageUrlService.current.rememberImageUrl(item, ImageType.LOGO)
        AnimatedVisibility(
            visible = !showDebugInfo && logoImageUrl.isNotNullOrBlank() && controllerViewState.controlsVisible,
            enter = slideIn(animationSpec = overlaySlide) { IntOffset(x = -it.width / 2, y = -it.height / 2) } + fadeIn(animationSpec = overlayFade),
            exit = slideOut(animationSpec = overlaySlide) { IntOffset(x = -it.width / 2, y = -it.height / 2) } + fadeOut(animationSpec = overlayFade),
            modifier =
                Modifier
                    .align(Alignment.TopStart),
        ) {
            AsyncImage(
                model = logoImageUrl,
                contentDescription = "Logo",
                alignment = Alignment.TopStart,
                modifier =
                    Modifier
                        .size(width = 240.dp, height = 120.dp)
                        .padding(16.dp),
            )
        }
        AnimatedVisibility(
            visible = !showDebugInfo && showClock && controllerViewState.controlsVisible,
            enter = slideIn(animationSpec = overlaySlide) { IntOffset(x = it.width / 2, y = -it.height / 2) } + fadeIn(animationSpec = overlayFade),
            exit = slideOut(animationSpec = overlaySlide) { IntOffset(x = it.width / 2, y = -it.height / 2) } + fadeOut(animationSpec = overlayFade),
            modifier =
                Modifier
                    .align(Alignment.TopEnd),
        ) {
            TimeDisplay()
        }

        // Debug overlay
        AnimatedVisibility(
            visible = showDebugInfo && controllerViewState.controlsVisible,
            enter = slideInVertically(animationSpec = overlaySlide) + fadeIn(animationSpec = overlayFade),
            exit = slideOutVertically(animationSpec = overlaySlide) + fadeOut(animationSpec = overlayFade),
            modifier =
                Modifier
                    .align(Alignment.TopStart),
        ) {
            val configuration = LocalConfiguration.current
            val height =
                remember(
                    configuration,
                    controllerHeight,
                ) { configuration.screenHeightDp.dp - controllerHeight }
            PlaybackDebugOverlay(
                analyticsState = analyticsState,
                currentPlayback = currentPlayback,
                streamOptions = streamOptions,
                onSelectStream = onSelectStream,
                modifier =
                    Modifier
                        .align(Alignment.TopStart)
                        .heightIn(max = height)
                        .padding(bottom = 16.dp)
                        .then(
                            if (LocalLiquidGlass.current) {
                                Modifier.glassPlayerDeck(shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                            } else {
                                Modifier.background(Color.Black.copy(alpha = 0.68f))
                            },
                        )
                        .padding(8.dp)
                        .onFocusChanged {
                            if (it.hasFocus) {
                                // If Debug overlay gains focus, do not hide the controls
                                controllerViewState.pulseControls(Long.MAX_VALUE)
                            } else {
                                controllerViewState.pulseControls()
                            }
                        },
            )
        }
    }
}

/**
 * The view state of the overlay
 */
enum class OverlayViewState {
    HIDDEN,
    CONTROLLER,
    CHAPTERS,
    QUEUE,
    GAMES,
}
