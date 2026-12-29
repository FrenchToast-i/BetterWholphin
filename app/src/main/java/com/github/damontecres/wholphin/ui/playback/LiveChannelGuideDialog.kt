package com.github.damontecres.wholphin.ui.playback

import com.github.damontecres.wholphin.ui.components.phoneDialogWidth

import com.github.damontecres.wholphin.ui.components.phoneTouchClick

import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.expressiveAnimateItem
import com.github.damontecres.wholphin.ui.theme.expressiveEnter
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.components.BasicDialog
import com.github.damontecres.wholphin.ui.tryRequestFocus
import java.util.UUID

/**
 * The channel list, over the game.
 *
 * Checking what else is on used to mean leaving the player, which stopped the stream and cost a
 * fresh tune. This is a dialog rather than a page: the picture behind it keeps playing, and picking
 * a row switches the channel in the player that is already running.
 */
@Composable
fun LiveChannelGuideDialog(
    channels: List<LiveChannel>,
    currentChannelId: UUID?,
    onSelect: (LiveChannel) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val currentIndex = remember(channels, currentChannelId) { channels.indexOfFirst { it.id == currentChannelId } }
    val focusIndex = if (currentIndex >= 0) currentIndex else 0
    val listState = rememberLazyListState((focusIndex - 2).coerceAtLeast(0))
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(channels, currentIndex) {
        if (channels.isNotEmpty()) focusRequester.tryRequestFocus()
    }
    BasicDialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val expressive = LocalMaterialExpressive.current
        val glass = LocalLiquidGlass.current
        val panelShape = if (expressive) ExpressiveTokens.panelShape else RoundedCornerShape(18.dp)
        Box(Modifier.padding(24.dp)) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier =
                    Modifier
                        .then(if (expressive) Modifier.expressiveEnter(fromScale = 0.92f) else Modifier)
                        .phoneDialogWidth(760.dp)
                        .height(430.dp)
                        // BasicDialog already draws the pane (glass in Liquid Glass). Painting an
                        // opaque slab inside it hid the frosted material completely.
                        .then(
                            if (glass) {
                                Modifier
                            } else {
                                Modifier.background(Color.Black.copy(alpha = 0.92f), panelShape)
                            },
                        ).padding(20.dp),
            ) {
                Text(
                    text = stringResource(R.string.live_game_guide_title),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
                Text(
                    text = stringResource(R.string.live_game_guide_hint),
                    style = androidx.tv.material3.MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.66f),
                )
                if (channels.isEmpty()) {
                    Text(
                        text = stringResource(R.string.live_game_guide_empty),
                        style = androidx.tv.material3.MaterialTheme.typography.bodyLarge,
                        color = Color.White.copy(alpha = 0.66f),
                        modifier = Modifier.padding(top = 12.dp),
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        itemsIndexed(channels, key = { _, channel -> channel.id }) { index, channel ->
                            ChannelRow(
                                channel = channel,
                                current = channel.id == currentChannelId,
                                onClick = { onSelect(channel) },
                                modifier =
                                    Modifier
                                        .expressiveAnimateItem(this)
                                        .then(
                                            if (index == focusIndex) {
                                                Modifier.focusRequester(focusRequester)
                                            } else {
                                                Modifier
                                            },
                                        ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelRow(
    channel: LiveChannel,
    current: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val expressive = LocalMaterialExpressive.current
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().height(48.dp).phoneTouchClick(onClick = onClick),
        shape = ClickableSurfaceDefaults.shape(if (expressive) ExpressiveTokens.cardShape else RoundedCornerShape(8.dp)),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = if (current) Color.White.copy(alpha = 0.16f) else Color.Transparent,
                contentColor = Color.White,
                focusedContainerColor = if (expressive) androidx.tv.material3.MaterialTheme.colorScheme.secondary else Color.White,
                focusedContentColor = if (expressive) androidx.tv.material3.MaterialTheme.colorScheme.onSecondary else Color.Black,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = if (expressive) 1.04f else 1.02f, pressedScale = if (expressive) 0.97f else 1f),
        border =
            ClickableSurfaceDefaults.border(
                focusedBorder =
                    androidx.tv.material3.Border(
                        androidx.compose.foundation.BorderStroke(
                            2.dp,
                            if (expressive) {
                                androidx.tv.material3.MaterialTheme.colorScheme.primary
                            } else {
                                Color.White.copy(alpha = 0.85f)
                            },
                        ),
                    ),
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        ) {
            Text(
                text = channel.number.orEmpty(),
                fontSize = 13.sp,
                color = Color.White.copy(alpha = 0.62f),
                modifier = Modifier.width(44.dp),
            )
            Text(
                text = channel.name,
                fontSize = 16.sp,
                fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(250.dp),
            )
            Text(
                text = channel.now.orEmpty(),
                fontSize = 13.sp,
                color = Color.White.copy(alpha = 0.66f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
