package com.github.damontecres.wholphin.ui.detail.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ListItem
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.api.seerr.model.Season
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.ui.FontAwesome
import com.github.damontecres.wholphin.ui.components.Button
import com.github.damontecres.wholphin.ui.formatSeasonNumber
import com.github.damontecres.wholphin.ui.preferences.glassListItemColors
import com.github.damontecres.wholphin.ui.preferences.glassListItemGlow
import com.github.damontecres.wholphin.ui.preferences.glassListItemScale
import com.github.damontecres.wholphin.ui.preferences.glassListItemShape
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.expressiveScale
import com.github.damontecres.wholphin.ui.theme.glassInteractive
import org.jellyfin.sdk.model.UUID

/** One episode of a discovered series, with its small still image already resolved. */
data class DiscoverEpisode(
    val seasonNumber: Int,
    val episodeNumber: Int,
    val title: String,
    val overview: String?,
    val airDate: String?,
    val stillUrl: String?,
)

/** An episode that already exists in the Jellyfin library and can be played directly. */
data class DiscoverSeriesEpisode(
    val id: UUID,
    val resumeMs: Long,
    val title: String? = null,
)

/**
 * What is known about one season's episodes.
 *
 * [libraryEpisodes] is keyed by episode number and holds only episodes Jellyfin actually owns, so
 * a season that Seerr knows about but the library only partly has can still be streamed or
 * requested episode by episode.
 */
data class DiscoverEpisodeSeasonState(
    val loading: Boolean = true,
    val loaded: Boolean = false,
    val error: Boolean = false,
    val episodes: List<DiscoverEpisode> = emptyList(),
    val libraryEpisodes: Map<Int, DiscoverSeriesEpisode> = emptyMap(),
)

/**
 * The season to open first: the season Seerr is currently working on if any, otherwise the first
 * regular season (number above zero), otherwise the first season with episodes at all.
 */
fun defaultSeasonNumber(
    seasons: List<Season>,
    preferred: Int? = null,
): Int? {
    val withEpisodes = seasons.filter { it.seasonNumber != null && (it.episodeCount ?: 0) > 0 }
    preferred?.let { number ->
        withEpisodes.firstOrNull { it.seasonNumber == number }?.let { return it.seasonNumber }
    }
    return (withEpisodes.firstOrNull { (it.seasonNumber ?: 0) > 0 } ?: withEpisodes.firstOrNull())?.seasonNumber
}

/** The short label for a season chip. Specials are named, never "Season 0". */
fun seasonChipLabel(
    season: Season,
    specialsLabel: String,
): String {
    val name = season.name?.takeIf { it.isNotBlank() }
    val number = season.seasonNumber ?: return name.orEmpty()
    return if (number == 0) {
        name ?: specialsLabel
    } else {
        name ?: formatSeasonNumber(number)
    }
}

/** A horizontal row of season chips. Scrolls sideways so many seasons never overflow the page. */
@Composable
fun DiscoverSeasonsRow(
    seasons: List<RequestSeason>,
    selectedSeason: Int?,
    onSelectSeason: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val specials = stringResource(R.string.specials)
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Text(
            text = stringResource(R.string.tv_seasons),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .focusGroup(),
        ) {
            items(
                items = seasons,
                key = { it.season.seasonNumber ?: it.season.name.orEmpty() },
            ) { season ->
                val number = season.season.seasonNumber ?: return@items
                val availability = season.availability
                val label =
                    buildString {
                        append(seasonChipLabel(season.season, specials))
                        if (
                            availability == SeerrAvailability.PENDING ||
                            availability == SeerrAvailability.PROCESSING
                        ) {
                            append(" · ")
                            append(stringResource(R.string.pending))
                        }
                    }
                DiscoverSeasonChip(
                    label = label,
                    selected = number == selectedSeason,
                    onClick = { onSelectSeason(number) },
                )
            }
        }
    }
}

@Composable
fun DiscoverSeasonChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = LocalLiquidGlass.current
    val expressive = LocalMaterialExpressive.current
    Button(
        onClick = onClick,
        glassFilled = glass,
        interactionSource = remember { MutableInteractionSource() },
        contentPadding = PaddingValues(horizontal = 16.dp),
        contentHeight = 30.dp,
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor =
                    when {
                        selected && glass -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                        selected -> MaterialTheme.colorScheme.secondary
                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                    },
                contentColor =
                    when {
                        selected && glass -> Color.Black
                        selected -> MaterialTheme.colorScheme.onSecondary
                        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                    },
                focusedContainerColor = MaterialTheme.colorScheme.onSurface,
                focusedContentColor =
                    if (glass) {
                        Color.Black
                    } else {
                        MaterialTheme.colorScheme.inverseOnSurface
                    },
                pressedContainerColor = MaterialTheme.colorScheme.onSurface,
                pressedContentColor =
                    if (glass) {
                        Color.Black
                    } else {
                        MaterialTheme.colorScheme.inverseOnSurface
                    },
            ),
        modifier = modifier,
    ) {
        Text(
            text = label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

/** One episode row: still, number, title, air date and short overview. */
@Composable
fun DiscoverEpisodeRow(
    episode: DiscoverEpisode,
    availableInLibrary: Boolean,
    streamConfigured: Boolean,
    canRequest: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    streamInFlight: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    ListItem(
        selected = false,
        onClick = onClick,
        leadingContent = {
            DiscoverEpisodeStill(
                imageUrl = episode.stillUrl,
                title = episode.title,
            )
        },
        headlineContent = {
            Text(
                text =
                    stringResource(
                        R.string.discover_episode_title,
                        episode.episodeNumber,
                        episode.title,
                    ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = {
            val meta =
                listOfNotNull(
                    episode.airDate?.takeIf { it.isNotBlank() },
                    episode.overview?.replace('\n', ' ')?.takeIf { it.isNotBlank() },
                ).joinToString(" · ")
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        trailingContent = {
            // A row that can still be requested shows the request glyph. The stream glyph only
            // appears when the episode is in the library or when streaming is the fallback
            // (its request is already in flight, or the viewer may not request).
            val glyph =
                when {
                    availableInLibrary || (streamConfigured && (streamInFlight || !canRequest)) -> R.string.fa_play
                    canRequest -> R.string.fa_download
                    else -> null
                }
            if (glyph != null) {
                Text(
                    text = stringResource(glyph),
                    fontFamily = FontAwesome,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        },
        colors = glassListItemColors(),
        shape = glassListItemShape(),
        scale = glassListItemScale(),
        glow = glassListItemGlow(),
        interactionSource = interactionSource,
        modifier =
            modifier.then(
                if (LocalMaterialExpressive.current) {
                    Modifier.expressiveScale(
                        interactionSource = interactionSource,
                        focusedScale = 1.02f,
                        pressedScale = 0.98f,
                    )
                } else if (LocalLiquidGlass.current) {
                    Modifier.glassInteractive(
                        interactionSource = interactionSource,
                        shape = RoundedCornerShape(12.dp),
                        focusScale = 1.02f,
                        pressScale = 0.97f,
                    )
                } else {
                    Modifier
                },
            ),
    )
}

/**
 * The still image for one episode, loaded at a small size (w300 from the server's answer) as the
 * row appears, with a quiet placeholder until it arrives.
 */
@Composable
fun DiscoverEpisodeStill(
    imageUrl: String?,
    title: String?,
    modifier: Modifier = Modifier,
) {
    var loading by remember(imageUrl) { mutableStateOf(imageUrl != null) }
    var failed by remember(imageUrl) { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .size(width = 160.dp, height = 90.dp)
                .clip(shape)
                .background(Color.Black.copy(alpha = 0.45f)),
    ) {
        if (imageUrl != null && !failed) {
            AsyncImage(
                model =
                    ImageRequest
                        .Builder(LocalContext.current)
                        .data(imageUrl)
                        .crossfade(true)
                        .build(),
                contentDescription = title,
                contentScale = ContentScale.Crop,
                onSuccess = { loading = false },
                onError = {
                    loading = false
                    failed = true
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (failed || imageUrl == null) {
            Text(
                text = stringResource(R.string.fa_film),
                fontFamily = FontAwesome,
                color = Color.White.copy(alpha = 0.45f),
                style = MaterialTheme.typography.titleMedium,
            )
        } else if (loading) {
            CircularProgressIndicator(
                color = Color.White.copy(alpha = 0.65f),
                strokeWidth = 2.dp,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

/** A short status line inside the episode list: loading, retry or "no episodes". */
@Composable
fun DiscoverEpisodeStatusRow(
    text: String,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.72f),
        )
        if (onRetry != null) {
            Button(
                onClick = onRetry,
                glassFilled = LocalLiquidGlass.current,
                contentPadding = PaddingValues(horizontal = 14.dp),
                contentHeight = 28.dp,
            ) {
                Text(text = stringResource(R.string.retry))
            }
        }
    }
}

