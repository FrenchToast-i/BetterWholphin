package com.github.damontecres.wholphin.ui.detail.discover

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.api.seerr.model.MediaInfo
import com.github.damontecres.wholphin.api.seerr.model.MediaRequest
import com.github.damontecres.wholphin.api.seerr.model.MovieDetails
import com.github.damontecres.wholphin.api.seerr.model.RelatedVideo
import com.github.damontecres.wholphin.api.seerr.model.RequestPostRequest
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.DiscoverRating
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.RemoteTrailer
import com.github.damontecres.wholphin.data.model.RequestStatus
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.data.model.SeerrPermission
import com.github.damontecres.wholphin.data.model.Trailer
import com.github.damontecres.wholphin.data.model.hasPermission
import com.github.damontecres.wholphin.services.BackdropService
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.SeerrServerRepository
import com.github.damontecres.wholphin.services.SeerrService
import com.github.damontecres.wholphin.services.StreamServerService
import com.github.damontecres.wholphin.services.TmdbItem
import com.github.damontecres.wholphin.services.jellyfinId
import com.github.damontecres.wholphin.services.SeerrUserConfig
import com.github.damontecres.wholphin.services.isInFlight
import com.github.damontecres.wholphin.ui.equalsNotNull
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
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.model.api.BaseItemKind
import timber.log.Timber
import kotlin.coroutines.cancellation.CancellationException

@HiltViewModel(assistedFactory = DiscoverMovieViewModel.Factory::class)
class DiscoverMovieViewModel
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
            fun create(item: DiscoverItem): DiscoverMovieViewModel
        }

        private val _state = MutableStateFlow(DiscoverMovieState())
        val state: StateFlow<DiscoverMovieState> = _state

        private var statusPoll: Job? = null

        val userConfig = seerrServerRepository.current.map { it?.config }
        val requestEnabled =
            seerrServerRepository.current.map { it?.requestMovieEnabled ?: false }
        val request4kEnabled =
            seerrServerRepository.current.map { it?.request4kMovieEnabled ?: false }
        val streamConfigured: StateFlow<Boolean> =
            streamServerService.baseUrlFlow
                .map { it != null }
                .stateIn(viewModelScope, SharingStarted.Eagerly, false)

        init {
            init()
        }

        private fun fetchAndSetItem(): Deferred<MovieDetails?> =
            viewModelScope.async(WholphinDispatchers.IO) {
                try {
                    val movie = seerrService.api.moviesApi.movieMovieIdGet(movieId = item.id)
                    val availability = availabilityFor(movie)
                    _state.update {
                        it.copy(
                            movie = DataLoadingState.Success(movie),
                            availability = availability,
                        )
                    }
                    startStatusPolling()
                    movie
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.e(ex, "Error updating movie details")
                    null
                }
            }

        fun init(): Job =
            viewModelScope.launchIO {
                Timber.v("Init for movie %s", item.id)
                try {
                    val movie = seerrService.api.moviesApi.movieMovieIdGet(movieId = item.id)
                    val availability = availabilityFor(movie)
                    _state.update {
                        it.copy(
                            movie = DataLoadingState.Success(movie),
                            availability = availability,
                        )
                    }
                    val discoveredItem = seerrService.createDiscoverItem(movie)
                    backdropService.submit(discoveredItem)

                    updateCanCancel()
                    startStatusPolling()

                    viewModelScope.launchIO {
                        val rating =
                            getDiscoverRating(item.id) {
                                DiscoverRating(
                                    seerrService.api.moviesApi.movieMovieIdRatingsGet(movieId = item.id),
                                )
                            }
                        _state.update { it.copy(rating = rating) }
                    }
                    if (state.value.similar.isEmpty()) {
                        viewModelScope.launchIO {
                            // A failed shelf must never crash the page or hide the title itself.
                            try {
                                val result =
                                    seerrService.api.moviesApi
                                        .movieMovieIdSimilarGet(movieId = item.id, page = 1)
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
                                    seerrService.api.moviesApi
                                        .movieMovieIdRecommendationsGet(movieId = item.id, page = 1)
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
                        movie.credits
                            ?.cast
                            ?.map { seerrService.createDiscoverItem(it) }
                            .orEmpty() +
                            movie.credits
                                ?.crew
                                ?.map { seerrService.createDiscoverItem(it) }
                                .orEmpty()
                    _state.update { it.copy(people = people) }
                    val trailers =
                        movie.relatedVideos
                            ?.filter { it.type == RelatedVideo.Type.TRAILER }
                            ?.filter { it.name.isNotNullOrBlank() && it.url.isNotNullOrBlank() }
                            ?.map {
                                RemoteTrailer(it.name!!, it.url!!, it.site)
                            }.orEmpty()
                    _state.update { it.copy(trailers = trailers) }
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.e(ex, "Error updating movie details")
                    _state.update { it.copy(movie = DataLoadingState.Error(ex)) }
                }
            }

        private suspend fun updateCanCancel() {
            val user = userConfig.firstOrNull()
            val canCancel =
                canUserCancelRequest(
                    user,
                    state.value.movie.successValue
                        ?.mediaInfo
                        ?.requests,
                )
            _state.update { it.copy(canCancelRequest = canCancel) }
        }

        /**
         * Seerr's availability for the film. The media status is the main answer, with the
         * viewer's own requests as fallback when the server still reports the status as unknown.
         */
        private suspend fun availabilityFor(movie: MovieDetails): SeerrAvailability {
            val overall = SeerrAvailability.from(movie.mediaInfo?.status) ?: SeerrAvailability.UNKNOWN
            if (overall != SeerrAvailability.UNKNOWN) return overall
            val user = userConfig.firstOrNull()
            val userRequests =
                movie.mediaInfo
                    ?.requests
                    ?.filter { it.requestedBy?.id == user?.id }
                    .orEmpty()
            return when {
                userRequests.any { RequestStatus.from(it.status) == RequestStatus.PENDING } -> {
                    SeerrAvailability.PENDING
                }

                userRequests.any { RequestStatus.from(it.status) == RequestStatus.APPROVED } -> {
                    SeerrAvailability.PROCESSING
                }

                else -> SeerrAvailability.UNKNOWN
            }
        }

        /**
         * Re-read the title while Seerr still reports it in flight, so the request chip turns
         * into Play by itself the moment the download lands. The viewer is looking at exactly
         * this page while that happens; a frozen "Pending" is the one moment it misleads.
         */
        private fun startStatusPolling() {
            statusPoll?.cancel()
            if (!state.value.availability.isInFlight) return
            statusPoll =
                viewModelScope.launchIO {
                    while (isActive) {
                        delay(REQUEST_STATUS_POLL_MS)
                        val currentAvailability = state.value.availability
                        if (!currentAvailability.isInFlight) {
                            return@launchIO
                        }
                        try {
                            val refreshed = seerrService.api.moviesApi.movieMovieIdGet(movieId = item.id)
                            val refreshedAvailability = availabilityFor(refreshed)
                            if (refreshedAvailability != currentAvailability) {
                                _state.update {
                                    it.copy(
                                        movie = DataLoadingState.Success(refreshed),
                                        availability = refreshedAvailability,
                                    )
                                }
                                updateCanCancel()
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

        /**
         * Starts the title rather than opening its page. The request button asked for this film,
         * so once Seerr reports the download is here the next press should show it.
         */
        fun play(mediaInfo: MediaInfo?) {
            viewModelScope.launchIO {
                val id = mediaInfo?.jellyfinId
                if (id == null) {
                    showToast(context, "No Jellyfin ID found")
                    return@launchIO
                }
                try {
                    val item = BaseItem(api.userLibraryApi.getItem(itemId = id).content)
                    navigationManager.navigateTo(Destination.Playback(item.id, item.resumeMs))
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.e(ex, "Error starting requested movie")
                    showToast(context, "An error occurred")
                }
            }
        }

        fun navigateTo(destination: Destination) {
            navigationManager.navigateTo(destination)
        }

        fun goTo(
            mediaInfo: MediaInfo?,
            type: BaseItemKind,
        ) {
            viewModelScope.launchDefault {
                goToButtonDiscover(mediaInfo, type, context, navigationManager)
            }
        }

        fun request(request: MovieRequest) {
            if (request.movieId == null) {
                Timber.w("Null movie ID")
                return
            }
            // Switch the primary action to Stream at once; the round trip must not delay it.
            val previousAvailability = state.value.availability
            _state.update { it.copy(availability = SeerrAvailability.PENDING) }
            viewModelScope.launchIO {
                var requested = false
                try {
                    val postRequest =
                        RequestPostRequest(
                            is4k = request.is4k,
                            mediaId = request.movieId,
                            mediaType = RequestPostRequest.MediaType.MOVIE,
                            serverId =
                                when {
                                    request.profileId == null && request.folder == null -> null
                                    request.is4k -> request.data.server4kId
                                    else -> request.data.serverId
                                },
                            profileId = request.profileId,
                            rootFolder = request.folder,
                            tags = emptyList(),
                        )
                    Timber.v("postRequest=%s", postRequest)
                    seerrService.api.requestApi.requestPost(postRequest)
                    requested = true
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.e(ex, "Error requesting %s", request.movieId)
                    showToast(context, context.getString(R.string.tmdb_request_failed))
                }
                val fetched = fetchAndSetItem().await()
                if (requested) {
                    if (fetched != null && state.value.availability == SeerrAvailability.UNKNOWN) {
                        // Seerr may lag behind the POST; keep Stream and let polling confirm.
                        _state.update { it.copy(availability = SeerrAvailability.PENDING) }
                    }
                } else if (fetched == null || state.value.availability == SeerrAvailability.UNKNOWN) {
                    // The request was rejected and the server still has nothing: put the button
                    // back to Request instead of leaving a "pending" that was never sent.
                    _state.update { it.copy(availability = previousAvailability) }
                }
                updateCanCancel()
                startStatusPolling()
            }
        }

        fun cancelRequest(id: Int) {
            viewModelScope.launchIO {
                val currentUserId = seerrServerRepository.currentUserId.first()
                state.value.movie.successValue?.mediaInfo?.requests
                    ?.firstOrNull { it.requestedBy?.id == currentUserId }
                    ?.let {
                    // TODO handle multiple requests? Or just delete self's request?
                    try {
                        seerrService.api.requestApi.requestRequestIdDelete(it.id.toString())
                    } catch (ex: kotlinx.coroutines.CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.e(ex, "Error requesting %s", id)
                        showToast(context, "An error occurred")
                    }
                    fetchAndSetItem().await()
                    updateCanCancel()
                    startStatusPolling()
                }
            }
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
                    val data = seerrService.getProfilesAndFolders(SeerrItemType.MOVIE)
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
    }

fun canUserCancelRequest(
    user: SeerrUserConfig?,
    requests: List<MediaRequest>?,
) = (user.hasPermission(SeerrPermission.MANAGE_REQUESTS) && requests?.isNotEmpty() == true) ||
    (
        // User requested this
        user.hasPermission(SeerrPermission.REQUEST) &&
            requests
                .orEmpty()
                .any {
                    equalsNotNull(it.requestedBy?.id, user?.id) &&
                        RequestStatus.from(it.status) < RequestStatus.APPROVED
                }
    )

data class DiscoverMovieState(
    val movie: DataLoadingState<MovieDetails> = DataLoadingState.Pending,
    val rating: DiscoverRating? = null,
    val seasons: List<RequestSeason> = emptyList(),
    val trailers: List<Trailer> = emptyList(),
    val people: List<DiscoverItem> = emptyList(),
    val similar: List<DiscoverItem> = emptyList(),
    val recommended: List<DiscoverItem> = emptyList(),
    val canCancelRequest: Boolean = false,
    val profileLoading: LoadingState = LoadingState.Pending,
    val requestData: SeerrRequestData = SeerrRequestData(),
    val availability: SeerrAvailability = SeerrAvailability.UNKNOWN,
    val streaming: Boolean = false,
)
