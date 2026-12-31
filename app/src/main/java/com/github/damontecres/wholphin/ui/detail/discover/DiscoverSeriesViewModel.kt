package com.github.damontecres.wholphin.ui.detail.discover

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.api.seerr.model.MediaInfo
import com.github.damontecres.wholphin.api.seerr.model.RelatedVideo
import com.github.damontecres.wholphin.api.seerr.model.RequestPostRequest
import com.github.damontecres.wholphin.api.seerr.model.RequestRequestIdPutRequest
import com.github.damontecres.wholphin.api.seerr.model.TvDetails
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.DiscoverRating
import com.github.damontecres.wholphin.data.model.RemoteTrailer
import com.github.damontecres.wholphin.data.model.RequestStatus
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.data.model.Trailer
import com.github.damontecres.wholphin.data.model.canRequestTv
import com.github.damontecres.wholphin.services.BackdropService
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.SeerrServerRepository
import com.github.damontecres.wholphin.services.SeerrService
import com.github.damontecres.wholphin.services.StreamServerService
import com.github.damontecres.wholphin.services.TmdbItem
import com.github.damontecres.wholphin.services.isInFlight
import com.github.damontecres.wholphin.services.jellyfinId
import com.github.damontecres.wholphin.ui.isNotNullOrBlank
import com.github.damontecres.wholphin.ui.launchDefault
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.showToast
import com.github.damontecres.wholphin.util.DataLoadingState
import com.github.damontecres.wholphin.util.LoadingState
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.successValue
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.tvShowsApi
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.request.GetEpisodesRequest
import timber.log.Timber

@HiltViewModel(assistedFactory = DiscoverSeriesViewModel.Factory::class)
class DiscoverSeriesViewModel
    @AssistedInject
    constructor(
        private val api: ApiClient,
        @param:ApplicationContext private val context: Context,
        private val navigationManager: NavigationManager,
        private val backdropService: BackdropService,
        val serverRepository: ServerRepository,
        val seerrService: SeerrService,
        private val seerrServerRepository: SeerrServerRepository,
        private val streamServerService: StreamServerService,
        @Assisted val item: DiscoverItem,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(item: DiscoverItem): DiscoverSeriesViewModel
        }

        private val _state = MutableStateFlow(DiscoverSeriesState())
        val state: StateFlow<DiscoverSeriesState> = _state

        private var statusPoll: Job? = null
        private val episodeJobs = mutableMapOf<Int, Job>()

        val userConfig = seerrServerRepository.current.map { it?.config }
        val requestEnabled =
            seerrServerRepository.current
                .map { it?.requestTvEnabled ?: false }
                .stateIn(viewModelScope, SharingStarted.Eagerly, false)
        val request4kEnabled =
            seerrServerRepository.current
                .map { it?.request4kTvEnabled ?: false }
                .stateIn(viewModelScope, SharingStarted.Eagerly, false)
        val streamConfigured: StateFlow<Boolean> =
            streamServerService.baseUrlFlow
                .map { it != null }
                .stateIn(viewModelScope, SharingStarted.Eagerly, false)

        init {
            init()
        }

        private fun fetchAndSetItem(): Deferred<TvDetails?> =
            viewModelScope.async(WholphinDispatchers.IO) {
                try {
                    val tv = seerrService.api.tvApi.tvTvIdGet(tvId = item.id)
                    _state.update { it.copy(tvSeries = DataLoadingState.Success(tv)) }
                    tv
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.e(ex, "Error updating tv details")
                    null
                }
            }

        fun init(): Job =
            viewModelScope.launchIO {
                Timber.v("Init for tv %s", item.id)
                try {
                    val tv = seerrService.api.tvApi.tvTvIdGet(tvId = item.id)
                    _state.update { it.copy(tvSeries = DataLoadingState.Success(tv)) }
                    val discoveredItem = seerrService.createDiscoverItem(tv)
                    backdropService.submit(discoveredItem)

                    updateSeasonStatus(tv)
                    updateAvailability()
                    loadInitialEpisodes(tv)
                    startStatusPolling()

                    viewModelScope.launchIO {
                        val rating =
                            getDiscoverRating(item.id) {
                                DiscoverRating(seerrService.api.tvApi.tvTvIdRatingsGet(tvId = item.id))
                            }
                        _state.update { it.copy(rating = rating) }
                    }
                    if (state.value.similar.isEmpty()) {
                        viewModelScope.launchIO {
                            // A failed shelf must never crash the page or hide the show itself.
                            try {
                                val result =
                                    seerrService.api.tvApi
                                        .tvTvIdSimilarGet(tvId = item.id, page = 1)
                                        .results
                                        ?.map { seerrService.createDiscoverItem(it) }
                                        .orEmpty()
                                _state.update { it.copy(similar = result) }
                            } catch (ex: CancellationException) {
                                throw ex
                            } catch (ex: Exception) {
                                Timber.w("Could not load similar titles: %s", ex.javaClass.simpleName)
                            }
                        }
                        viewModelScope.launchIO {
                            try {
                                val result =
                                    seerrService.api.tvApi
                                        .tvTvIdRecommendationsGet(tvId = item.id, page = 1)
                                        .results
                                        ?.map { seerrService.createDiscoverItem(it) }
                                        .orEmpty()
                                _state.update { it.copy(recommended = result) }
                            } catch (ex: CancellationException) {
                                throw ex
                            } catch (ex: Exception) {
                                Timber.w("Could not load recommended titles: %s", ex.javaClass.simpleName)
                            }
                        }
                    }
                    val people =
                        tv.credits
                            ?.cast
                            ?.map { seerrService.createDiscoverItem(it) }
                            .orEmpty() +
                            tv.credits
                                ?.crew
                                ?.map { seerrService.createDiscoverItem(it) }
                                .orEmpty()
                    _state.update { it.copy(people = people) }

                    val trailers =
                        tv.relatedVideos
                            ?.filter { it.type == RelatedVideo.Type.TRAILER }
                            ?.filter { it.name.isNotNullOrBlank() && it.url.isNotNullOrBlank() }
                            ?.map {
                                RemoteTrailer(it.name!!, it.url!!, it.site)
                            }.orEmpty()
                    _state.update { it.copy(trailers = trailers) }
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.e(ex, "Error getting tv details")
                    _state.update { it.copy(tvSeries = DataLoadingState.Error(ex)) }
                }
            }

        fun navigateTo(destination: Destination) {
            navigationManager.navigateTo(destination)
        }

        /** Pick the season to show on open and fetch its episodes straight away. */
        private fun loadInitialEpisodes(tv: TvDetails) {
            val validNumbers = tv.seasons.orEmpty().mapNotNull { it.seasonNumber }.toSet()
            val preferred =
                state.value.seasons
                    .firstOrNull {
                        it.availability == SeerrAvailability.PENDING ||
                            it.availability == SeerrAvailability.PROCESSING
                    }?.season
                    ?.seasonNumber
            val fallback = defaultSeasonNumber(tv.seasons.orEmpty(), preferred)
            val selected = state.value.selectedSeason?.takeIf { it in validNumbers } ?: fallback
            _state.update { it.copy(selectedSeason = selected) }
            selected?.let { loadSeasonEpisodes(tv, it) }
        }

        /** Choose a season from the chip row. Loads its episodes the first time it is opened. */
        fun selectSeason(seasonNumber: Int) {
            val tv = state.value.tvSeries.successValue ?: return
            _state.update { it.copy(selectedSeason = seasonNumber) }
            loadSeasonEpisodes(tv, seasonNumber)
        }

        /** Retry the selected season after an error. */
        fun retrySelectedSeason() {
            val tv = state.value.tvSeries.successValue ?: return
            state.value.selectedSeason?.let { loadSeasonEpisodes(tv, it, force = true) }
        }

        private fun refreshSelectedEpisodes(tv: TvDetails) {
            state.value.selectedSeason?.let { loadSeasonEpisodes(tv, it, force = true) }
        }

        private fun loadSeasonEpisodes(
            tv: TvDetails,
            seasonNumber: Int,
            force: Boolean = false,
        ) {
            val existing = state.value.episodeSeasons[seasonNumber]
            if (!force && existing?.loaded == true) return
            if (!force && episodeJobs[seasonNumber]?.isActive == true) return
            episodeJobs.remove(seasonNumber)?.cancel()
            _state.update { current ->
                current.copy(
                    episodeSeasons =
                        current.episodeSeasons +
                            (seasonNumber to DiscoverEpisodeSeasonState(loading = true)),
                )
            }
            episodeJobs[seasonNumber] =
                viewModelScope.launchIO {
                    try {
                        val tvId = tv.id ?: item.id
                        val season =
                            seerrService.api.tvApi.tvTvIdSeasonSeasonNumberGet(
                                tvId = tvId,
                                seasonNumber = seasonNumber,
                            )
                        val library = fetchLibraryEpisodes(tv, seasonNumber)
                        val episodes =
                            season.episodes
                                .orEmpty()
                                .mapNotNull { ep ->
                                    val number = ep.episodeNumber ?: return@mapNotNull null
                                    DiscoverEpisode(
                                        seasonNumber = ep.seasonNumber ?: seasonNumber,
                                        episodeNumber = number,
                                        title =
                                            ep.name?.takeIf { it.isNotBlank() }
                                                ?: context.getString(R.string.episode_number_short, number),
                                        overview = ep.overview,
                                        airDate = ep.airDate,
                                        stillUrl =
                                            seerrService.createTmdbImageUrl(
                                                path = ep.stillPath,
                                                size = EPISODE_STILL_SIZE,
                                            ),
                                    )
                                }.sortedBy { it.episodeNumber }
                        _state.update { current ->
                            current.copy(
                                episodeSeasons =
                                    current.episodeSeasons +
                                        (
                                            seasonNumber to
                                                DiscoverEpisodeSeasonState(
                                                    loading = false,
                                                    loaded = true,
                                                    episodes = episodes,
                                                    libraryEpisodes = library,
                                                )
                                        ),
                            )
                        }
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.w("Could not load episodes for season %s: %s", seasonNumber, ex.javaClass.simpleName)
                        _state.update { current ->
                            current.copy(
                                episodeSeasons =
                                    current.episodeSeasons +
                                        (seasonNumber to DiscoverEpisodeSeasonState(loading = false, error = true)),
                            )
                        }
                    }
                }
        }

        private suspend fun fetchLibraryEpisodes(
            tv: TvDetails,
            seasonNumber: Int,
        ): Map<Int, DiscoverSeriesEpisode> {
            val seriesId = tv.mediaInfo?.jellyfinId ?: return emptyMap()
            return try {
                val items =
                    api.tvShowsApi
                        .getEpisodes(
                            GetEpisodesRequest(
                                seriesId = seriesId,
                                season = seasonNumber,
                            ),
                        ).content.items
                items
                    .mapNotNull { dto ->
                        val number = dto.indexNumber ?: return@mapNotNull null
                        val parent = dto.parentIndexNumber
                        if (parent != null && parent != seasonNumber) return@mapNotNull null
                        number to
                            DiscoverSeriesEpisode(
                                id = dto.id,
                                resumeMs = (dto.userData?.playbackPositionTicks ?: 0L) / 10_000L,
                                title = dto.name,
                            )
                    }.toMap()
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w("Could not read library episodes for season %s: %s", seasonNumber, ex.javaClass.simpleName)
                emptyMap()
            }
        }

        /**
         * Tap on an episode row. A library episode plays from Jellyfin as before. Anything else
         * opens the request dialog for its season first; streaming is the fallback only when the
         * viewer cannot request, and the row's side button streams at any time.
         */
        fun onClickEpisode(episode: DiscoverEpisode) {
            val tv = state.value.tvSeries.successValue ?: return
            viewModelScope.launchIO {
                try {
                    val local = findLibraryEpisode(tv, episode)
                    if (local != null) {
                        navigationManager.navigateTo(Destination.Playback(local.id, local.resumeMs))
                        return@launchIO
                    }
                    val action =
                        discoverEpisodeTapAction(
                            inLibrary = false,
                            canRequest = userConfig.firstOrNull().canRequestTv,
                            streamConfigured = streamServerService.baseUrl() != null,
                        )
                    when (action) {
                        DiscoverEpisodeTapAction.REQUEST -> {
                            _state.update { it.copy(episodeRequestSeason = episode.seasonNumber) }
                        }

                        DiscoverEpisodeTapAction.STREAM -> streamEpisode(episode)

                        else -> showToast(context, context.getString(R.string.unavailable))
                    }
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w("Episode action failed: %s", ex.javaClass.simpleName)
                    showToast(context, context.getString(R.string.unavailable))
                }
            }
        }

        /** Stream one episode from the personal server; the row's side button calls this. */
        fun streamEpisode(episode: DiscoverEpisode) {
            val tv = state.value.tvSeries.successValue ?: return
            if (_state.value.streamingEpisode != null) return
            _state.update { it.copy(streamingEpisode = episode.seasonNumber to episode.episodeNumber) }
            viewModelScope.launchIO {
                try {
                    val tmdbItem =
                        tv.toTmdbItem().copy(
                            season = episode.seasonNumber,
                            episode = episode.episodeNumber,
                        )
                    val started = streamTmdbItem(tmdbItem, streamServerService, navigationManager)
                    if (!started) {
                        showToast(context, context.getString(R.string.tmdb_stream_unavailable))
                    }
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w("Episode stream failed: %s", ex.javaClass.simpleName)
                    showToast(context, context.getString(R.string.tmdb_stream_unavailable))
                } finally {
                    _state.update { it.copy(streamingEpisode = null) }
                }
            }
        }

        /** Find one episode in the library, reading and caching the season's map when needed. */
        private suspend fun findLibraryEpisode(
            tv: TvDetails,
            episode: DiscoverEpisode,
        ): DiscoverSeriesEpisode? {
            val cached =
                state.value.episodeSeasons[episode.seasonNumber]
                    ?.libraryEpisodes
                    ?.get(episode.episodeNumber)
            if (cached != null) return cached
            val local = fetchLibraryEpisodes(tv, episode.seasonNumber)[episode.episodeNumber] ?: return null
            _state.update { current ->
                val existing = current.episodeSeasons[episode.seasonNumber] ?: return@update current
                current.copy(
                    episodeSeasons =
                        current.episodeSeasons +
                            (
                                episode.seasonNumber to
                                    existing.copy(
                                        libraryEpisodes =
                                            existing.libraryEpisodes +
                                                (episode.episodeNumber to local),
                                    )
                            ),
                )
            }
            return local
        }

        /** The request dialog has taken the season hint from [DiscoverSeriesState.episodeRequestSeason]. */
        fun clearEpisodeRequest() {
            _state.update { it.copy(episodeRequestSeason = null) }
        }

        fun goTo(
            mediaInfo: MediaInfo?,
            type: BaseItemKind,
        ) {
            viewModelScope.launchDefault {
                goToButtonDiscover(mediaInfo, type, context, navigationManager)
            }
        }

        private suspend fun updateSeasonStatus(tv: TvDetails) {
            if (request4kEnabled.first()) {
                updateSeasonStatus(tv, true)
            }
            updateSeasonStatus(tv, false)
        }

        private suspend fun updateSeasonStatus(
            tv: TvDetails,
            is4k: Boolean,
        ) {
            Timber.v("updateSeasonStatus: id=%s, is4k=%s", tv.id, is4k)
            val currentUserId = seerrServerRepository.currentUserId.first()
            val seasonStatus = mutableMapOf<Int, RequestStatus>()
            val seasonAvailability = mutableMapOf<Int, SeerrAvailability>()
            val editable = mutableMapOf<Int, Boolean>()
            tv.seasons?.forEach {
                it.seasonNumber?.let { seasonNumber ->
                    seasonStatus[seasonNumber] = RequestStatus.UNKNOWN
                    val status = if (is4k) it.status4k else it.status
                    val availability =
                        SeerrAvailability.from(status) ?: SeerrAvailability.UNKNOWN
                    seasonAvailability[seasonNumber] = availability
                }
            }
            tv.mediaInfo?.seasons?.forEach {
                it.seasonNumber?.let { seasonNumber ->
                    val status = if (is4k) it.status4k else it.status
                    val availability =
                        SeerrAvailability.from(status) ?: SeerrAvailability.UNKNOWN
                    val current =
                        seasonAvailability.getOrDefault(seasonNumber, SeerrAvailability.UNKNOWN)
                    if (availability > current) {
                        seasonAvailability[seasonNumber] = availability
                    }
                }
            }

            tv.mediaInfo
                ?.requests
                ?.filter { it.is4k == is4k }
                ?.forEach { req ->
                    req.seasons?.mapNotNull { season ->
                        season.seasonNumber?.let {
                            val current = seasonStatus[season.seasonNumber]
                            // Not status4k because the request itself is marked as is4k or not
                            val status = season.status
                            val new = RequestStatus.from(status)
                            if (current == null || new.status > current.status) {
                                seasonStatus[season.seasonNumber] = new
                            }
                            editable[season.seasonNumber] =
                                currentUserId == req.requestedBy?.id && (
                                    req.status == RequestStatus.PENDING.status ||
                                        req.status == RequestStatus.DECLINED.status
                                )
                        }
                    }
                }
            Timber.v("seasonAvailability=%s", seasonAvailability)
            Timber.v("seasonStatus=%s", seasonStatus)
            val requestSeasons =
                seasonStatus.mapNotNull { (seasonNumber, status) ->
                    tv.seasons?.firstOrNull { it.seasonNumber == seasonNumber }?.let {
                        val availability =
                            when (status) {
                                RequestStatus.PENDING -> {
                                    SeerrAvailability.PENDING
                                }

                                RequestStatus.APPROVED -> {
                                    SeerrAvailability.PROCESSING
                                }

                                RequestStatus.DECLINED -> {
                                    SeerrAvailability.UNKNOWN
                                }

                                RequestStatus.FAILURE -> {
                                    SeerrAvailability.UNKNOWN
                                }

                                RequestStatus.UNKNOWN,
                                RequestStatus.COMPLETED,
                                -> {
                                    seasonAvailability.getOrDefault(
                                        seasonNumber,
                                        SeerrAvailability.UNKNOWN,
                                    )
                                }
                            }
                        val defaultEditable =
                            availability != SeerrAvailability.AVAILABLE &&
                                availability != SeerrAvailability.PARTIALLY_AVAILABLE &&
                                availability != SeerrAvailability.PROCESSING &&
                                availability != SeerrAvailability.BLOCKLISTED
                        RequestSeason(
                            season = it,
                            status = status,
                            availability = availability,
                            editable = editable.getOrDefault(seasonNumber, defaultEditable),
                        )
                    }
                }
            Timber.v("Got %s seasons, is4k=%s", requestSeasons.size, is4k)
//            requestSeasons.forEach {
//                Timber.v(
//                    "is4k=%s, season %s: availability=%s, status=%s, editable=%s",
//                    is4k,
//                    it.season.seasonNumber,
//                    it.availability,
//                    it.status,
//                    it.editable,
//                )
//            }
            _state.update {
                if (is4k) {
                    it.copy(seasons4k = requestSeasons)
                } else {
                    it.copy(seasons = requestSeasons)
                }
            }
        }

        private suspend fun computeAvailability(tv: TvDetails): SeerrAvailability {
            val user = userConfig.firstOrNull()
            val overallStatus =
                SeerrAvailability.from(tv.mediaInfo?.status) ?: SeerrAvailability.UNKNOWN
            return if (overallStatus == SeerrAvailability.UNKNOWN) {
                val userRequests =
                    tv.mediaInfo
                        ?.requests
                        ?.filter { it.requestedBy?.id == user?.id }
                        .orEmpty()
                if (userRequests.any { RequestStatus.from(it.status) == RequestStatus.PENDING }) {
                    SeerrAvailability.PENDING
                } else if (userRequests.any { RequestStatus.from(it.status) == RequestStatus.APPROVED }) {
                    SeerrAvailability.PROCESSING
                } else {
                    SeerrAvailability.UNKNOWN
                }
            } else {
                overallStatus
            }
        }

        private suspend fun updateAvailability() {
            val tv = state.value.tvSeries.successValue
            val canCancel =
                canUserCancelRequest(
                    userConfig.firstOrNull(),
                    tv?.mediaInfo?.requests,
                )
            val status = tv?.let { computeAvailability(it) } ?: SeerrAvailability.UNKNOWN
            _state.update {
                it.copy(
                    canCancelRequest = canCancel,
                    availability = status,
                )
            }
        }

        /**
         * Re-read the show while a request is in flight, so the page switches to the library copy
         * (and the Stream button turns into Go to) the moment the download lands.
         */
        private fun startStatusPolling() {
            statusPoll?.cancel()
            if (!state.value.availability.isInFlight) return
            statusPoll =
                viewModelScope.launchIO {
                    while (isActive) {
                        delay(REQUEST_STATUS_POLL_MS)
                        val current = state.value.availability
                        if (!current.isInFlight) return@launchIO
                        try {
                            val refreshed = seerrService.api.tvApi.tvTvIdGet(tvId = item.id)
                            val refreshedAvailability = computeAvailability(refreshed)
                            if (refreshedAvailability != current) {
                                _state.update { it.copy(tvSeries = DataLoadingState.Success(refreshed)) }
                                updateSeasonStatus(refreshed)
                                updateAvailability()
                                refreshSelectedEpisodes(refreshed)
                            }
                        } catch (ex: CancellationException) {
                            throw ex
                        } catch (ex: Exception) {
                            Timber.w("Could not refresh request state: %s", ex.javaClass.simpleName)
                        }
                    }
                }
        }

        /** Stops the request poll while the page is not on screen. */
        fun stopStatusPolling() {
            statusPoll?.cancel()
        }

        /** Play from the personal stream server while the library copy is not ready. */
        fun stream(item: TmdbItem) {
            if (_state.value.streaming) return
            _state.update { it.copy(streaming = true) }
            viewModelScope.launchIO {
                try {
                    val started = streamTmdbItem(item, streamServerService, navigationManager)
                    if (!started) {
                        showToast(context, context.getString(R.string.tmdb_stream_unavailable))
                    }
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w("Stream failed: %s", ex.javaClass.simpleName)
                    showToast(context, context.getString(R.string.tmdb_stream_unavailable))
                } finally {
                    _state.update { it.copy(streaming = false) }
                }
            }
        }

        fun requestOnClick() {
            viewModelScope.launchIO {
                try {
                    val data = seerrService.getProfilesAndFolders(SeerrItemType.TV)
                    _state.update {
                        it.copy(
                            profileLoading = LoadingState.Success,
                            requestData = data,
                        )
                    }
                } catch (ex: Exception) {
                    Timber.e(ex, "Error getting profiles & folders")
                    showToast(context, "Error getting profiles & folders: ${ex.localizedMessage}")
                    _state.update {
                        it.copy(
                            profileLoading = LoadingState.Success,
                        )
                    }
                }
            }
        }

        fun request(request: TvRequest) {
            // Switch the primary action to Stream at once; the round trip must not delay it.
            val previousAvailability = state.value.availability
            _state.update { it.copy(availability = SeerrAvailability.PENDING) }
            viewModelScope.launchIO {
                val tv = state.value.tvSeries.successValue
                if (tv == null) {
                    // Nothing loaded to ask for: do not leave a "pending" the page cannot back up.
                    _state.update { it.copy(availability = previousAvailability) }
                    return@launchIO
                }
                val currentUserId = seerrServerRepository.currentUserId.first()
                val currentRequest =
                    tv.mediaInfo?.requests?.firstOrNull {
                        it.status == RequestStatus.PENDING.status &&
                            it.is4k == request.is4k &&
                            it.requestedBy?.id == currentUserId
                    }
                var requested = false
                try {
                    if (currentRequest != null) {
                        Timber.v("User has pending request, will update")
                        seerrService.api.requestApi.requestRequestIdPut(
                            requestId = currentRequest.id.toString(),
                            requestRequestIdPutRequest =
                                RequestRequestIdPutRequest(
                                    is4k = request.is4k,
                                    mediaType = RequestRequestIdPutRequest.MediaType.TV,
                                    seasons = request.seasons,
                                    serverId =
                                        when {
                                            request.profileId == null && request.folder == null -> null
                                            request.is4k -> request.data.server4kId
                                            else -> request.data.serverId
                                        },
                                    profileId = request.profileId,
                                    rootFolder = request.folder,
                                ),
                        )
                    } else {
                        Timber.v("New request for %s seasons", request.seasons.size)
                        seerrService.api.requestApi.requestPost(
                            RequestPostRequest(
                                is4k = request.is4k,
                                mediaId = request.tvId,
                                mediaType = RequestPostRequest.MediaType.TV,
                                seasons = request.seasons,
                                serverId =
                                    when {
                                        request.profileId == null && request.folder == null -> null
                                        request.is4k -> request.data.server4kId
                                        else -> request.data.serverId
                                    },
                                profileId = request.profileId,
                                rootFolder = request.folder,
                                tags = emptyList(),
                            ),
                        )
                    }
                    requested = true
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.e(ex, "Error requesting %s", request.tvId)
                    showToast(context, context.getString(R.string.tmdb_request_failed))
                }

                val refreshed = fetchAndSetItem().await()
                if (refreshed != null) {
                    updateSeasonStatus(refreshed)
                    updateAvailability()
                    refreshSelectedEpisodes(refreshed)
                }
                if (requested) {
                    if (refreshed != null && state.value.availability == SeerrAvailability.UNKNOWN) {
                        // Seerr may lag behind the POST; keep Stream and let polling confirm.
                        _state.update { it.copy(availability = SeerrAvailability.PENDING) }
                    }
                } else if (refreshed == null || state.value.availability == SeerrAvailability.UNKNOWN) {
                    // The request was rejected and the server still has nothing: put the button
                    // back to Request instead of leaving a "pending" that was never sent.
                    _state.update { it.copy(availability = previousAvailability) }
                }
                startStatusPolling()
            }
        }

        fun cancelRequest(id: Int) {
            viewModelScope.launchIO {
                val currentUserId = seerrServerRepository.currentUserId.first()
                state.value.tvSeries.successValue?.mediaInfo?.requests
                    ?.firstOrNull { it.requestedBy?.id == currentUserId }
                    ?.let {
                    // TODO handle multiple requests? Or just delete self's request?
                    try {
                        seerrService.api.requestApi.requestRequestIdDelete(it.id.toString())
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.e(ex, "Error requesting %s", id)
                        showToast(context, "An error occurred")
                    }

                    fetchAndSetItem().await()?.let {
                        updateSeasonStatus(it)
                        updateAvailability()
                        refreshSelectedEpisodes(it)
                    }
                    startStatusPolling()
                }
            }
        }
    }

data class DiscoverSeriesState(
    val tvSeries: DataLoadingState<TvDetails> = DataLoadingState.Pending,
    val rating: DiscoverRating? = null,
    val seasons: List<RequestSeason> = emptyList(),
    val seasons4k: List<RequestSeason> = emptyList(),
    val trailers: List<Trailer> = emptyList(),
    val people: List<DiscoverItem> = emptyList(),
    val similar: List<DiscoverItem> = emptyList(),
    val recommended: List<DiscoverItem> = emptyList(),
    val canCancelRequest: Boolean = false,
    val profileLoading: LoadingState = LoadingState.Pending,
    val requestData: SeerrRequestData = SeerrRequestData(),
    val availability: SeerrAvailability = SeerrAvailability.UNKNOWN,
    val streaming: Boolean = false,
    val selectedSeason: Int? = null,
    val episodeSeasons: Map<Int, DiscoverEpisodeSeasonState> = emptyMap(),
    val streamingEpisode: Pair<Int, Int>? = null,
    val episodeRequestSeason: Int? = null,
)

/** Episode stills load at w300: sharp on a television row and fast on a first open. */
private const val EPISODE_STILL_SIZE = "w300"
