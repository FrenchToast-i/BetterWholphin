package com.github.damontecres.wholphin.ui.multiview

import android.graphics.Color as AndroidColor
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.github.damontecres.wholphin.services.ScoreboardService
import com.github.damontecres.wholphin.services.ScoreMatcher
import com.github.damontecres.wholphin.ui.components.BasicDialog
import com.github.damontecres.wholphin.ui.components.Button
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
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.expressiveAnimateItem
import com.github.damontecres.wholphin.ui.theme.expressiveScale
import com.github.damontecres.wholphin.ui.tryRequestFocus
import kotlinx.coroutines.delay
import java.util.UUID

private val TileShape = RoundedCornerShape(12.dp)
private val TileGap = 8.dp

/**
 * Split games: several live games at once, on one television.
 *
 * The focused tile has the sound; the others are pictures. Select goes fullscreen through the
 * normal player, so a game started from the wall keeps its usual resume and transcoding story.
 * The grid adapts to how many games are on: side by side for two, one large picture with two
 * smaller ones beside it for three, and a 2x2 grid for four. Up from the top row reaches the
 * "Change game" control, which opens a picker of every live game so a tile can be swapped without
 * leaving the wall. Retry and error states live inside each tile, so one silent channel does not
 * hide the games that are playing.
 */
@Composable
fun MultiViewPage(
    preferences: UserPreferences,
    modifier: Modifier = Modifier,
    viewModel: MultiViewViewModel = hiltViewModel(),
    scoreboardViewModel: ScoreboardViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val scores by scoreboardViewModel.scores.collectAsState()
    val glass = LocalLiquidGlass.current
    val focusedTileFocus = remember { FocusRequester() }
    val changeGameFocus = remember { FocusRequester() }
    var pickerOpen by remember { mutableStateOf(false) }
    var pickerTarget by remember { mutableStateOf<UUID?>(null) }
    var focusRequestedFor by remember { mutableStateOf<List<UUID>?>(null) }
    var wasPickerOpen by remember { mutableStateOf(false) }
    val tileIds = state.tiles.map { it.channelId }

    // A television that goes to the home screen must not leave four tuner sessions running, and
    // it must rebuild the wall when it comes back.
    LifecycleStartEffect(Unit) {
        viewModel.load()
        onStopOrDispose { viewModel.release() }
    }

    // The wall has no focus owner until a tile asks for it; without this the first D-pad press is
    // swallowed. Request focus whenever a fresh set of tiles arrives.
    LaunchedEffect(tileIds, state.focusedChannelId) {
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

    fun openPicker() {
        val target = state.focusedChannelId ?: state.tiles.firstOrNull()?.channelId ?: return
        pickerTarget = target
        pickerOpen = true
    }

    fun closePicker() {
        pickerOpen = false
        pickerTarget = null
    }

    val expressive = LocalMaterialExpressive.current
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(
                    if (expressive) {
                        MaterialTheme.colorScheme.background
                    } else {
                        Color.Black
                    },
                ).onPreviewKeyEvent { event ->
                    // Menu/Info is an accelerator for the Change game pill on remotes that
                    // carry one; every other key is left to the grid and the focus system.
                    if (event.type == KeyEventType.KeyDown &&
                        (event.key == Key.Menu || event.key == Key.Info) &&
                        state.tiles.isNotEmpty() &&
                        !pickerOpen
                    ) {
                        openPicker()
                        true
                    } else {
                        false
                    }
                },
    ) {
        Column(Modifier.fillMaxSize()) {
            WallHeader(
                liveCount = state.availableGames.size,
                showChange = state.tiles.isNotEmpty() && !state.loading,
                glass = glass,
                changeGameFocus = changeGameFocus,
                focusedTileFocus = focusedTileFocus,
                onChangeGame = { openPicker() },
            )
            when {
                state.loading ->
                    WallLoading(
                        glass = glass,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    )

                state.tiles.isEmpty() ->
                    WallEmpty(
                        reason = state.emptyReason,
                        glass = glass,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    )
                else -> {
                    WallGrid(
                        state = state,
                        viewModel = viewModel,
                        scores = scores,
                        focusedTileFocus = focusedTileFocus,
                        changeGameFocus = changeGameFocus,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(horizontal = 16.dp),
                    )
                    Text(
                        text = stringResource(R.string.live_game_wall_hint),
                        fontSize = 12.sp,
                        color =
                            if (expressive) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                Color.White.copy(alpha = 0.55f)
                            },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 4.dp),
                    )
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
                onDismiss = { closePicker() },
            )
        }
    }
}

@Composable
private fun WallHeader(
    liveCount: Int,
    showChange: Boolean,
    glass: Boolean,
    changeGameFocus: FocusRequester,
    focusedTileFocus: FocusRequester,
    onChangeGame: () -> Unit,
) {
    val expressive = LocalMaterialExpressive.current
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.live_game_wall_title),
            style =
                if (glass) {
                    GlassType.pageTitle
                } else {
                    MaterialTheme.typography.headlineSmall
                },
            color = if (expressive) scheme.onSurface else Color.White,
            maxLines = 1,
        )
        if (liveCount > 0) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier =
                    Modifier
                        .background(
                            if (expressive) scheme.secondaryContainer else LiveRed.copy(alpha = 0.16f),
                            RoundedCornerShape(percent = 50),
                        ).padding(horizontal = 11.dp, vertical = 5.dp),
            ) {
                Box(
                    Modifier
                        .size(7.dp)
                        .background(LiveRed, CircleShape),
                )
                Text(
                    text = stringResource(R.string.live_game_wall_live_count, liveCount),
                    style =
                        if (glass) {
                            GlassType.meta
                        } else {
                            MaterialTheme.typography.labelMedium
                        },
                    color = if (expressive) scheme.onSecondaryContainer else Color.White,
                    maxLines = 1,
                )
            }
        }
        Text(
            text = stringResource(R.string.live_game_wall_muted),
            style =
                if (glass) {
                    GlassType.meta
                } else {
                    MaterialTheme.typography.bodyMedium
                },
            color = if (expressive) scheme.onSurfaceVariant else Color.White.copy(alpha = 0.66f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (showChange) {
            Button(
                onClick = onChangeGame,
                modifier =
                    Modifier
                        .focusRequester(changeGameFocus)
                        .focusProperties { down = focusedTileFocus },
                glassFilled = true,
                shape =
                    ClickableSurfaceDefaults.shape(
                        RoundedCornerShape(GlassTokens.pillRadius),
                    ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                contentHeight = 40.dp,
            ) {
                Text(
                    text = stringResource(R.string.live_game_wall_change),
                    style =
                        if (glass) {
                            GlassType.button
                        } else {
                            MaterialTheme.typography.labelLarge
                        },
                )
            }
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
                EmptyReason.NEEDS_TWO_GAMES -> R.string.live_game_wall_needs_two
                EmptyReason.LOAD_FAILED -> R.string.live_game_wall_load_failed
                null -> R.string.live_game_wall_empty
            },
        )
    val hint =
        when (reason) {
            EmptyReason.NEEDS_TWO_GAMES,
            null,
            -> stringResource(R.string.live_game_wall_empty_hint)

            EmptyReason.LOAD_FAILED -> null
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
    changeGameFocus: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val tiles = state.tiles
    Box(modifier = modifier) {
        if (tiles.isEmpty()) return@Box
        when (SplitGamesPlanner.layoutFor(tiles.size)) {
            SplitGamesPlanner.WallLayout.SINGLE -> {
                WallSlot(
                    tile = tiles[0],
                    state = state,
                    viewModel = viewModel,
                    scores = scores,
                    focusedTileFocus = focusedTileFocus,
                    changeGameFocus = changeGameFocus,
                    isTopRow = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            SplitGamesPlanner.WallLayout.SIDE_BY_SIDE -> {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(TileGap),
                ) {
                    tiles.forEach { tile ->
                        WallSlot(
                            tile = tile,
                            state = state,
                            viewModel = viewModel,
                            scores = scores,
                            focusedTileFocus = focusedTileFocus,
                            changeGameFocus = changeGameFocus,
                            isTopRow = true,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
            }

            SplitGamesPlanner.WallLayout.FEATURE_LEFT -> {
                // One big picture and two smaller ones use the whole screen; the old 2x2 grid
                // with an empty quadrant read as a missing tile rather than a layout.
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(TileGap),
                ) {
                    WallSlot(
                        tile = tiles[0],
                        state = state,
                        viewModel = viewModel,
                        scores = scores,
                        focusedTileFocus = focusedTileFocus,
                        changeGameFocus = changeGameFocus,
                        isTopRow = true,
                        modifier = Modifier.weight(2f).fillMaxHeight(),
                    )
                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(TileGap),
                    ) {
                        WallSlot(
                            tile = tiles[1],
                            state = state,
                            viewModel = viewModel,
                            scores = scores,
                            focusedTileFocus = focusedTileFocus,
                            changeGameFocus = changeGameFocus,
                            isTopRow = true,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        )
                        WallSlot(
                            tile = tiles[2],
                            state = state,
                            viewModel = viewModel,
                            scores = scores,
                            focusedTileFocus = focusedTileFocus,
                            changeGameFocus = changeGameFocus,
                            isTopRow = false,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        )
                    }
                }
            }

            SplitGamesPlanner.WallLayout.GRID -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(TileGap),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(TileGap),
                    ) {
                        tiles.getOrNull(0)?.let { tile ->
                            WallSlot(
                                tile = tile,
                                state = state,
                                viewModel = viewModel,
                                scores = scores,
                                focusedTileFocus = focusedTileFocus,
                                changeGameFocus = changeGameFocus,
                                isTopRow = true,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                        }
                        tiles.getOrNull(1)?.let { tile ->
                            WallSlot(
                                tile = tile,
                                state = state,
                                viewModel = viewModel,
                                scores = scores,
                                focusedTileFocus = focusedTileFocus,
                                changeGameFocus = changeGameFocus,
                                isTopRow = true,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(TileGap),
                    ) {
                        tiles.getOrNull(2)?.let { tile ->
                            WallSlot(
                                tile = tile,
                                state = state,
                                viewModel = viewModel,
                                scores = scores,
                                focusedTileFocus = focusedTileFocus,
                                changeGameFocus = changeGameFocus,
                                isTopRow = false,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                        }
                        tiles.getOrNull(3)?.let { tile ->
                            WallSlot(
                                tile = tile,
                                state = state,
                                viewModel = viewModel,
                                scores = scores,
                                focusedTileFocus = focusedTileFocus,
                                changeGameFocus = changeGameFocus,
                                isTopRow = false,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WallSlot(
    tile: WallTile,
    state: MultiViewViewModel.WallState,
    viewModel: MultiViewViewModel,
    scores: List<ScoreboardService.GameScore>,
    focusedTileFocus: FocusRequester,
    changeGameFocus: FocusRequester,
    isTopRow: Boolean,
    modifier: Modifier = Modifier,
) {
    WallTileCard(
        tile = tile,
        focused = state.focusedChannelId == tile.channelId,
        scores = scores,
        isTopRow = isTopRow,
        focusedTileFocus = focusedTileFocus,
        changeGameFocus = changeGameFocus,
        onFocus = { viewModel.focusTile(tile.channelId) },
        onClick = {
            val status = tile.status
            // A tile that only needs transcoding opens the full-screen player, whose error page
            // offers Play with transcoding. Retrying the wall cannot change the setting.
            if (status is TileStatus.Failed && status.reason == WallFailure.NOT_STREAMING) {
                viewModel.retryTile(tile.channelId)
            } else {
                viewModel.openFullscreen(tile.channelId)
            }
        },
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WallTileCard(
    tile: WallTile,
    focused: Boolean,
    scores: List<ScoreboardService.GameScore>,
    isTopRow: Boolean,
    focusedTileFocus: FocusRequester,
    changeGameFocus: FocusRequester,
    onFocus: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val score =
        remember(tile.title, tile.start, scores) {
            ScoreMatcher.scoreFor(tile.title, scores, tile.start.toLocalDate())
        }
    val expressive = LocalMaterialExpressive.current
    val interactionSource = remember { MutableInteractionSource() }
    val tileShape = if (expressive) ExpressiveTokens.cardShape else TileShape
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier =
            modifier
                .then(if (focused) Modifier.focusRequester(focusedTileFocus) else Modifier)
                .then(
                    if (isTopRow) {
                        Modifier.focusProperties { up = changeGameFocus }
                    } else {
                        Modifier
                    },
                ).then(
                    if (expressive) {
                        Modifier.expressiveScale(
                            interactionSource = interactionSource,
                            focusedScale = 1.03f,
                            pressedScale = 0.98f,
                        )
                    } else {
                        Modifier
                    },
                ).then(
                    if (expressive && focused) {
                        Modifier.border(3.dp, MaterialTheme.colorScheme.primary, tileShape)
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
        scale =
            ClickableSurfaceDefaults.scale(
                focusedScale = 1.0f,
                pressedScale = if (expressive) 1.0f else 1.0f,
            ),
        glow =
            ClickableSurfaceDefaults.glow(
                glow = Glow.None,
                focusedGlow = Glow.None,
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
                TileStatus.Connecting -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier =
                            Modifier
                                .align(Alignment.Center)
                                .clip(if (LocalMaterialExpressive.current) ExpressiveTokens.cardShape else RoundedCornerShape(12.dp))
                                .background(Color.Black.copy(alpha = 0.45f))
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        if (LocalMaterialExpressive.current) {
                            LoadingIndicator(
                                color = Color.White,
                                modifier = Modifier.size(28.dp),
                            )
                        } else {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(28.dp),
                            )
                        }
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
                            fontSize = 14.sp,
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
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                        )
                    }
                }

                TileStatus.Playing -> Unit
            }

            WallLiveBadge(
                modifier = Modifier.align(Alignment.TopStart).padding(10.dp),
            )

            if (focused) {
                Box(
                    modifier =
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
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
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f)),
                            ),
                        ).padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = tile.title,
                        fontSize = 15.sp,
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
                            fontSize = 13.sp,
                            fontWeight = if (score != null) FontWeight.Medium else FontWeight.Normal,
                            color = if (score != null) Color.White else Color.White.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Drawn last so the focus rim sits over the video and the copy rather than behind
            // the player surface.
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .border(
                            width = if (focused) 3.dp else 1.dp,
                            color = if (focused) Color.White else Color.White.copy(alpha = 0.18f),
                            shape = TileShape,
                        ),
            )
        }
    }
}

@Composable
private fun WallLiveBadge(modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .clip(RoundedCornerShape(percent = 50))
                .background(Color.Black.copy(alpha = 0.62f))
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
