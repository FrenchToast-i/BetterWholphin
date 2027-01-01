package com.github.damontecres.wholphin.ui.components

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.TmdbRequestStatus
import com.github.damontecres.wholphin.data.model.TmdbRequestUiState
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.SeerrServerRepository
import com.github.damontecres.wholphin.services.StreamResult
import com.github.damontecres.wholphin.services.StreamServerService
import com.github.damontecres.wholphin.services.TmdbItem
import com.github.damontecres.wholphin.services.TmdbRequestService
import com.github.damontecres.wholphin.ui.detail.discover.streamTmdbItem
import com.github.damontecres.wholphin.ui.detail.discover.toDiscoverItem
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.util.WholphinDispatchers
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.model.api.BaseItemKind
import timber.log.Timber
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

/**
 * Drives the one request control on a discovery dialog.
 *
 * The dialog itself is stateless — it is drawn by three different shelves — so the state lives
 * here and the host composable feeds it in. The status is read when the dialog opens rather than
 * for every poster: a shelf of twenty posters would otherwise be twenty requests to Seerr just to
 * find out which badges to draw.
 */
@HiltViewModel
class TmdbRequestViewModel
    @Inject
    constructor(
        private val requestService: TmdbRequestService,
        private val navigationManager: NavigationManager,
        private val streamServerService: StreamServerService,
        private val seerrServerRepository: SeerrServerRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(TmdbRequestUiState())
        val state: StateFlow<TmdbRequestUiState> = _state

        /** Whether Seerr is connected, so poster selection can open the full Seerr detail page. */
        val seerrActive: StateFlow<Boolean> =
            seerrServerRepository.active.stateIn(
                viewModelScope,
                SharingStarted.Eagerly,
                seerrServerRepository.isActive,
            )

        private var loadJob: Job? = null

        /** The personal server's address, read once here it is needed rather than per poster. */
        private var streamBase: String? = null

        /**
         * Read the server's answer for [item].
         *
         * Restarted rather than skipped when a second dialog opens: the previous title's status
         * is not an answer about this one, and a failed read should be retried the next time the
         * viewer opens the title rather than cached for the session.
         */
        fun load(item: TmdbItem) {
            loadJob?.cancel()
            _state.value = TmdbRequestUiState(loading = true)
            loadJob =
                viewModelScope.launchIO {
                    streamBase = streamServerService.baseUrl()
                    try {
                        val status = requestService.status(item)
                        // A null status means Seerr is not configured; clearing the loading flag
                        // is what tells the dialog to draw exactly what it drew before.
                        _state.value = TmdbRequestUiState(status = status, streamConfigured = streamBase != null)
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        // No URL, message, or body: a Seerr error message can carry the request.
                        Timber.w("Could not read Seerr request status: %s", ex.javaClass.simpleName)
                        _state.value = TmdbRequestUiState(failed = true)
                    }
                }
        }

        /**
         * Ask for [item], then show what the server did with it.
         *
         * Re-reading the status instead of assuming "requested" is what makes an auto-approved
         * request appear as downloading, and a moderated one appear as waiting for approval —
         * the viewer sees the answer their server actually gave.
         */
        fun request(item: TmdbItem) {
            if (_state.value.submitting) return
            _state.update { it.copy(submitting = true, failed = false) }
            viewModelScope.launchIO {
                try {
                    val status = requestService.request(item)
                    _state.update { it.copy(status = status, submitting = false) }
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w("Seerr request failed: %s", ex.javaClass.simpleName)
                    // A request that failed may still have been accepted — a second press, or a
                    // 409 for a title already asked for — so ask for the current truth before
                    // reporting failure. Only an unchanged, unrequested title is a real failure.
                    val refreshed = readStatusQuietly(item)
                    _state.update { current ->
                        if (refreshed != null && refreshed.availability != SeerrAvailability.UNKNOWN) {
                            current.copy(status = refreshed, submitting = false)
                        } else {
                            current.copy(submitting = false, failed = true)
                        }
                    }
                }
            }
        }

        /**
         * Play the title from the personal server while Jellyfin is still fetching it.
         *
         * Only the URLs and the headers they need cross from here to the player, best source
         * first: the answer names where the server got the stream, and that is neither stored nor
         * shown.
         */
        fun stream(
            item: TmdbItem,
            onPlayable: (sources: List<StreamResult.Playable.Source>) -> Unit,
        ) {
            if (_state.value.streaming) return
            _state.update { it.copy(streaming = true, streamFailed = false) }
            viewModelScope.launchIO {
                when (val result = streamServerService.resolve(item)) {
                    is StreamResult.Playable -> {
                        _state.update { it.copy(streaming = false) }
                        onPlayable(result.sources)
                    }

                    StreamResult.Unavailable ->
                        _state.update { it.copy(streaming = false, streamFailed = true) }
                }
            }
        }

        /** Open the resolved stream in the player, which hands over to the library on its own. */
        fun playStream(
            sources: List<StreamResult.Playable.Source>,
            item: TmdbItem,
        ) {
            val first = sources.firstOrNull() ?: return
            navigationManager.navigateTo(
                Destination.PlaybackStream(
                    url = first.url,
                    tmdbId = item.id,
                    title = item.displayTitle,
                    season = item.season,
                    episode = item.episode,
                    /** The stream starts at its first frame, so a film or episode may hand over. */
                    followLibrary = true,
                    headers = first.headers.map { (name, value) -> "$name=$value" },
                    fallbackUrls = sources.drop(1).map { it.url },
                    sourceLabels = sources.map { it.label },
                    sourceKeys = sources.map { it.sourceKey },
                    handledUrls = sources.map { it.url },
                ),
            )
        }

        /**
         * Open the unified Seerr detail page for [item], then close the discovery dialog.
         *
         * Navigation happens at once with the TMDB data the poster already carries; the detail
         * page reads the current Seerr status itself. Waiting for a status call here would make
         * the press look dead on a slow connection. [onOpened] runs on the main thread.
         */
        fun open(
            item: TmdbItem,
            onOpened: () -> Unit,
        ) {
            loadJob?.cancel()
            loadJob =
                viewModelScope.launchIO {
                    navigationManager.navigateTo(Destination.DiscoveredItem(item.toDiscoverItem()))
                    withContext(WholphinDispatchers.Main) { onOpened() }
                }
        }

        /** Open a title the server already has, in the library rather than in TMDB. */
        fun openInLibrary(item: TmdbItem) {
            val itemId = _state.value.status?.jellyfinItemId ?: return
            navigationManager.navigateTo(
                Destination.MediaItem(
                    itemId = itemId,
                    type = if (item.isMovie) BaseItemKind.MOVIE else BaseItemKind.SERIES,
                ),
            )
        }

        private suspend fun readStatusQuietly(item: TmdbItem): TmdbRequestStatus? =
            try {
                requestService.status(item)
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                null
            }
    }
