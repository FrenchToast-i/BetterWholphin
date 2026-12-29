package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.playback.EndPickCandidate
import com.github.damontecres.wholphin.ui.playback.EndPickHistoryItem
import com.github.damontecres.wholphin.ui.playback.EndPickItem
import com.github.damontecres.wholphin.ui.playback.EndPickTitle
import com.github.damontecres.wholphin.ui.playback.EndPicksPlanner
import kotlinx.coroutines.CancellationException
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.libraryApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemFilter
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.SortOrder
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import org.jellyfin.sdk.model.api.request.GetSimilarItemsRequest
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Gathers the learned signals for the end-of-video picks, then hands them to the pure
 * [EndPicksPlanner].
 *
 * Read-only on the server: this service only calls Jellyfin's item and similar queries and
 * Streamystats' recommendations GET. Streamystats is asked first; when it has no answer for this
 * viewer (not configured, empty, unreachable), Jellyfin's own signals are used: Similar items for
 * the finished title, the viewer's watch history (played, favourite, times watched), shared
 * genres, people and studios. Every request is best-effort and silent.
 */
@Singleton
class EndPicksService
    @Inject
    constructor(
        private val api: ApiClient,
        private val streamystats: StreamystatsService,
    ) {
        private class MutableCandidate(
            var dto: BaseItemDto,
            var similarPosition: Int? = null,
            var streamystatsSimilarity: Double? = null,
            var streamystatsBasedOn: List<String> = emptyList(),
            var streamystatsReason: String? = null,
        )

        suspend fun picksFor(
            item: BaseItem,
            userId: UUID,
        ): List<EndPickItem> {
            if (item.type != BaseItemKind.MOVIE &&
                item.type != BaseItemKind.SERIES &&
                item.type != BaseItemKind.EPISODE
            ) {
                return emptyList()
            }
            val subjectId = if (item.type == BaseItemKind.EPISODE) item.data.seriesId ?: item.id else item.id
            val subjectDto = quiet("finished title") { fetchItems(userId, listOf(subjectId)).firstOrNull() }
            val subject = subjectDto ?: item.data
            val finishedTitle =
                EndPickTitle(
                    id = subjectId,
                    name =
                        subject.name?.takeIf { it.isNotBlank() }
                            ?: if (item.type == BaseItemKind.EPISODE) {
                                item.data.seriesName.orEmpty().ifBlank { item.name.orEmpty() }
                            } else {
                                item.name.orEmpty()
                            },
                    genres = subject.genres.orEmpty(),
                    people = subject.people?.mapNotNull { it.name }.orEmpty(),
                    studios = subject.studios?.mapNotNull { it.name }.orEmpty(),
                )
            if (finishedTitle.name.isBlank()) return emptyList()

            val historyDtos =
                quiet("watch history") {
                    api.itemsApi
                        .getItems(
                            GetItemsRequest(
                                userId = userId,
                                recursive = true,
                                includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.EPISODE),
                                filters = listOf(ItemFilter.IS_PLAYED),
                                sortBy = listOf(ItemSortBy.DATE_PLAYED),
                                sortOrder = listOf(SortOrder.DESCENDING),
                                fields = HISTORY_FIELDS,
                                limit = HISTORY_LIMIT,
                                enableTotalRecordCount = false,
                            ),
                        ).content.items
                }.orEmpty()
            val history =
                historyDtos
                    .map { dto ->
                        val seriesId = if (dto.type == BaseItemKind.EPISODE) dto.seriesId else null
                        val id = seriesId ?: dto.id
                        EndPickHistoryItem(
                            id = id,
                            name =
                                (if (dto.type == BaseItemKind.EPISODE) dto.seriesName else dto.name)
                                    ?.takeIf { it.isNotBlank() }
                                    ?: dto.name.orEmpty(),
                            genres = dto.genres.orEmpty(),
                            people = dto.people?.mapNotNull { it.name }.orEmpty(),
                            studios = dto.studios?.mapNotNull { it.name }.orEmpty(),
                            favorite = dto.userData?.isFavorite == true,
                            playCount = dto.userData?.playCount ?: 0,
                        )
                    }.filter { it.name.isNotBlank() }
                    .distinctBy { it.id }

            val candidates = LinkedHashMap<UUID, MutableCandidate>()
            fun add(dto: BaseItemDto) {
                val kind = dto.type ?: return
                if (kind != BaseItemKind.MOVIE && kind != BaseItemKind.SERIES) return
                if (dto.name.isNullOrBlank()) return
                val existing = candidates[dto.id]
                if (existing == null) {
                    candidates[dto.id] = MutableCandidate(dto)
                } else {
                    // Keep the richer record; merge the signal fields below.
                    if (existing.dto.genres.isNullOrEmpty() && !dto.genres.isNullOrEmpty()) {
                        existing.dto = dto
                    }
                }
            }

            // 1. Streamystats, built from this viewer's watch history.
            val streamystatsPicks =
                quiet("Streamystats") { streamystats.recommendations(userId) }.orEmpty()
            val streamystatsIds =
                streamystatsPicks.mapNotNull { it.itemId.toUUIDOrNull() }.distinct()
            if (streamystatsIds.isNotEmpty()) {
                val byId =
                    quiet("Streamystats titles") { fetchItems(userId, streamystatsIds) }
                        .orEmpty()
                        .associateBy { it.id }
                streamystatsPicks.forEach { pick ->
                    val id = pick.itemId.toUUIDOrNull() ?: return@forEach
                    val dto = byId[id] ?: return@forEach
                    add(dto)
                    candidates[id]?.apply {
                        streamystatsSimilarity = pick.similarity
                        streamystatsBasedOn = pick.basedOn
                        streamystatsReason = pick.reason
                    }
                }
            }

            // 2. Jellyfin's Similar items for the finished title.
            val similarDtos =
                quiet("similar titles") {
                    api.libraryApi
                        .getSimilarItems(
                            GetSimilarItemsRequest(
                                userId = userId,
                                itemId = subjectId,
                                fields = CANDIDATE_FIELDS,
                                limit = SIMILAR_LIMIT,
                            ),
                        ).content.items
                }.orEmpty()
            similarDtos.forEachIndexed { index, dto ->
                add(dto)
                candidates[dto.id]?.let { candidate ->
                    val position = index
                    candidate.similarPosition =
                        listOfNotNull(candidate.similarPosition, position).minOrNull()
                }
            }

            // 3. Titles from the genres the viewer returns to.
            val topGenres = (history.flatMap { it.genres } + finishedTitle.genres).distinctBy { it.lowercase() }.take(GENRE_FILTERS)
            if (topGenres.isNotEmpty()) {
                quiet("genre titles") {
                    api.itemsApi
                        .getItems(
                            GetItemsRequest(
                                userId = userId,
                                recursive = true,
                                includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
                                genres = topGenres,
                                filters = listOf(ItemFilter.IS_UNPLAYED),
                                sortBy = listOf(ItemSortBy.COMMUNITY_RATING),
                                sortOrder = listOf(SortOrder.DESCENDING),
                                fields = CANDIDATE_FIELDS,
                                limit = GENRE_LIMIT,
                                enableTotalRecordCount = false,
                            ),
                        ).content.items
                }.orEmpty().forEach(::add)
            }

            // 4. Titles that share a person or a studio with the finished title or the history.
            val personIds =
                (
                    subjectDto?.people.orEmpty() +
                        historyDtos.take(RECENT_SEEDS).flatMap { it.people.orEmpty() }
                ).map { it.id }.distinct().take(PEOPLE_FILTERS)
            val studioIds =
                (
                    subjectDto?.studios.orEmpty() +
                        historyDtos.take(RECENT_SEEDS).flatMap { it.studios.orEmpty() }
                ).map { it.id }.distinct().take(STUDIO_FILTERS)
            if (personIds.isNotEmpty()) {
                quiet("shared people") {
                    api.itemsApi
                        .getItems(
                            GetItemsRequest(
                                userId = userId,
                                recursive = true,
                                includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
                                personIds = personIds,
                                filters = listOf(ItemFilter.IS_UNPLAYED),
                                fields = CANDIDATE_FIELDS,
                                limit = SIGNAL_LIMIT,
                                enableTotalRecordCount = false,
                            ),
                        ).content.items
                }.orEmpty().forEach(::add)
            }
            if (studioIds.isNotEmpty()) {
                quiet("shared studios") {
                    api.itemsApi
                        .getItems(
                            GetItemsRequest(
                                userId = userId,
                                recursive = true,
                                includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
                                studioIds = studioIds,
                                filters = listOf(ItemFilter.IS_UNPLAYED),
                                fields = CANDIDATE_FIELDS,
                                limit = SIGNAL_LIMIT,
                                enableTotalRecordCount = false,
                            ),
                        ).content.items
                }.orEmpty().forEach(::add)
            }
            val candidatesForPlanner =
                candidates.values.map { candidate ->
                    val dto = candidate.dto
                    val userData = dto.userData
                    EndPickCandidate(
                        id = dto.id,
                        name = dto.name.orEmpty(),
                        genres = dto.genres.orEmpty(),
                        people = dto.people?.mapNotNull { it.name }.orEmpty(),
                        studios = dto.studios?.mapNotNull { it.name }.orEmpty(),
                        similarPosition = candidate.similarPosition,
                        streamystatsSimilarity = candidate.streamystatsSimilarity,
                        streamystatsBasedOn = candidate.streamystatsBasedOn,
                        streamystatsReason = candidate.streamystatsReason,
                        communityRating = dto.communityRating?.toDouble(),
                        played = userData?.played == true,
                        hasProgress =
                            (userData?.playbackPositionTicks ?: 0L) > 0L ||
                                ((userData?.playedPercentage ?: 0.0) > 0.0 && userData?.played != true),
                        playCount = userData?.playCount ?: 0,
                        favorite = userData?.isFavorite == true,
                    )
                }
            val picks =
                EndPicksPlanner.plan(
                    finished = finishedTitle,
                    finishedSeriesId = if (item.type == BaseItemKind.EPISODE) subjectId else null,
                    candidates = candidatesForPlanner,
                    history = history,
                )
            return picks.mapNotNull { pick ->
                val dto = candidates[pick.candidate.id]?.dto ?: return@mapNotNull null
                EndPickItem(BaseItem(dto, useSeriesForPrimary = false), pick.reason)
            }
        }

        private suspend fun fetchItems(
            userId: UUID,
            ids: List<UUID>,
        ): List<BaseItemDto> {
            if (ids.isEmpty()) return emptyList()
            return api.itemsApi
                .getItems(
                    GetItemsRequest(
                        userId = userId,
                        ids = ids,
                        fields = CANDIDATE_FIELDS,
                        limit = ids.size,
                        enableTotalRecordCount = false,
                    ),
                ).content.items
        }

        private suspend fun <T> quiet(
            what: String,
            block: suspend () -> T,
        ): T? =
            try {
                block()
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                // Only the class: a SDK exception can carry a request URL.
                Timber.w("End picks could not load %s: %s", what, ex.javaClass.simpleName)
                null
            }

        companion object {
            private const val HISTORY_LIMIT = 120
            private const val SIMILAR_LIMIT = 40
            private const val GENRE_FILTERS = 4
            private const val GENRE_LIMIT = 40
            private const val PEOPLE_FILTERS = 5
            private const val STUDIO_FILTERS = 3
            private const val SIGNAL_LIMIT = 30
            private const val RECENT_SEEDS = 3
            private val HISTORY_FIELDS =
                listOf(
                    ItemFields.GENRES,
                    ItemFields.PEOPLE,
                    ItemFields.STUDIOS,
                )
            private val CANDIDATE_FIELDS =
                listOf(
                    ItemFields.GENRES,
                    ItemFields.PEOPLE,
                    ItemFields.STUDIOS,
                    ItemFields.OVERVIEW,
                    ItemFields.SORT_NAME,
                    ItemFields.MEDIA_SOURCE_COUNT,
                    ItemFields.CAN_DELETE,
                    ItemFields.PRIMARY_IMAGE_ASPECT_RATIO,
                    ItemFields.MEDIA_SOURCES,
                )
        }
    }
