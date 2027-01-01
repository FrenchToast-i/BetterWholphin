package com.github.damontecres.wholphin.ui.playback.overlay

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.LocalReduceMotion
import com.github.damontecres.wholphin.ui.theme.expressiveSpatialSpec
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.Chapter
import com.github.damontecres.wholphin.data.model.WatchParty
import com.github.damontecres.wholphin.ui.FontAwesome
import com.github.damontecres.wholphin.ui.components.Button
import com.github.damontecres.wholphin.ui.detail.livetv.LiveBadge
import com.github.damontecres.wholphin.ui.formatTime
import com.github.damontecres.wholphin.ui.playback.ControllerViewState
import com.github.damontecres.wholphin.ui.playback.PlaybackDialogType
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import org.jellyfin.sdk.model.api.MediaSegmentDto
import java.time.LocalTime
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@Composable
fun PlaybackController(
    item: BaseItem?,
    nextState: OverlayViewState?,
    player: Player,
    controllerViewState: ControllerViewState,
    showPlay: Boolean,
    previousEnabled: Boolean,
    nextEnabled: Boolean,
    seekEnabled: Boolean,
    seekBack: Duration,
    skipBackOnResume: Duration?,
    seekForward: Duration,
    onPlaybackActionClick: (PlaybackAction) -> Unit,
    onClickPlaybackDialogType: (PlaybackDialogType) -> Unit,
    onSeekBarChange: (Long) -> Unit,
    currentSegment: MediaSegmentDto?,
    onChangeState: (OverlayViewState) -> Unit,
    modifier: Modifier = Modifier,
    sleepTimerRemainingSeconds: Int? = null,
    onSleepTimerClick: () -> Unit = {},
    seekBarInteractionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    watchParty: WatchParty? = null,
    onWatchPartyClick: () -> Unit = {},
    isLive: Boolean = false,
    showGames: Boolean = false,
    onShowGames: () -> Unit = {},
    showRecord: Boolean = false,
    onRecord: () -> Unit = {},
    onShowChannelGuide: () -> Unit = {},
    chapters: List<Chapter> = emptyList(),
) {
    // Down from the transport lands on the Chapters/Queue chip below the deck. Up from the chip
    // goes to Settings, and Right from Settings returns to the transport, so focus cannot leap
    // from Previous across the deck to Settings.
    val transportFocusRequester = remember { FocusRequester() }
    val rowChipFocusRequester = remember { FocusRequester() }
    val settingsFocusRequester = remember { FocusRequester() }
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier,
    ) {
        Controller(
            title = item?.title,
            subtitle = item?.subtitleLong,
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
            onSeekProgress = onSeekBarChange,
            seekBarInteractionSource = seekBarInteractionSource,
            currentSegment = currentSegment,
            sleepTimerRemainingSeconds = sleepTimerRemainingSeconds,
            onSleepTimerClick = onSleepTimerClick,
            watchParty = watchParty,
            onWatchPartyClick = onWatchPartyClick,
            isLive = isLive,
            showGames = showGames,
            onShowGames = onShowGames,
            showRecord = showRecord,
            onRecord = onRecord,
            onShowChannelGuide = onShowChannelGuide,
            chapters = chapters,
            initialFocusRequester = transportFocusRequester,
            downFocusRequester = rowChipFocusRequester.takeIf { nextState != null },
            settingsFocusRequester = settingsFocusRequester,
            modifier = Modifier,
        )
        when (nextState) {
            OverlayViewState.CHAPTERS, OverlayViewState.QUEUE -> {
                val glass = LocalLiquidGlass.current
                val chipInteractionSource = remember { MutableInteractionSource() }
                val chipFocused = chipInteractionSource.collectIsFocusedAsState().value
                Text(
                    text = stringResource(
                        if (nextState == OverlayViewState.CHAPTERS) R.string.chapters else R.string.queue,
                    ),
                    style = if (glass) GlassType.rowTitle else MaterialTheme.typography.titleLarge,
                    color =
                        when {
                            glass && chipFocused -> Color.Black
                            glass -> Color.White
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                    modifier =
                        Modifier
                            .padding(start = 24.dp, top = 4.dp, bottom = 4.dp)
                            .then(
                                if (glass) {
                                    // Match the deck's focus signal: a white slab with dark ink,
                                    // rather than the purple capsule highlight used elsewhere.
                                    Modifier
                                        .background(
                                            color = if (chipFocused) Color.White else Color.Black.copy(alpha = 0.55f),
                                            shape = RoundedCornerShape(12.dp),
                                        ).padding(horizontal = 12.dp, vertical = 4.dp)
                                } else {
                                    Modifier
                                },
                            // Open the row on select, not on focus: when Back returns from a row
                            // to the controller, focus restoration lands here, and a focus-triggered
                            // switch sent the viewer straight back into the row.
                            ).focusRequester(rowChipFocusRequester)
                            .focusProperties {
                                up = settingsFocusRequester
                                down = FocusRequester.Cancel
                            }.onFocusChanged {
                                if (it.isFocused) controllerViewState.pulseControls()
                            }.clickable(
                                interactionSource = chipInteractionSource,
                                indication = null,
                            ) { onChangeState.invoke(nextState) },
                )
            }

            else -> {
                Unit
            }
        }
    }
}

internal val titleTextSize = 28.sp
internal val subtitleTextSize = 18.sp

/**
 * A wrapper for the playback controls to show title and other information, plus the actual controls
 *
 * @see PlaybackControls
 */
@Composable
fun Controller(
    title: String?,
    player: Player,
    controllerViewState: ControllerViewState,
    showPlay: Boolean,
    previousEnabled: Boolean,
    nextEnabled: Boolean,
    seekEnabled: Boolean,
    seekBack: Duration,
    skipBackOnResume: Duration?,
    seekForward: Duration,
    onPlaybackActionClick: (PlaybackAction) -> Unit,
    onClickPlaybackDialogType: (PlaybackDialogType) -> Unit,
    onSeekProgress: (Long) -> Unit,
    currentSegment: MediaSegmentDto?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    sleepTimerRemainingSeconds: Int? = null,
    onSleepTimerClick: () -> Unit = {},
    seekBarInteractionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    watchParty: WatchParty? = null,
    onWatchPartyClick: () -> Unit = {},
    isLive: Boolean = false,
    showGames: Boolean = false,
    onShowGames: () -> Unit = {},
    showRecord: Boolean = false,
    onRecord: () -> Unit = {},
    onShowChannelGuide: () -> Unit = {},
    initialFocusRequester: FocusRequester = remember { FocusRequester() },
    downFocusRequester: FocusRequester? = null,
    settingsFocusRequester: FocusRequester = remember { FocusRequester() },
    chapters: List<Chapter> = emptyList(),
) {
    val seekBarFocused by seekBarInteractionSource.collectIsFocusedAsState()
    val glass = LocalLiquidGlass.current
    val expressive = LocalMaterialExpressive.current
    val reduceMotion = LocalReduceMotion.current
    // While the seek bar owns focus the trickplay preview sits above the deck, where the title
    // and subtitle used to be. Fade that block out instead of nudging it up into the preview.
    val titleAlpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (seekBarFocused) 0f else 1f,
        label = "TitleSeekFade",
        animationSpec = androidx.compose.animation.core.tween(if (reduceMotion) 0 else 150),
    )

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier =
                Modifier
                    .padding(start = if (glass) 24.dp else 16.dp)
                    .graphicsLayer { alpha = titleAlpha },
        ) {
            title?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.titleLarge,
                    fontSize = titleTextSize,
                    maxLines = 1,
                    overflow = TextOverflow.MiddleEllipsis,
                    modifier = Modifier.fillMaxWidth(.75f),
                )
            }
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .align(Alignment.End),
            ) {
                subtitle?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.titleMedium,
                        fontSize = subtitleTextSize,
                        maxLines = 1,
                        overflow = TextOverflow.MiddleEllipsis,
                        modifier = Modifier.fillMaxWidth(.75f),
                    )
                }

                val context = LocalContext.current
                var endTimeStr by remember { mutableStateOf("...") }
                LaunchedEffect(player, context) {
                    while (isActive) {
                        val duration = player.duration
                        val position = player.currentPosition

                        endTimeStr =
                            if (duration > 0 && position >= 0) {
                                val remaining =
                                    (duration - position)
                                        .div(player.playbackParameters.speed)
                                        .toLong()
                                        .milliseconds
                                formatTime(context, LocalTime.now().plusSeconds(remaining.inWholeSeconds))
                            } else {
                                "..."
                            }
                        delay(1.seconds)
                    }
                }
                val party = watchParty
                if (isLive) {
                    // "Ends at 11:20" is a file's sentence. A channel's end time belongs to the
                    // programme, and the readout here is what tells the sofa the picture is on
                    // the air rather than an hour into a recording.
                    LiveBadge(modifier = Modifier.padding(end = 32.dp))
                } else if (party != null) {
                    // A party replaces the end-time readout rather than sitting beside it: the
                    // header row has one spare slot, and "who is in this with me" is the more
                    // useful fact while the room controls the transport. It is also the way back
                    // to the dialog (leave, or see who joined) without leaving the player.
                    Button(
                        onClick = onWatchPartyClick,
                        glassFilled = true,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                        contentHeight = 32.dp,
                        modifier = Modifier.padding(end = 32.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.fa_users),
                            fontFamily = FontAwesome,
                            fontSize = 14.sp,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.watch_party_members, party.members),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                } else {
                    Text(
                        text = stringResource(R.string.ends_at, endTimeStr),
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.labelLarge,
                        modifier =
                            Modifier
                                .padding(end = 32.dp),
                    )
                }
            }
        }
        PlaybackControls(
            modifier = Modifier.fillMaxWidth(),
            player = player,
            onPlaybackActionClick = onPlaybackActionClick,
            controllerViewState = controllerViewState,
            onSeekProgress = {
                onSeekProgress(it)
            },
            showPlay = showPlay,
            previousEnabled = previousEnabled,
            nextEnabled = nextEnabled,
            seekEnabled = seekEnabled,
            initialFocusRequester = initialFocusRequester,
            downFocusRequester = downFocusRequester,
            settingsFocusRequester = settingsFocusRequester,
            seekBarInteractionSource = seekBarInteractionSource,
            seekBarIntervals = 16,
            seekBack = seekBack,
            seekForward = seekForward,
            skipBackOnResume = skipBackOnResume,
            currentSegment = currentSegment,
            onClickPlaybackDialogType = onClickPlaybackDialogType,
            sleepTimerRemainingSeconds = sleepTimerRemainingSeconds,
            onSleepTimerClick = onSleepTimerClick,
            isLive = isLive,
            showGames = showGames,
            onShowGames = onShowGames,
            showRecord = showRecord,
            onRecord = onRecord,
            chapterPositions = chapters.map { it.position.inWholeMilliseconds },
        )
    }
}
