@file:kotlin.OptIn(ExperimentalMaterial3Api::class)

package com.github.damontecres.wholphin.ui.playback.overlay

import android.view.Gravity
import androidx.annotation.DrawableRes
import androidx.annotation.OptIn
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.ListItem
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.ui.text.style.TextOverflow
import com.github.damontecres.wholphin.ui.components.BasicDialog
import com.github.damontecres.wholphin.ui.components.Button
import com.github.damontecres.wholphin.ui.components.isPhoneLayout
import com.github.damontecres.wholphin.ui.components.phoneTouchClick
import com.github.damontecres.wholphin.preferences.AppThemeColors
import com.github.damontecres.wholphin.services.SleepTimerPlan
import com.github.damontecres.wholphin.ui.AppColors
import com.github.damontecres.wholphin.ui.FontAwesome
import com.github.damontecres.wholphin.ui.PreviewTvSpec
import com.github.damontecres.wholphin.ui.components.SelectedLeadingContent
import com.github.damontecres.wholphin.ui.components.TextButton
import com.github.damontecres.wholphin.ui.components.glassDialogSurface
import com.github.damontecres.wholphin.ui.components.glassMenuRowColors
import com.github.damontecres.wholphin.ui.components.glassMenuRowGlow
import com.github.damontecres.wholphin.ui.components.selectKeyPressGuard
import com.github.damontecres.wholphin.ui.theme.backdropOverlayGuard
import com.github.damontecres.wholphin.ui.components.glassMenuRowShape
import com.github.damontecres.wholphin.ui.formatDuration
import com.github.damontecres.wholphin.ui.indexOfFirstOrNull
import com.github.damontecres.wholphin.ui.playback.ControllerViewState
import com.github.damontecres.wholphin.ui.playback.PlaybackDialogType
import com.github.damontecres.wholphin.ui.seekBack
import com.github.damontecres.wholphin.ui.seekForward
import com.github.damontecres.wholphin.ui.skipStringRes
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.LocalReduceMotion
import com.github.damontecres.wholphin.ui.theme.LocalTheme
import com.github.damontecres.wholphin.ui.theme.WholphinTheme
import com.github.damontecres.wholphin.ui.theme.expressiveEffectsSpec
import com.github.damontecres.wholphin.ui.theme.expressiveEnter
import com.github.damontecres.wholphin.ui.theme.expressiveSpatialSpec
import com.github.damontecres.wholphin.ui.theme.glassPlayerDeck
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.ExceptionHandler
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.MediaSegmentDto
import org.jellyfin.sdk.model.extensions.ticks
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Possible actions the user can take during playback
 */
sealed interface PlaybackAction {
    data object ShowDebug : PlaybackAction

    data object ShowPlaylist : PlaybackAction

    data object ShowVideoFilterDialog : PlaybackAction

    data object SearchCaptions : PlaybackAction

    data class ToggleCaptions(
        val index: Int,
    ) : PlaybackAction

    data class ToggleAudio(
        val index: Int,
    ) : PlaybackAction

    data class PlaybackSpeed(
        val value: Float,
    ) : PlaybackAction

    data class Scale(
        val scale: ContentScale,
    ) : PlaybackAction

    data object Previous : PlaybackAction

    data object Next : PlaybackAction

    data class ChangeBitrate(
        val maxBitrate: Long,
    ) : PlaybackAction

    /**
     * Live TV only: switch between Jellyfin's relay and the tuner/provider URL the server
     * handed us. The direct path is what makes the picture independent of the server's link.
     */
    data class SetLiveSource(
        val direct: Boolean,
    ) : PlaybackAction
}

/**
 * UI for actual playback controls such as seek bar, play/pause and seek buttons
 */
@OptIn(UnstableApi::class)
@Composable
fun PlaybackControls(
    player: Player,
    controllerViewState: ControllerViewState,
    onPlaybackActionClick: (PlaybackAction) -> Unit,
    onClickPlaybackDialogType: (PlaybackDialogType) -> Unit,
    onSeekProgress: (Long) -> Unit,
    showPlay: Boolean,
    previousEnabled: Boolean,
    nextEnabled: Boolean,
    seekEnabled: Boolean,
    seekBarIntervals: Int,
    seekBack: Duration,
    skipBackOnResume: Duration?,
    seekForward: Duration,
    currentSegment: MediaSegmentDto?,
    modifier: Modifier = Modifier,
    sleepTimerRemainingSeconds: Int? = null,
    onSleepTimerClick: () -> Unit = {},
    initialFocusRequester: FocusRequester = remember { FocusRequester() },
    /** Where Down from the transport lands (the Chapters/Queue chip below the deck). */
    downFocusRequester: FocusRequester? = null,
    seekBarInteractionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    /**
     * A tuner channel has no timeline to scrub. Drawing the aim bar over it left the viewer with
     * two timecodes computed from a live window (`-9:13:37:44:07`) and a knob that could not move,
     * so a live deck carries the transport only.
     */
    isLive: Boolean = false,
    /** Whether there is a set of games to switch between; the ball key is absent without one. */
    showGames: Boolean = false,
    onShowGames: () -> Unit = {},
    /** Live TV: the programme that is on can be recorded from the deck. */
    showRecord: Boolean = false,
    onRecord: () -> Unit = {},
    /** Live TV: the channel list, over the picture the viewer is already watching. */
    onShowChannelGuide: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()

    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val onControllerInteraction = {
        scope.launch(ExceptionHandler()) {
            bringIntoViewRequester.bringIntoView()
        }
        controllerViewState.pulseControls()
    }
    LaunchedEffect(controllerViewState.controlsVisible) {
        if (controllerViewState.controlsVisible) {
            initialFocusRequester.tryRequestFocus()
        }
    }
    // How far the picture is behind the live edge. A negative value means the stream did not
    // report a seekable live window, in which case replay and Go live are not offered at all.
    var liveOffsetMs by remember(player) { mutableLongStateOf(-1L) }
    LaunchedEffect(player, isLive) {
        if (!isLive) {
            liveOffsetMs = -1L
            return@LaunchedEffect
        }
        while (isActive) {
            liveOffsetMs =
                runCatching {
                    if (player.isCurrentMediaItemSeekable) player.currentLiveOffset else -1L
                }.getOrDefault(-1L)
            delay(1_000)
        }
    }
    val glass = LocalLiquidGlass.current
    val isPhone = isPhoneLayout()
    val phoneDeck = isPhone
    val phoneWide =
        isPhone && androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 500
    var showMore by remember { mutableStateOf(false) }
    Column(
        modifier =
            modifier
                .then(
                    if (glass) {
                        // The deck floats clear of the screen edges so the picture keeps its frame,
                        // and the transport sits on the material instead of on the scrim alone.
                        Modifier
                            .padding(horizontal = if (phoneDeck) 8.dp else 24.dp, vertical = 4.dp)
                            .glassPlayerDeck()
                            .padding(
                                horizontal = if (phoneDeck) 10.dp else 18.dp,
                                // Phone landscape is only 411dp tall; a tighter deck keeps more
                                // of the picture visible while the controls are open.
                                vertical = if (phoneDeck) 8.dp else 12.dp,
                            )
                    } else {
                        Modifier
                    },
                ).bringIntoViewRequester(bringIntoViewRequester),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        if (!isLive && !(phoneDeck && phoneWide)) {
            SeekBar(
                player = player,
                controllerViewState = controllerViewState,
                onSeekProgress = onSeekProgress,
                interactionSource = seekBarInteractionSource,
                isEnabled = seekEnabled,
                intervals = seekBarIntervals,
                seekBack = seekBack,
                seekForward = seekForward,
                sleepTimerRemainingSeconds = sleepTimerRemainingSeconds,
                modifier =
                    Modifier
                        .padding(vertical = 0.dp)
                        .fillMaxWidth(.95f),
            )
        }
        val downFocus = downFocusRequester
        val leftButtons: @Composable (Modifier) -> Unit = { mod ->
            LeftPlaybackButtons(
                onControllerInteraction = onControllerInteraction,
                onClickPlaybackDialogType = onClickPlaybackDialogType,
                showGames = showGames,
                onShowGames = {
                    onControllerInteraction.invoke()
                    onShowGames.invoke()
                },
                showRecord = showRecord,
                onRecord = {
                    onControllerInteraction.invoke()
                    onRecord.invoke()
                },
                showChannelGuide = isLive,
                onShowChannelGuide = {
                    onControllerInteraction.invoke()
                    onShowChannelGuide.invoke()
                },
                liveOffsetMs = liveOffsetMs.takeIf { it >= 0 },
                onReplay = {
                    player.seekTo((player.currentPosition - 30_000L).coerceAtLeast(0L))
                },
                onGoLive = {
                    player.seekToDefaultPosition()
                    player.play()
                },
                modifier = mod,
            )
        }
        val rightButtons: @Composable (Modifier) -> Unit = { mod ->
            RightPlaybackButtons(
                onControllerInteraction = onControllerInteraction,
                onClickPlaybackDialogType = onClickPlaybackDialogType,
                sleepTimerActive = sleepTimerRemainingSeconds != null,
                onSleepTimerClick = {
                    onControllerInteraction()
                    onSleepTimerClick()
                },
                modifier = mod,
            )
        }
        if (phoneDeck) {
            // Phone deck: five 48dp transport keys with 16dp gaps; everything secondary lives
            // in one More sheet so the deck never crowds the picture or clips on 360dp.
            val transport: @Composable () -> Unit = {
                PlaybackButtons(
                    player = player,
                    initialFocusRequester = initialFocusRequester,
                    onControllerInteraction = onControllerInteraction,
                    onPlaybackActionClick = onPlaybackActionClick,
                    showPlay = showPlay,
                    previousEnabled = previousEnabled,
                    nextEnabled = nextEnabled,
                    seekBack = seekBack,
                    seekForward = seekForward,
                    skipBackOnResume = skipBackOnResume,
                    modifier = Modifier,
                )
            }
            // Skip intro/credits while the deck is open. On television the skip text sits beside
            // the transport; on a phone the deck only shows transport and More, so the skip had
            // disappeared as soon as the viewer opened the controls. A full-height pill joins
            // the transport row in landscape and its own line in portrait.
            val skipSegment: @Composable () -> Unit = {
                currentSegment?.let { segment ->
                    Button(
                        onClick = {
                            onControllerInteraction()
                            player.seekTo(segment.endTicks.ticks.inWholeMilliseconds)
                        },
                        glassFilled = true,
                        contentHeight = 48.dp,
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 0.dp),
                    ) {
                        Text(
                            text = stringResource(segment.type.skipStringRes),
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp),
                            maxLines = 1,
                        )
                    }
                }
            }
            val moreButton: @Composable () -> Unit = {
                Button(
                    onClick = {
                        onControllerInteraction()
                        showMore = true
                    },
                    modifier =
                        Modifier
                            .size(48.dp)
                            .then(
                                if (downFocus != null) {
                                    Modifier.focusProperties { down = downFocus }
                                } else {
                                    Modifier
                                },
                            ),
                    glassFilled = true,
                    contentPadding = PaddingValues(0.dp),
                    contentHeight = 48.dp,
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "More controls",
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
            if (phoneWide) {
                // Landscape phone: seek bar beside the transport in one row. Stacked, the seek
                // bar, transport, title and Chapters chip took about three quarters of the
                // 411dp height and hid most of the picture.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (!isLive) {
                        SeekBar(
                            player = player,
                            controllerViewState = controllerViewState,
                            onSeekProgress = onSeekProgress,
                            interactionSource = seekBarInteractionSource,
                            isEnabled = seekEnabled,
                            intervals = seekBarIntervals,
                            seekBack = seekBack,
                            seekForward = seekForward,
                            sleepTimerRemainingSeconds = sleepTimerRemainingSeconds,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    skipSegment()
                    transport()
                    moreButton()
                }
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    skipSegment()
                    transport()
                    moreButton()
                }
            }
            if (showMore) {
                val maxMoreHeight = (LocalConfiguration.current.screenHeightDp * 0.72f).dp
                BasicDialog(onDismissRequest = { showMore = false }) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier =
                            Modifier
                                .fillMaxWidth(0.94f)
                                .heightIn(max = maxMoreHeight)
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.more),
                            fontSize = 18.sp,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        val options =
                            buildList {
                                // Live TV controls the television deck keeps beside the transport:
                                // without a row here the phone had no way to reach the channel list,
                                // the games strip or recording once Live TV was playing.
                                if (isLive) {
                                    add(
                                        stringResource(R.string.channels) to {
                                            onControllerInteraction()
                                            onShowChannelGuide()
                                        },
                                    )
                                    if (showGames) {
                                        add(
                                            stringResource(R.string.live_tv_games) to {
                                                onControllerInteraction()
                                                onShowGames()
                                            },
                                        )
                                    }
                                    if (showRecord) {
                                        add(
                                            stringResource(R.string.record_program) to {
                                                onControllerInteraction()
                                                onRecord()
                                            },
                                        )
                                    }
                                }
                                add(
                                    stringResource(R.string.settings) to {
                                        onClickPlaybackDialogType(PlaybackDialogType.SETTINGS)
                                    },
                                )
                                add(
                                    stringResource(R.string.subtitles) to {
                                        onClickPlaybackDialogType(PlaybackDialogType.CAPTIONS)
                                    },
                                )
                                add(
                                    stringResource(R.string.audio) to {
                                        onClickPlaybackDialogType(PlaybackDialogType.AUDIO)
                                    },
                                )
                                add(
                                    stringResource(R.string.sleep_timer) to {
                                        onSleepTimerClick()
                                    },
                                )
                            }
                        options.forEach { (label, action) ->
                            Button(
                                onClick = {
                                    showMore = false
                                    action()
                                },
                                modifier = Modifier.fillMaxWidth(),
                                glassFilled = true,
                                contentHeight = 48.dp,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Box(
                modifier =
                    Modifier
                        .padding(horizontal = 8.dp)
                        .fillMaxWidth()
                        .then(
                            if (downFocus != null) {
                                Modifier.focusProperties { down = downFocus }
                            } else {
                                Modifier
                            },
                        ),
            ) {
                leftButtons(Modifier.align(Alignment.CenterStart))

                PlaybackButtons(
                    player = player,
                    initialFocusRequester = initialFocusRequester,
                    onControllerInteraction = onControllerInteraction,
                    onPlaybackActionClick = onPlaybackActionClick,
                    showPlay = showPlay,
                    previousEnabled = previousEnabled,
                    nextEnabled = nextEnabled,
                    seekBack = seekBack,
                    seekForward = seekForward,
                    skipBackOnResume = skipBackOnResume,
                    modifier = Modifier.align(Alignment.Center),
                )

                Row(
                    modifier = Modifier.align(Alignment.CenterEnd),
                ) {
                    currentSegment?.let { segment ->
                        TextButton(
                            stringRes = segment.type.skipStringRes,
                            onClick = {
                                player.seekTo(segment.endTicks.ticks.inWholeMilliseconds)
                            },
                            modifier =
                                Modifier
                                    .align(Alignment.CenterVertically)
                                    .padding(end = 32.dp),
                        )
                    }
                    rightButtons(Modifier)
                }
            }
        }
    }
}

@OptIn(UnstableApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SeekBar(
    player: Player,
    isEnabled: Boolean,
    intervals: Int,
    controllerViewState: ControllerViewState,
    onSeekProgress: (Long) -> Unit,
    seekBack: Duration,
    seekForward: Duration,
    modifier: Modifier = Modifier,
    sleepTimerRemainingSeconds: Int? = null,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    var bufferedProgress by remember(player) { mutableFloatStateOf(player.bufferedPosition.toFloat() / player.duration) }
    var position by remember(player) { mutableLongStateOf(player.currentPosition) }
    var progress by remember(player) { mutableFloatStateOf(player.currentPosition.toFloat() / player.duration) }
    LaunchedEffect(player) {
        while (isActive) {
            bufferedProgress = player.bufferedPosition.toFloat() / player.duration
            position = player.currentPosition
            progress = player.currentPosition.toFloat() / player.duration
            delay(250L)
        }
    }
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        IntervalSeekBarImpl(
            progress = progress,
            bufferedProgress = bufferedProgress,
            onSeek = {
                onSeekProgress(it)
            },
            controllerViewState = controllerViewState,
//            intervals = intervals,
            modifier = Modifier.fillMaxWidth(),
            interactionSource = interactionSource,
            enabled = isEnabled,
            durationMs = player.duration,
            seekBack = seekBack,
            seekForward = seekForward,
        )
        SeekTimecodes(
            positionMs = position,
            durationMs = player.duration,
            sleepTimerRemainingSeconds = sleepTimerRemainingSeconds,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
fun SeekTimecodes(
    positionMs: Long,
    durationMs: Long,
    modifier: Modifier = Modifier,
    sleepTimerRemainingSeconds: Int? = null,
) {
    val currentLayoutDirection = LocalLayoutDirection.current
    val phoneTimecodes = isPhoneLayout()
    val timecodePadding = if (phoneTimecodes) 2.dp else 8.dp
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val resources = LocalResources.current
            val positionSec = positionMs.coerceAtLeast(0) / 1000
            val remainingSec = if (durationMs > 0 && positionMs >= 0) (durationMs - positionMs) / 1000 else null
            val positionText =
                remember(positionSec) { resources.formatDuration(positionSec.seconds) }
            val remainingText =
                remember(remainingSec) {
                    remainingSec?.let { "-${resources.formatDuration(it.seconds)}" } ?: "..."
                }
            CompositionLocalProvider(LocalLayoutDirection provides currentLayoutDirection) {
                Text(
                    text = positionText,
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.labelLarge,
                    modifier =
                        Modifier
                            .padding(horizontal = 8.dp, vertical = timecodePadding),
                )
            }
            // The countdown sits between the two timecodes rather than beside the transport:
            // the row already has the whole width, and a fourth control on the right would have
            // pushed the seek bar's own labels out of the deck.
            sleepTimerRemainingSeconds?.let { remainingSeconds ->
                CompositionLocalProvider(LocalLayoutDirection provides currentLayoutDirection) {
                    Text(
                        text =
                            stringResource(
                                R.string.sleep_timer_remaining,
                                resources.formatDuration(SleepTimerPlan.remainingMinutes(remainingSeconds).minutes),
                            ),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                        style = MaterialTheme.typography.labelLarge,
                        modifier =
                            Modifier
                                .padding(horizontal = 8.dp, vertical = timecodePadding),
                    )
                }
            }
            CompositionLocalProvider(LocalLayoutDirection provides currentLayoutDirection) {
                Text(
                    text = remainingText,
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.labelLarge,
                    modifier =
                        Modifier
                            .padding(horizontal = 8.dp, vertical = timecodePadding),
                )
            }
        }
    }
}

val buttonSpacing = 12.dp

@Composable
fun LeftPlaybackButtons(
    onControllerInteraction: () -> Unit,
    onClickPlaybackDialogType: (PlaybackDialogType) -> Unit,
    modifier: Modifier = Modifier,
    showGames: Boolean = false,
    onShowGames: () -> Unit = {},
    showRecord: Boolean = false,
    onRecord: () -> Unit = {},
    showChannelGuide: Boolean = false,
    onShowChannelGuide: () -> Unit = {},
    liveOffsetMs: Long? = null,
    onReplay: () -> Unit = {},
    onGoLive: () -> Unit = {},
) {
    Row(
        modifier = modifier.focusGroup(),
        horizontalArrangement = Arrangement.spacedBy(buttonSpacing),
    ) {
        if (showChannelGuide) {
            // The channel list is the guide, over the game. It is on the transport because a
            // viewer who is flipping games should not have to leave the player to see the rest.
            PlaybackFaButton(
                enabled = true,
                iconRes = R.string.fa_tv,
                onClick = onShowChannelGuide,
                onControllerInteraction = onControllerInteraction,
                modifier = Modifier,
            )
        }
        if (showGames) {
            // A ball rather than a word: the transport's left cluster is the first thing the
            // D-pad reaches, and on a sports channel the switch is the most useful key there.
            PlaybackFaButton(
                enabled = true,
                iconRes = R.string.fa_football,
                onClick = onShowGames,
                onControllerInteraction = onControllerInteraction,
                modifier = Modifier,
            )
        }
        if (showRecord) {
            PlaybackFaButton(
                enabled = true,
                iconRes = R.string.fa_circle,
                onClick = {
                    onControllerInteraction.invoke()
                    onRecord.invoke()
                },
                onControllerInteraction = onControllerInteraction,
                modifier = Modifier,
                textColor = Color(0xFFE53935),
            )
        }
        if (liveOffsetMs != null) {
            PlaybackFaButton(
                enabled = true,
                iconRes = R.string.fa_rotate_left,
                onClick = {
                    onControllerInteraction.invoke()
                    onReplay.invoke()
                },
                onControllerInteraction = onControllerInteraction,
                modifier = Modifier,
            )
            // The words "12s behind live" sat between two buttons and pushed the left cluster
            // into the centred transport on a 960dp television. The Go live pill is the action;
            // it appears once the viewer is far enough back for it to matter.
            if (liveOffsetMs > 15_000L) {
                TextButton(
                    stringRes = R.string.live_game_go_live,
                    onClick = {
                        onControllerInteraction.invoke()
                        onGoLive.invoke()
                    },
                )
            }
        }
        PlaybackButton(
            iconRes = R.drawable.vector_settings,
            onClick = {
                onControllerInteraction.invoke()
                onClickPlaybackDialogType.invoke(PlaybackDialogType.SETTINGS)
            },
            enabled = true,
            onControllerInteraction = onControllerInteraction,
            modifier = Modifier,
        )
    }
}

@Composable
fun RightPlaybackButtons(
    onControllerInteraction: () -> Unit,
    onClickPlaybackDialogType: (PlaybackDialogType) -> Unit,
    modifier: Modifier = Modifier,
    sleepTimerActive: Boolean = false,
    onSleepTimerClick: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.focusGroup(),
        horizontalArrangement = Arrangement.spacedBy(buttonSpacing),
    ) {
        // Captions
        PlaybackButton(
            enabled = true,
            iconRes = R.drawable.captions_svgrepo_com,
            onClick = {
                onControllerInteraction.invoke()
                onClickPlaybackDialogType.invoke(PlaybackDialogType.CAPTIONS)
            },
            onControllerInteraction = onControllerInteraction,
            modifier = Modifier,
        )
        // Audio
        PlaybackFaButton(
            enabled = true,
            iconRes = R.string.fa_volume_high,
            onClick = {
                onControllerInteraction.invoke()
                onClickPlaybackDialogType.invoke(PlaybackDialogType.AUDIO)
            },
            onControllerInteraction = onControllerInteraction,
            modifier = Modifier,
        )
        onSleepTimerClick?.let { onClick ->
            // At the end of the deck because it is the least-used key, and lit while it runs so
            // the overlay explains the volume drop the fade causes at the end of the countdown.
            PlaybackFaButton(
                enabled = true,
                iconRes = R.string.fa_clock,
                onClick = {
                    onControllerInteraction.invoke()
                    onClick()
                },
                onControllerInteraction = onControllerInteraction,
                textColor = if (sleepTimerActive) MaterialTheme.colorScheme.border else Color.Unspecified,
                modifier = Modifier,
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun PlaybackButtons(
    player: Player,
    initialFocusRequester: FocusRequester,
    onControllerInteraction: () -> Unit,
    onPlaybackActionClick: (PlaybackAction) -> Unit,
    showPlay: Boolean,
    previousEnabled: Boolean,
    nextEnabled: Boolean,
    seekBack: Duration,
    skipBackOnResume: Duration?,
    seekForward: Duration,
    modifier: Modifier = Modifier,
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = modifier.focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(if (isPhoneLayout()) 16.dp else buttonSpacing),
        ) {
            PlaybackButton(
                iconRes = R.drawable.baseline_skip_previous_24,
                onClick = {
                    onControllerInteraction.invoke()
                    onPlaybackActionClick.invoke(PlaybackAction.Previous)
                },
                enabled = previousEnabled,
                onControllerInteraction = onControllerInteraction,
            )
            PlaybackButton(
                iconRes = R.drawable.baseline_fast_rewind_24,
                onClick = {
                    onControllerInteraction.invoke()
                    player.seekBack(seekBack)
                },
                onControllerInteraction = onControllerInteraction,
            )
            PlaybackButton(
                modifier = Modifier.focusRequester(initialFocusRequester),
                iconRes = if (showPlay) R.drawable.baseline_play_arrow_24 else R.drawable.baseline_pause_24,
                onClick = {
                    onControllerInteraction.invoke()
                    if (showPlay) {
                        player.play()
                        skipBackOnResume?.let {
                            player.seekBack(it)
                        }
                    } else {
                        player.pause()
                    }
                },
                onControllerInteraction = onControllerInteraction,
            )
            PlaybackButton(
                iconRes = R.drawable.baseline_fast_forward_24,
                onClick = {
                    onControllerInteraction.invoke()
                    player.seekForward(seekForward)
                },
                onControllerInteraction = onControllerInteraction,
            )
            PlaybackButton(
                iconRes = R.drawable.baseline_skip_next_24,
                onClick = {
                    onControllerInteraction.invoke()
                    onPlaybackActionClick.invoke(PlaybackAction.Next)
                },
                enabled = nextEnabled,
                onControllerInteraction = onControllerInteraction,
            )
        }
    }
}

@Composable
fun PlaybackButton(
    @DrawableRes iconRes: Int,
    onClick: () -> Unit,
    onControllerInteraction: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
) {
    val selectedColor = MaterialTheme.colorScheme.border
    val glass = LocalLiquidGlass.current
    val expressive = LocalMaterialExpressive.current
    val reducedMotion = LocalReduceMotion.current
    val fadeSpec = expressiveEffectsSpec<Float>()
    val scaleSpec = expressiveSpatialSpec<Float>()
    var focused by remember { mutableStateOf(false) }
    val phoneButton = isPhoneLayout()
    Button(
        enabled = enabled,
        onClick = onClick,
//        shape = ButtonDefaults.shape(CircleShape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = AppColors.TransparentBlack25,
                focusedContainerColor = if (expressive) MaterialTheme.colorScheme.secondary else selectedColor,
            ),
        contentPadding = PaddingValues(if (phoneButton) 10.dp else 4.dp),
        interactionSource = interactionSource,
        modifier =
            modifier
                // A disabled key (skip-next on the last title, skip-previous on the first) must not
                // take focus: tv-material still lets a disabled surface hold focus and draws only a
                // faint grey ring, so the D-pad stops on a dead key with no white focus signal.
                .focusProperties { canFocus = enabled }
                .size(if (phoneButton) 48.dp else 36.dp)
                .onFocusChanged {
                    focused = it.isFocused
                    onControllerInteraction.invoke()
                },
    ) {
        // Play/pause (and any other state-dependent transport glyph) cross-fades with a small
        // expressive scale in Expressive mode instead of swapping abruptly. Classic and glass
        // keep the direct glyph swap.
        if (expressive) {
            AnimatedContent(
                targetState = iconRes,
                transitionSpec = {
                    if (reducedMotion) {
                        fadeIn(animationSpec = fadeSpec).togetherWith(fadeOut(animationSpec = fadeSpec))
                    } else {
                        (
                            fadeIn(animationSpec = fadeSpec) +
                                scaleIn(initialScale = 0.86f, animationSpec = scaleSpec)
                        ).togetherWith(
                            fadeOut(animationSpec = fadeSpec) +
                                scaleOut(targetScale = 0.86f, animationSpec = scaleSpec),
                        )
                    }
                },
                modifier = Modifier.fillMaxSize(),
                label = "playbackIcon",
            ) { res ->
                Icon(
                    modifier = Modifier.fillMaxSize(),
                    painter = painterResource(res),
                    contentDescription = "",
                    // The glass scheme's `border` (the focused fill) and `onSurface` (the glyph) are
                    // both white, so the transport's focused key — the one control the viewer lands on
                    // when the overlay opens — drew a white play triangle on a white disc. Focus is a
                    // white fill with a dark glyph, the same signal as a selected bar pill.
                    tint =
                        when {
                            glass && focused -> Color.Black
                            expressive && focused -> MaterialTheme.colorScheme.onSecondary
                            LocalTheme.current == AppThemeColors.OLED_BLACK -> LocalContentColor.current
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                )
            }
        } else {
            Icon(
                modifier = Modifier.fillMaxSize(),
                painter = painterResource(iconRes),
                contentDescription = "",
                tint =
                    when {
                        glass && focused -> Color.Black
                        LocalTheme.current == AppThemeColors.OLED_BLACK -> LocalContentColor.current
                        else -> MaterialTheme.colorScheme.onSurface
                    },
            )
        }
    }
}

@Composable
fun PlaybackFaButton(
    @StringRes iconRes: Int,
    onClick: () -> Unit,
    onControllerInteraction: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
    textColor: Color = Color.Unspecified,
) {
    val selectedColor = MaterialTheme.colorScheme.border
    val glass = LocalLiquidGlass.current
    val expressive = LocalMaterialExpressive.current
    var focused by remember { mutableStateOf(false) }
    val phoneButton = isPhoneLayout()
    Button(
        enabled = enabled,
        onClick = onClick,
//        shape = ButtonDefaults.shape(CircleShape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = AppColors.TransparentBlack25,
                focusedContainerColor = if (expressive) MaterialTheme.colorScheme.secondary else selectedColor,
            ),
        contentPadding = PaddingValues(if (phoneButton) 10.dp else 4.dp),
        interactionSource = interactionSource,
        modifier =
            modifier
                .focusProperties { canFocus = enabled }
                .size(if (phoneButton) 48.dp else 36.dp)
                .onFocusChanged {
                    focused = it.isFocused
                    onControllerInteraction.invoke()
                },
    ) {
        Text(
            text = stringResource(iconRes),
            fontSize = 18.sp,
            fontFamily = FontAwesome,
            textAlign = TextAlign.Center,
            color =
                when {
                    textColor.isSpecified -> textColor
                    // White glyph on the white focus fill: same fix as the transport keys.
                    glass && focused -> Color.Black
                    expressive && focused -> MaterialTheme.colorScheme.onSecondary
                    LocalTheme.current == AppThemeColors.OLED_BLACK -> LocalContentColor.current
                    else -> MaterialTheme.colorScheme.onSurface
                },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .align(Alignment.CenterVertically),
        )
    }
}

/**
 * Show a dialog aligned to the bottom of the screen instead of centered.
 *
 * @param gravity The [Gravity] to align the dialog to left or right
 */
@Composable
fun <T> BottomDialog(
    choices: List<BottomDialogItem<T>>,
    onDismissRequest: () -> Unit,
    onSelectChoice: (Int, BottomDialogItem<T>) -> Unit,
    gravity: Int,
    currentChoice: BottomDialogItem<T>? = null,
    header: String? = null,
) {
    val initialIndex =
        remember(choices, currentChoice) { choices.indexOfFirstOrNull { it == currentChoice } } ?: 0
    val listState =
        rememberLazyListState(
            initialFirstVisibleItemIndex = initialIndex,
        )
    val focusRequesters = remember(choices.size) { List(choices.size) { FocusRequester() } }
    val bringIntoViewRequesters =
        remember(choices.size) { List(choices.size) { BringIntoViewRequester() } }
    if (currentChoice != null) {
        LaunchedEffect(Unit) {
            bringIntoViewRequesters.getOrNull(initialIndex)?.bringIntoView()
            focusRequesters.getOrNull(initialIndex)?.tryRequestFocus()
        }
    }
    // TODO enforcing a width ends up ignore the gravity
    val phoneDialog = isPhoneLayout()
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = !phoneDialog),
    ) {
        val dialogWindowProvider = LocalView.current.parent as? DialogWindowProvider
        dialogWindowProvider?.window?.let { window ->
            window.setGravity(Gravity.BOTTOM or gravity) // Move down, by default dialogs are in the centre
            window.setDimAmount(0f) // Remove dimmed background of ongoing playback
        }

        val glass = LocalLiquidGlass.current
        val expressive = LocalMaterialExpressive.current
        Box(
            modifier =
                Modifier
                    .backdropOverlayGuard()
                    .selectKeyPressGuard()
                    .then(if (phoneDialog) Modifier.fillMaxWidth() else Modifier.wrapContentSize())
                    .then(if (expressive) Modifier.expressiveEnter(fromScale = 0.94f) else Modifier)
                    .then(
                        if (phoneDialog) {
                            Modifier.navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)
                        } else {
                            Modifier.padding(8.dp)
                        },
                    )
                    .glassDialogSurface(
                        shape =
                            if (glass) {
                                GlassTokens.panelShape
                            } else if (expressive) {
                                ExpressiveTokens.panelShape
                            } else {
                                RoundedCornerShape(8.dp)
                            },
                        classicElevation = 1.dp,
                    ),
        ) {
            val maxSheetHeight = (LocalConfiguration.current.screenHeightDp * 0.72f).dp
            LazyColumn(
                state = listState,
                modifier =
                    if (phoneDialog) {
                        Modifier.fillMaxWidth().heightIn(max = maxSheetHeight)
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .wrapContentWidth()
                    },
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                header?.let { title ->
                    // A sheet of bare options with no title makes the viewer read the whole list to
                    // learn what they are choosing; the timer is the one menu here whose rows do
                    // not name themselves ("In 30m" of what?).
                    item {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color =
                                if (LocalLiquidGlass.current) {
                                    Color.White.copy(alpha = 0.72f)
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                }
                itemsIndexed(choices) { index, choice ->
                    val interactionSource = remember { MutableInteractionSource() }
                    ListItem(
                        selected = choice == currentChoice,
                        enabled = choice.enabled,
                        shape = glassMenuRowShape(),
                        colors = glassMenuRowColors(),
                        glow = glassMenuRowGlow(),
                        onClick = {
                            onDismissRequest()
                            onSelectChoice(index, choice)
                        },
                        leadingContent = {
                            SelectedLeadingContent(choice == currentChoice)
                        },
                        headlineContent = {
                            Text(
                                text = choice.headline,
                            )
                        },
                        supportingContent = {
                            choice.supporting?.let {
                                Text(
                                    text = it,
                                )
                            }
                        },
                        interactionSource = interactionSource,
                        modifier =
                            Modifier
                                .phoneTouchClick(
                                    enabled = choice.enabled,
                                    onClick = {
                                        onDismissRequest()
                                        onSelectChoice(index, choice)
                                    },
                                )
                                .bringIntoViewRequester(bringIntoViewRequesters[index])
                                .focusRequester(focusRequesters[index]),
                    )
                }
            }
        }
    }
}

data class BottomDialogItem<T>(
    val data: T,
    val headline: String,
    val supporting: String?,
    val enabled: Boolean = true,
)

@PreviewTvSpec
@Composable
private fun ButtonPreview() {
    WholphinTheme {
        Row(Modifier.background(Color.Red)) {
            PlaybackButton(
                iconRes = R.drawable.baseline_play_arrow_24,
                onClick = {},
                onControllerInteraction = {},
            )
            PlaybackFaButton(
                iconRes = R.string.fa_volume_high,
                onClick = {},
                onControllerInteraction = {},
                textColor = Color.Green,
            )
        }
    }
}
