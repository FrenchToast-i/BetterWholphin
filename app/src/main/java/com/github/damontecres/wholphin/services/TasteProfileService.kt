package com.github.damontecres.wholphin.services

import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemFilter
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.SortOrder
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What the viewer has been watching lately, in the shape a recommender can use.
 *
 * The home page's For You row reads this profile: the history query and the genre weighting live
 * here, once, so every recommendation follows what the viewer actually watches.
 *
 * [seeds] are the distinct movies and series in the history, newest first. Episodes are mapped to
 * their series because recommending "the next episode of a show you finished" is a job for the
 * watch rows, while a seed is the thing whose company a viewer is in: a show, not a file.
 */
@Singleton
class TasteProfileService
    @Inject
    constructor(
        private val api: ApiClient,
    ) {
        data class Seed(
            val id: UUID,
            val name: String,
            val isMovie: Boolean,
        )

        data class TasteProfile(
            /** Genre weights in `0..1`, most recent viewing counting most. Keys are lowercase. */
            val affinity: Map<String, Double>,
            /** The strongest genres, spelled the way the library spells them. */
            val topGenres: List<String>,
            /** The newest distinct movies/series in the history, newest first. */
            val seeds: List<Seed>,
        )

        /** Never null: a viewer with no history simply has an empty profile. */
        suspend fun profile(userId: UUID): TasteProfile {
            val history =
                api.itemsApi
                    .getItems(
                        userId = userId,
                        recursive = true,
                        includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.EPISODE),
                        filters = listOf(ItemFilter.IS_PLAYED),
                        sortBy = listOf(ItemSortBy.DATE_PLAYED),
                        sortOrder = listOf(SortOrder.DESCENDING),
                        fields = listOf(ItemFields.GENRES),
                        limit = HISTORY_LIMIT,
                    ).content.items

            val affinity = genreAffinity(history.map { it.genres.orEmpty() })

            // The affinity map is lowercase so matching is case-insensitive, but a heading has to
            // read "Science Fiction", not "science fiction".
            val spelling = mutableMapOf<String, String>()
            history.forEach { item ->
                item.genres.orEmpty().forEach { genre ->
                    spelling.putIfAbsent(genre.lowercase(), genre)
                }
            }
            val topGenres =
                affinity.entries
                    .sortedByDescending { it.value }
                    .mapNotNull { spelling[it.key] }
                    .take(MAX_TOP_GENRES)

            val seeds =
                history
                    .mapNotNull { item ->
                        when (item.type) {
                            BaseItemKind.MOVIE ->
                                item.name?.takeIf { it.isNotBlank() }?.let {
                                    Seed(item.id, it, isMovie = true)
                                }
                            BaseItemKind.EPISODE ->
                                item.seriesId?.let { seriesId ->
                                    item.seriesName
                                        ?.takeIf { it.isNotBlank() }
                                        ?.let { Seed(seriesId, it, isMovie = false) }
                                }
                            else -> null
                        }
                    }.distinctBy { it.id }
                    .take(MAX_SEEDS)

            return TasteProfile(affinity, topGenres, seeds)
        }

        companion object {
            /** How much history the taste model reads. */
            const val HISTORY_LIMIT = 120

            /** Enough genres for a readable reason line and a useful query. */
            private const val MAX_TOP_GENRES = 4

            /** Similar-title lookups are per seed, so this stays small. */
            private const val MAX_SEEDS = 3
        }
    }

/**
 * Genre weights in `0..1`, most recent history counting most.
 *
 * The newest watched title is the strongest signal of what the viewer wants next, so the weight
 * decays linearly with position in [history] rather than counting each watched genre equally —
 * otherwise a decade of watching one genre would drown out the thing they just finished. Keys are
 * lowercase so "Science Fiction" and "science fiction" count as one genre.
 */
internal fun genreAffinity(history: List<List<String>>): Map<String, Double> {
    if (history.isEmpty()) return emptyMap()
    val totals = mutableMapOf<String, Double>()
    history.forEachIndexed { index, genres ->
        val recency = (history.size - index).toDouble() / history.size
        genres.forEach { genre ->
            val key = genre.lowercase()
            totals[key] = (totals[key] ?: 0.0) + recency
        }
    }
    val max = totals.values.maxOrNull() ?: return emptyMap()
    if (max <= 0.0) return emptyMap()
    return totals.mapValues { it.value / max }
}
