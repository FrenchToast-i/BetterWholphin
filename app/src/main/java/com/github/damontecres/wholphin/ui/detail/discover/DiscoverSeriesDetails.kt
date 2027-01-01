package com.github.damontecres.wholphin.ui.detail.discover

import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.tv.material3.MaterialTheme
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.GlassPanel
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive

import android.content.res.Resources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.api.seerr.model.TvDetails
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.DiscoverRating
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.Trailer
import com.github.damontecres.wholphin.data.model.canRequestTv
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.services.SeerrUserConfig
import com.github.damontecres.wholphin.services.TrailerService
import com.github.damontecres.wholphin.services.containsWatchlist
import com.github.damontecres.wholphin.services.jellyfinId
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.cards.DiscoverItemCard
import com.github.damontecres.wholphin.ui.cards.DiscoverPersonRow
import com.github.damontecres.wholphin.ui.cards.ItemRow
import com.github.damontecres.wholphin.ui.components.DialogItem
import com.github.damontecres.wholphin.ui.components.DialogParams
import com.github.damontecres.wholphin.ui.components.DialogPopup
import com.github.damontecres.wholphin.ui.components.ErrorMessage
import com.github.damontecres.wholphin.ui.components.GenreText
import com.github.damontecres.wholphin.ui.components.HeaderUtils
import com.github.damontecres.wholphin.ui.components.LoadingPage
import com.github.damontecres.wholphin.ui.components.OverviewText
import com.github.damontecres.wholphin.ui.components.QuickDetailsText
import com.github.damontecres.wholphin.ui.components.TitleOrLogo
import com.github.damontecres.wholphin.ui.components.TmdbWatchlistViewModel
import com.github.damontecres.wholphin.ui.data.ItemDetailsDialog
import com.github.damontecres.wholphin.ui.data.ItemDetailsDialogInfo
import com.github.damontecres.wholphin.ui.formatDuration
import com.github.damontecres.wholphin.ui.letNotEmpty
import com.github.damontecres.wholphin.ui.listToDotString
import com.github.damontecres.wholphin.ui.nav.Destination
import androidx.compose.foundation.focusGroup
import com.github.damontecres.wholphin.ui.onFocusEnter
import com.github.damontecres.wholphin.ui.rememberInt
import com.github.damontecres.wholphin.ui.roundMinutes
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.DataLoadingState
import com.github.damontecres.wholphin.util.ExceptionHandler
import com.github.damontecres.wholphin.util.successValue
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import kotlin.time.Duration.Companion.minutes

@Composable
fun DiscoverSeriesDetails(
    preferences: UserPreferences,
    destination: Destination.DiscoveredItem,
    modifier: Modifier = Modifier,
    viewModel: DiscoverSeriesViewModel =
        hiltViewModel<DiscoverSeriesViewModel, DiscoverSeriesViewModel.Factory>(
            creationCallback = { it.create(destination.item) },
        ),
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    LifecycleResumeEffect(Unit) {
        viewModel.init()
        onPauseOrDispose { viewModel.stopStatusPolling() }
    }
    val state by viewModel.state.collectAsState()
    val requestEnabled by viewModel.requestEnabled.collectAsState()
    val request4kEnabled by viewModel.request4kEnabled.collectAsState()
    val streamConfigured by viewModel.streamConfigured.collectAsState()
    val watchlistViewModel: TmdbWatchlistViewModel = hiltViewModel()
    val watchlist by watchlistViewModel.items.collectAsState()

    var overviewDialog by remember { mutableStateOf<ItemDetailsDialogInfo?>(null) }
    var seasonDialog by remember { mutableStateOf<DialogParams?>(null) }
    var moreDialog by remember { mutableStateOf<DialogParams?>(null) }
    var showRequestSeasonDialog by remember { mutableStateOf(false) }
    var requestSeasonPreselect by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(state.episodeRequestSeason) {
        val seasonNumber = state.episodeRequestSeason
        if (seasonNumber != null) {
            requestSeasonPreselect = seasonNumber
            viewModel.requestOnClick()
            showRequestSeasonDialog = true
            viewModel.clearEpisodeRequest()
        }
    }

    when (val st = state.tvSeries) {
        is DataLoadingState.Error -> {
            ErrorMessage(st, modifier)
        }

        DataLoadingState.Loading,
        DataLoadingState.Pending,
        -> {
            LoadingPage(modifier)
        }

        is DataLoadingState.Success<TvDetails> -> {
            val item = st.data
            val userConfig by viewModel.userConfig.collectAsState(null)
            val tmdbItem = remember(item) { item.toTmdbItem() }
            // Stream the season the viewer asked for while the request is in flight.
            val preferredSeason =
                remember(state.seasons, state.availability) {
                    state.seasons
                        .firstOrNull {
                            it.availability == SeerrAvailability.PENDING ||
                                it.availability == SeerrAvailability.PROCESSING
                        }?.season
                        ?.seasonNumber
                }
            val streamItem = remember(item, preferredSeason) { item.toStreamTmdbItem(preferredSeason) }
            DiscoverSeriesDetailsContent(
                preferences = preferences,
                series = item,
                availability = state.availability,
                userConfig = userConfig,
                rating = state.rating,
                canCancel = state.canCancelRequest,
                streamOnClick =
                    if (streamConfigured && streamItem != null) {
                        { viewModel.stream(streamItem) }
                    } else {
                        null
                    },
                streaming = state.streaming,
                inWatchlist = watchlist.containsWatchlist(tmdbItem),
                onToggleWatchlist = { watchlistViewModel.toggle(tmdbItem) },
                seasons = state.seasons,
                selectedSeason = state.selectedSeason,
                episodeSeasons = state.episodeSeasons,
                streamingEpisode = state.streamingEpisode,
                streamConfigured = streamConfigured,
                canRequest = userConfig.canRequestTv,
                onSelectSeason = { viewModel.selectSeason(it) },
                onClickEpisode = { viewModel.onClickEpisode(it) },
                onStreamEpisode = { viewModel.streamEpisode(it) },
                onRetryEpisodes = { viewModel.retrySelectedSeason() },
                people = state.people,
                similar = state.similar,
                recommended = state.recommended,
                modifier = modifier,
                onClickItem = { index, item ->
                    viewModel.navigateTo(Destination.DiscoveredItem(item))
                },
                onClickPerson = {
                    viewModel.navigateTo(Destination.DiscoveredItem(it))
                },
                goToOnClick = {
                    viewModel.goTo(item.mediaInfo, BaseItemKind.SERIES)
                },
                overviewOnClick = {
                    overviewDialog =
                        ItemDetailsDialogInfo(
                            title = item.name ?: resources.getString(R.string.unknown),
                            overview = item.overview,
                            genres = item.genres?.mapNotNull { it.name }.orEmpty(),
                            files = listOf(),
                        )
                },
                trailerOnClick = {
                    TrailerService.onClick(context, it, viewModel::navigateTo)
                },
                trailers = state.trailers,
                requestOnClick = {
                    viewModel.requestOnClick()
                    showRequestSeasonDialog = true
                },
                cancelOnClick = {
                    item.id?.let { viewModel.cancelRequest(it) }
                },
                moreOnClick = {
                },
                onLongClickPerson = { _, _ -> },
                onLongClickSimilar = { _, _ -> },
            )
        }
    }
    overviewDialog?.let { info ->
        ItemDetailsDialog(
            info = info,
            showFilePath = false,
            onDismissRequest = { overviewDialog = null },
        )
    }
    seasonDialog?.let { params ->
        DialogPopup(
            showDialog = true,
            title = params.title,
            dialogItems = params.items,
            onDismissRequest = { seasonDialog = null },
        )
    }
    moreDialog?.let { params ->
        DialogPopup(
            showDialog = true,
            title = params.title,
            dialogItems = params.items,
            onDismissRequest = { moreDialog = null },
            dismissOnClick = true,
        )
    }
    if (showRequestSeasonDialog) {
        RequestSeasonsDialog(
            id = state.tvSeries.successValue?.id ?: -1,
            title = state.tvSeries.successValue?.name ?: "",
            seasons = state.seasons,
            seasons4k = state.seasons4k,
            initialSeason = requestSeasonPreselect,
            requestEnabled = requestEnabled,
            request4kEnabled = request4kEnabled,
            onSubmit = {
                showRequestSeasonDialog = false
                requestSeasonPreselect = null
                viewModel.request(it)
            },
            loading = state.profileLoading,
            data = state.requestData,
            onDismissRequest = {
                showRequestSeasonDialog = false
                requestSeasonPreselect = null
            },
        )
    }
}

private const val HEADER_ROW = 0
private const val SEASONS_ROW = HEADER_ROW + 1
private const val PEOPLE_ROW = SEASONS_ROW + 1
private const val EXTRAS_ROW = PEOPLE_ROW + 1
private const val SIMILAR_ROW = EXTRAS_ROW + 1
private const val RECOMMENDED_ROW = SIMILAR_ROW + 1

@Composable
fun DiscoverSeriesDetailsContent(
    preferences: UserPreferences,
    userConfig: SeerrUserConfig?,
    series: TvDetails,
    availability: SeerrAvailability,
    rating: DiscoverRating?,
    canCancel: Boolean,
    streamOnClick: (() -> Unit)?,
    streaming: Boolean,
    inWatchlist: Boolean,
    onToggleWatchlist: () -> Unit,
    seasons: List<RequestSeason>,
    selectedSeason: Int?,
    episodeSeasons: Map<Int, DiscoverEpisodeSeasonState>,
    streamingEpisode: Pair<Int, Int>?,
    streamConfigured: Boolean,
    canRequest: Boolean,
    onSelectSeason: (Int) -> Unit,
    onClickEpisode: (DiscoverEpisode) -> Unit,
    onStreamEpisode: (DiscoverEpisode) -> Unit,
    onRetryEpisodes: () -> Unit,
    similar: List<DiscoverItem>,
    recommended: List<DiscoverItem>,
    trailers: List<Trailer>,
    people: List<DiscoverItem>,
    requestOnClick: () -> Unit,
    cancelOnClick: () -> Unit,
    trailerOnClick: (Trailer) -> Unit,
    overviewOnClick: () -> Unit,
    goToOnClick: () -> Unit,
    moreOnClick: () -> Unit,
    onClickItem: (Int, DiscoverItem) -> Unit,
    onClickPerson: (DiscoverItem) -> Unit,
    onLongClickPerson: (Int, DiscoverItem) -> Unit,
    onLongClickSimilar: (Int, DiscoverItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val expressive = LocalMaterialExpressive.current
    val glass = LocalLiquidGlass.current
    val bringIntoViewRequester = remember { BringIntoViewRequester() }

    var position by rememberInt()
    val focusRequesters = remember { List(RECOMMENDED_ROW + 1) { FocusRequester() } }
    val playFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        focusRequesters.getOrNull(position)?.tryRequestFocus()
    }
    var moreDialog by remember { mutableStateOf<DialogParams?>(null) }

    Box(
        modifier = modifier,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize(),
        ) {
            LazyColumn(
                contentPadding =
                    PaddingValues(
                        start = if (expressive) 16.dp else 0.dp,
                        end = if (expressive) 16.dp else 0.dp,
                        bottom = 80.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(0.dp),
                modifier = Modifier,
            ) {
                item {
                    val headerAndActions: @Composable () -> Unit = {
                        DiscoverSeriesDetailsHeader(
                            series = series,
                            rating = rating,
                            overviewOnClick = overviewOnClick,
                            showLogo = preferences.appPreferences.interfacePreferences.showLogos,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        top = if (expressive || glass) 0.dp else HeaderUtils.topPadding,
                                        bottom = if (expressive) 8.dp else if (glass) 12.dp else 16.dp,
                                    ),
                        )
                        ExpandableDiscoverButtons(
                            availability = availability,
                            requestOnClick = requestOnClick,
                            pendingOnClick = requestOnClick,
                            cancelOnClick = cancelOnClick,
                            moreOnClick = moreOnClick,
                            goToOnClick = goToOnClick,
                            streamOnClick = streamOnClick,
                            streaming = streaming,
                            inWatchlist = inWatchlist,
                            onToggleWatchlist = onToggleWatchlist,
                            buttonOnFocusChanged = {
                                if (it.isFocused) {
                                    position = HEADER_ROW
                                }
                            },
                            canRequest = userConfig.canRequestTv,
                            canCancel = canCancel,
                            trailers = trailers,
                            trailerOnClick = trailerOnClick,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = if (expressive || glass) 0.dp else 16.dp)
                                    .focusGroup()
                                    .onFocusEnter {
                                        scope.launch(ExceptionHandler()) {
                                            bringIntoViewRequester.bringIntoView()
                                        }
                                    }.focusRequester(focusRequesters[HEADER_ROW]),
                        )
                    }
                    if (glass) {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = GlassTokens.screenInset, vertical = 4.dp)
                                    .bringIntoViewRequester(bringIntoViewRequester),
                        ) {
                            GlassPanel(
                                modifier = Modifier.fillMaxWidth(0.66f),
                                scrim = 1f,
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(0.dp),
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                                ) {
                                    headerAndActions()
                                }
                            }
                        }
                    } else {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(0.dp),
                            modifier =
                                Modifier
                                    .fillMaxWidth(if (expressive) 0.66f else 1f)
                                    .then(
                                        if (expressive) {
                                            Modifier
                                                .clip(ExpressiveTokens.panelShape)
                                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f))
                                                .padding(horizontal = 20.dp, vertical = 18.dp)
                                        } else {
                                            Modifier
                                        },
                                    ).bringIntoViewRequester(bringIntoViewRequester),
                        ) {
                            headerAndActions()
                        }
                    }
                }
                if (seasons.isNotEmpty()) {
                    val sectionPadding = if (glass) GlassTokens.screenInset + 20.dp else 16.dp
                    item(key = "seasons") {
                        DiscoverSeasonsRow(
                            seasons = seasons,
                            selectedSeason = selectedSeason,
                            onSelectSeason = onSelectSeason,
                            modifier = Modifier.padding(horizontal = sectionPadding, vertical = 8.dp),
                        )
                    }
                    val seasonNumber = selectedSeason
                    val seasonState = seasonNumber?.let { episodeSeasons[it] }
                    val seasonRequest = seasons.firstOrNull { it.season.seasonNumber == seasonNumber }
                    val seasonInFlight =
                        seasons.any {
                            it.season.seasonNumber == seasonNumber &&
                                (
                                    it.availability == SeerrAvailability.PENDING ||
                                        it.availability == SeerrAvailability.PROCESSING
                                )
                        }
                    if (seasonNumber != null) {
                        val rowModifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = sectionPadding, vertical = 2.dp)
                        when {
                            seasonState == null || seasonState.loading -> {
                                item(key = "episodes_loading_$seasonNumber") {
                                    DiscoverEpisodeStatusRow(
                                        text = stringResource(R.string.loading),
                                        modifier = rowModifier,
                                    )
                                }
                            }

                            seasonState.error -> {
                                item(key = "episodes_error_$seasonNumber") {
                                    DiscoverEpisodeStatusRow(
                                        text = stringResource(R.string.discover_episodes_error),
                                        onRetry = onRetryEpisodes,
                                        modifier = rowModifier,
                                    )
                                }
                            }

                            seasonState.episodes.isEmpty() -> {
                                item(key = "episodes_empty_$seasonNumber") {
                                    DiscoverEpisodeStatusRow(
                                        text = stringResource(R.string.discover_no_episodes),
                                        modifier = rowModifier,
                                    )
                                }
                            }

                            else -> {
                                items(
                                    items = seasonState.episodes,
                                    key = { "episode_${it.seasonNumber}_${it.episodeNumber}" },
                                ) { episode ->
                                    val inLibrary =
                                        seasonState.libraryEpisodes.containsKey(episode.episodeNumber)
                                    val streaming =
                                        streamingEpisode == episode.seasonNumber to episode.episodeNumber
                                    DiscoverEpisodeRow(
                                        episode = episode,
                                        availableInLibrary = inLibrary,
                                        status =
                                            discoverEpisodeStatus(
                                                inLibrary = inLibrary,
                                                requestStatus = seasonRequest?.status,
                                                availability = seasonRequest?.availability,
                                            ),
                                        streamConfigured = streamConfigured,
                                        streaming = streaming,
                                        canRequest = canRequest,
                                        streamInFlight = seasonInFlight,
                                        onClick = { onClickEpisode(episode) },
                                        onStreamClick = { onStreamEpisode(episode) },
                                        modifier =
                                            rowModifier.then(
                                                if (streaming) Modifier.alpha(0.6f) else Modifier,
                                            ),
                                    )
                                }
                            }
                        }
                    }
                }
                if (people.isNotEmpty()) {
                    item {
                        DiscoverPersonRow(
                            people = people,
                            onClick = {
                                position = PEOPLE_ROW
                                onClickPerson.invoke(it)
                            },
                            onLongClick = { index, person ->
                                position = PEOPLE_ROW
                                onLongClickPerson.invoke(index, person)
                            },
                            modifier = Modifier.focusRequester(focusRequesters[PEOPLE_ROW]),
                        )
                    }
                }
                if (similar.isNotEmpty()) {
                    item {
                        ItemRow(
                            title = stringResource(R.string.more_like_this),
                            items = similar,
                            onClickItem = { index, item ->
                                position = SIMILAR_ROW
                                onClickItem.invoke(index, item)
                            },
                            onLongClickItem = { index, similar ->
                                position = SIMILAR_ROW
                                onLongClickSimilar.invoke(index, similar)
                            },
                            cardContent = { index, item, mod, onClick, onLongClick ->
                                DiscoverItemCard(
                                    item = item,
                                    onClick = onClick,
                                    onLongClick = onLongClick,
                                    showOverlay = true,
                                    modifier = mod,
                                )
                            },
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequesters[SIMILAR_ROW]),
                        )
                    }
                }
                if (recommended.isNotEmpty()) {
                    item {
                        ItemRow(
                            title = stringResource(R.string.recommended),
                            items = recommended,
                            onClickItem = { index, item ->
                                position = RECOMMENDED_ROW
                                onClickItem.invoke(index, item)
                            },
                            onLongClickItem = { index, similar ->
                                position = RECOMMENDED_ROW
                                onLongClickSimilar.invoke(index, similar)
                            },
                            cardContent = { index, item, mod, onClick, onLongClick ->
                                DiscoverItemCard(
                                    item = item,
                                    onClick = onClick,
                                    onLongClick = onLongClick,
                                    showOverlay = true,
                                    modifier = mod,
                                )
                            },
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequesters[RECOMMENDED_ROW]),
                        )
                    }
                }
            }
        }
    }
    moreDialog?.let { params ->
        DialogPopup(
            showDialog = true,
            title = params.title,
            dialogItems = params.items,
            onDismissRequest = { moreDialog = null },
            dismissOnClick = true,
        )
    }
}

@Composable
fun DiscoverSeriesDetailsHeader(
    series: TvDetails,
    rating: DiscoverRating?,
    overviewOnClick: () -> Unit,
    showLogo: Boolean,
    modifier: Modifier = Modifier,
) {
    val imageUrlService = LocalImageUrlService.current
    val logoImageUrl =
        remember(series) {
            series.mediaInfo?.jellyfinId?.let {
                imageUrlService.getItemImageUrl(it, ImageType.LOGO)
            }
        }
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier,
    ) {
        TitleOrLogo(
            title = series.name,
            logoImageUrl = logoImageUrl,
            showLogo = showLogo,
            modifier =
                Modifier
                    .fillMaxWidth(.75f)
                    .padding(start = HeaderUtils.startPadding),
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxWidth(.60f),
        ) {
            val resources = LocalResources.current
            val details =
                remember(series, rating, resources) {
                    buildList {
                        series.firstAirDate?.let(::add)
                        series.episodeRunTime
                            ?.average()
                            ?.takeIf { !it.isNaN() && it > 0 }
                            ?.minutes
                            ?.roundMinutes
                            ?.let { add(resources.formatDuration(it)) }
                        // TODO
                    }.let {
                        listToDotString(
                            it,
                            rating?.audienceRating,
                            rating?.criticRating?.toFloat(),
                        )
                    }
                }

            QuickDetailsText(details, Modifier.padding(start = HeaderUtils.startPadding))
            series.genres?.mapNotNull { it.name }?.letNotEmpty {
                GenreText(it, Modifier.padding(start = HeaderUtils.startPadding, bottom = 4.dp))
            }
            series.overview?.let { overview ->
                OverviewText(
                    overview = overview,
                    maxLines = 3,
                    onClick = overviewOnClick,
                    textBoxHeight = Dp.Unspecified,
                )
            }
        }
    }
}

fun buildDialogForSeason(
    resources: Resources,
    s: BaseItem,
    onClickItem: (BaseItem) -> Unit,
    markPlayed: (Boolean) -> Unit,
    onClickPlay: (Boolean) -> Unit,
): DialogParams {
    val items =
        buildList {
            add(
                DialogItem(resources.getString(R.string.go_to), Icons.Default.PlayArrow) {
                    onClickItem.invoke(s)
                },
            )
            if (s.data.userData?.played == true) {
                add(
                    DialogItem(resources.getString(R.string.mark_unwatched), R.string.fa_eye) {
                        markPlayed.invoke(false)
                    },
                )
            } else {
                add(
                    DialogItem(resources.getString(R.string.mark_watched), R.string.fa_eye_slash) {
                        markPlayed.invoke(true)
                    },
                )
            }
            add(
                DialogItem(
                    resources.getString(R.string.play),
                    Icons.Default.PlayArrow,
                ) {
                    onClickPlay.invoke(false)
                },
            )
            add(
                DialogItem(
                    resources.getString(R.string.shuffle),
                    R.string.fa_shuffle,
                ) {
                    onClickPlay.invoke(true)
                },
            )
        }
    return DialogParams(
        title = s.name ?: resources.getString(R.string.tv_season),
        fromLongClick = true,
        items = items,
    )
}
