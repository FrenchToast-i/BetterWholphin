package com.github.damontecres.wholphin.ui.detail.series

import com.github.damontecres.wholphin.ui.components.ConfirmDeleteDialog
import androidx.tv.material3.Text
import androidx.tv.material3.Icon
import com.github.damontecres.wholphin.ui.components.Button
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.expressiveEnter

import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.expressiveEffectsSpec
import com.github.damontecres.wholphin.ui.theme.expressiveSpatialSpec
import android.content.res.Resources
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.tv.material3.MaterialTheme
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.ExtrasItem
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.Person
import com.github.damontecres.wholphin.data.model.Trailer
import com.github.damontecres.wholphin.data.model.studioNames
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.services.TrailerService
import com.github.damontecres.wholphin.ui.Cards
import com.github.damontecres.wholphin.ui.RequestOrRestoreFocus
import com.github.damontecres.wholphin.ui.cards.ExtrasRow
import com.github.damontecres.wholphin.ui.cards.ItemRow
import com.github.damontecres.wholphin.ui.cards.PersonRow
import com.github.damontecres.wholphin.ui.cards.SeasonCard
import com.github.damontecres.wholphin.ui.components.ConfirmDialog
import com.github.damontecres.wholphin.ui.components.ContextMenu
import com.github.damontecres.wholphin.ui.components.ContextMenuActions
import com.github.damontecres.wholphin.ui.components.ContextMenuDialog
import com.github.damontecres.wholphin.ui.components.DeleteButton
import com.github.damontecres.wholphin.ui.components.DialogItem
import com.github.damontecres.wholphin.ui.components.DialogParams
import com.github.damontecres.wholphin.ui.components.ErrorMessage
import com.github.damontecres.wholphin.ui.components.ExpandableFaButton
import com.github.damontecres.wholphin.ui.components.ExpandablePlayButton
import com.github.damontecres.wholphin.ui.components.GenreText
import com.github.damontecres.wholphin.ui.components.HeaderUtils
import com.github.damontecres.wholphin.ui.components.LoadingPage
import com.github.damontecres.wholphin.ui.components.Optional
import com.github.damontecres.wholphin.ui.components.OverviewText
import com.github.damontecres.wholphin.ui.components.PersonContextActions
import com.github.damontecres.wholphin.ui.components.QuickDetails
import com.github.damontecres.wholphin.ui.components.TitleOrLogo
import com.github.damontecres.wholphin.ui.components.TrailerButton
import com.github.damontecres.wholphin.ui.data.AddPlaylistViewModel
import com.github.damontecres.wholphin.ui.data.ItemDetailsDialog
import com.github.damontecres.wholphin.ui.data.ItemDetailsDialogInfo
import com.github.damontecres.wholphin.ui.detail.PhoneDetailHeader
import com.github.damontecres.wholphin.ui.detail.PlaylistDialog
import com.github.damontecres.wholphin.ui.components.PhoneActionItem
import com.github.damontecres.wholphin.ui.components.PhoneDetailActionBar
import com.github.damontecres.wholphin.ui.discover.DiscoverRow
import com.github.damontecres.wholphin.ui.discover.DiscoverRowData
import com.github.damontecres.wholphin.ui.letNotEmpty
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.onFocusEnter
import com.github.damontecres.wholphin.ui.rememberInt
import com.github.damontecres.wholphin.ui.theme.GlassPanel
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.FontAwesome
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.util.ResStringProvider
import com.github.damontecres.wholphin.util.DataLoadingState
import com.github.damontecres.wholphin.util.DiscoverRequestType
import com.github.damontecres.wholphin.util.ExceptionHandler
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.serializer.toUUID
import java.util.UUID
import kotlin.time.Duration
import com.github.damontecres.wholphin.ui.components.isPhoneLayout

@Composable
fun SeriesDetails(
    preferences: UserPreferences,
    destination: Destination.MediaItem,
    modifier: Modifier = Modifier,
    viewModel: SeriesViewModel =
        hiltViewModel<SeriesViewModel, SeriesViewModel.Factory>(
            creationCallback = {
                it.create(destination.itemId, null, SeriesPageType.DETAILS)
            },
        ),
    playlistViewModel: AddPlaylistViewModel = hiltViewModel(),
) {
    val context = LocalContext.current

    val state by viewModel.state.collectAsState()
    val playlistState by playlistViewModel.playlistState.collectAsState()

    var overviewDialog by remember { mutableStateOf<ItemDetailsDialogInfo?>(null) }
    var showContextMenu by remember { mutableStateOf<ContextMenu?>(null) }

    var showWatchConfirmation by remember { mutableStateOf(false) }
    var showPlaylistDialog by remember { mutableStateOf<Optional<UUID>>(Optional.absent()) }

    val contextActions =
        remember {
            ContextMenuActions(
                navigateTo = viewModel::navigateTo,
                onClickWatch = { itemId, watched ->
                    if (itemId == destination.itemId) {
                        // Confirm if marking whole series
                        showWatchConfirmation = true
                    } else {
                        viewModel.setWatched(itemId, watched, null)
                    }
                },
                onClickFavorite = { itemId, favorite ->
                    viewModel.setFavorite(itemId, favorite, null)
                },
                onClickAddPlaylist = { itemId ->
                    playlistViewModel.loadPlaylists()
                    showPlaylistDialog = Optional.present(itemId)
                },
                onSendMediaInfo = viewModel.serverReportService::sendMediaReportFor,
                onDeleteItem = viewModel::deleteItem,
                onChooseVersion = { item, source ->
                    viewModel.savePlayVersion(
                        item,
                        source.id!!.toUUID(),
                    )
                },
                onChooseTracks = { result ->
                    viewModel.saveTrackSelection(
                        result.item,
                        result.itemPlayback,
                        result.trackIndex,
                        result.streamType,
                    )
                },
                onShowOverview = { overviewDialog = ItemDetailsDialogInfo(it) },
                onClearChosenStreams = {},
            )
        }

    LifecycleResumeEffect(destination.itemId) {
        viewModel.refresh()

        onPauseOrDispose {
            viewModel.release()
        }
    }

    when (val st = state.series) {
        is DataLoadingState.Error -> {
            ErrorMessage(st, modifier)
        }

        DataLoadingState.Loading,
        DataLoadingState.Pending,
        -> {
            LoadingPage(modifier)
        }

        is DataLoadingState.Success<BaseItem> -> {
            LifecycleResumeEffect(destination.itemId) {
                viewModel.onResumePage()

                onPauseOrDispose {}
            }
            val series = st.data
            val played = series.data.userData?.played ?: false
            SeriesDetailsContent(
                preferences = preferences,
                series = series,
                seasons = state.seasons,
                trailers = state.trailers,
                extras = state.extras,
                people = state.people,
                similar = state.similar,
                played = played,
                favorite = series.data.userData?.isFavorite ?: false,
                canDelete = state.canDeleteSeries,
                onBack = viewModel::goBack,
                modifier = modifier,
                onClickItem = { index, item ->
                    viewModel.navigateTo(item.destination())
                },
                onClickPerson = {
                    viewModel.navigateTo(
                        Destination.MediaItem(
                            it.id,
                            BaseItemKind.PERSON,
                        ),
                    )
                },
                onLongClickItem = { index, season ->
                    showContextMenu =
                        ContextMenu.ForBaseItem(
                            fromLongClick = true,
                            item = season,
                            chosenStreams = null,
                            showGoTo = true,
                            showStreamChoices = false,
                            canDelete = viewModel.canDelete(season, preferences.appPreferences),
                            canRemoveContinueWatching = false,
                            canRemoveNextUp = false,
                            actions = contextActions,
                        )
                },
                overviewOnClick = {
                    overviewDialog = ItemDetailsDialogInfo(series)
                },
                playOnClick = { shuffle ->
                    if (shuffle) {
                        viewModel.navigateTo(
                            Destination.PlaybackList(
                                itemId = series.id,
                                shuffle = true,
                            ),
                        )
                    } else {
                        viewModel.playNextUp()
                    }
                },
                watchOnClick = { showWatchConfirmation = true },
                favoriteOnClick = {
                    val favorite = series.data.userData?.isFavorite ?: false
                    viewModel.setFavorite(series.id, !favorite, null)
                },
                trailerOnClick = {
                    TrailerService.onClick(context, it, viewModel::navigateTo)
                },
                onClickExtra = { _, extra ->
                    viewModel.navigateTo(extra.destination)
                },
                discoverSeries = state.discoverSeries,
                onClickDiscoverSeries = {
                    state.discoverSeries?.let {
                        viewModel.navigateTo(Destination.DiscoveredItem(it))
                    }
                },
                discovered = state.discovered,
                onClickDiscover = { index, item ->
                    viewModel.navigateTo(item.destination)
                },
                onShowContextMenu = {
                    showContextMenu = it
                },
                actions = contextActions,
            )
            if (showWatchConfirmation) {
                ConfirmDialog(
                    title = series.name ?: "",
                    body =
                        stringResource(if (played) R.string.mark_entire_series_as_unplayed else R.string.mark_entire_series_as_played),
                    onCancel = {
                        showWatchConfirmation = false
                    },
                    onConfirm = {
                        viewModel.setWatchedSeries(!played)
                        showWatchConfirmation = false
                    },
                )
            }
        }
    }
    showContextMenu?.let { contextMenu ->
        ContextMenuDialog(
            onDismissRequest = { showContextMenu = null },
            getMediaSource = viewModel.streamChoiceService::chooseSource,
            contextMenu = contextMenu,
            preferredSubtitleLanguage = null,
        )
    }
    overviewDialog?.let { info ->
        ItemDetailsDialog(
            info = info,
            showFilePath = false,
            onDismissRequest = { overviewDialog = null },
        )
    }
    showPlaylistDialog.compose { itemId ->
        PlaylistDialog(
            title = stringResource(R.string.add_to_playlist),
            state = playlistState,
            onDismissRequest = { showPlaylistDialog.makeAbsent() },
            onClick = {
                playlistViewModel.addToPlaylist(it.id, itemId)
                showPlaylistDialog.makeAbsent()
            },
            createEnabled = true,
            onCreatePlaylist = {
                playlistViewModel.createPlaylistAndAddItem(it, itemId)
                showPlaylistDialog.makeAbsent()
            },
            onSearch = playlistViewModel::loadPlaylists,
            elevation = 3.dp,
        )
    }
}

private const val HEADER_ROW = 0
private const val SEASONS_ROW = HEADER_ROW + 1
private const val PEOPLE_ROW = SEASONS_ROW + 1
private const val TRAILER_ROW = PEOPLE_ROW + 1
private const val EXTRAS_ROW = TRAILER_ROW + 1
private const val SIMILAR_ROW = EXTRAS_ROW + 1
private const val DISCOVER_ROW = SIMILAR_ROW + 1

@Composable
fun SeriesDetailsContent(
    preferences: UserPreferences,
    series: BaseItem,
    seasons: List<BaseItem?>,
    similar: List<BaseItem>,
    trailers: List<Trailer>,
    extras: List<ExtrasItem>,
    people: List<Person>,
    discovered: List<DiscoverItem>,
    played: Boolean,
    favorite: Boolean,
    canDelete: Boolean,
    onClickItem: (Int, BaseItem) -> Unit,
    onClickPerson: (Person) -> Unit,
    onLongClickItem: (Int, BaseItem) -> Unit,
    overviewOnClick: () -> Unit,
    playOnClick: (Boolean) -> Unit,
    watchOnClick: () -> Unit,
    favoriteOnClick: () -> Unit,
    trailerOnClick: (Trailer) -> Unit,
    onClickExtra: (Int, ExtrasItem) -> Unit,
    onShowContextMenu: (ContextMenu) -> Unit,
    actions: ContextMenuActions,
    onClickDiscover: (Int, DiscoverItem) -> Unit,
    discoverSeries: DiscoverItem?,
    onClickDiscoverSeries: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bringIntoViewRequester = remember { BringIntoViewRequester() }

    var position by rememberInt()
    val focusRequesters = remember { List(DISCOVER_ROW + 1) { FocusRequester() } }
    val playFocusRequester = remember { FocusRequester() }
    RequestOrRestoreFocus(focusRequesters.getOrNull(position))

    Box(
        modifier = modifier,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize(),
        ) {
            LazyColumn(
                contentPadding = PaddingValues(
                    start = if (isPhoneLayout()) 4.dp else 0.dp,
                    end = if (isPhoneLayout()) 4.dp else 0.dp,
                    bottom = 80.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier,
            ) {
                item {
                    if (isPhoneLayout()) {
                        val contextActions = actions
                        var showPhoneTrailer by remember { mutableStateOf(false) }
                        var showPhoneDelete by remember { mutableStateOf(false) }
                        PhoneDetailHeader(
                            item = series,
                            title = series.title ?: series.name ?: "",
                            onBack = onBack,
                            meta = {
                                QuickDetails(
                                    details = series.ui.quickDetails,
                                    timeRemaining = null,
                                    oneLine = true,
                                    maxLines = 2,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                )
                            },
                            extra = {
                                series.data.studios?.let {
                                    val studios = remember { series.studioNames }
                                    GenreText(
                                        studios,
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                                    )
                                }
                                series.data.genres?.letNotEmpty {
                                    GenreText(
                                        it,
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                                    )
                                }
                            },
                            actions = {
                                val overflowActions =
                                    buildList {
                                        if (trailers.isNotEmpty()) {
                                            add(
                                                PhoneActionItem(
                                                    label = stringResource(R.string.trailers_title),
                                                    onClick = {
                                                        if (trailers.size == 1) {
                                                            trailerOnClick.invoke(trailers.first())
                                                        } else {
                                                            showPhoneTrailer = true
                                                        }
                                                    },
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.fa_film),
                                                        fontFamily = FontAwesome,
                                                        fontSize = 18.sp,
                                                    )
                                                },
                                            )
                                        }
                                        if (canDelete) {
                                            add(
                                                PhoneActionItem(
                                                    label = stringResource(R.string.delete),
                                                    destructive = true,
                                                    onClick = { showPhoneDelete = true },
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Delete,
                                                        contentDescription = null,
                                                        tint = Color.Red.copy(alpha = 0.9f),
                                                        modifier = Modifier.size(20.dp),
                                                    )
                                                },
                                            )
                                        }
                                        if (discoverSeries != null) {
                                            add(
                                                PhoneActionItem(
                                                    label = stringResource(R.string.discover),
                                                    onClick = onClickDiscoverSeries,
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.fa_magnifying_glass_plus),
                                                        fontFamily = FontAwesome,
                                                        fontSize = 18.sp,
                                                    )
                                                },
                                            )
                                        }
                                    }
                                val rowActions =
                                    buildList {
                                        add(
                                            PhoneActionItem(
                                                label = stringResource(R.string.shuffle),
                                                onClick = {
                                                    position = HEADER_ROW
                                                    playOnClick.invoke(true)
                                                },
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.fa_shuffle),
                                                    fontFamily = FontAwesome,
                                                    fontSize = 18.sp,
                                                )
                                            },
                                        )
                                        add(
                                            PhoneActionItem(
                                                label = stringResource(if (played) R.string.mark_unwatched else R.string.mark_watched),
                                                onClick = watchOnClick,
                                            ) {
                                                Text(
                                                    text = stringResource(if (played) R.string.fa_eye else R.string.fa_eye_slash),
                                                    fontFamily = FontAwesome,
                                                    fontSize = 18.sp,
                                                )
                                            },
                                        )
                                        add(
                                            PhoneActionItem(
                                                label = stringResource(if (favorite) R.string.remove_favorite else R.string.add_favorite),
                                                onClick = favoriteOnClick,
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.fa_heart),
                                                    fontFamily = FontAwesome,
                                                    fontSize = 18.sp,
                                                    color = if (favorite) Color.Red else Color.White,
                                                )
                                            },
                                        )
                                    }
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .focusRequester(focusRequesters[HEADER_ROW])
                                            .focusRestorer(playFocusRequester)
                                            .focusGroup()
                                            .onFocusEnter {
                                                scope.launch(ExceptionHandler()) {
                                                    bringIntoViewRequester.bringIntoView()
                                                }
                                            },
                                ) {
                                    PhoneDetailActionBar(
                                        primaryLabel = stringResource(R.string.play),
                                        onPrimaryClick = {
                                            position = HEADER_ROW
                                            playOnClick.invoke(false)
                                        },
                                        primaryModifier = Modifier.focusRequester(playFocusRequester),
                                        rowActions = rowActions,
                                        overflowActions = overflowActions,
                                        onMoreOptions = {
                                            onShowContextMenu(
                                                ContextMenu.ForBaseItem(
                                                    fromLongClick = false,
                                                    item = series,
                                                    chosenStreams = null,
                                                    showGoTo = false,
                                                    showStreamChoices = false,
                                                    canDelete = canDelete,
                                                    canRemoveContinueWatching = false,
                                                    canRemoveNextUp = false,
                                                    actions = contextActions,
                                                ),
                                            )
                                        },
                                        playOnTvItemId = series.id.toString(),
                                        playOnTvPositionMs = 0L,
                                    )
                                }
                            },
                            overview = series.data.overview,
                            overviewOnClick = overviewOnClick,
                        )
                        if (showPhoneTrailer) {
                            com.github.damontecres.wholphin.ui.components.TrailerDialog(
                                onDismissRequest = { showPhoneTrailer = false },
                                trailers = trailers,
                                onClick = trailerOnClick,
                            )
                        }
                        if (showPhoneDelete) {
                            ConfirmDeleteDialog(
                                itemTitle = series.title ?: "",
                                onCancel = { showPhoneDelete = false },
                                onConfirm = {
                                    position = HEADER_ROW
                                    actions.onDeleteItem.invoke(series)
                                    showPhoneDelete = false
                                },
                            )
                        }
                        return@item
                    }
                    val glass = LocalLiquidGlass.current
                    val headerContent: @Composable () -> Unit = {
                        SeriesDetailsHeader(
                        series = series,
                        showLogo = preferences.appPreferences.interfacePreferences.showLogos,
                        overviewOnClick = overviewOnClick,
                        bringIntoViewRequester = bringIntoViewRequester,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .bringIntoViewRequester(bringIntoViewRequester)
                                .padding(
                                    top = if (glass) 0.dp else HeaderUtils.topPadding,
                                    bottom = 16.dp,
                                ),
                    )
                    if (isPhoneLayout()) {
                        var showPhoneTrailer by remember { mutableStateOf(false) }
                        var showPhoneDelete by remember { mutableStateOf(false) }
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(start = HeaderUtils.startPadding)
                                    .focusRequester(focusRequesters[HEADER_ROW])
                                    .focusRestorer(playFocusRequester)
                                    .focusGroup()
                                    .onFocusEnter {
                                        scope.launch(ExceptionHandler()) {
                                            bringIntoViewRequester.bringIntoView()
                                        }
                                    }.padding(bottom = 16.dp),
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Box(Modifier.weight(1f)) {
                                    Button(
                                        onClick = {
                                            position = HEADER_ROW
                                            playOnClick.invoke(false)
                                        },
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .focusRequester(playFocusRequester),
                                        glassProminent = LocalLiquidGlass.current,
                                        glassFilled = !LocalLiquidGlass.current,
                                        contentHeight = 48.dp,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PlayArrow,
                                                contentDescription = null,
                                                modifier = Modifier.size(22.dp),
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = stringResource(R.string.play),
                                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp),
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                                Box(Modifier.weight(1f)) {
                                    com.github.damontecres.wholphin.ui.phone.PhonePlayOnTvAction(
                                        itemId = series.id.toString(),
                                        positionMs = 0L,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                com.github.damontecres.wholphin.ui.components.PhoneIconActionButton(
                                    contentDescription = stringResource(R.string.shuffle),
                                    onClick = {
                                        position = HEADER_ROW
                                        playOnClick.invoke(true)
                                    },
                                ) {
                                    Text(
                                        text = stringResource(R.string.fa_shuffle),
                                        fontFamily = FontAwesome,
                                        fontSize = 20.sp,
                                    )
                                }
                                com.github.damontecres.wholphin.ui.components.PhoneIconActionButton(
                                    contentDescription =
                                        stringResource(if (played) R.string.mark_unwatched else R.string.mark_watched),
                                    onClick = watchOnClick,
                                ) {
                                    Text(
                                        text = stringResource(if (played) R.string.fa_eye else R.string.fa_eye_slash),
                                        fontFamily = FontAwesome,
                                        fontSize = 20.sp,
                                    )
                                }
                                com.github.damontecres.wholphin.ui.components.PhoneIconActionButton(
                                    contentDescription =
                                        stringResource(if (favorite) R.string.remove_favorite else R.string.add_favorite),
                                    onClick = favoriteOnClick,
                                ) {
                                    Text(
                                        text = stringResource(R.string.fa_heart),
                                        fontFamily = FontAwesome,
                                        fontSize = 20.sp,
                                        color = if (favorite) Color.Red else Color.White,
                                    )
                                }
                                if (trailers != null) {
                                    com.github.damontecres.wholphin.ui.components.PhoneIconActionButton(
                                        contentDescription = stringResource(R.string.trailers_title),
                                        onClick = {
                                            if (trailers.size == 1) {
                                                trailerOnClick.invoke(trailers.first())
                                            } else {
                                                showPhoneTrailer = true
                                            }
                                        },
                                    ) {
                                        Text(
                                            text = stringResource(R.string.fa_film),
                                            fontFamily = FontAwesome,
                                            fontSize = 20.sp,
                                        )
                                    }
                                }
                                if (canDelete) {
                                    com.github.damontecres.wholphin.ui.components.PhoneIconActionButton(
                                        contentDescription = stringResource(R.string.delete),
                                        onClick = { showPhoneDelete = true },
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = null,
                                            tint = Color.Red.copy(alpha = 0.9f),
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                }
                                if (discoverSeries != null) {
                                    com.github.damontecres.wholphin.ui.components.PhoneIconActionButton(
                                        contentDescription = stringResource(R.string.discover),
                                        onClick = onClickDiscoverSeries,
                                    ) {
                                        Text(
                                            text = stringResource(R.string.fa_magnifying_glass_plus),
                                            fontFamily = FontAwesome,
                                            fontSize = 20.sp,
                                        )
                                    }
                                }
                            }
                        }
                        if (showPhoneTrailer) {
                            com.github.damontecres.wholphin.ui.components.TrailerDialog(
                                onDismissRequest = { showPhoneTrailer = false },
                                trailers = trailers.orEmpty(),
                                onClick = trailerOnClick,
                            )
                        }
                        if (showPhoneDelete) {
                            ConfirmDeleteDialog(
                                itemTitle = series.title ?: "",
                                onCancel = { showPhoneDelete = false },
                                onConfirm = {
                                    position = HEADER_ROW
                                    actions.onDeleteItem.invoke(series)
                                    showPhoneDelete = false
                                },
                            )
                        }
                    } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        modifier =
                            Modifier
                                .padding(start = HeaderUtils.startPadding)
                                .focusRequester(focusRequesters[HEADER_ROW])
                                .focusRestorer(playFocusRequester)
                                .focusGroup()
                                .onFocusEnter {
                                    scope.launch(ExceptionHandler()) {
                                        bringIntoViewRequester.bringIntoView()
                                    }
                                }.padding(bottom = 16.dp),
                    ) {
                        ExpandablePlayButton(
                            title = R.string.play,
                            resume = Duration.ZERO,
                            icon = Icons.Default.PlayArrow,
                            onClick = {
                                position = HEADER_ROW
                                playOnClick.invoke(false)
                            },
                            modifier = Modifier.focusRequester(playFocusRequester),
                        )
                        ExpandableFaButton(
                            title = R.string.shuffle,
                            iconStringRes = R.string.fa_shuffle,
                            onClick = {
                                position = HEADER_ROW
                                playOnClick.invoke(true)
                            },
                        )
                        com.github.damontecres.wholphin.ui.phone.PhonePlayOnTvAction(
                            itemId = series.id.toString(),
                            positionMs = 0L,
                        )
                        ExpandableFaButton(
                            title = if (played) R.string.mark_unwatched else R.string.mark_watched,
                            iconStringRes = if (played) R.string.fa_eye else R.string.fa_eye_slash,
                            onClick = watchOnClick,
                        )
                        ExpandableFaButton(
                            title = if (favorite) R.string.remove_favorite else R.string.add_favorite,
                            iconStringRes = R.string.fa_heart,
                            onClick = favoriteOnClick,
                            iconColor = if (favorite) Color.Red else Color.Unspecified,
                        )
                        TrailerButton(
                            trailers = trailers,
                            trailerOnClick = trailerOnClick,
                        )
                        if (canDelete) {
                            DeleteButton(
                                title = series.title ?: "",
                                onConfirmDelete = {
                                    position = HEADER_ROW
                                    actions.onDeleteItem.invoke(series)
                                },
                            )
                        }
                        val expressiveDiscover = LocalMaterialExpressive.current
                        AnimatedVisibility(
                            visible = discoverSeries != null,
                            enter =
                                if (expressiveDiscover) {
                                    fadeIn(animationSpec = expressiveEffectsSpec()) +
                                        androidx.compose.animation.scaleIn(
                                            animationSpec = expressiveSpatialSpec(),
                                            initialScale = 0.9f,
                                        )
                                } else {
                                    fadeIn()
                                },
                            exit =
                                if (expressiveDiscover) {
                                    fadeOut(animationSpec = expressiveEffectsSpec()) +
                                        androidx.compose.animation.scaleOut(
                                            animationSpec = expressiveSpatialSpec(),
                                            targetScale = 0.9f,
                                        )
                                } else {
                                    fadeOut()
                                },
                        ) {
                            ExpandableFaButton(
                                title = R.string.discover,
                                iconStringRes = R.string.fa_magnifying_glass_plus,
                                onClick = onClickDiscoverSeries,
                            )
                        }
                    }
                    }
                    }
                    if (glass) {
                        // Same material as the home hero and the movie page: the series copy
                        // lives on one pane of clear glass, not on bare artwork.
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = GlassTokens.screenInset, vertical = 4.dp),
                        ) {
                            GlassPanel(
                                modifier = Modifier.fillMaxWidth(if (isPhoneLayout()) 1f else 0.66f),
                                scrim = 1f,
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                                ) {
                                    headerContent()
                                }
                            }
                        }
                    } else if (LocalMaterialExpressive.current) {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = GlassTokens.screenInset, vertical = 4.dp),
                        ) {
                            Column(
                                modifier =
                                    Modifier
                                        .fillMaxWidth(if (isPhoneLayout()) 1f else 0.66f)
                                        .clip(ExpressiveTokens.panelShape)
                                        .expressiveEnter(fromScale = 0.96f)
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f))
                                        .padding(horizontal = 20.dp, vertical = 18.dp),
                            ) {
                                headerContent()
                            }
                        }
                    } else {
                        headerContent()
                    }
                }
                item {
                    ItemRow(
                        title = stringResource(R.string.tv_seasons) + " (${seasons.size})",
                        items = seasons,
                        onClickItem = { index, item ->
                            position = SEASONS_ROW
                            onClickItem.invoke(index, item)
                        },
                        onLongClickItem = { index, item ->
                            position = SEASONS_ROW
                            onLongClickItem.invoke(index, item)
                        },
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequesters[SEASONS_ROW]),
                        cardContent = @Composable { index, item, mod, onClick, onLongClick ->
                            SeasonCard(
                                item = item,
                                onClick = onClick,
                                onLongClick = onLongClick,
                                imageHeight = Cards.height2x3,
                                imageWidth = Dp.Unspecified,
                                showImageOverlay = true,
                                modifier = mod,
                            )
                        },
                    )
                }
                if (people.isNotEmpty()) {
                    item {
                        PersonRow(
                            people = people,
                            onClick = {
                                position = PEOPLE_ROW
                                onClickPerson.invoke(it)
                            },
                            onLongClick = { index, person ->
                                position = PEOPLE_ROW
                                onShowContextMenu.invoke(
                                    ContextMenu.ForPerson(
                                        fromLongClick = true,
                                        person = person,
                                        actions =
                                            PersonContextActions(
                                                navigateTo = actions.navigateTo,
                                                onClickFavorite = actions.onClickFavorite,
                                            ),
                                    ),
                                )
                            },
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequesters[PEOPLE_ROW]),
                        )
                    }
                }
                if (extras.isNotEmpty()) {
                    item {
                        ExtrasRow(
                            extras = extras,
                            onClickItem = { index, item ->
                                position = EXTRAS_ROW
                                onClickExtra.invoke(index, item)
                            },
                            onLongClickItem = { _, _ -> },
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequesters[EXTRAS_ROW]),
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
                            onLongClickItem = { index, item ->
                                position = SIMILAR_ROW
                                onShowContextMenu.invoke(
                                    ContextMenu.ForBaseItem(
                                        fromLongClick = true,
                                        item = item,
                                        chosenStreams = null,
                                        showGoTo = true,
                                        showStreamChoices = false,
                                        canDelete = false,
                                        canRemoveContinueWatching = false,
                                        canRemoveNextUp = false,
                                        actions = actions,
                                    ),
                                )
                            },
                            cardContent = { index, item, mod, onClick, onLongClick ->
                                SeasonCard(
                                    item = item,
                                    onClick = onClick,
                                    onLongClick = onLongClick,
                                    modifier = mod,
                                    showImageOverlay = true,
                                    imageHeight = Cards.height2x3,
                                    imageWidth = Dp.Unspecified,
                                )
                            },
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequesters[SIMILAR_ROW]),
                        )
                    }
                }
                if (discovered.isNotEmpty()) {
                    item {
                        DiscoverRow(
                            row =
                                DiscoverRowData(
                                    ResStringProvider(R.string.discover),
                                    DataLoadingState.Success(discovered),
                                    type = DiscoverRequestType.UNKNOWN,
                                ),
                            onClickItem = { index: Int, item: DiscoverItem ->
                                position = DISCOVER_ROW
                                onClickDiscover.invoke(index, item)
                            },
                            onLongClickItem = { _, _ -> },
                            onCardFocus = {},
                            focusRequester = focusRequesters[DISCOVER_ROW],
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SeriesDetailsHeader(
    series: BaseItem,
    showLogo: Boolean,
    overviewOnClick: () -> Unit,
    bringIntoViewRequester: BringIntoViewRequester,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val dto = series.data
    val phoneHeader = com.github.damontecres.wholphin.ui.components.isPhoneLayout()
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier,
    ) {
        TitleOrLogo(
            item = series,
            showLogo = showLogo,
            modifier =
                Modifier
                    .fillMaxWidth(if (phoneHeader) 1f else .75f)
                    .padding(start = HeaderUtils.startPadding),
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxWidth(if (phoneHeader) 1f else .60f),
        ) {
            QuickDetails(
                series.ui.quickDetails,
                null,
                Modifier.padding(start = HeaderUtils.startPadding),
                // Inside the 60%-wide pane the Row variant measures the last rating past the
                // rounded corner; one line ellipsizes where the sentence actually ends. The
                // phone header is full width and wraps the metadata onto two lines.
                oneLine = phoneHeader || LocalLiquidGlass.current || LocalMaterialExpressive.current,
                maxLines = if (phoneHeader) 2 else 1,
                textStyle =
                    if (phoneHeader) {
                        MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp)
                    } else {
                        MaterialTheme.typography.bodyMedium
                    },
            )
            dto.studios?.let {
                val studios = remember { series.studioNames }
                GenreText(
                    studios,
                    textStyle = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(start = HeaderUtils.startPadding),
                )
            }
            dto.genres?.letNotEmpty {
                GenreText(it, Modifier.padding(start = HeaderUtils.startPadding, bottom = 4.dp))
            }
            dto.overview?.let { overview ->
                OverviewText(
                    overview = overview,
                    maxLines = if (phoneHeader) 5 else 3,
                    onClick = overviewOnClick,
                    textBoxHeight = Dp.Unspecified,
                    modifier =
                        Modifier.onFocusChanged {
                            if (it.isFocused) {
                                scope.launch(ExceptionHandler()) {
                                    bringIntoViewRequester.bringIntoView()
                                }
                            }
                        },
                )
            }
        }
    }
}

fun buildDialogForSeason(
    resources: Resources,
    s: BaseItem,
    canDelete: Boolean,
    onClickItem: (BaseItem) -> Unit,
    markPlayed: (Boolean) -> Unit,
    onClickPlay: (Boolean) -> Unit,
    onClickDelete: (BaseItem) -> Unit,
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
            if (canDelete) {
                add(
                    DialogItem(
                        resources.getString(R.string.delete),
                        Icons.Default.Delete,
                        iconColor = Color.Red.copy(alpha = .8f),
                    ) {
                        onClickDelete.invoke(s)
                    },
                )
            }
        }
    return DialogParams(
        title = s.name ?: resources.getString(R.string.tv_season),
        fromLongClick = true,
        items = items,
    )
}
