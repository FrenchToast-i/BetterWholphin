package com.github.damontecres.wholphin.ui.cards

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.AspectRatios
import com.github.damontecres.wholphin.ui.components.ViewOptionImageType
import com.github.damontecres.wholphin.ui.enableMarquee
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.expressiveEffectsSpec
import com.github.damontecres.wholphin.ui.theme.expressiveSpatialSpec
import com.github.damontecres.wholphin.ui.theme.expressiveScale
import kotlinx.coroutines.delay

/**
 * Card for use in [com.github.damontecres.wholphin.ui.detail.CardGrid]
 */
/** Card subtitles are on screen longer than a channel pill, so they scroll slower. */
private val GridCardMarqueeVelocity = 28.dp

@Composable
fun GridCard(
    item: BaseItem?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    imageAspectRatio: Float = AspectRatios.TALL,
    imageContentScale: ContentScale = ContentScale.Fit,
    imageType: ViewOptionImageType = ViewOptionImageType.PRIMARY,
    showTitle: Boolean = true,
    fillWidth: Int? = null,
    fillHeight: Int? = null,
) {
    val dto = item?.data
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

    val expressive = LocalMaterialExpressive.current
    val liquidGlass = LocalLiquidGlass.current
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier,
    ) {
        Card(
            modifier =
                Modifier
                    .fillMaxWidth()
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
                    containerColor = Color.Transparent,
                ),
        ) {
            ItemCardImage(
                item = item,
                imageType = imageType.imageType,
                name = item?.name,
//                        showOverlay = !focusedAfterDelay,
                showOverlay = true,
                favorite = dto?.userData?.isFavorite ?: false,
                watched = dto?.userData?.played ?: false,
                unwatchedCount = dto?.userData?.unplayedItemCount ?: -1,
                watchedPercent = dto?.userData?.playedPercentage,
                numberOfVersions = dto?.mediaSourceCount ?: 0,
                useFallbackText = false,
                contentScale = imageContentScale,
                fillWidth = fillWidth,
                fillHeight = fillHeight,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(imageAspectRatio.coerceAtLeast(AspectRatios.MIN))
                        .background(if (liquidGlass) Color.Transparent else MaterialTheme.colorScheme.surfaceVariant),
            )
        }
        val titleEnter =
            if (expressive) {
                fadeIn(animationSpec = expressiveEffectsSpec()) +
                    androidx.compose.animation.expandVertically(animationSpec = expressiveSpatialSpec())
            } else {
                fadeIn() + androidx.compose.animation.expandVertically()
            }
        val titleExit =
            if (expressive) {
                fadeOut(animationSpec = expressiveEffectsSpec()) +
                    androidx.compose.animation.shrinkVertically(animationSpec = expressiveSpatialSpec())
            } else {
                fadeOut() + androidx.compose.animation.shrinkVertically()
            }
        AnimatedVisibility(showTitle, enter = titleEnter, exit = titleExit) {
            SlidingCardText(focused) {
                Text(
                    text = item?.title ?: "",
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    overflow = TextOverflow.Ellipsis,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp)
                            // A full slot of gap between the scrolling copies leaves one
                            // readable piece of a long title on screen at a time; the stock
                            // third-of-a-slot gap showed the tail and the next start side by
                            // side ("troit Lions   Ne") on narrow grid cards. 28dp/s instead of
                            // the stock 40dp/s: at ten feet the faster scroll read as a blur
                            // and the viewer kept missing the end of the title.
                            .enableMarquee(
                                focusedAfterDelay,
                                spacingFraction = 1f,
                                velocity = GridCardMarqueeVelocity,
                            ),
                )
                Text(
                    text = item?.subtitle ?: "",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Normal,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp)
                            .enableMarquee(focusedAfterDelay, velocity = GridCardMarqueeVelocity),
                )
            }
        }
    }
}
