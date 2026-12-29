package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.util.WholphinDispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.liveTvApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.GetProgramsDto
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.request.GetLiveTvChannelsRequest
import timber.log.Timber
import java.time.Duration
import java.time.LocalDateTime
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The household's live sport, without the guide.
 *
 * The Sports page asks for a week of fixtures and the guide asks for 48 hours across every
 * channel. The top bar, the game wall and the launcher row only need one question answered —
 * "what game can I put on right now?" — so this service keeps a small snapshot of the tuner's
 * channels and the sport that is on or about to start.
 *
 * It is deliberately separate from [com.github.damontecres.wholphin.ui.detail.livetv.LiveTvViewModel]:
 * the bar exists on every page and must not pull a guide into the shell. One channel request and
 * one sport request are enough.
 */
@Singleton
class LiveSportsService
    @Inject
    constructor(
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
        private val imageUrlService: ImageUrlService,
    ) {
        data class SportsGame(
            val programId: UUID,
            val channelId: UUID,
            val title: String,
            val channelName: String?,
            val channelNumber: String?,
            val start: LocalDateTime,
            val end: LocalDateTime,
            val imageUrl: String?,
            val channelImageUrl: String?,
        ) {
            fun isLiveAt(now: LocalDateTime): Boolean = !start.isAfter(now) && now.isBefore(end)

            val duration: Duration get() = Duration.between(start, end)

            /**
             * A 48-hour "NFL GameDay" filler is a real programme and a terrible headline. Six
             * hours is longer than any game, so anything past it is treated as filler when the
             * bar chooses what to offer.
             */
            val isPlaceholder: Boolean get() = duration > MAX_GAME_DURATION
        }

        data class SportsChannel(
            val id: UUID,
            val number: String?,
            val name: String?,
            val imageUrl: String?,
            val current: SportsGame?,
            val next: SportsGame?,
        )

        data class Snapshot(
            val games: List<SportsGame> = emptyList(),
            val channels: List<SportsChannel> = emptyList(),
            val loadedAtMillis: Long? = null,
            val loading: Boolean = false,
            val failed: Boolean = false,
        )

        private val _snapshot = MutableStateFlow(Snapshot())
        val snapshot: StateFlow<Snapshot> = _snapshot.asStateFlow()

        private val mutex = Mutex()

        /**
         * Refresh when the snapshot is older than [maxAgeMs]. Callers can ask on every page
         * start: the service decides whether the server needs another request.
         */
        suspend fun refreshIfStale(
            maxAgeMs: Long = FRESH_MS,
            now: LocalDateTime = LocalDateTime.now(),
        ): Snapshot {
            val loadedAt = _snapshot.value.loadedAtMillis
            if (loadedAt != null && System.currentTimeMillis() - loadedAt < maxAgeMs) {
                return _snapshot.value
            }
            return refresh(now)
        }

        suspend fun refresh(now: LocalDateTime = LocalDateTime.now()): Snapshot =
            withContext(WholphinDispatchers.IO) {
                mutex.withLock {
                    val userId = serverRepository.currentUser?.id
                    if (userId == null) {
                        _snapshot.value = Snapshot()
                        return@withLock _snapshot.value
                    }
                    _snapshot.value = _snapshot.value.copy(loading = true, failed = false)
                    try {
                        // The two requests do not depend on each other: asking in parallel
                        // halves the wait before the wall and the top bar know what is on.
                        val (channelData, programmes) =
                            coroutineScope {
                                val channels =
                                    async {
                                        api.liveTvApi
                                            .getLiveTvChannels(
                                                GetLiveTvChannelsRequest(
                                                    startIndex = 0,
                                                    userId = userId,
                                                    addCurrentProgram = true,
                                                ),
                                            ).content.items
                                    }
                                val sports =
                                    async {
                                        api.liveTvApi
                                            .getPrograms(
                                                GetProgramsDto(
                                                    userId = userId,
                                                    isSports = true,
                                                    minEndDate = now.minusHours(LOOK_BACK_HOURS),
                                                    maxStartDate = now.plusHours(LOOK_AHEAD_HOURS),
                                                    sortBy = listOf(ItemSortBy.START_DATE),
                                                    fields = listOf(ItemFields.OVERVIEW),
                                                    enableImages = true,
                                                    imageTypeLimit = 1,
                                                    limit = PROGRAM_LIMIT,
                                                ),
                                            ).content.items
                                    }
                                channels.await() to sports.await()
                            }
                        val channelsById = channelData.associateBy { it.id }

                        val games =
                            programmes
                                .mapNotNull { dto -> dto.toSportsGame(channelsById[dto.channelId]) }
                                .distinctBy { it.programId }
                                .sortedBy { it.start }
                        val gamesByChannel = games.groupBy { it.channelId }
                        val channels =
                            channelData.map { dto ->
                                val channelGames = gamesByChannel[dto.id].orEmpty()
                                val current =
                                    channelGames.firstOrNull { it.isLiveAt(now) }
                                        ?: dto.currentProgram
                                            ?.toSportsGame(dto)
                                            ?.takeIf { it.isLiveAt(now) }
                                SportsChannel(
                                    id = dto.id,
                                    number = dto.channelNumber,
                                    name = dto.channelName ?: dto.name,
                                    imageUrl =
                                        imageUrlService.getItemImageUrl(
                                            itemId = dto.id,
                                            imageType = ImageType.PRIMARY,
                                            tag = dto.imageTags?.get(ImageType.PRIMARY),
                                        ),
                                    current = current,
                                    next =
                                        channelGames
                                            .filter { it.start.isAfter(now) }
                                            .minByOrNull { it.start },
                                )
                            }
                        val snapshot =
                            Snapshot(
                                games = games,
                                channels = channels,
                                loadedAtMillis = System.currentTimeMillis(),
                                loading = false,
                                failed = false,
                            )
                        Timber.v("Live sport: %s games on %s channels", games.size, channels.size)
                        _snapshot.value = snapshot
                        snapshot
                    } catch (ex: Exception) {
                        // A server without Live TV, or a tuner with no guide, is a normal state.
                        // The bar and the wall draw nothing rather than an error between rows.
                        Timber.w("Could not load live sport: %s", ex.javaClass.simpleName)
                        _snapshot.value =
                            _snapshot.value.copy(loading = false, failed = true)
                        _snapshot.value
                    }
                }
            }

        private fun BaseItemDto.toSportsGame(channel: BaseItemDto?): SportsGame? {
            val channelId = channelId ?: return null
            val start = startDate ?: return null
            val end = endDate ?: return null
            val title =
                (seriesName ?: name)
                    ?.replace(WHITESPACE, " ")
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?: return null
            return SportsGame(
                programId = id,
                channelId = channelId,
                title = title,
                channelName = channel?.let { it.channelName ?: it.name },
                channelNumber = channel?.channelNumber,
                start = start,
                end = end,
                imageUrl =
                    imageUrlService.getItemImageUrl(
                        itemId = id,
                        imageType = ImageType.PRIMARY,
                        tag = imageTags?.get(ImageType.PRIMARY),
                    ),
                channelImageUrl =
                    channel?.let {
                        imageUrlService.getItemImageUrl(
                            itemId = it.id,
                            imageType = ImageType.PRIMARY,
                            tag = it.imageTags?.get(ImageType.PRIMARY),
                        )
                    },
            )
        }

        companion object {
            /** Long enough that a page return is free, short enough to notice a kickoff. */
            const val FRESH_MS = 45_000L

            private val WHITESPACE = Regex("\\s+")
            private const val LOOK_AHEAD_HOURS = 12L
            private const val LOOK_BACK_HOURS = 1L
            private const val PROGRAM_LIMIT = 80
            private val MAX_GAME_DURATION: Duration = Duration.ofHours(6)
        }
    }
