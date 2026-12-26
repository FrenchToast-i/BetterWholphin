package com.github.damontecres.wholphin.ui.detail.music

import com.github.damontecres.wholphin.ui.components.phoneTouchClick

import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.glassSurface
import com.github.damontecres.wholphin.ui.theme.expressiveAnimateItem
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.AudioItem
import com.github.damontecres.wholphin.services.rememberQueue
import com.github.damontecres.wholphin.ui.components.Button as WholphinButton
import com.github.damontecres.wholphin.ui.main.settings.MoveDirection
import com.github.damontecres.wholphin.ui.playback.ControllerViewState
import com.github.damontecres.wholphin.ui.preferences.MoveButton
import com.github.damontecres.wholphin.ui.roundSeconds
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.tryRequestFocus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The now-playing deck: the song's buttons, the song's clock, and the queue.
 *
 * It comes up from the bottom of the page as one sheet rather than a set of floating controls.
 * On a music screen the queue *is* the page's second half — what plays next is what a listener
 * reaches for — so the sheet grows to show more of it as focus moves down, and shrinks back to
 * its transport height when focus returns upward. The fade at its top belongs to the sheet, not
 * to the page: the artwork stays visible through the gap above it.
 */
@OptIn(UnstableApi::class)
@Composable
internal fun NowPlayingOverlay(
    state: NowPlayingState,
    player: Player,
    current: AudioItem?,
    controllerViewState: ControllerViewState,
    onClickSong: (Int, AudioItem) -> Unit,
    onLongClickSong: (Int, AudioItem) -> Unit,
    onClickMore: () -> Unit,
    onMoveQueue: (Int, MoveDirection) -> Unit,
    onClickMoreItem: (Int, AudioItem) -> Unit,
    onClickStop: () -> Unit,
    /** The season's line above the clock, in the Christmas theme; null otherwise. */
    kicker: String? = null,
    /** Station position/duration when the live radio is playing; null for a normal song. */
    radioPositionMs: Long? = null,
    radioDurationMs: Long? = null,
    /** True while the live station is the current item; its deck has no queue to walk. */
    isRadio: Boolean = false,
    modifier: Modifier = Modifier,
) {
    // The deck takes focus too: without a requester of its own the D-pad lands on the queue's
    // first row and skips the transport entirely.
    val transportFocus = remember { FocusRequester() }
    // The sheet is composed inside an AnimatedVisibility, so on the first frame its buttons are
    // not placed yet and a focus request goes nowhere. Wait a frame, then ask a few times until a
    // node answers: without this the page's own key handler keeps every press, and Right seeks
    // through the song instead of walking the transport.
    LaunchedEffect(Unit) {
        withFrameNanos { }
        repeat(6) {
            if (transportFocus.tryRequestFocus()) return@LaunchedEffect
            delay(50)
        }
    }

    val listState =
        rememberLazyListState(
            initialFirstVisibleItemIndex = state.musicServiceState.currentIndex,
        )
    var queueHasFocus by remember { mutableStateOf(false) }
    val queue = rememberQueue(player, state.musicServiceState.queueVersion, state.musicServiceState.queueSize)

    val glassDeck = LocalLiquidGlass.current
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .fillMaxHeight(if (queueHasFocus) 0.92f else 0.62f)
                .then(
                    if (glassDeck) {
                        val topShape =
                            RoundedCornerShape(
                                topStart = GlassTokens.panelRadius,
                                topEnd = GlassTokens.panelRadius,
                            )
                        Modifier.glassSurface(
                            shape = topShape,
                            scrim = 1f,
                            elevation = GlassTokens.islandElevation,
                        )
                    } else {
                        Modifier.background(
                            Brush.verticalGradient(
                                colors =
                                    listOf(
                                        Color.Transparent,
                                        Color.Black.copy(alpha = 0.70f),
                                        Color.Black.copy(alpha = 0.93f),
                                    ),
                            ),
                        )
                    },
                ).padding(horizontal = 48.dp, vertical = 10.dp),
    ) {
        if (kicker != null) {
            MusicKicker(kicker)
        }
        DeckClock(player, radioPositionMs, radioDurationMs)
        Spacer(Modifier.height(8.dp))
        NowPlayingButtons(
            player = player,
            controllerViewState = controllerViewState,
            initialFocusRequester = transportFocus,
            onClickMore = onClickMore,
            onClickStop = onClickStop,
            isRadio = isRadio,
            modifier = Modifier.fillMaxWidth(),
        )
        if (queue.isEmpty()) {
            Text(
                text = stringResource(R.string.no_data),
                style = GlassType.meta,
                color = Color.White.copy(alpha = 0.6f),
                modifier = Modifier.padding(top = 16.dp),
            )
        } else {
            Spacer(Modifier.height(12.dp))
            DeckQueueHeading(
                count = queue.size,
                onClickMore = onClickMore,
                modifier =
                    Modifier.onFocusChanged {
                        if (it.hasFocus) controllerViewState.pulseControls()
                    },
            )
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(top = 6.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .onFocusChanged { queueHasFocus = it.hasFocus },
            ) {
                itemsIndexed(queue, key = { _, song -> song.key }) { index, song ->
                    QueueRow(
                        song = song,
                        index = index,
                        isPlaying = current?.id == song.id,
                        isCurrentIndex = index == state.musicServiceState.currentIndex,
                        onClick = { onClickSong.invoke(index, song) },
                        onLongClick = { onLongClickSong.invoke(index, song) },
                        onMove = { direction -> onMoveQueue.invoke(index, direction) },
                        canMoveUp = index > 0,
                        canMoveDown = index < queue.lastIndex,
                        onClickMore = { onClickMoreItem.invoke(index, song) },
                        onInteraction = controllerViewState::pulseControls,
                        modifier = Modifier.expressiveAnimateItem(this),
                    )
                }
            }
        }
    }
}

/**
 * The clock the deck reads every half second, and the rule under it.
 *
 * The player's own seek bar is a video control; here the numbers are the story and the rule is
 * the only fill.
 */
@Composable
private fun DeckClock(
    player: Player,
    radioPositionMs: Long? = null,
    radioDurationMs: Long? = null,
) {
    var position by remember { mutableStateOf(radioPositionMs ?: player.currentPosition) }
    var duration by remember { mutableStateOf(radioDurationMs ?: player.duration) }
    LaunchedEffect(player, radioPositionMs, radioDurationMs) {
        if (radioPositionMs != null) {
            position = radioPositionMs
            duration = radioDurationMs ?: 0L
            return@LaunchedEffect
        }
        while (true) {
            position = player.currentPosition
            duration = player.duration
            delay(500)
        }
    }
    val shownPosition = radioPositionMs ?: position
    val shownDuration = if (radioPositionMs != null) (radioDurationMs ?: 0L) else duration
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = musicClock(shownPosition),
                style = GlassType.meta,
                color = Color.White.copy(alpha = 0.72f),
            )
            Text(
                text = if (shownDuration > 0) musicClock(shownDuration) else "",
                style = GlassType.meta,
                color = Color.White.copy(alpha = 0.50f),
            )
        }
        TrackProgressRule(
            progress = musicProgress(shownPosition, shownDuration),
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/** The queue's heading: the count and a door into the list's options. */
@Composable
private fun DeckQueueHeading(
    count: Int,
    onClickMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MusicKicker(stringResource(R.string.queue))
        }
        MoreGlyphButton(
            onClick = onClickMore,
            size = 34.dp,
            fontSize = 14.sp,
        )
    }
}

/**
 * The "more" disc on the deck headings and queue rows. Glass uses the shared smoked capsule
 * button (`glassFilled`); classic and Expressive keep the TV Material disc.
 */
@Composable
private fun MoreGlyphButton(
    onClick: () -> Unit,
    size: Dp,
    fontSize: TextUnit,
) {
    if (LocalLiquidGlass.current) {
        WholphinButton(
            onClick = onClick,
            glassFilled = true,
            contentPadding = PaddingValues(0.dp),
            contentHeight = size,
            modifier = Modifier.size(size).phoneTouchClick(onClick = onClick),
        ) {
            TransportGlyph(
                glyph = stringResource(R.string.fa_ellipsis),
                fontSize = fontSize,
            )
        }
    } else {
        val expressive = LocalMaterialExpressive.current
        androidx.tv.material3.Button(
            onClick = onClick,
            shape = ButtonDefaults.shape(RoundedCornerShape(percent = 50)),
            colors =
                ButtonDefaults.colors(
                    containerColor =
                        if (expressive) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.26f)
                        } else {
                            Color.White.copy(alpha = 0.10f)
                        },
                ),
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier.size(size),
        ) {
            TransportGlyph(
                glyph = stringResource(R.string.fa_ellipsis),
                fontSize = fontSize,
            )
        }
    }
}

/**
 * One row of the queue.
 *
 * The number, the title, the artist and the clock on one line, in that order of weight, with the
 * row of controls appearing on focus rather than sitting in every row: a queue of eight songs
 * with twenty-four keys under it is a cockpit, not a playlist. The current song's number is
 * replaced by a small level mark, so the row reads as "this is playing" before any focus.
 */
@OptIn(UnstableApi::class)
@Composable
private fun QueueRow(
    song: AudioItem,
    index: Int,
    isPlaying: Boolean,
    isCurrentIndex: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMove: (MoveDirection) -> Unit,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onClickMore: () -> Unit,
    onInteraction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    var focused by remember { mutableStateOf(false) }
    val expressive = LocalMaterialExpressive.current
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier =
            modifier
                .fillMaxWidth()
                .bringIntoViewRequester(bringIntoViewRequester)
                .onFocusChanged {
                    focused = it.isFocused
                    onInteraction()
                }
                .phoneTouchClick(onClick = onClick, onLongClick = onLongClick),
        shape = ClickableSurfaceDefaults.shape(if (expressive) ExpressiveTokens.cardShape else RoundedCornerShape(10.dp)),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor =
                    when {
                        expressive && isCurrentIndex -> MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                        isCurrentIndex -> Color.White.copy(alpha = 0.08f)
                        else -> Color.Transparent
                    },
                                        focusedContainerColor =
                    if (expressive) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.38f)
                    } else {
                        Color.Black.copy(alpha = 0.34f)
                    },
            ),
        scale =
            if (expressive) {
                ClickableSurfaceDefaults.scale(focusedScale = 1.02f, pressedScale = 0.98f)
            } else {
                ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 0.99f)
            },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.width(34.dp),
            ) {
                if (isPlaying) {
                    PlayingMark()
                } else {
                    Text(
                        text = (index + 1).toString().padStart(2, '0'),
                        style = GlassType.meta,
                        color = Color.White.copy(alpha = if (isCurrentIndex) 0.8f else 0.4f),
                    )
                }
            }
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .padding(start = 8.dp),
            ) {
                Text(
                    text = song.title.orEmpty(),
                    style = GlassType.chip,
                    color = if (isCurrentIndex) Color.White else Color.White.copy(alpha = 0.88f),
                    maxLines = 1,
                )
                song.artistNames?.let {
                    Text(
                        text = it,
                        style = GlassType.posterBadge,
                        color = Color.White.copy(alpha = 0.5f),
                        maxLines = 1,
                    )
                }
            }
            Text(
                text = song.runtime?.roundSeconds?.inWholeMilliseconds?.let(::musicClock) ?: "",
                style = GlassType.posterBadge,
                color = Color.White.copy(alpha = 0.45f),
            )
            if (focused) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 10.dp),
                ) {
                    MoveButton(
                        icon = R.string.fa_caret_up,
                        enabled = canMoveUp,
                        onClick = {
                            onMove(MoveDirection.UP)
                            scope.launch { bringIntoViewRequester.bringIntoView() }
                        },
                    )
                    MoveButton(
                        icon = R.string.fa_caret_down,
                        enabled = canMoveDown,
                        onClick = {
                            onMove(MoveDirection.DOWN)
                            scope.launch { bringIntoViewRequester.bringIntoView() }
                        },
                    )
                    MoreGlyphButton(
                        onClick = onClickMore,
                        size = 32.dp,
                        fontSize = 13.sp,
                    )
                }
            }
        }
    }
}

/** Three small bars: the mark that says a row is the one on the speakers. */
@Composable
private fun PlayingMark() {
    val expressive = LocalMaterialExpressive.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(8.dp, 14.dp, 10.dp).forEach { barHeight ->
            Box(
                Modifier
                    .width(if (expressive) 4.dp else 3.dp)
                    .height(barHeight)
                    .background(
                        if (expressive) MaterialTheme.colorScheme.primary else Color.White,
                        if (expressive) RoundedCornerShape(percent = 50) else RoundedCornerShape(1.dp),
                    ),
            )
        }
    }
}
