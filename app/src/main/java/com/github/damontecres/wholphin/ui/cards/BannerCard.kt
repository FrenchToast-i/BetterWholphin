package com.github.damontecres.wholphin.ui.cards

import com.github.damontecres.wholphin.ui.components.phoneTouchClick
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.AppColors
import com.github.damontecres.wholphin.ui.AspectRatios
import com.github.damontecres.wholphin.ui.Cards
import com.github.damontecres.wholphin.ui.FontAwesome
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.components.GlassProgressBar
import com.github.damontecres.wholphin.ui.enableMarquee
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.expressiveScale
import org.jellyfin.sdk.model.api.ImageType

/**
 * Displays an image as a card. If no image is available, the name will be shown instead
 */
@Composable
fun BannerCard(
    name: String?,
    item: BaseItem?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    cornerText: String? = null,
    played: Boolean = false,
    favorite: Boolean = false,
    playPercent: Double = 0.0,
    cardHeight: Dp = 120.dp,
    aspectRatio: Float = AspectRatios.WIDE,
    interactionSource: MutableInteractionSource? = null,
    imageType: ImageType = ImageType.PRIMARY,
    imageContentScale: ContentScale = ContentScale.FillBounds,
    useSeriesForPrimary: Boolean = true,
    phoneTouchEnabled: Boolean = true,
) {
    val imageUrlService = LocalImageUrlService.current
    val density = LocalDensity.current
    val phonePortrait = com.github.damontecres.wholphin.ui.components.isPhonePortrait()
    val effectiveHeight = if (phonePortrait) com.github.damontecres.wholphin.ui.cards.phonePortraitCardHeight() else cardHeight
    val effectiveAspect = if (phonePortrait) AspectRatios.TALL else aspectRatio
    val effectiveContentScale = if (phonePortrait) ContentScale.Crop else imageContentScale
    val fillHeight =
        remember(effectiveHeight, density) {
            if (effectiveHeight.isSpecified) {
                with(density) {
                    effectiveHeight.roundToPx()
                }
            } else {
                null
            }
        }
    val imageUrl =
        remember(item, fillHeight, imageType, useSeriesForPrimary) {
            if (item != null) {
                item.imageUrlOverride
                    ?: imageUrlService.getItemImageUrl(
                        item,
                        imageType,
                        fillWidth = null,
                        fillHeight = fillHeight,
                        useSeriesForPrimary = useSeriesForPrimary,
                    )
            } else {
                null
            }
        }
    var imageError by remember(imageUrl) { mutableStateOf(false) }
    var imageLoaded by remember(imageUrl) { mutableStateOf(false) }
    val phone = com.github.damontecres.wholphin.ui.components.isPhoneLayout()

    // Stabilize callbacks to prevent AsyncImage from recomposing
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnLongClick by rememberUpdatedState(onLongClick)
    val expressive = LocalMaterialExpressive.current
    val liquidGlass = LocalLiquidGlass.current
    val source = interactionSource ?: remember { MutableInteractionSource() }

    Box(
        modifier =
            if (phoneTouchEnabled) {
                modifier.phoneTouchClick(onLongClick = { currentOnLongClick() }, onClick = { currentOnClick() })
            } else {
                modifier
            },
    ) {
    Card(
        modifier =
            Modifier
                .size(effectiveHeight * effectiveAspect, effectiveHeight)
                .then(
                    when {
                        expressive ->
                            Modifier.expressiveScale(
                                interactionSource = source,
                                focusedScale = ExpressiveTokens.cardFocusScale,
                                pressedScale = ExpressiveTokens.pressScale,
                            )
                        liquidGlass -> Modifier.glassCardMotion(source)
                        else -> Modifier
                    },
                ),
        onClick = { currentOnClick() },
        onLongClick = { currentOnLongClick() },
        interactionSource = source,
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
//                containerColor = Color.Transparent,
            ),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize(),
//                    .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            if (phone && (imageUrl == null || !imageLoaded)) {
                // On a phone a result card sits on screen while its image is still in flight;
                // without this it is a blank dark rectangle. Show a small glyph and the label.
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(8.dp),
                    ) {
                        androidx.compose.foundation.Image(
                            painter = androidx.compose.ui.res.painterResource(R.drawable.video_solid),
                            contentDescription = null,
                            colorFilter =
                                androidx.compose.ui.graphics.ColorFilter.tint(
                                    MaterialTheme.colorScheme.onSurfaceVariant,
                                    androidx.compose.ui.graphics.BlendMode.SrcIn,
                                ),
                            modifier = Modifier.size(20.dp),
                        )
                        if (!name.isNullOrBlank()) {
                            Text(
                                text = name,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            if (!imageError && imageUrl != null) {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = null,
                    contentScale = effectiveContentScale,
                    onSuccess = { imageLoaded = true },
                    onError = remember { { imageError = true } },
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (!phone) {
                Text(
                    text = name ?: "",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier =
                        Modifier
                            .padding(16.dp)
                            .align(Alignment.Center),
                )
            }
            if (played || cornerText != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier =
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp),
                ) {
                    if (played && (playPercent <= 0 || playPercent >= 100)) {
                        WatchedIcon(Modifier.size(24.dp))
                    }
                    if (cornerText != null) {
                        Box(
                            modifier =
                                Modifier
                                    .background(
                                        AppColors.TransparentBlack50,
                                        shape = if (expressive) ExpressiveTokens.pillShape else RoundedCornerShape(25),
                                    ),
                        ) {
                            Text(
                                text = cornerText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(4.dp),
                            )
                        }
                    }
                }
            }
            if (favorite) {
                Text(
                    modifier =
                        Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp),
                    color = colorResource(android.R.color.holo_red_light),
                    text = stringResource(R.string.fa_heart),
                    fontSize = 16.sp,
                    fontFamily = FontAwesome,
                )
            }
            if (playPercent > 0 && playPercent < 100) {
                if (liquidGlass) {
                    GlassProgressBar(
                        progress = (playPercent / 100.0).toFloat(),
                        activeColor = Color.White,
                        trackColor = Color.Black.copy(alpha = 0.34f),
                        height = (Cards.playedPercentHeight + 2.dp).coerceAtMost(8.dp),
                        modifier =
                            Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                } else {
                    Box(
                        modifier =
                            Modifier
                                .align(Alignment.BottomStart)
                                .background(
                                    MaterialTheme.colorScheme.tertiary,
                                ).clip(RectangleShape)
                                .height(Cards.playedPercentHeight)
                                .fillMaxWidth((playPercent / 100).toFloat()),
                    )
                }
            }
        }
    }
    }
}

@Composable
fun BannerCardWithTitle(
    title: String?,
    subtitle: String?,
    item: BaseItem?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    cornerText: String? = null,
    played: Boolean = false,
    favorite: Boolean = false,
    playPercent: Double = 0.0,
    cardHeight: Dp = 120.dp,
    aspectRatio: Float = AspectRatios.WIDE,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    imageType: ImageType = ImageType.PRIMARY,
    imageContentScale: ContentScale = ContentScale.FillBounds,
    useSeriesForPrimary: Boolean = item?.useSeriesForPrimary ?: true,
) {
    val focused by interactionSource.collectIsFocusedAsState()
    val focusedAfterDelay by rememberFocusedAfterDelay(interactionSource)
    val phonePortrait = com.github.damontecres.wholphin.ui.components.isPhonePortrait()
    val effectiveHeight = if (phonePortrait) com.github.damontecres.wholphin.ui.cards.phonePortraitCardHeight() else cardHeight
    val effectiveAspect = if (phonePortrait) AspectRatios.TALL else aspectRatio
    val aspectRationToUse = effectiveAspect.coerceAtLeast(AspectRatios.MIN)
    val width = effectiveHeight * aspectRationToUse
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier =
            modifier
                .phoneTouchClick(onClick = onClick, onLongClick = onLongClick)
                .width(width),
    ) {
        BannerCard(
            name = if (com.github.damontecres.wholphin.ui.components.isPhoneLayout()) title else null,
            item = item,
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = Modifier,
            cornerText = cornerText,
            played = played,
            favorite = favorite,
            playPercent = playPercent,
            cardHeight = effectiveHeight,
            aspectRatio = effectiveAspect,
            interactionSource = interactionSource,
            imageType = imageType,
            imageContentScale = imageContentScale,
            useSeriesForPrimary = useSeriesForPrimary,
            phoneTouchEnabled = false,
        )
        SlidingCardText(focused) {
            Text(
                text = title ?: "",
                style = if (phonePortrait) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                        .enableMarquee(focusedAfterDelay),
            )
            Text(
                text = subtitle ?: "",
                style = if (phonePortrait) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                        .enableMarquee(focusedAfterDelay),
            )
        }
    }
}
