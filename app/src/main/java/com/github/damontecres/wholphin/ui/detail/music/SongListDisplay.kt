package com.github.damontecres.wholphin.ui.detail.music

import com.github.damontecres.wholphin.ui.components.phoneTouchClick

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.DenseListItem
import androidx.tv.material3.Icon
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.PreviewTvSpec
import com.github.damontecres.wholphin.ui.components.Button
import com.github.damontecres.wholphin.ui.enableMarquee
import com.github.damontecres.wholphin.ui.formatDuration
import com.github.damontecres.wholphin.ui.letNotEmpty
import com.github.damontecres.wholphin.ui.roundSeconds
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.WholphinTheme
import com.github.damontecres.wholphin.ui.theme.expressiveScale
import org.jellyfin.sdk.model.extensions.ticks
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@Composable
fun SongListItem(
    song: BaseItem?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onClickMore: () -> Unit,
    modifier: Modifier = Modifier,
    showArtist: Boolean = false,
    isPlaying: Boolean = false,
    isQueued: Boolean = false,
) = SongListItem(
    title = song?.title,
    artist =
        if (showArtist) {
            remember(song) { song?.data?.artists?.joinToString(", ") }
        } else {
            null
        },
    indexNumber = song?.data?.indexNumber,
    runtime =
        remember(song) {
            song
                ?.data
                ?.runTimeTicks
                ?.ticks
                ?.roundSeconds
        },
    onClick = onClick,
    onLongClick = onLongClick,
    modifier = modifier,
    showArtist = showArtist,
    isPlaying = isPlaying,
    isQueued = isQueued,
    showMoreButton = true,
    onClickMore = onClickMore,
)

@Composable
fun SongListItem(
    title: String?,
    artist: String?,
    indexNumber: Int?,
    runtime: Duration?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    showArtist: Boolean = false,
    isPlaying: Boolean = false,
    isQueued: Boolean = false,
    showMoreButton: Boolean = false,
    onClickMore: () -> Unit = {},
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val expressive = LocalMaterialExpressive.current
    val rowShape =
        if (expressive) {
            ListItemDefaults.shape(
                shape = ExpressiveTokens.cardShape,
                focusedShape = ExpressiveTokens.cardShape,
                pressedShape = ExpressiveTokens.cardShape,
                selectedShape = ExpressiveTokens.cardShape,
                disabledShape = ExpressiveTokens.cardShape,
                focusedSelectedShape = ExpressiveTokens.cardShape,
                focusedDisabledShape = ExpressiveTokens.cardShape,
                pressedSelectedShape = ExpressiveTokens.cardShape,
            )
        } else {
            ListItemDefaults.shape()
        }
    val rowColors =
        if (expressive) {
            ListItemDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onSurface,
                focusedContainerColor = MaterialTheme.colorScheme.secondary,
                focusedContentColor = MaterialTheme.colorScheme.onSecondary,
                pressedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                pressedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                selectedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        } else {
            ListItemDefaults.colors()
        }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier.then(
                if (expressive) {
                    Modifier.expressiveScale(
                        interactionSource = interactionSource,
                        focusedScale = 1.03f,
                        pressedScale = 0.97f,
                    )
                } else {
                    Modifier
                },
            ),
    ) {
        val focused by interactionSource.collectIsFocusedAsState()
        val leadingContent: @Composable (BoxScope.() -> Unit) = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = indexNumber?.toString() ?: "",
                )
                MusicQueueMarker(
                    isPlaying = isPlaying,
                    isQueued = isQueued,
                )
            }
        }
        val headlineContent = @Composable {
            Text(
                text = title ?: "",
                maxLines = 1,
                modifier = Modifier.enableMarquee(focused),
            )
        }
        val trailingContent = @Composable {
            Text(
                text = runtime?.let { LocalResources.current.formatDuration(it) } ?: "",
            )
        }

        DenseListItem(
            selected = isPlaying,
            onClick = onClick,
            onLongClick = onLongClick,
            interactionSource = interactionSource,
            leadingContent = leadingContent,
            headlineContent = headlineContent,
            supportingContent =
                if (showArtist && artist != null) {
                    {
                        Text(
                            text = artist,
                        )
                    }
                } else {
                    null
                },
            trailingContent = trailingContent,
            shape = rowShape,
            colors = rowColors,
            scale =
                if (expressive) {
                    ListItemDefaults.scale(scale = 1f, focusedScale = 1f, pressedScale = 1f)
                } else {
                    ListItemDefaults.scale(1f, 1f, .95f)
                },
            modifier = Modifier.weight(1f).phoneTouchClick(onClick = onClick, onLongClick = onLongClick),
        )
        if (showMoreButton) {
            Button(
                onClick = onClickMore,
                enabled = true,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = stringResource(R.string.more),
                )
            }
        }
    }
}

val BaseItem.artistsString: String? get() = data.artists?.letNotEmpty { it.joinToString(", ") }

/**
 * Add an indicator for if the item is currently playing or queued
 */
@Composable
fun MusicQueueMarker(
    isPlaying: Boolean,
    isQueued: Boolean,
    modifier: Modifier = Modifier,
) {
    if (isPlaying) {
        Icon(
            imageVector = Icons.Default.PlayArrow,
            contentDescription = null,
            modifier = modifier,
        )
    } else if (isQueued) {
        Box(
            modifier =
                modifier
                    .padding(horizontal = 8.dp)
                    .clip(CircleShape)
                    .background(LocalContentColor.current)
                    .size(8.dp),
        )
    }
}

@PreviewTvSpec
@Composable
fun SongListItemPreview() {
    WholphinTheme {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SongListItem(
                title = "Song title",
                artist = "Artists",
                indexNumber = 1,
                runtime = 2.minutes + 30.seconds,
                onClick = {},
                onLongClick = { },
                modifier = Modifier,
                showArtist = false,
            )
            SongListItem(
                title = "Song title",
                artist = "Artists",
                indexNumber = 1,
                runtime = 2.minutes + 30.seconds,
                onClick = {},
                onLongClick = { },
                modifier = Modifier,
                showArtist = false,
                isQueued = true,
                showMoreButton = true,
            )
            SongListItem(
                title = "Song title",
                artist = "Artists",
                indexNumber = 2,
                runtime = 2.minutes + 30.seconds,
                onClick = {},
                onLongClick = { },
                modifier = Modifier,
                showArtist = true,
                isPlaying = true,
            )
            SongListItem(
                title = "Song title",
                artist = null,
                indexNumber = 2,
                runtime = 2.minutes + 30.seconds,
                onClick = {},
                onLongClick = { },
                modifier = Modifier,
                showArtist = true,
                isPlaying = true,
            )
        }
    }
}
