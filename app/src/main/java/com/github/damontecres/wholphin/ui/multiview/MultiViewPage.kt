package com.github.damontecres.wholphin.ui.multiview

import android.graphics.Color as AndroidColor
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.ui.components.LoadingPage
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import java.util.UUID

/**
 * Four games at once.
 *
 * The focused tile has the sound; the others are pictures. Select goes fullscreen through the
 * normal player, so a game started from the wall keeps its usual resume and transcoding story.
 * The wall is built for a 1080p television: two 16:9 tiles across and two down, with a header
 * small enough that the bottom row is not cut off by the screen edge.
 */
@Composable
fun MultiViewPage(
    preferences: UserPreferences,
    modifier: Modifier = Modifier,
    viewModel: MultiViewViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    var focusedChannel by remember { mutableStateOf(state.tiles.firstOrNull()?.channelId) }
    val firstTileFocus = remember { FocusRequester() }

    // A television that goes to the home screen must not leave four tuner sessions running, and
    // it must rebuild the wall when it comes back.
    LifecycleStartEffect(Unit) {
        viewModel.load()
        onStopOrDispose { viewModel.release() }
    }
    LaunchedEffect(state.tiles) {
        val first = state.tiles.firstOrNull()?.channelId ?: return@LaunchedEffect
        if (focusedChannel == null) {
            focusedChannel = first
            viewModel.setAudio(first)
        }
        // A fresh wall has no focus owner, so the first D-pad press would be swallowed.
        runCatching { firstTileFocus.requestFocus() }
    }

    val glass = LocalLiquidGlass.current
    Box(
        modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.live_game_wall_title),
                    style = if (glass) GlassType.pageTitle else androidx.tv.material3.MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                )
                Text(
                    text = stringResource(R.string.live_game_wall_muted),
                    style = if (glass) GlassType.meta else androidx.tv.material3.MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.66f),
                )
            }
            when {
                state.loading -> {
                    LoadingPage()
                }

                state.tiles.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = stringResource(R.string.live_game_wall_empty),
                                style = androidx.tv.material3.MaterialTheme.typography.titleLarge,
                                color = Color.White,
                            )
                            Text(
                                text = state.message ?: stringResource(R.string.live_game_wall_empty_hint),
                                style = androidx.tv.material3.MaterialTheme.typography.bodyLarge,
                                color = Color.White.copy(alpha = 0.66f),
                            )
                        }
                    }
                }

                else -> {
                    val tiles = state.tiles
                    Column(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (tiles.size <= 2) {
                            Row(
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                tiles.forEachIndexed { index, tile ->
                                    WallTile(
                                        tile = tile,
                                        focused = tile.channelId == focusedChannel,
                                        onClick = { viewModel.openFullscreen(tile.channelId) },
                                        onFocus = {
                                            focusedChannel = tile.channelId
                                            viewModel.setAudio(tile.channelId)
                                        },
                                        modifier =
                                            Modifier
                                                .weight(1f)
                                                .fillMaxSize()
                                                .then(if (index == 0) Modifier.focusRequester(firstTileFocus) else Modifier),
                                    )
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                tiles.take(2).forEachIndexed { index, tile ->
                                    WallTile(
                                        tile = tile,
                                        focused = tile.channelId == focusedChannel,
                                        onClick = { viewModel.openFullscreen(tile.channelId) },
                                        onFocus = {
                                            focusedChannel = tile.channelId
                                            viewModel.setAudio(tile.channelId)
                                        },
                                        modifier =
                                            Modifier
                                                .weight(1f)
                                                .fillMaxSize()
                                                .then(if (index == 0) Modifier.focusRequester(firstTileFocus) else Modifier),
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                tiles.drop(2).forEach { tile ->
                                    WallTile(
                                        tile = tile,
                                        focused = tile.channelId == focusedChannel,
                                        onClick = { viewModel.openFullscreen(tile.channelId) },
                                        onFocus = {
                                            focusedChannel = tile.channelId
                                            viewModel.setAudio(tile.channelId)
                                        },
                                        modifier = Modifier.weight(1f).fillMaxSize(),
                                    )
                                }
                                if (tiles.size == 3) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    Text(
                        text = stringResource(R.string.live_game_wall_hint),
                        fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.5f),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun WallTile(
    tile: MultiViewViewModel.WallTile,
    focused: Boolean,
    onClick: () -> Unit,
    onFocus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier =
            modifier
                .onFocusChanged { if (it.isFocused) onFocus() }
                .border(
                    width = if (focused) 3.dp else 1.dp,
                    color = if (focused) Color.White else Color.White.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(10.dp),
                ),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = Color.Black,
                contentColor = Color.White,
                focusedContainerColor = Color.Black,
                focusedContentColor = Color.White,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
        glow = ClickableSurfaceDefaults.glow(
            glow = androidx.tv.material3.Glow.None,
            focusedGlow = androidx.tv.material3.Glow.None,
        ),
    ) {
        Box(Modifier.fillMaxSize()) {
            if (tile.player != null) {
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
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.live_game_wall_failed),
                        color = Color.White.copy(alpha = 0.7f),
                        style = androidx.tv.material3.MaterialTheme.typography.bodyMedium,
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
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)),
                            ),
                        ).padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Text(
                    text = tile.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
