package com.github.damontecres.wholphin.ui.multiview

import android.graphics.Color as AndroidColor
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.services.ScoreMatcher
import com.github.damontecres.wholphin.services.ScoreboardService
import com.github.damontecres.wholphin.ui.components.BasicDialog
import com.github.damontecres.wholphin.ui.components.glassMenuRowColors
import com.github.damontecres.wholphin.ui.components.glassMenuRowGlow
import com.github.damontecres.wholphin.ui.components.glassMenuRowShape
import com.github.damontecres.wholphin.ui.detail.livetv.LiveRed
import com.github.damontecres.wholphin.ui.detail.livetv.ScoreboardViewModel
import com.github.damontecres.wholphin.ui.multiview.MultiViewViewModel.EmptyReason
import com.github.damontecres.wholphin.ui.multiview.MultiViewViewModel.TileStatus
import com.github.damontecres.wholphin.ui.multiview.MultiViewViewModel.WallFailure
import com.github.damontecres.wholphin.ui.multiview.MultiViewViewModel.WallGame
import com.github.damontecres.wholphin.ui.multiview.MultiViewViewModel.WallTile
import com.github.damontecres.wholphin.ui.multiview.SplitGamesPlanner.WallMode
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.glassPlayerDeck
import com.github.damontecres.wholphin.ui.theme.expressiveAnimateItem
import com.github.damontecres.wholphin.ui.theme.expressiveScale
import com.github.damontecres.wholphin.ui.tryRequestFocus
import kotlinx.coroutines.delay
import java.util.UUID

private const val CHROME_TIMEOUT_MS = 3_500L

/**
 * Split games: several live games at once, on one television.
 *
 * The focused tile has the sound; the others are pictures. Select goes fullscreen through the
 * normal player. Holding Select (or pressing Menu/Info) on a tile opens the game picker for that
 * tile. The Sports page chooses the view: a carousel with one large rounded picture and the next
 * game peeking in, a 2x2 grid, or a 3x3 grid.
 *
 * Idle chrome is hidden. When the wall opens or the viewer presses a key, the highlighted tile
 * shows its outline, title and sound mark for a few seconds; after that only the videos remain.
 * Loading, retry and error notes stay visible so a silent channel is never mistaken for a paused
 * game.
 */
@Composable
fun MultiViewPage(
    preferences: UserPreferences,
    mode: WallMode,
    modifier: Modifier = Modifier,
    channelIds: List<UUID> = emptyList(),
    viewModel: MultiViewViewModel = hiltViewModel(),
    scoreboardViewModel: ScoreboardViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val scores by scoreboardViewModel.scores.collectAsState()
    val glass = LocalLiquidGlass.current
    val expressive = LocalMaterialExpressive.current
    val focusedTileFocus = remember { FocusRequester() }
    var pickerOpen by remember { mutableStateOf(false) }
    var pickerTarget by remember { mutableStateOf<UUID?>(null) }
    var focusRequestedFor by remember { mutableStateOf<List<UUID>?>(null) }
    var wasPickerOpen by remember { mutableStateOf(false) }
    var chromeVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }
    val tileIds = state.tiles.map { it.channelId }
    val markInteraction: () -> Unit = remember { { interactionTick++ } }
    val latestState by rememberUpdatedState(state)

    // A television that goes to the home screen must not leave tuner sessions running, and it
    // must rebuild the wall when it comes back.
    LifecycleStartEffect(mode, channelIds) {
        viewModel.load(mode, channelIds)
        onStopOrDispose { viewModel.release() }
    }

    // The wall has no focus owner until a tile asks for it; without this the first D-pad press is
    // swallowed. Request focus whenever a fresh set of tiles arrives or a tile is replaced.
    LaunchedEffect(tileIds, state.focusedChannelId, state.mode) {
        if (tileIds.isEmpty()) {
            focusRequestedFor = null
        } else if (state.focusedChannelId != null && focusRequestedFor != tileIds) {
            repeat(10) {
                withFrameNanos { }
                if (focusedTileFocus.tryRequestFocus("split games tiles")) {
                    focusRequestedFor = tileIds
                    return@LaunchedEffect
                }
                delay(32)
            }
        }
    }

    // A dialog is its own window. Closing it does not hand focus back to the tile that opened it,
    // so the highlighted tile is requested once the wall has the window again.
    LaunchedEffect(pickerOpen) {
        if (pickerOpen) {
            wasPickerOpen = true
        } else if (wasPickerOpen) {
            wasPickerOpen = false
            repeat(10) {
                withFrameNanos { }
                if (focusedTileFocus.tryRequestFocus("split games picker closed")) {
                    return@LaunchedEffect
                }
                delay(32)
            }
        }
    }

    // Idle means only the streams. Any key, focus move or picker close restarts the short countdown
    // that shows the highlighted tile's title and the hint; when it ends the chrome fades away.
    LaunchedEffect(interactionTick, pickerOpen, state.loading, state.mode) {
        if (state.loading || pickerOpen) {
            chromeVisible = true
        } else {
            chromeVisible = true
            delay(CHROME_TIMEOUT_MS)
            chromeVisible = false
        }
    }

    val openPicker: (UUID?) -> Unit =
        remember(viewModel) {
            { target ->
                val current = latestState
                val channelId =
                    target ?: current.focusedChannelId ?: current.tiles.firstOrNull()?.channelId
                if (channelId != null) {
                    viewModel.focusTile(channelId)
                    pickerTarget = channelId
                    pickerOpen = true
                    markInteraction()
                }
            }
        }

    val closePicker: () -> Unit =
        remember {
            {
                pickerOpen = false
                pickerTarget = null
            }
        }

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(
                    if (expressive && !glass) {
                        MaterialTheme.colorScheme.background
                    } else {
                        Color.Black
                    },
                ).onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown) {
                        markInteraction()
                        if ((event.key == Key.Menu || event.key == Key.Info) &&
                            state.tiles.isNotEmpty() &&
                            !pickerOpen
                        ) {
                            openPicker(null)
                            true
                        } else {
                            false
                        }
                    } else {
                        false
                    }
                },
    ) {
        when {
            state.loading ->
                WallLoading(
                    glass = glass,
                    modifier = Modifier.fillMaxSize(),
                )

            state.tiles.isEmpty() ->
                WallEmpty(
                    reason = state.emptyReason,
                    glass = glass,
                    modifier = Modifier.fillMaxSize(),
                )

            else -> {
                WallGrid(
                    state = state,
                    viewModel = viewModel,
                    scores = scores,
                    focusedTileFocus = focusedTileFocus,
                    chromeVisible = chromeVisible,
                    onInteraction = markInteraction,
                    onOpenPicker = openPicker,
                    modifier = Modifier.fillMaxSize(),
                )
                if (chromeVisible && !pickerOpen) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 14.dp),
                    ) {
                        if (state.tiles.size < state.mode.capacity) {
                            Text(
                                text =
                                    if (state.tiles.size == 1) {
                                        stringResource(R.string.live_game_wall_live_count_one)
                                    } else {
                                        stringResource(
                                            R.string.live_game_wall_live_count,
                                            state.tiles.size,
                                        )
                                    },
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                modifier =
                                    Modifier
                                        .then(
                                            if (glass) {
                                                Modifier.glassPlayerDeck(shape = GlassTokens.barItemShape)
                                            } else {
                                                Modifier
                                                    .clip(RoundedCornerShape(percent = 50))
                                                    .background(Color.Black.copy(alpha = 0.62f))
                                            },
                                        )
                                        .padding(horizontal = 14.dp, vertical = 6.dp),
                            )
                        }
                        Text(
                            text = stringResource(R.string.live_game_wall_hint),
                            color = Color.White.copy(alpha = 0.86f),
                            fontSize = 12.sp,
                            maxLines = 1,
                            modifier =
                                Modifier
                                    .then(
                                        if (glass) {
                                            Modifier.glassPlayerDeck(shape = GlassTokens.barItemShape)
                                        } else {
                                            Modifier
                                                .clip(RoundedCornerShape(percent = 50))
                                                .background(Color.Black.copy(alpha = 0.52f))
                                        },
                                    )
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
        if (pickerOpen) {
            val target = pickerTarget ?: state.focusedChannelId
            GamePickerDialog(
                games = state.availableGames,
                scores = scores,
                onWall = state.tiles.map { it.channelId }.toSet(),
                targetChannelId = target,
                onPick = { newChannelId ->
                    val slot = target ?: state.focusedChannelId
                    if (slot != null) {
                        viewModel.replaceTile(slot, newChannelId)
                    }
                    closePicker()
                },
                onDismiss = closePicker,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WallLoading(
    glass: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (LocalMaterialExpressive.current) {
                LoadingIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp),
                )
            } else {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(40.dp),
                )
            }
            Text(
                text = stringResource(R.string.live_game_wall_loading),
                style =
                    if (glass) {
                        GlassType.meta
                    } else {
                        MaterialTheme.typography.bodyMedium
                    },
                color =
                    if (LocalMaterialExpressive.current) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        Color.White.copy(alpha = 0.72f)
                    },
            )
        }
    }
}

@Composable
private fun WallEmpty(
    reason: EmptyReason?,
    glass: Boolean,
    modifier: Modifier = Modifier,
) {
    val title =
        stringResource(
            when (reason) {
                EmptyReason.NO_LIVE_GAMES -> R.string.live_game_wall_empty
                EmptyReason.LOAD_FAILED -> R.string.live_game_wall_load_failed
                EmptyReason.STREAMS_UNAVAILABLE -> R.string.live_game_wall_streams_unavailable
                null -> R.string.live_game_wall_empty
            },
        )
    val hint =
        when (reason) {
            EmptyReason.NO_LIVE_GAMES,
            null,
            -> stringResource(R.string.live_game_wall_empty_hint)

            EmptyReason.LOAD_FAILED -> null

            EmptyReason.STREAMS_UNAVAILABLE ->
                stringResource(R.string.live_game_wall_streams_unavailable_hint)
        }
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 40.dp),
        ) {
            val expressiveEmpty = LocalMaterialExpressive.current
            Text(
                text = title,
                style =
                    if (glass) {
                        GlassType.sectionTitle
                    } else {
                        MaterialTheme.typography.headlineSmall
                    },
                color = if (expressiveEmpty) MaterialTheme.colorScheme.onSurface else Color.White,
                textAlign = TextAlign.Center,
            )
            hint?.let {
                Text(
                    text = it,
                    style =
                        if (glass) {
                            GlassType.meta
                        } else {
                            MaterialTheme.typography.bodyLarge
                        },
                    color =
                        if (expressiveEmpty) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            Color.White.copy(alpha = 0.66f)
                        },
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun WallGrid(
    state: MultiViewViewModel.WallState,
    viewModel: MultiViewViewModel,
    scores: List<ScoreboardService.GameScore>,
    focusedTileFocus: FocusRequester,
    chromeVisible: Boolean,
    onInteraction: () -> Unit,
    onOpenPicker: (UUID?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tiles = state.tiles
    if (tiles.isEmpty()) return
    val glass = LocalLiquidGlass.current
    val gridPadding = if (glass) 10.dp else 6.dp
    val tileGap = if (glass) 8.dp else 6.dp

    if (state.mode == WallMode.ONE_TO_TWO) {
        WallCarousel(
            tiles = tiles,
            state = state,
            viewModel = viewModel,
            scores = scores,
            focusedTileFocus = focusedTileFocus,
            chromeVisible = chromeVisible,
            onInteraction = onInteraction,
            onOpenPicker = onOpenPicker,
            modifier = modifier,
        )
        return
    }

    Box(modifier = modifier) {
        if (state.mode == WallMode.THREE_BY_THREE && tiles.size > 4) {
            Column(
                modifier = Modifier.fillMaxSize().padding(gridPadding),
                verticalArrangement = Arrangement.spacedBy(tileGap),
            ) {
                tiles.chunked(3).forEach { rowTiles ->
                    Row(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(tileGap),
                    ) {
                        rowTiles.forEach { tile ->
                            WallSlot(
                                tile = tile,
                                focused = state.focusedChannelId == tile.channelId,
                                                                viewModel = viewModel,
                                scores = scores,
                                focusedTileFocus = focusedTileFocus,
                                chromeVisible = chromeVisible,
                                large = false,
                                onInteraction = onInteraction,
                                onOpenPicker = onOpenPicker,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                        }
                        repeat(3 - rowTiles.size) {
                            Spacer(Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                }
            }
            return@Box
        }

        when (SplitGamesPlanner.layoutFor(tiles.size)) {
            SplitGamesPlanner.WallLayout.SINGLE -> {
                WallSlot(
                    tile = tiles[0],
                    focused = state.focusedChannelId == tiles[0].channelId,
                                        viewModel = viewModel,
                    scores = scores,
                    focusedTileFocus = focusedTileFocus,
                    chromeVisible = chromeVisible,
                    large = true,
                    onInteraction = onInteraction,
                    onOpenPicker = onOpenPicker,
                    modifier = Modifier.fillMaxSize().padding(gridPadding),
                )
            }

            SplitGamesPlanner.WallLayout.SIDE_BY_SIDE -> {
                Row(
                    modifier = Modifier.fillMaxSize().padding(gridPadding),
                    horizontalArrangement = Arrangement.spacedBy(tileGap),
                ) {
                    tiles.forEach { tile ->
                        WallSlot(
                            tile = tile,
                            focused = state.focusedChannelId == tile.channelId,
                                                        viewModel = viewModel,
                            scores = scores,
                            focusedTileFocus = focusedTileFocus,
                            chromeVisible = chromeVisible,
                            large = false,
                            onInteraction = onInteraction,
                            onOpenPicker = onOpenPicker,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
            }

            SplitGamesPlanner.WallLayout.FEATURE_LEFT -> {
                Row(
                    modifier = Modifier.fillMaxSize().padding(gridPadding),
                    horizontalArrangement = Arrangement.spacedBy(tileGap),
                ) {
                    WallSlot(
                        tile = tiles[0],
                        focused = state.focusedChannelId == tiles[0].channelId,
                                                viewModel = viewModel,
                        scores = scores,
                        focusedTileFocus = focusedTileFocus,
                        chromeVisible = chromeVisible,
                        large = true,
                        onInteraction = onInteraction,
                        onOpenPicker = onOpenPicker,
                        modifier = Modifier.weight(2f).fillMaxHeight(),
                    )
                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(tileGap),
                    ) {
                        listOf(tiles[1], tiles[2]).forEach { tile ->
                            WallSlot(
                                tile = tile,
                                focused = state.focusedChannelId == tile.channelId,
                                                                viewModel = viewModel,
                                scores = scores,
                                focusedTileFocus = focusedTileFocus,
                                chromeVisible = chromeVisible,
                                large = false,
                                onInteraction = onInteraction,
                                onOpenPicker = onOpenPicker,
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                            )
                        }
                    }
                }
            }

            SplitGamesPlanner.WallLayout.GRID -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(gridPadding),
                    verticalArrangement = Arrangement.spacedBy(tileGap),
                ) {
                    listOf(tiles.subList(0, 2), tiles.subList(2, 4)).forEach { rowTiles ->
                        Row(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(tileGap),
                        ) {
                            rowTiles.forEach { tile ->
                                WallSlot(
                                    tile = tile,
                                    focused = state.focusedChannelId == tile.channelId,
                                                                        viewModel = viewModel,
                                    scores = scores,
                                    focusedTileFocus = focusedTileFocus,
                                    chromeVisible = chromeVisible,
                                    large = false,
                                    onInteraction = onInteraction,
                                    onOpenPicker = onOpenPicker,
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WallCarousel(
    tiles: List<WallTile>,
    state: MultiViewViewModel.WallState,
    viewModel: MultiViewViewModel,
    scores: List<ScoreboardService.GameScore>,
    focusedTileFocus: FocusRequester,
    chromeVisible: Boolean,
    onInteraction: () -> Unit,
    onOpenPicker: (UUID?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    BoxWithConstraints(modifier = modifier) {
        val cardWidth = if (maxWidth > 380.dp) maxWidth - 96.dp else maxWidth - 32.dp
        val cardHeight = if (maxHeight > 200.dp) maxHeight - 24.dp else maxHeight
        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            itemsIndexed(tiles, key = { _, tile -> tile.channelId }) { _, tile ->
                WallSlot(
                    tile = tile,
                    focused = state.focusedChannelId == tile.channelId,
                                        viewModel = viewModel,
                    scores = scores,
                    focusedTileFocus = focusedTileFocus,
                    chromeVisible = chromeVisible,
                    large = true,
                    onInteraction = onInteraction,
                    onOpenPicker = onOpenPicker,
                    modifier = Modifier.width(cardWidth).height(cardHeight),
                )
            }
        }
    }
}

@Composable
private fun WallSlot(
    tile: WallTile,
    focused: Boolean,
    viewModel: MultiViewViewModel,
    scores: List<ScoreboardService.GameScore>,
    focusedTileFocus: FocusRequester,
    chromeVisible: Boolean,
    large: Boolean,
    onInteraction: () -> Unit,
    onOpenPicker: (UUID?) -> Unit,
    modifier: Modifier = Modifier,
) {
    // The callbacks are remembered so a focus move or chrome tick does not give every tile on
    // the wall a new lambda and force it to recompose. The latest tile is read through a state so
    // clicks still see its current status.
    val latestTile by rememberUpdatedState(tile)
    val channelId = tile.channelId
    val onFocus = remember(viewModel, channelId, onInteraction) {
        {
            onInteraction()
            viewModel.focusTile(channelId)
        }
    }
    val onClick = remember(viewModel, channelId, onInteraction) {
        {
            onInteraction()
            val status = latestTile.status
            // A tile that only needs transcoding opens the full-screen player, whose error page
            // offers Play with transcoding. Retrying the wall cannot change the setting.
            if (status is TileStatus.Failed && status.reason == WallFailure.NOT_STREAMING) {
                viewModel.retryTile(channelId)
            } else {
                viewModel.openFullscreen(channelId)
            }
        }
    }
    val onLongClick = remember(viewModel, channelId, onInteraction, onOpenPicker) {
        {
            onInteraction()
            viewModel.focusTile(channelId)
            onOpenPicker(channelId)
        }
    }
    WallTileCard(
        tile = tile,
        focused = focused,
        scores = scores,
        focusedTileFocus = focusedTileFocus,
        chromeVisible = chromeVisible,
        large = large,
        onFocus = onFocus,
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WallTileCard(
    tile: WallTile,
    focused: Boolean,
    scores: List<ScoreboardService.GameScore>,
    focusedTileFocus: FocusRequester,
    chromeVisible: Boolean,
    large: Boolean,
    onFocus: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val score =
        remember(tile.title, tile.start, scores) {
            ScoreMatcher.scoreFor(tile.title, scores, tile.start.toLocalDate())
        }
    val expressive = LocalMaterialExpressive.current
    val glass = LocalLiquidGlass.current
    val interactionSource = remember { MutableInteractionSource() }
    val tileShape: Shape =
        if (expressive) {
            ExpressiveTokens.cardShape
        } else {
            RoundedCornerShape(if (large) 28.dp else if (glass) 22.dp else 16.dp)
        }
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        interactionSource = interactionSource,
        modifier =
            modifier
                .then(if (focused) Modifier.focusRequester(focusedTileFocus) else Modifier)
                .then(
                    if (expressive && !large) {
                        Modifier.expressiveScale(
                            interactionSource = interactionSource,
                            focusedScale = 1.02f,
                            pressedScale = 0.985f,
                        )
                    } else {
                        Modifier
                    },
                ).onFocusChanged { if (it.isFocused) onFocus() },
        shape = ClickableSurfaceDefaults.shape(tileShape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = Color.Black,
                contentColor = Color.White,
                focusedContainerColor = Color.Black,
                focusedContentColor = Color.White,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f, pressedScale = 1.0f),
        glow =
            ClickableSurfaceDefaults.glow(
                glow = Glow.None,
                focusedGlow = Glow.None,
                pressedGlow = Glow.None,
            ),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .clip(tileShape)
                    .background(Color.Black),
        ) {
            if (tile.player != null && tile.status !is TileStatus.Failed) {
                AndroidView(
                    factory = { context ->
                        PlayerView(context).apply {
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            setShutterBackgroundColor(AndroidColor.BLACK)
                            layoutParams =
                                ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                        }
                    },
                    update = { view -> view.player = tile.player },
                    onRelease = { view -> view.player = null },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            when (val status = tile.status) {
                TileStatus.Idle -> Unit

                TileStatus.Connecting -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier =
                            Modifier
                                .align(Alignment.Center)
                                .then(
                                    if (glass) {
                                        Modifier.glassPlayerDeck(shape = GlassTokens.barItemShape)
                                    } else {
                                        Modifier
                                            .clip(
                                                if (expressive) {
                                                    ExpressiveTokens.cardShape
                                                } else {
                                                    RoundedCornerShape(12.dp)
                                                },
                                            )
                                            .background(Color.Black.copy(alpha = 0.45f))
                                    },
                                )
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        // No spinner animation here: on a wall of connecting tiles the endless
                        // circular animations cost frames on the television's weak GPU while the
                        // text already says what is happening.
                        Text(
                            text =
                                stringResource(
                                    if (tile.retrying) {
                                        R.string.live_game_wall_retrying
                                    } else {
                                        R.string.live_game_wall_connecting
                                    },
                                ),
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }

                is TileStatus.Failed -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier =
                            Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 20.dp),
                    ) {
                        Text(
                            text =
                                stringResource(
                                    when (status.reason) {
                                        WallFailure.NOT_STREAMING -> R.string.live_game_wall_failed
                                        WallFailure.NEEDS_TRANSCODING ->
                                            R.string.live_game_wall_needs_transcoding
                                    },
                                ),
                            color = Color.White,
                            fontSize = if (large) 18.sp else 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text =
                                stringResource(
                                    if (status.reason == WallFailure.NOT_STREAMING) {
                                        R.string.live_game_wall_retry_hint
                                    } else {
                                        R.string.live_game_wall_open_fullscreen
                                    },
                                ),
                            color = Color.White.copy(alpha = 0.66f),
                            fontSize = if (large) 14.sp else 12.sp,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                        )
                    }
                }

                TileStatus.Playing -> Unit
            }

            if (chromeVisible) Box(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (focused) {
                        Box(
                            modifier =
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(12.dp)
                                    .clip(RoundedCornerShape(percent = 50))
                                    .background(Color.White)
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.live_game_wall_sound),
                                color = Color.Black,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                        }
                    }
                    Box(
                        modifier =
                            Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.86f)),
                                    ),
                                ).padding(horizontal = if (large) 18.dp else 12.dp, vertical = 12.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = tile.title,
                                fontSize = if (large) 20.sp else 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val secondary =
                                when {
                                    score != null -> score.line()
                                    !tile.channelName.isNullOrBlank() &&
                                        !tile.channelName.equals(tile.title, ignoreCase = true) -> {
                                        tile.channelName
                                    }

                                    else -> null
                                }
                            if (secondary != null) {
                                Text(
                                    text = secondary,
                                    fontSize = if (large) 15.sp else 13.sp,
                                    fontWeight = if (score != null) FontWeight.Medium else FontWeight.Normal,
                                    color = if (score != null) Color.White else Color.White.copy(alpha = 0.8f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            // Idle wall shows only the picture; the rim and title appear while the chrome is up.
            if (focused && chromeVisible) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .border(
                                width = 3.dp,
                                color =
                                    if (expressive) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        Color.White.copy(alpha = 0.92f)
                                    },
                                shape = tileShape,
                            ),
                )
            }
        }
    }
}

@Composable
private fun WallLiveBadge(modifier: Modifier = Modifier) {
    val glass = LocalLiquidGlass.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .then(
                    if (glass) {
                        Modifier.glassPlayerDeck(shape = GlassTokens.barItemShape)
                    } else {
                        Modifier
                            .clip(RoundedCornerShape(percent = 50))
                            .background(Color.Black.copy(alpha = 0.62f))
                    },
                )
                .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Box(
            Modifier
                .size(7.dp)
                .background(LiveRed, CircleShape),
        )
        Text(
            text = stringResource(R.string.live_game_wall_badge_live),
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            modifier = Modifier.padding(start = 6.dp),
        )
    }
}

@Composable
private fun GamePickerDialog(
    games: List<WallGame>,
    scores: List<ScoreboardService.GameScore>,
    onWall: Set<UUID>,
    targetChannelId: UUID?,
    onPick: (UUID) -> Unit,
    onDismiss: () -> Unit,
) {
    val glass = LocalLiquidGlass.current
    val glassDialog = DialogProperties(usePlatformDefaultWidth = false)
    BasicDialog(
        onDismissRequest = onDismiss,
        properties = glassDialog,
        elevation = 3.dp,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier =
                Modifier
                    .width(620.dp)
                    .height(460.dp)
                    .padding(24.dp),
        ) {
            Text(
                text = stringResource(R.string.live_game_wall_picker_title),
                style =
                    if (glass) {
                        GlassType.sectionTitle
                    } else {
                        MaterialTheme.typography.headlineSmall
                    },
                color = LocalContentColor.current,
                maxLines = 1,
            )
            Text(
                text = stringResource(R.string.live_game_wall_picker_hint),
                style =
                    if (glass) {
                        GlassType.meta
                    } else {
                        MaterialTheme.typography.bodyMedium
                    },
                color = LocalContentColor.current.copy(alpha = 0.7f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (games.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.live_game_wall_empty),
                        style =
                            if (glass) {
                                GlassType.meta
                            } else {
                                MaterialTheme.typography.bodyMedium
                            },
                        color = LocalContentColor.current.copy(alpha = 0.7f),
                    )
                }
            } else {
                val listState = rememberLazyListState()
                val focusRequesters = remember(games.size) { List(games.size) { FocusRequester() } }
                val initialIndex =
                    remember(games, targetChannelId, onWall) {
                        val target = games.indexOfFirst { it.channelId == targetChannelId }
                        when {
                            target >= 0 -> target
                            else -> games.indexOfFirst { it.channelId in onWall }.takeIf { it >= 0 } ?: 0
                        }
                    }
                LaunchedEffect(Unit) {
                    if (initialIndex > 0) {
                        listState.scrollToItem(initialIndex)
                    }
                    repeat(20) {
                        withFrameNanos { }
                        val requester =
                            focusRequesters.getOrNull(initialIndex)
                                ?: focusRequesters.firstOrNull()
                        if (requester != null && requester.tryRequestFocus("split games picker")) {
                            return@LaunchedEffect
                        }
                        val first = focusRequesters.firstOrNull()
                        if (first != null && first.tryRequestFocus("split games picker")) {
                            return@LaunchedEffect
                        }
                        delay(32)
                    }
                }
                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                ) {
                    itemsIndexed(games, key = { _, game -> game.channelId }) { index, game ->
                        val onThisWall = game.channelId in onWall
                        val score =
                            remember(game.title, game.start, scores) {
                                ScoreMatcher.scoreFor(game.title, scores, game.start.toLocalDate())
                            }
                        GamePickerRow(
                            game = game,
                            score = score,
                            onWall = onThisWall,
                            onClick = { onPick(game.channelId) },
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .focusRequester(
                                        focusRequesters.getOrElse(index) { focusRequesters.first() },
                                    ).expressiveAnimateItem(this),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GamePickerRow(
    game: WallGame,
    score: ScoreboardService.GameScore?,
    onWall: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = LocalLiquidGlass.current
    val supporting =
        buildList {
            game.channelName
                ?.takeIf { !it.equals(game.title, ignoreCase = true) }
                ?.let(::add)
            score?.line()?.let(::add)
        }.joinToString(" · ")
    ListItem(
        selected = false,
        shape = glassMenuRowShape(),
        colors =
            if (LocalMaterialExpressive.current) {
                ListItemDefaults.colors(
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    focusedContainerColor = MaterialTheme.colorScheme.secondary,
                    focusedContentColor = MaterialTheme.colorScheme.onSecondary,
                )
            } else {
                glassMenuRowColors()
            },
        glow = glassMenuRowGlow(),
        onClick = onClick,
        headlineContent = {
            Text(
                text = game.title,
                style =
                    if (glass) {
                        GlassType.settingsTitle
                    } else {
                        MaterialTheme.typography.titleMedium
                    },
                color = LocalContentColor.current,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                WallLiveBadge()
                if (supporting.isNotBlank()) {
                    Text(
                        text = supporting,
                        style =
                            if (glass) {
                                GlassType.settingsSummary
                            } else {
                                MaterialTheme.typography.bodySmall
                            },
                        color = LocalContentColor.current.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
            }
        },
        trailingContent = {
            if (onWall) {
                Box(
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(percent = 50))
                            .background(LocalContentColor.current.copy(alpha = 0.16f))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = stringResource(R.string.live_game_wall_on_wall),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = LocalContentColor.current,
                        maxLines = 1,
                    )
                }
            }
        },
        modifier = modifier,
    )
}
