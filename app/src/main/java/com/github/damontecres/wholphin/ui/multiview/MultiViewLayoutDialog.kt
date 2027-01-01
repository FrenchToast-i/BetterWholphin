package com.github.damontecres.wholphin.ui.multiview

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.surfaceColorAtElevation
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.components.BasicDialog
import com.github.damontecres.wholphin.ui.components.Button
import com.github.damontecres.wholphin.ui.components.glassMenuRowColors
import com.github.damontecres.wholphin.ui.components.glassMenuRowGlow
import com.github.damontecres.wholphin.ui.components.glassMenuRowShape
import com.github.damontecres.wholphin.ui.multiview.SplitGamesPlanner.WallMode
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.glassSurface
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.expressiveScale
import com.github.damontecres.wholphin.ui.tryRequestFocus
import kotlinx.coroutines.delay
import java.util.UUID

/**
 * The "Watch multiple" chooser: three glass cards, each a miniature of the wall it opens.
 *
 * The first card mirrors the Sports page's own mockup — one large rounded picture with the next
 * game peeking at the right edge. The other two are the 2x2 and 3x3 grids. Selecting a card opens
 * the wall in that view; Back returns to the Sports page.
 */
@Composable
fun MultiViewLayoutDialog(
    onDismiss: () -> Unit,
    onSelect: (WallMode) -> Unit,
) {
    val glass = LocalLiquidGlass.current
    val focusRequesters = remember { WallMode.entries.associateWith { FocusRequester() } }
    val glassDialog = DialogProperties(usePlatformDefaultWidth = false)
    BasicDialog(
        onDismissRequest = onDismiss,
        properties = glassDialog,
        elevation = 3.dp,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.width(840.dp).padding(28.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.live_game_wall_choose_title),
                    style =
                        if (glass) {
                            GlassType.pageTitle
                        } else {
                            MaterialTheme.typography.headlineSmall
                        },
                    color = if (glass) Color.White else LocalContentColor.current,
                    maxLines = 1,
                )
                Text(
                    text = stringResource(R.string.live_game_wall_choose_summary),
                    style =
                        if (glass) {
                            GlassType.meta
                        } else {
                            MaterialTheme.typography.bodyMedium
                        },
                    color =
                        (if (glass) Color.White else LocalContentColor.current).copy(alpha = 0.72f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                WallMode.entries.forEach { mode ->
                    LayoutChoiceCard(
                        mode = mode,
                        onClick = { onSelect(mode) },
                        modifier =
                            Modifier
                                .weight(1f)
                                .focusRequester(focusRequesters.getValue(mode)),
                    )
                }
            }
        }
        LaunchedEffect(Unit) {
            val first = focusRequesters.getValue(WallMode.entries.first())
            repeat(20) {
                withFrameNanos { }
                if (first.tryRequestFocus("watch multiple chooser")) {
                    return@LaunchedEffect
                }
                delay(32)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LayoutChoiceCard(
    mode: WallMode,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = LocalLiquidGlass.current
    val expressive = LocalMaterialExpressive.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape: RoundedCornerShape =
        when {
            expressive -> {
                com.github.damontecres.wholphin.ui.theme.ExpressiveTokens.cardShape
            }

            glass -> RoundedCornerShape(24.dp)
            else -> RoundedCornerShape(16.dp)
        }
    val container =
        when {
            glass -> Color.Transparent
            expressive -> {
                if (focused) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceColorAtElevation(1.dp)
                }
            }

            else -> {
                if (focused) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                }
            }
        }
    val content =
        when {
            glass -> Color.White
            expressive -> {
                if (focused) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            }

            else -> {
                if (focused) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            }
        }
    val focusRim =
        when {
            glass -> Color.White.copy(alpha = 0.92f)
            else -> MaterialTheme.colorScheme.primary
        }
    val idleRim = Color.Transparent
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = container,
                contentColor = content,
                focusedContainerColor = container,
                focusedContentColor = content,
                pressedContainerColor = if (glass) Color.White.copy(alpha = 0.10f) else container,
                pressedContentColor = content,
            ),
        scale = ClickableSurfaceDefaults.scale(scale = 1f, focusedScale = 1f, pressedScale = 1f),
        glow =
            ClickableSurfaceDefaults.glow(
                glow = Glow.None,
                focusedGlow = Glow.None,
                pressedGlow = Glow.None,
            ),
        border =
            ClickableSurfaceDefaults.border(
                border = Border(border = BorderStroke(1.dp, idleRim), shape = shape),
                focusedBorder = Border(border = BorderStroke(2.dp, focusRim), shape = shape),
            ),
        modifier =
            modifier
                .then(
                    if (glass) {
                        Modifier.glassSurface(
                            shape = shape,
                            backdrop = null,
                            tint = Color.Black.copy(alpha = if (focused) 0.42f else 0.28f),
                            elevation = GlassTokens.islandElevation,
                            scrim = 0f,
                        )
                    } else {
                        Modifier
                    },
                ).then(
                    if (expressive) {
                        Modifier.expressiveScale(
                            interactionSource = interactionSource,
                            focusedScale = 1.035f,
                            pressedScale = 0.98f,
                        )
                    } else {
                        Modifier
                    },
                ),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth().padding(14.dp),
        ) {
            WallModePreview(
                mode = mode,
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 10f),
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = stringResource(mode.labelRes()),
                    style =
                        if (glass) {
                            GlassType.sectionTitle
                        } else {
                            MaterialTheme.typography.titleMedium
                        },
                    color = content,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Text(
                    text = stringResource(mode.hintRes()),
                    style =
                        if (glass) {
                            GlassType.meta
                        } else {
                            MaterialTheme.typography.bodySmall
                        },
                    color = content.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * The horizontal view's step before watching: check up to [SplitGamesPlanner.HORIZONTAL_PICK_LIMIT]
 * live games, then press Watch. The checked order is the carousel order.
 */
@Composable
fun HorizontalGamePickerDialog(
    games: List<MultiViewViewModel.WallGame>,
    initialSelection: List<UUID> = emptyList(),
    onWatch: (List<UUID>) -> Unit,
    onDismiss: () -> Unit,
) {
    val glass = LocalLiquidGlass.current
    val limit = SplitGamesPlanner.HORIZONTAL_PICK_LIMIT
    val gameIds = remember(games) { games.map { it.channelId }.toSet() }
    var selected by remember(games) {
        mutableStateOf(
            initialSelection.distinct().filter { it in gameIds }.take(limit),
        )
    }
    val listState = rememberLazyListState()
    val rowFocus = remember(games.size) { List(games.size) { FocusRequester() } }
    val watchFocus = remember { FocusRequester() }
    LaunchedEffect(games) {
        repeat(20) {
            withFrameNanos { }
            val target = rowFocus.firstOrNull() ?: watchFocus
            if (target.tryRequestFocus("horizontal game picker")) {
                return@LaunchedEffect
            }
            delay(32)
        }
    }
    BasicDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        elevation = 3.dp,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.width(680.dp).heightIn(max = 486.dp).padding(24.dp),
        ) {
            Text(
                text = stringResource(R.string.live_game_wall_pick_title),
                style =
                    if (glass) {
                        GlassType.pageTitle
                    } else {
                        MaterialTheme.typography.headlineSmall
                    },
                color = if (glass) Color.White else LocalContentColor.current,
                maxLines = 1,
            )
            Text(
                text = stringResource(R.string.live_game_wall_pick_summary, limit),
                style =
                    if (glass) {
                        GlassType.meta
                    } else {
                        MaterialTheme.typography.bodyMedium
                    },
                color =
                    (if (glass) Color.White else LocalContentColor.current).copy(alpha = 0.74f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (games.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp),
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
                        color =
                            (if (glass) Color.White else LocalContentColor.current).copy(alpha = 0.7f),
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                ) {
                    itemsIndexed(games, key = { _, game -> game.channelId }) { index, game ->
                        val checked = game.channelId in selected
                        val order = selected.indexOf(game.channelId) + 1
                        val supporting =
                            game.channelName
                                ?.takeIf { !it.equals(game.title, ignoreCase = true) }
                                .orEmpty()
                        ListItem(
                            selected = false,
                            onClick = {
                                selected =
                                    if (checked) {
                                        selected - game.channelId
                                    } else if (selected.size < limit) {
                                        selected + game.channelId
                                    } else {
                                        selected
                                    }
                            },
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
                            leadingContent = {
                                Box(
                                    modifier =
                                        Modifier
                                            .size(30.dp)
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(
                                                if (checked) {
                                                    Color.White
                                                } else {
                                                    Color.White.copy(alpha = 0.12f)
                                                },
                                            ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (checked) {
                                        Text(
                                            text = order.toString(),
                                            color = Color.Black,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.labelLarge,
                                        )
                                    }
                                }
                            },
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
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            supportingContent =
                                if (supporting.isNotBlank()) {
                                    {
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
                                        )
                                    }
                                } else {
                                    null
                                },
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .focusRequester(rowFocus.getOrElse(index) { rowFocus.first() }),
                        )
                    }
                }
            }
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.live_game_wall_pick_count, selected.size, limit),
                    style =
                        if (glass) {
                            GlassType.meta
                        } else {
                            MaterialTheme.typography.bodySmall
                        },
                    color = (if (glass) Color.White else LocalContentColor.current).copy(alpha = 0.72f),
                    maxLines = 1,
                )
                Button(
                    onClick = { onWatch(selected) },
                    enabled = selected.isNotEmpty(),
                    glassFilled = glass,
                    modifier =
                        Modifier
                            .focusRequester(watchFocus)
                            .focusProperties { canFocus = selected.isNotEmpty() },
                ) {
                    Text(text = stringResource(R.string.live_game_wall_pick_watch))
                }
            }
        }
    }
}

private fun WallMode.labelRes(): Int =
    when (this) {
        WallMode.ONE_TO_TWO -> R.string.live_game_wall_mode_one
        WallMode.TWO_BY_TWO -> R.string.live_game_wall_mode_two
        WallMode.THREE_BY_THREE -> R.string.live_game_wall_mode_three
    }

private fun WallMode.hintRes(): Int =
    when (this) {
        WallMode.ONE_TO_TWO -> R.string.live_game_wall_mode_one_hint
        WallMode.TWO_BY_TWO -> R.string.live_game_wall_mode_two_hint
        WallMode.THREE_BY_THREE -> R.string.live_game_wall_mode_three_hint
    }

@Composable
private fun WallModePreview(
    mode: WallMode,
    modifier: Modifier = Modifier,
) {
    val glass = LocalLiquidGlass.current
    val expressive = LocalMaterialExpressive.current
    val accentA =
        when {
            glass -> Color(0xFF8DB7FF)
            expressive -> MaterialTheme.colorScheme.primary
            else -> Color(0xFF4A78B8)
        }
    val accentB =
        when {
            glass -> Color(0xFFB99CFF)
            expressive -> MaterialTheme.colorScheme.tertiary
            else -> Color(0xFF7A5CB0)
        }
    val frameShape = RoundedCornerShape(16.dp)
    Box(
        modifier =
            modifier
                .clip(frameShape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            accentA.copy(alpha = 0.62f),
                            accentB.copy(alpha = 0.50f),
                            Color(0xFF0A0C12),
                        ),
                    ),
                ).border(1.dp, Color.White.copy(alpha = 0.18f), frameShape)
                .padding(10.dp),
    ) {
        when (mode) {
            WallMode.ONE_TO_TWO -> {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val gap = 6.dp
                    val peek = maxWidth * 0.13f
                    val previewWidth = maxWidth - peek - gap
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(gap),
                    ) {
                        PreviewCell(
                            modifier =
                                Modifier
                                    .width(previewWidth)
                                    .fillMaxHeight(),
                            radius = 12.dp,
                        )
                        PreviewCell(
                            modifier = Modifier.width(peek).fillMaxHeight(),
                            radius = 12.dp,
                            alpha = 0.60f,
                        )
                    }
                }
            }

            WallMode.TWO_BY_TWO -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    repeat(2) {
                        Row(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            repeat(2) {
                                PreviewCell(
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                    radius = 9.dp,
                                )
                            }
                        }
                    }
                }
            }

            WallMode.THREE_BY_THREE -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    repeat(3) {
                        Row(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            repeat(3) {
                                PreviewCell(
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                    radius = 5.dp,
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
private fun PreviewCell(
    modifier: Modifier,
    radius: Dp,
    alpha: Float = 0.94f,
) {
    Box(
        modifier =
            modifier
                .clip(RoundedCornerShape(radius))
                .background(
                    Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = alpha),
                            Color.White.copy(alpha = alpha * 0.84f),
                        ),
                    ),
                ),
    )
}
