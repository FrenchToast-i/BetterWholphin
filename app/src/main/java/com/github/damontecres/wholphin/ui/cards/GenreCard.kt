package com.github.damontecres.wholphin.ui.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.github.damontecres.wholphin.ui.AspectRatios
import com.github.damontecres.wholphin.ui.PreviewTvSpec
import com.github.damontecres.wholphin.ui.components.Genre
import com.github.damontecres.wholphin.ui.setup.rememberIdColor
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.WholphinTheme
import com.github.damontecres.wholphin.ui.theme.expressiveScale
import java.util.UUID
import com.github.damontecres.wholphin.ui.components.phoneTouchClick


@Composable
fun GenreCard(
    genre: Genre?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) = GenreCard(
    genreId = genre?.id,
    name = genre?.name,
    imageUrl = genre?.imageUrl,
    onClick = onClick,
    onLongClick = onLongClick,
    modifier = modifier,
    interactionSource = interactionSource,
)

@Composable
fun GenreCard(
    genreId: UUID?,
    name: String?,
    imageUrl: String?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val background = rememberIdColor(genreId).copy(alpha = .6f)
    val expressive = LocalMaterialExpressive.current
    val glass = LocalLiquidGlass.current
    val phonePortrait = com.github.damontecres.wholphin.ui.components.isPhonePortrait()
    val cardRatio = if (phonePortrait) AspectRatios.TALL else AspectRatios.WIDE
    Card(
        modifier =
            modifier
                .then(
                    if (phonePortrait) {
                        Modifier.width(
                            com.github.damontecres.wholphin.ui.cards.phonePortraitCardHeight() * AspectRatios.TALL,
                        )
                    } else {
                        Modifier
                    },
                )
                .phoneTouchClick(onClick = onClick, onLongClick = onLongClick)
                .then(
                if (expressive) {
                    Modifier.expressiveScale(
                        interactionSource = interactionSource,
                        focusedScale = ExpressiveTokens.cardFocusScale,
                        pressedScale = ExpressiveTokens.pressScale,
                    )
                } else {
                    Modifier.glassCardMotion(interactionSource)
                },
            ),
        onClick = onClick,
        onLongClick = onLongClick,
        interactionSource = interactionSource,
        shape = if (expressive || glass) glassCardShape() else CardDefaults.shape(),
        border = if (expressive || glass) glassCardBorder() else CardDefaults.border(),
        glow = if (expressive || glass) glassCardGlow() else CardDefaults.glow(),
        scale =
            if (expressive || glass) {
                CardDefaults.scale(scale = 1f, focusedScale = 1f, pressedScale = 1f)
            } else {
                CardDefaults.scale()
            },
        colors =
            CardDefaults.colors(
                containerColor = Color.Transparent,
            ),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .aspectRatio(cardRatio)
                    .fillMaxSize()
                    .clip(
                        when {
                            expressive -> ExpressiveTokens.cardShape
                            // Match the card's own 16dp corner so the clip never leaves slivers.
                            glass -> RoundedCornerShape(GlassTokens.cardRadius)
                            else -> RoundedCornerShape(8.dp)
                        },
                    ),
        ) {
            if (imageUrl != null) {
                AsyncImage(
                    model =
                        ImageRequest
                            .Builder(LocalContext.current)
                            .data(imageUrl)
                            .crossfade(true)
                            .build(),
                    contentScale = if (phonePortrait) ContentScale.Crop else ContentScale.FillBounds,
                    contentDescription = null,
                    modifier =
                        Modifier
                            .alpha(.75f)
                            .aspectRatio(cardRatio)
                            .fillMaxSize(),
                )
            }
            Box(
                modifier =
                    Modifier
                        .aspectRatio(cardRatio)
                        .fillMaxSize()
                        .background(background),
            ) {
                Text(
                    text = name ?: "",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style =
                        if (phonePortrait) {
                            MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        } else {
                            MaterialTheme.typography.titleLarge
                        },
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier =
                        Modifier
                            .padding(if (phonePortrait) 8.dp else 16.dp)
                            .align(Alignment.Center),
                )
            }
        }
    }
}

@PreviewTvSpec
@Composable
private fun GenreCardPreview() {
    WholphinTheme {
        val genre =
            Genre(
                UUID.randomUUID(),
                "Adventure",
                null,
            )
        GenreCard(
            genre = genre,
            onClick = {},
            onLongClick = {},
            modifier = Modifier.width(180.dp),
        )
    }
}
