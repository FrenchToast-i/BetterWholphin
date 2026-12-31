package com.github.damontecres.wholphin.ui.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.api.seerr.model.MediaRequest
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.services.BackdropService
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.SeerrServerRepository
import com.github.damontecres.wholphin.services.SeerrService
import com.github.damontecres.wholphin.ui.cards.DiscoverItemCard
import com.github.damontecres.wholphin.ui.components.ErrorMessage
import com.github.damontecres.wholphin.ui.components.LoadingPage
import com.github.damontecres.wholphin.ui.detail.CardGrid
import com.github.damontecres.wholphin.ui.detail.CardGridItem
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.expressiveEnter
import com.github.damontecres.wholphin.ui.theme.glassSurface
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.DataLoadingState
import com.github.damontecres.wholphin.util.WholphinDispatchers
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import timber.log.Timber
import javax.inject.Inject

/** How often an open requests page re-reads what Seerr is doing with each title. */
private const val REQUESTS_REFRESH_MS = 20_000L

@HiltViewModel
class SeerrRequestsViewModel
    @Inject
    constructor(
        private val seerrServerRepository: SeerrServerRepository,
        private val seerrService: SeerrService,
        val navigationManager: NavigationManager,
        private val backdropService: BackdropService,
    ) : ViewModel() {
        val state = MutableStateFlow(SeerrRequestsState.EMPTY)
        private val refreshTicker = MutableStateFlow(0)

        init {
            viewModelScope.launchIO {
                backdropService.clearBackdrop()
            }
            seerrServerRepository.connection
                .combine(refreshTicker) { connection, _ -> connection }
                .onEach { user ->
                    if (state.value.requests !is DataLoadingState.Success) {
                        state.update { it.copy(requests = DataLoadingState.Loading) }
                    }
                    if (user != null) {
                        val semaphore = Semaphore(3)
                        val mediaRequests =
                            seerrService.api.requestApi
                                .requestGet()
                                .results
                                .orEmpty()
                        val requests =
                            mediaRequests.mapNotNull { request ->
                                if (request.media?.tmdbId != null) {
                                    viewModelScope.async(WholphinDispatchers.IO) {
                                        // One unresolvable request (for example a title removed
                                        // from TMDB) must be skipped, not break the whole page:
                                        // awaitAll would cancel every row with it.
                                        try {
                                            semaphore.withPermit {
                                                val type = SeerrItemType.fromString(request.type)
                                                when (type) {
                                                    SeerrItemType.MOVIE -> {
                                                        seerrService.api.moviesApi
                                                            .movieMovieIdGet(
                                                                movieId = request.media.tmdbId,
                                                            ).let { seerrService.createDiscoverItem(it) }
                                                    }

                                                    SeerrItemType.TV -> {
                                                        seerrService.api.tvApi
                                                            .tvTvIdGet(tvId = request.media.tmdbId)
                                                            .let { seerrService.createDiscoverItem(it) }
                                                    }

                                                    SeerrItemType.PERSON -> {
                                                        null
                                                    }

                                                    SeerrItemType.UNKNOWN -> {
                                                        null
                                                    }
                                                }?.let { RequestGridItem(request, it) }
                                            }
                                        } catch (ex: kotlinx.coroutines.CancellationException) {
                                            throw ex
                                        } catch (ex: Exception) {
                                            Timber.w(
                                                "Could not resolve request %s: %s",
                                                request.id,
                                                ex.javaClass.simpleName,
                                            )
                                            null
                                        }
                                    }
                                } else {
                                    Timber.v("No TMDB ID for request %s", request.id)
                                    null
                                }
                            }
                        val results = requests.awaitAll().filterNotNull()

                        val current = state.value.requests
                        if (current !is DataLoadingState.Success || current.data != results) {
                            state.update { it.copy(requests = DataLoadingState.Success(results)) }
                        }
                    }
                }.catch { ex ->
                    Timber.e(ex, "Error fetching requests")
                    // A refresh that fails while rows are already on screen keeps them; the
                    // page should not turn into an error page because one poll was unlucky.
                    if (state.value.requests !is DataLoadingState.Success) {
                        state.update { it.copy(requests = DataLoadingState.Error(ex)) }
                    }
                }.launchIn(viewModelScope)
        }

        fun refresh() {
            refreshTicker.update { it + 1 }
        }

        fun updateBackdrop(item: DiscoverItem?) {
            viewModelScope.launchIO {
                if (item != null) {
                    backdropService.submit("discover_${item.id}", item.backDropUrl)
                }
            }
        }
    }

data class SeerrRequestsState(
    val requests: DataLoadingState<List<RequestGridItem>>,
) {
    companion object {
        val EMPTY = SeerrRequestsState(DataLoadingState.Pending)
    }
}

data class RequestGridItem(
    val request: MediaRequest,
    val item: DiscoverItem,
) : CardGridItem {
    override val gridId: String = request.id.toString()
    override val playable: Boolean = false
    override val sortName: String = request.updatedAt ?: "0000"
}

@Composable
fun SeerrRequestsPage(
    focusRequesterOnEmpty: FocusRequester?,
    positionCallback: (columns: Int, position: Int) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SeerrRequestsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState(SeerrRequestsState.EMPTY)
    val columns = 6
    var resumed by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        resumed = true
        onPauseOrDispose { resumed = false }
    }
    // A download can land while the viewer is sitting on this page. Poll instead of making
    // them leave and come back to see the badge change.
    LaunchedEffect(Unit) {
        while (true) {
            delay(REQUESTS_REFRESH_MS)
            if (resumed) viewModel.refresh()
        }
    }

    val expressive = LocalMaterialExpressive.current
    when (val state = state.requests) {
        is DataLoadingState.Error -> {
            ErrorMessage(state.message, state.exception, modifier.focusable())
        }

        DataLoadingState.Loading,
        DataLoadingState.Pending,
        -> {
            LoadingPage(modifier.focusable())
        }

        is DataLoadingState.Success<List<RequestGridItem>> -> {
            val focusRequester = remember { FocusRequester() }
            LaunchedEffect(Unit) {
                if (state.data.isNotEmpty()) {
                    focusRequester.tryRequestFocus()
                } else {
                    focusRequesterOnEmpty?.tryRequestFocus()
                }
            }
            val glass = LocalLiquidGlass.current
            Column(modifier = modifier) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(
                                start = if (glass) 16.dp else if (expressive) 24.dp else 16.dp,
                                end = if (glass) 16.dp else if (expressive) 24.dp else 16.dp,
                                bottom = if (glass) 10.dp else 6.dp,
                            ),
                ) {
                    Text(
                        text = stringResource(R.string.seerr_requests),
                        style =
                            when {
                                glass -> GlassType.pageTitle
                                expressive -> MaterialTheme.typography.headlineMedium
                                else -> MaterialTheme.typography.headlineSmall
                            },
                        color = if (glass) Color.White else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.seerr_requests_summary),
                        style =
                            if (glass) GlassType.meta else MaterialTheme.typography.bodyMedium,
                        color =
                            if (glass) {
                                Color.White.copy(alpha = 0.62f)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                    )
                }
                if (state.data.isEmpty()) {
                    // The same smoked state pane the library grids use for "nothing here":
                    // a bare sentence over someone else's poster is not legible.
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier =
                                Modifier
                                    .then(
                                        when {
                                            glass ->
                                                Modifier.glassSurface(
                                                    shape = RoundedCornerShape(24.dp),
                                                    tint = GlassTokens.emptyStateTint,
                                                    scrim = 1f,
                                                )
                                            expressive ->
                                                Modifier
                                                    .expressiveEnter(fromScale = 0.94f)
                                                    .background(
                                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f),
                                                        RoundedCornerShape(24.dp),
                                                    )
                                            else -> Modifier
                                        },
                                    ).padding(horizontal = 30.dp, vertical = 18.dp),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.seerr_no_requests_title),
                                    style =
                                        when {
                                            glass -> GlassType.rowTitle
                                            expressive -> MaterialTheme.typography.headlineSmall
                                            else -> MaterialTheme.typography.titleLarge
                                        },
                                    color =
                                        when {
                                            glass -> Color.White.copy(alpha = 0.92f)
                                            expressive -> MaterialTheme.colorScheme.onSurfaceVariant
                                            else -> MaterialTheme.colorScheme.onBackground
                                        },
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    text = stringResource(R.string.seerr_no_requests_message),
                                    style =
                                        if (glass) {
                                            GlassType.meta
                                        } else {
                                            MaterialTheme.typography.bodyMedium
                                        },
                                    color =
                                        when {
                                            glass -> Color.White.copy(alpha = 0.64f)
                                            expressive -> MaterialTheme.colorScheme.onSurfaceVariant
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                } else {
                    CardGrid(
                        pager = state.data,
                        onClickItem = { index: Int, item: RequestGridItem ->
                            viewModel.navigationManager.navigateTo(Destination.DiscoveredItem(item.item))
                        },
                        onLongClickItem = { index: Int, item: RequestGridItem ->
                        },
                        onClickPlay = { _, item ->
                        },
                        letterPosition = { c: Char -> 0 },
                        gridFocusRequester = focusRequester,
                        showJumpButtons = false,
                        showLetterButtons = false,
                        spacing = 16.dp,
                        cardContent = @Composable { (item, index, onClick, onLongClick, widthPx, mod) ->
                            val badgeRes = item?.let { requestBadgeRes(it.item.availability) }
                            DiscoverItemCard(
                                item = item?.item,
                                onClick = onClick,
                                onLongClick = onLongClick,
                                // The requests list states the status in words instead of
                                // repeating the media type: status is what this page is for.
                                showOverlay = false,
                                badge = badgeRes?.let { stringResource(it) },
                                modifier = mod,
                            )
                        },
                        columns = columns,
                        positionCallback = positionCallback,
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .then(
                                    if (glass) Modifier.padding(horizontal = 16.dp) else Modifier,
                                ),
                    )
                }
            }
        }
    }
}

/** The request's state in one word for the poster badge. */
private fun requestBadgeRes(availability: SeerrAvailability?): Int? =
    when (availability) {
        SeerrAvailability.PENDING -> R.string.seerr_request_badge_pending
        SeerrAvailability.PROCESSING -> R.string.seerr_request_badge_processing
        SeerrAvailability.PARTIALLY_AVAILABLE -> R.string.seerr_request_badge_partial
        SeerrAvailability.AVAILABLE -> R.string.seerr_request_badge_available
        SeerrAvailability.BLOCKLISTED,
        SeerrAvailability.UNKNOWN,
        SeerrAvailability.DELETED,
        null,
        -> null
    }
