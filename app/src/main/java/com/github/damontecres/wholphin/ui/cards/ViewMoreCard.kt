package com.github.damontecres.wholphin.ui.cards

import com.github.damontecres.wholphin.ui.components.phoneTouchClick
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import androidx.tv.material3.surfaceColorAtElevation
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.AspectRatio
import com.github.damontecres.wholphin.ui.Cards
import com.github.damontecres.wholphin.ui.PreviewTvSpec
import com.github.damontecres.wholphin.ui.enableMarquee
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.WholphinTheme
import com.github.damontecres.wholphin.ui.theme.expressiveScale
import kotlinx.coroutines.delay

@Composable
fun ViewMoreCard(
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    aspectRatio: AspectRatio = AspectRatio.TALL,
    size: DpSize = DpSize(width = Cards.height2x3 * aspectRatio.ratio, height = Cards.height2x3),
    showTitle: Boolean = true,
) {
    val focused by interactionSource.collectIsFocusedAsState()
    var focusedAfterDelay by remember { mutableStateOf(false) }

    val hideOverlayDelay = 500L
    if (focused) {
        LaunchedEffect(Unit) {
            delay(hideOverlayDelay)
            if (focused) {
                focusedAfterDelay = true
            } else {
                focusedAfterDelay = false
            }
        }
    } else {
        focusedAfterDelay = false
    }
    val phonePortrait = com.github.damontecres.wholphin.ui.components.isPhonePortrait()
    val effectiveRatio = if (phonePortrait) AspectRatio.TALL else aspectRatio
    val portraitHeight = com.github.damontecres.wholphin.ui.cards.phonePortraitCardHeight()
    val width =
        if (phonePortrait) {
            portraitHeight * effectiveRatio.ratio
        } else {
            remember(size, aspectRatio) {
                size.width.takeIf { it.isSpecified } ?: (size.height * aspectRatio.ratio)
            }
        }
    val height =
        if (phonePortrait) {
            portraitHeight
        } else {
            remember(size, aspectRatio) {
                size.height.takeIf { it.isSpecified } ?: (size.height * (1f / aspectRatio.ratio))
            }
        }
    val expressive = LocalMaterialExpressive.current
    val liquidGlass = LocalLiquidGlass.current
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier.phoneTouchClick(onLongClick = onLongClick, onClick = onClick),
    ) {
        Card(
            modifier =
                Modifier
                    .size(width, height)
                    .aspectRatio(effectiveRatio.ratio)
                    .then(
                        when {
                            expressive ->
                                Modifier.expressiveScale(
                                    interactionSource = interactionSource,
                                    focusedScale = ExpressiveTokens.cardFocusScale,
                                    pressedScale = ExpressiveTokens.pressScale,
                                )
                            liquidGlass -> Modifier.glassCardMotion(interactionSource)
                            else -> Modifier
                        },
                    ),
            onClick = onClick,
            onLongClick = onLongClick,
            interactionSource = interactionSource,
            shape = glassCardShape(),
            border = glassCardBorder(),
            glow = glassCardGlow(),
            scale =
                if (expressive || liquidGlass) {
                    CardDefaults.scale(scale = 1f, focusedScale = 1f, pressedScale = 1f)
                } else {
                    glassCardScale()
                },
            colors =
                CardDefaults.colors(
                    containerColor =
                        if (LocalLiquidGlass.current) {
                            Color.White.copy(alpha = 0.10f)
                        } else {
                            MaterialTheme.colorScheme.surfaceColorAtElevation(1.dp)
                        },
                ),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize(),
            ) {
                Icon(
                    imageVector = Icons.Default.ArrowForward,
                    tint = MaterialTheme.colorScheme.onSurface,
                    contentDescription = "View more",
                    modifier = Modifier.fillMaxSize(.66f),
                )
            }
        }
        if (showTitle) {
            SlidingCardText(focused) {
                Text(
                    text = stringResource(R.string.view_more),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    modifier =
                        Modifier
                            .width(width)
                            .padding(horizontal = 4.dp)
                            .enableMarquee(focusedAfterDelay),
                )
            }
        }
    }
}

@PreviewTvSpec
@Composable
private fun Preview() {
    WholphinTheme {
        Column {
            ViewMoreCard(
                onClick = {},
                onLongClick = {},
                modifier = Modifier.padding(16.dp),
                aspectRatio = AspectRatio.TALL,
                size = DpSize(width = Dp.Unspecified, height = Cards.heightEpisode),
                showTitle = false,
            )
        }
    }
}
