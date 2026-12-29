package com.github.damontecres.wholphin.ui.playback

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import androidx.tv.material3.surfaceColorAtElevation
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.cards.glassCardBorder
import com.github.damontecres.wholphin.ui.cards.glassCardGlow
import com.github.damontecres.wholphin.ui.cards.glassCardMotion
import com.github.damontecres.wholphin.ui.cards.glassCardShape
import com.github.damontecres.wholphin.ui.requestFocusWhenReady
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.glassPlayerDeck

/** The end screen shows up during the last seconds or credits as well as at STATE_ENDED. */
const val END_PICKS_LEAD_MS = 45_000L

/**
 * The end-of-video screen: three learned picks, a poster, title and one truthful reason each.
 *
 * It sits over video, where nothing can be refracted, so glass mode uses the player's smoked
 * fallback ([glassPlayerDeck]) rather than a sampled pane. The first card takes focus and a
 * Select press starts it; the other picks are queued after it.
 */
@Composable
fun EndPicksOverlay(
    picks: List<EndPickItem>,
    onPick: (com.github.damontecres.wholphin.data.model.BaseItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (picks.isEmpty()) return
    val glass = LocalLiquidGlass.current
    val ink = if (glass) Color.White else MaterialTheme.colorScheme.onSurface
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(picks.map { it.item.id }) {
        firstFocus.requestFocusWhenReady()
    }
    Box(
        modifier = modifier.padding(8.dp),
        contentAlignment = Alignment.Center,
    ) {
        val panelModifier =
            if (glass) {
                Modifier.glassPlayerDeck()
            } else {
                Modifier.background(
                    MaterialTheme.colorScheme.surfaceColorAtElevation(2.dp),
                    RoundedCornerShape(16.dp),
                )
            }
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier =
                Modifier
                    .fillMaxWidth(0.92f)
                    .then(panelModifier)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.end_picks_heading),
                    style = if (glass) GlassType.rowTitle else MaterialTheme.typography.titleMedium,
                    color = ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.end_picks_hint),
                    style = if (glass) GlassType.settingsSummary else MaterialTheme.typography.bodySmall,
                    color = ink.copy(alpha = 0.68f),
                    maxLines = 1,
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                picks.take(EndPicksPlanner.LIMIT).forEachIndexed { index, pick ->
                    EndPickCard(
                        pick = pick,
                        ink = ink,
                        onClick = { onPick(pick.item) },
                        modifier =
                            Modifier
                                .weight(1f)
                                .then(
                                    if (index == 0) {
                                        Modifier.focusRequester(firstFocus)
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

@Composable
private fun EndPickCard(
    pick: EndPickItem,
    ink: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val imageUrl = LocalImageUrlService.current.rememberImageUrl(pick.item)
    val glass = LocalLiquidGlass.current
    val shape = RoundedCornerShape(14.dp)
    Card(
        modifier =
            modifier.then(
                if (glass) {
                    Modifier.glassCardMotion(interactionSource, radius = 14.dp, focusScale = 1.03f)
                } else {
                    Modifier
                },
            ),
        onClick = onClick,
        interactionSource = interactionSource,
        shape = if (glass) glassCardShape(14.dp) else CardDefaults.shape(),
        border = if (glass) glassCardBorder(14.dp) else CardDefaults.border(),
        glow = if (glass) glassCardGlow() else CardDefaults.glow(),
        scale =
            if (glass) {
                CardDefaults.scale(scale = 1f, focusedScale = 1f, pressedScale = 1f)
            } else {
                CardDefaults.scale()
            },
        colors =
            CardDefaults.colors(
                containerColor = if (glass) Color.Transparent else MaterialTheme.colorScheme.surface,
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier =
                Modifier
                    .then(if (glass) Modifier.glassPlayerDeck(shape = shape) else Modifier)
                    .padding(8.dp),
        ) {
            AsyncImage(
                model = imageUrl,
                contentDescription = pick.item.name,
                contentScale = ContentScale.Crop,
                modifier =
                    Modifier
                        .width(80.dp)
                        .height(120.dp)
                        .clip(RoundedCornerShape(8.dp)),
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = pick.item.title ?: pick.item.name.orEmpty(),
                    style =
                        if (glass) {
                            GlassType.meta.copy(fontWeight = FontWeight.SemiBold)
                        } else {
                            MaterialTheme.typography.titleSmall
                        },
                    color = ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = pick.reason,
                    style = if (glass) GlassType.settingsSummary else MaterialTheme.typography.bodySmall,
                    color = ink.copy(alpha = 0.76f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
