package com.github.damontecres.wholphin.ui.playback

import com.github.damontecres.wholphin.ui.components.isPhoneLayout

import com.github.damontecres.wholphin.ui.components.isPhonePortrait

import com.github.damontecres.wholphin.ui.components.phoneTouchClick

import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Card
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import androidx.tv.material3.surfaceColorAtElevation
import coil3.ColorImage
import coil3.annotation.ExperimentalCoilApi
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.AppColors
import com.github.damontecres.wholphin.ui.AspectRatios
import com.github.damontecres.wholphin.ui.PreviewTvSpec
import com.github.damontecres.wholphin.ui.dot
import com.github.damontecres.wholphin.ui.formatDuration
import com.github.damontecres.wholphin.ui.formatTime
import com.github.damontecres.wholphin.ui.theme.WholphinTheme
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.Clock
import com.github.damontecres.wholphin.ui.util.LocalClock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration

/**
 * Layout for showing the next up episode during playback
 */
@Composable
fun NextUpEpisode(
    title: String?,
    description: String?,
    imageUrl: String?,
    onClick: () -> Unit,
    timeLeft: Duration?,
    modifier: Modifier = Modifier,
    aspectRatio: Float = AspectRatios.WIDE,
    runtime: Duration? = null,
    /** One muted line under the card, e.g. which key starts the episode now. */
    hint: String? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focusRequester = remember { FocusRequester() }
    // The card sits over video, where the glass theme's dark ink is unreadable on the
    // smoked slab the player uses. Glass mode draws white type, the classic themes keep
    // their own onSurface.
    val ink =
        if (LocalLiquidGlass.current) Color.White else MaterialTheme.colorScheme.onSurface
    val phone = isPhoneLayout()
    val phonePortrait = isPhonePortrait()
    LaunchedEffect(Unit) { focusRequester.tryRequestFocus() }
    Box(
        modifier = modifier,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(if (phone) 4.dp else 8.dp),
            modifier =
                Modifier
                    // A portrait phone hugs the card and text instead of filling the whole
                    // bottom panel, so the next-up prompt has no empty space above and below it.
                    .then(if (phonePortrait) Modifier.wrapContentHeight() else Modifier.fillMaxSize())
                    .padding(
                        horizontal = if (phone) 8.dp else 24.dp,
                        vertical = if (phone) 8.dp else 16.dp,
                    ),
        ) {
            Text(
                text = stringResource(R.string.next_up) + "...",
                style = if (phone) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                color = ink,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(if (phone) 12.dp else 32.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .then(if (phonePortrait) Modifier else Modifier.weight(1f))
                        .padding(if (phone) 4.dp else 8.dp),
            ) {
                NextUpCard(
                    imageUrl = imageUrl,
                    onClick = onClick,
                    timeLeft = timeLeft,
                    interactionSource = interactionSource,
                    modifier =
                        if (phonePortrait) {
                            // Portrait: the card takes a share of the width so it cannot grow
                            // wider than the panel; the text keeps the rest.
                            Modifier
                                .weight(0.45f)
                                .aspectRatio(aspectRatio.coerceAtLeast(AspectRatios.MIN))
                                .focusRequester(focusRequester)
                        } else {
                            Modifier
                                .fillMaxHeight()
                                .aspectRatio(aspectRatio.coerceAtLeast(AspectRatios.MIN))
                                .focusRequester(focusRequester)
                        },
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(if (phone) 4.dp else 8.dp),
                    modifier =
                        Modifier
                            .weight(if (phonePortrait) 0.55f else 1f)
                            .then(if (phonePortrait) Modifier else Modifier.fillMaxHeight()),
                ) {
                    Text(
                        text = title ?: "",
                        style = if (phone) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                        color = ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier,
                    )
                    Text(
                        text = description ?: "",
                        style = if (phone) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                        color = ink.copy(alpha = 0.86f),
                        maxLines =
                            if (phone) {
                                if (phonePortrait) 3 else 2
                            } else {
                                4
                            },
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier,
                    )
                    hint?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = ink.copy(alpha = 0.66f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier,
                        )
                    }
                    runtime?.let {
                        val context = LocalContext.current
                        val resources = LocalResources.current
                        val now by LocalClock.current.now
                        val text =
                            remember(now, runtime) {
                                buildAnnotatedString {
                                    append(resources.formatDuration(runtime))
                                    dot()
                                    val endsAt = now.plus(runtime.toJavaDuration())
                                    val endTimeStr = formatTime(context, endsAt)
                                    append(resources.getString(R.string.ends_at, endTimeStr))
                                }
                            }
                        Text(
                            text = text,
                            style = MaterialTheme.typography.bodySmall,
                            color = ink.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier =
                                Modifier
                                    .padding(top = 4.dp)
                                    .align(Alignment.Start),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun NextUpCard(
    imageUrl: String?,
    onClick: () -> Unit,
    timeLeft: Duration?,
    interactionSource: MutableInteractionSource,
    modifier: Modifier = Modifier,
) {
    val ink =
        if (LocalLiquidGlass.current) Color.White else MaterialTheme.colorScheme.onSurface
    Card(
        modifier = modifier.phoneTouchClick(onClick = onClick),
        onClick = onClick,
        interactionSource = interactionSource,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )

            Box(
                modifier =
                    Modifier
                        .align(Alignment.Center)
                        .background(
                            AppColors.TransparentBlack50,
                            shape = CircleShape,
                        ),
            ) {
                if (timeLeft != null && timeLeft > Duration.ZERO) {
                    Text(
                        text = timeLeft.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        color = ink,
                        modifier = Modifier.padding(12.dp),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = ink,
                        modifier =
                            Modifier
                                .size(60.dp)
                                .align(Alignment.Center),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalCoilApi::class)
@PreviewTvSpec
@Composable
private fun NextUpEpisodePreview() {
    WholphinTheme(true) {
        val theme = MaterialTheme.colorScheme
        val previewHandler =
            AsyncImagePreviewHandler {
                ColorImage(theme.surfaceVariant.toArgb())
            }
        Box(
            modifier = Modifier.fillMaxSize().background(Color.Black),
        ) {
            CompositionLocalProvider(
                LocalAsyncImagePreviewHandler provides previewHandler,
                LocalClock provides Clock(),
            ) {
                NextUpEpisode(
                    title = "Episode Title",
                    description =
                        "This is the description of the episode. It might be long. " +
                            "It might be very, very long and overflow the available space. " +
                            "But it just keeps going and going.",
                    imageUrl = "",
                    onClick = {},
                    aspectRatio = AspectRatios.WIDE,
                    timeLeft = 30.seconds,
                    runtime = 32.minutes + 20.seconds,
                    modifier =
                        Modifier
                            .padding(8.dp)
                            .fillMaxHeight(.4f)
                            .fillMaxWidth(.66f)
                            .align(Alignment.BottomCenter)
                            .background(
                                MaterialTheme.colorScheme.surfaceColorAtElevation(2.dp),
                                shape = if (LocalMaterialExpressive.current) ExpressiveTokens.panelShape else RoundedCornerShape(8.dp),
                            ),
                )
            }
        }
    }
}
