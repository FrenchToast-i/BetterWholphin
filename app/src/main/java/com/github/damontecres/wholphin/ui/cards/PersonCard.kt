package com.github.damontecres.wholphin.ui.cards

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.Person
import com.github.damontecres.wholphin.ui.AspectRatios
import com.github.damontecres.wholphin.ui.FontAwesome
import com.github.damontecres.wholphin.ui.PreviewTvSpec
import com.github.damontecres.wholphin.ui.enableMarquee
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.WholphinTheme
import com.github.damontecres.wholphin.ui.theme.expressiveScale
import kotlinx.coroutines.delay
import org.jellyfin.sdk.model.UUID
import org.jellyfin.sdk.model.api.PersonKind

/**
 * A Card for a [Person] such as an actor or director
 */
@Composable
fun PersonCard(
    person: Person,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) = PersonCard(
    name = person.name,
    role = person.role,
    imageUrl = person.imageUrl,
    favorite = person.favorite,
    onClick = onClick,
    onLongClick = onLongClick,
    modifier = modifier,
    interactionSource = interactionSource,
)

@Composable
fun PersonCard(
    name: String?,
    role: String?,
    imageUrl: String?,
    favorite: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val hideOverlayDelay = 1_000L

    val focused by interactionSource.collectIsFocusedAsState()
    var focusedAfterDelay by remember { mutableStateOf(false) }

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
    val glass = LocalLiquidGlass.current
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp), // Fixed base spacing
        modifier = modifier,
    ) {
        Card(
            modifier =
                Modifier.then(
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
            scale =
                if (expressive || glass) {
                    CardDefaults.scale(scale = 1f, focusedScale = 1f, pressedScale = 1f)
                } else {
                    CardDefaults.scale()
                },
            shape =
                if (expressive || glass) {
                    glassCardShape()
                } else {
                    CardDefaults.shape(CircleShape)
                },
            border =
                if (expressive || glass) {
                    glassCardBorder()
                } else {
                    CardDefaults.border(
                        focusedBorder =
                            Border(
                                border =
                                    BorderStroke(
                                        width = 3.dp,
                                        color = MaterialTheme.colorScheme.border,
                                    ),
                                shape = CircleShape,
                            ),
                    )
                },
            glow = if (expressive || glass) glassCardGlow() else CardDefaults.glow(),
            colors =
                CardDefaults.colors(
                    containerColor = Color.Transparent,
                ),
        ) {
            ItemCardImage(
                imageUrl = imageUrl,
                name = name,
                showOverlay = false,
                favorite = favorite,
                watched = false,
                unwatchedCount = -1,
                numberOfVersions = -1,
                watchedPercent = null,
                useFallbackText = true,
                contentScale = ContentScale.Crop,
                fallback = {
                    // Only the card's own size: the card's modifier carries the item width, the
                    // focus requester and lazy-item animation, none of which belong inside it.
                    Box(
                        modifier =
                            Modifier
                                .background(
                                    if (glass) {
                                        Color.White.copy(alpha = 0.12f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    },
                                )
                                .fillMaxSize()
                                .align(Alignment.Center),
                    ) {
                        Text(
                            text = stringResource(R.string.fa_user),
                            fontFamily = FontAwesome,
                            color = if (glass) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 64.sp,
                            textAlign = TextAlign.Center,
                            modifier =
                                Modifier
                                    .padding(8.dp)
                                    .fillMaxWidth()
                                    .align(Alignment.Center),
                        )
                    }
                },
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(AspectRatios.SQUARE)
                        .clip(
                            when {
                                expressive -> ExpressiveTokens.cardShape
                                // A glass card is the 16dp rounded square; a circular portrait inside
                                // it left transparent corners under the focused rim.
                                glass -> RoundedCornerShape(GlassTokens.cardRadius)
                                else -> CircleShape
                            },
                        ),
            )
        }
        SlidingCardText(focused) {
            Text(
                text = name ?: "",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                        .enableMarquee(focusedAfterDelay),
            )
            role?.let {
                Text(
                    text = role,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Normal,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp)
                            .enableMarquee(focusedAfterDelay),
                )
            }
        }
    }
}

@PreviewTvSpec
@Composable
private fun PersonCardPreview() {
    WholphinTheme {
        PersonCard(
            person =
                Person(
                    id = UUID.randomUUID(),
                    name = "John Smith",
                    role = "Actor",
                    type = PersonKind.ACTOR,
                    imageUrl = null,
                    favorite = false,
                ),
            onClick = {},
            onLongClick = {},
            modifier = Modifier.width(personRowCardWidth),
        )
    }
}
