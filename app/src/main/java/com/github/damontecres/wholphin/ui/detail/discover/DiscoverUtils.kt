package com.github.damontecres.wholphin.ui.detail.discover

import android.content.Context
import com.github.damontecres.wholphin.api.seerr.infrastructure.ClientException
import com.github.damontecres.wholphin.api.seerr.model.MediaInfo
import com.github.damontecres.wholphin.api.seerr.model.MovieDetails
import com.github.damontecres.wholphin.api.seerr.model.TvDetails
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.DiscoverRating
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.data.model.TmdbRequestStatus
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.StreamResult
import com.github.damontecres.wholphin.services.StreamServerService
import com.github.damontecres.wholphin.services.TmdbItem
import com.github.damontecres.wholphin.services.TmdbService
import com.github.damontecres.wholphin.services.jellyfinId
import com.github.damontecres.wholphin.services.jellyfinIdAsString
import com.github.damontecres.wholphin.ui.isNotNullOrBlank
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.showToast
import kotlinx.coroutines.CancellationException
import org.jellyfin.sdk.model.api.BaseItemKind
import timber.log.Timber
import java.time.LocalDate

/** How often an in-flight request is re-read while its detail page is open. */
internal const val REQUEST_STATUS_POLL_MS = 5_000L

suspend fun getDiscoverRating(
    id: Int,
    func: suspend () -> DiscoverRating,
): DiscoverRating? =
    try {
        func.invoke()
    } catch (ex: CancellationException) {
        throw ex
    } catch (ex: ClientException) {
        if (ex.statusCode == 404) {
            Timber.w("No rating for %s", id)
        } else {
            Timber.e(ex, "Error fetching rating for %s", id)
        }
        null
    } catch (ex: Exception) {
        Timber.e(ex, "Error fetching rating for %s", id)
        null
    }

/**
 * Navigates to the Jellyfin media item if the [mediaInfo] has a valid [jellyfinId]
 *
 * If not, a error toast is shown
 */
suspend fun goToButtonDiscover(
    mediaInfo: MediaInfo?,
    type: BaseItemKind,
    context: Context,
    navigationManager: NavigationManager,
) {
    val id = mediaInfo?.jellyfinId
    if (id != null) {
        navigationManager.navigateTo(
            Destination.MediaItem(
                itemId = id,
                type = type,
            ),
        )
    } else {
        val stringId = mediaInfo?.jellyfinIdAsString
        val msg =
            if (stringId.isNotNullOrBlank()) {
                "Unknown Jellyfin ID: $stringId"
            } else {
                "No Jellyfin ID found"
            }
        Timber.w(
            "Unknown jellyfinId for tmdb=%s: %s/%s",
            mediaInfo?.tmdbId,
            mediaInfo?.jellyfinMediaId,
            mediaInfo?.jellyfinMediaId4k,
        )
        showToast(context, msg)
    }
}

/** Builds the unified Seerr detail model for a TMDB title. */
fun TmdbItem.toDiscoverItem(status: TmdbRequestStatus? = null): DiscoverItem =
    DiscoverItem(
        id = id,
        type = if (isMovie) SeerrItemType.MOVIE else SeerrItemType.TV,
        title = displayTitle,
        subtitle = null,
        overview = overview,
        availability = status?.availability ?: SeerrAvailability.UNKNOWN,
        releaseDate =
            runCatching {
                LocalDate.parse(releaseDate ?: firstAirDate)
            }.getOrNull(),
        posterUrl = TmdbService.imageUrl(posterPath),
        backDropUrl = TmdbService.imageUrl(backdropPath, size = "w1280"),
        logoUrl = null,
        jellyfinItemId = status?.jellyfinItemId,
    )

/** The TMDB title behind a Seerr movie page, for the watchlist and stream server. */
fun MovieDetails.toTmdbItem(): TmdbItem =
    TmdbItem(
        id = id ?: 0,
        mediaType = "movie",
        title = title,
        overview = overview.orEmpty(),
        posterPath = posterPath,
        backdropPath = backdropPath,
        releaseDate = releaseDate,
    )

/** The TMDB title behind a Seerr series page. */
fun TvDetails.toTmdbItem(): TmdbItem =
    TmdbItem(
        id = id ?: 0,
        mediaType = "tv",
        name = name,
        overview = overview.orEmpty(),
        posterPath = posterPath,
        backdropPath = backdropPath,
        firstAirDate = firstAirDate,
    )

/**
 * The title to ask the stream server for from a series page: the first episode of the requested
 * (in-flight) season when there is one, otherwise the first regular season. The server needs a
 * season and an episode number, and a page opened from discovery has no episode selection yet.
 */
fun TvDetails.toStreamTmdbItem(preferredSeason: Int? = null): TmdbItem? {
    val preferred =
        preferredSeason?.let { number ->
            seasons?.firstOrNull { it.seasonNumber == number && (it.episodeCount ?: 0) > 0 }
        }
    val season =
        preferred
            ?: seasons?.firstOrNull { (it.episodeCount ?: 0) > 0 && (it.seasonNumber ?: 0) > 0 }
            ?: seasons?.firstOrNull { (it.episodeCount ?: 0) > 0 }
    val seasonNumber = season?.seasonNumber ?: return null
    return toTmdbItem().copy(season = seasonNumber, episode = 1)
}

/**
 * Resolve [item] on the stream server and open it in the player, or return false when no stream
 * is available. The player's follow-library handover switches a film or episode to the library
 * copy once it lands.
 */
suspend fun streamTmdbItem(
    item: TmdbItem,
    streamServerService: StreamServerService,
    navigationManager: NavigationManager,
): Boolean {
    val sources =
        when (val result = streamServerService.resolve(item)) {
            is StreamResult.Playable -> result.sources
            StreamResult.Unavailable -> return false
        }
    val first = sources.firstOrNull() ?: return false
    navigationManager.navigateTo(
        Destination.PlaybackStream(
            url = first.url,
            tmdbId = item.id,
            title = item.displayTitle,
            season = item.season,
            episode = item.episode,
            // The stream always starts at its first frame, so the library copy can take over
            // when it lands: a film at its own item, an episode at the requested one.
            followLibrary = true,
            headers = first.headers.map { (name, value) -> "$name=$value" },
            fallbackUrls = sources.drop(1).map { it.url },
            sourceLabels = sources.map { it.label },
            sourceKeys = sources.map { it.sourceKey },
            handledUrls = sources.map { it.url },
        ),
    )
    return true
}
