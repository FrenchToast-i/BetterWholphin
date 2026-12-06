package com.github.damontecres.wholphin.ui.detail.discover

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.model.api.BaseItemKind
import timber.log.Timber
import kotlin.coroutines.cancellation.CancellationException

/** How often an in-flight request is re-read while its page is open. */
private const val REQUEST_STATUS_POLL_MS = 15_000L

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

        init {
            init()
        }

        private fun fetchAndSetItem(): Deferred<MovieDetails?> =
            viewModelScope.async(WholphinDispatchers.IO) {
                try {
                    val movie = seerrService.api.moviesApi.movieMovieIdGet(movieId = item.id)
                    _state.update { it.copy(movie = DataLoadingState.Success(movie)) }
                    startStatusPolling(movie)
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
                    _state.update { it.copy(movie = DataLoadingState.Success(movie)) }
                    val discoveredItem = seerrService.createDiscoverItem(movie)
                    backdropService.submit(discoveredItem)

                    updateCanCancel()
                    startStatusPolling(movie)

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
                            val result =
                                seerrService.api.moviesApi
                                    .movieMovieIdSimilarGet(movieId = item.id, page = 1)
                                    .results
                                    ?.map { seerrService.createDiscoverItem(it) }
                                    .orEmpty()
                            _state.update { it.copy(similar = result) }
                        }
                        viewModelScope.launchIO {
                            val result =
                                seerrService.api.moviesApi
                                    .movieMovieIdRecommendationsGet(movieId = item.id, page = 1)
                                    .results
                                    ?.map { seerrService.createDiscoverItem(it) }
                                    .orEmpty()
                            _state.update { it.copy(recommended = result) }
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
         * Re-read the title while Seerr still reports it in flight, so the request chip turns
         * into Play by itself the moment the download lands. The viewer is looking at exactly
         * this page while that happens; a frozen "Pending" is the one moment it misleads.
         */
        private fun startStatusPolling(movie: MovieDetails) {
            statusPoll?.cancel()
            val availability = SeerrAvailability.from(movie.mediaInfo?.status)
            if (availability == null || !availability.isInFlight) return
            statusPoll =
                viewModelScope.launchIO {
                    while (isActive) {
                        delay(REQUEST_STATUS_POLL_MS)
                        val current = state.value.movie.successValue ?: return@launchIO
                        val currentAvailability = SeerrAvailability.from(current.mediaInfo?.status)
                        if (currentAvailability == null || !currentAvailability.isInFlight) {
                            return@launchIO
                        }
                        try {
                            val refreshed = seerrService.api.moviesApi.movieMovieIdGet(movieId = item.id)
                            if (SeerrAvailability.from(refreshed.mediaInfo?.status) != currentAvailability) {
                                _state.update { it.copy(movie = DataLoadingState.Success(refreshed)) }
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
            viewModelScope.launchIO {
                if (request.movieId == null) {
                    Timber.w("Null movie ID")
                    return@launchIO
                }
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
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.e(ex, "Error requesting %s", request.movieId)
                    showToast(context, "An error occurred")
                }
                fetchAndSetItem().await()
                updateCanCancel()
            }
        }

        fun cancelRequest(id: Int) {
            viewModelScope.launchIO {
                state.value.movie.successValue?.mediaInfo?.requests?.firstOrNull()?.let {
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
)
