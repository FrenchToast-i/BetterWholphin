package com.github.damontecres.wholphin.ui.detail.episode

import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import androidx.compose.ui.unit.sp
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.expressiveEnter

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.ChosenStreams
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.ui.RequestOrRestoreFocus
import com.github.damontecres.wholphin.ui.components.ContextMenu
import com.github.damontecres.wholphin.ui.components.ContextMenuActions
import com.github.damontecres.wholphin.ui.components.ContextMenuDialog
import com.github.damontecres.wholphin.ui.components.ErrorMessage
import com.github.damontecres.wholphin.ui.components.ExpandablePlayButtons
import com.github.damontecres.wholphin.ui.components.QuickDetails
import com.github.damontecres.wholphin.ui.components.VideoStreamDetails
import com.github.damontecres.wholphin.ui.detail.PhoneDetailHeader
import com.github.damontecres.wholphin.ui.components.HeaderUtils
import com.github.damontecres.wholphin.ui.components.LoadingPage
import com.github.damontecres.wholphin.ui.components.Optional
import com.github.damontecres.wholphin.ui.watchparty.WatchPartyDialog
import com.github.damontecres.wholphin.ui.data.AddPlaylistViewModel
import com.github.damontecres.wholphin.ui.data.ChooseVersionParams
import com.github.damontecres.wholphin.ui.data.ItemDetailsDialog
import com.github.damontecres.wholphin.ui.data.ItemDetailsDialogInfo
import com.github.damontecres.wholphin.ui.detail.PlaylistDialog
import com.github.damontecres.wholphin.ui.nav.Destination
import androidx.compose.foundation.focusGroup
import com.github.damontecres.wholphin.ui.onFocusEnter
import com.github.damontecres.wholphin.ui.rememberInt
import com.github.damontecres.wholphin.ui.theme.GlassPanel
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.util.DataLoadingState
import com.github.damontecres.wholphin.util.ExceptionHandler
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.MediaSourceInfo
import org.jellyfin.sdk.model.extensions.ticks
import org.jellyfin.sdk.model.serializer.toUUID
import java.util.UUID
import kotlin.time.Duration
import com.github.damontecres.wholphin.ui.components.isPhoneLayout

@Composable
fun EpisodeDetails(
    preferences: UserPreferences,
    destination: Destination.MediaItem,
    modifier: Modifier = Modifier,
    viewModel: EpisodeViewModel =
        hiltViewModel<EpisodeViewModel, EpisodeViewModel.Factory>(
            creationCallback = { it.create(destination.itemId) },
        ),
    playlistViewModel: AddPlaylistViewModel = hiltViewModel(),
) {
    LifecycleResumeEffect(Unit) {
        viewModel.init()
        onPauseOrDispose { }
    }
    val state by viewModel.state.collectAsState()

    var overviewDialog by remember { mutableStateOf<ItemDetailsDialogInfo?>(null) }
    var showContextMenu by remember { mutableStateOf<ContextMenu?>(null) }
    var showPlaylistDialog by remember { mutableStateOf<Optional<UUID>>(Optional.absent()) }
    var showWatchParty by remember { mutableStateOf(false) }
    val playlistState by playlistViewModel.playlistState.collectAsState()
    val canDelete by viewModel.canDelete.collectAsState()

    val userDto by viewModel.serverRepository.currentUserDtoFlow.collectAsState(null)
    val preferredSubtitleLanguage = userDto?.configuration?.subtitleLanguagePreference

    val contextActions =
        remember {
            ContextMenuActions(
                navigateTo = viewModel::navigateTo,
                onClickWatch = viewModel::setWatched,
                onClickFavorite = viewModel::setFavorite,
                onClickAddPlaylist = { itemId ->
                    playlistViewModel.loadPlaylists()
                    showPlaylistDialog.makePresent(itemId)
                },
                onSendMediaInfo = viewModel.serverReportService::sendMediaReportFor,
                onDeleteItem = viewModel::deleteItem,
                onShowOverview = { overviewDialog = ItemDetailsDialogInfo(it) },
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
                onClearChosenStreams = { viewModel.clearChosenStreams(it) },
            )
        }

    when (val st = state.episode) {
        is DataLoadingState.Error -> {
            ErrorMessage(st, modifier)
        }

        DataLoadingState.Loading,
        DataLoadingState.Pending,
        -> {
            LoadingPage(modifier)
        }

        is DataLoadingState.Success<BaseItem> -> {
            val ep = st.data
            LifecycleResumeEffect(ep) {
                ep.data.seriesId?.let { seriesId ->
                    viewModel.maybePlayThemeSong(seriesId)
                }
                onPauseOrDispose {
                    viewModel.release()
                }
            }
            EpisodeDetailsContent(
                preferences = preferences,
                ep = ep,
                chosenStreams = state.chosenStreams,
                playOnClick = {
                    viewModel.navigateTo(
                        Destination.Playback(
                            ep.id,
                            it.inWholeMilliseconds,
                        ),
                    )
                },
                overviewOnClick = {
                    overviewDialog =
                        ItemDetailsDialogInfo(ep)
                },
                moreOnClick = {
                    showContextMenu =
                        ContextMenu.ForBaseItem(
                            fromLongClick = false,
                            item = ep,
                            chosenStreams = state.chosenStreams,
                            showGoTo = false,
                            showStreamChoices = true,
                            canDelete = canDelete,
                            canRemoveContinueWatching = false,
                            canRemoveNextUp = false,
                            actions = contextActions,
                        )
                },
                watchOnClick = {
                    viewModel.setWatched(ep.id, !ep.played)
                },
                favoriteOnClick = {
                    viewModel.setFavorite(ep.id, !ep.favorite)
                },
                canDelete = canDelete,
                onConfirmDelete = { viewModel.deleteItem(ep) },
                onChooseVersion = { contextActions.onChooseVersion.invoke(ep, it) },
                watchTogetherOnClick = { showWatchParty = true },
                onBack = viewModel::goBack,
                modifier = modifier,
            )
            if (showWatchParty) {
                WatchPartyDialog(
                    title = ep.title,
                    onDismissRequest = { showWatchParty = false },
                    onStartParty = {
                        showWatchParty = false
                        viewModel.navigateTo(Destination.Playback(ep.id, 0))
                    },
                    onJoined = { target ->
                        showWatchParty = false
                        viewModel.navigateTo(Destination.Playback(target.itemId, target.positionMs))
                    },
                )
            }
        }
    }
    overviewDialog?.let { info ->
        ItemDetailsDialog(
            info = info,
            showFilePath =
                userDto
                    ?.policy
                    ?.isAdministrator == true,
            onDismissRequest = { overviewDialog = null },
        )
    }
    showContextMenu?.let { contextMenu ->
        ContextMenuDialog(
            onDismissRequest = { showContextMenu = null },
            getMediaSource = viewModel.streamChoiceService::chooseSource,
            contextMenu = contextMenu,
            preferredSubtitleLanguage = preferredSubtitleLanguage,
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

@Composable
fun EpisodeDetailsContent(
    preferences: UserPreferences,
    ep: BaseItem,
    chosenStreams: ChosenStreams?,
    playOnClick: (Duration) -> Unit,
    overviewOnClick: () -> Unit,
    watchOnClick: () -> Unit,
    favoriteOnClick: () -> Unit,
    moreOnClick: () -> Unit,
    canDelete: Boolean,
    onConfirmDelete: () -> Unit,
    onChooseVersion: (MediaSourceInfo) -> Unit,
    watchTogetherOnClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var position by rememberInt(0)
    val focusRequesters = remember { List(1) { FocusRequester() } }
    val dto = ep.data
    val resumePosition = dto.userData?.playbackPositionTicks?.ticks ?: Duration.ZERO

    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    RequestOrRestoreFocus(focusRequesters.getOrNull(position))
    Box(modifier = modifier) {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(
                start = if (isPhoneLayout()) 4.dp else 0.dp,
                end = if (isPhoneLayout()) 4.dp else 0.dp,
                bottom = 8.dp,
            ),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                if (isPhoneLayout()) {
                    val phoneDirector =
                        dto.people
                            ?.filter { it.type == org.jellyfin.sdk.model.api.PersonKind.DIRECTOR && it.name != null }
                            ?.joinToString(", ") { it.name!! }
                            ?.takeIf { it.isNotBlank() }
                    PhoneDetailHeader(
                        item = ep,
                        kicker = dto.seriesName,
                        title = dto.name ?: ep.title ?: "",
                        onBack = onBack,
                        meta = {
                            QuickDetails(
                                details = ep.ui.quickDetails,
                                timeRemaining = ep.timeRemainingOrRuntime,
                                oneLine = true,
                                maxLines = 2,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                            )
                        },
                        extra = {
                            VideoStreamDetails(
                                chosenStreams = chosenStreams,
                                numberOfVersions = dto.mediaSourceCount ?: 0,
                            )
                            dto.taglines?.firstOrNull()?.let { tagline ->
                                Text(
                                    text = tagline,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.84f),
                                )
                            }
                        },
                        actions = {
                            ExpandablePlayButtons(
                                title = ep.title ?: "",
                                resumePosition = resumePosition,
                                watched = dto.userData?.played ?: false,
                                favorite = dto.userData?.isFavorite ?: false,
                                playOnClick = {
                                    position = HEADER_ROW
                                    playOnClick.invoke(it)
                                },
                                moreOnClick = moreOnClick,
                                watchOnClick = watchOnClick,
                                favoriteOnClick = favoriteOnClick,
                                buttonOnFocusChanged = {
                                    if (it.isFocused) {
                                        position = HEADER_ROW
                                    }
                                },
                                trailers = null,
                                trailerOnClick = {},
                                canDelete = canDelete,
                                onConfirmDelete = onConfirmDelete,
                                watchTogetherOnClick = watchTogetherOnClick,
                                playOnTvItemId = ep.id.toString(),
                                playOnTvPositionMs = resumePosition.inWholeMilliseconds,
                                chooseVersionParams =
                                    remember(chosenStreams, ep, onChooseVersion) {
                                        ChooseVersionParams(
                                            chosenStreams = chosenStreams,
                                            mediaSources = ep.data.mediaSources.orEmpty(),
                                            onChooseVersion = onChooseVersion,
                                        )
                                    },
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .focusGroup()
                                        .onFocusEnter {
                                            scope.launch(ExceptionHandler()) {
                                                bringIntoViewRequester.bringIntoView()
                                            }
                                        }.focusRequester(focusRequesters[HEADER_ROW]),
                            )
                        },
                        overview = dto.overview,
                        overviewOnClick = overviewOnClick,
                        footer = {
                            phoneDirector?.let {
                                Text(
                                    text = stringResource(R.string.directed_by, it),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                                )
                            }
                        },
                    )
                    return@item
                }
                // The episode page was the last detail page still drawing its copy and its
                // buttons straight onto the backdrop. A movie and a series both present one
                // pane that holds the whole header; an episode is the page a viewer opens most
                // often from a season list, and it should not be the one that looks unfinished.
                val glass = LocalLiquidGlass.current

                @Composable
                fun CopyAndActions(inPane: Boolean) {
                    EpisodeDetailsHeader(
                        preferences = preferences,
                        ep = ep,
                        chosenStreams = chosenStreams,
                        bringIntoViewRequester = bringIntoViewRequester,
                        overviewOnClick = overviewOnClick,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(
                                    top = if (inPane) 0.dp else HeaderUtils.topPadding,
                                    bottom = if (inPane) 12.dp else 16.dp,
                                ),
                    )
                    ExpandablePlayButtons(
                        title = ep.title ?: "",
                        resumePosition = resumePosition,
                        watched = dto.userData?.played ?: false,
                        favorite = dto.userData?.isFavorite ?: false,
                        playOnClick = {
                            position = HEADER_ROW
                            playOnClick.invoke(it)
                        },
                        moreOnClick = moreOnClick,
                        watchOnClick = watchOnClick,
                        favoriteOnClick = favoriteOnClick,
                        buttonOnFocusChanged = {
                            if (it.isFocused) {
                                position = HEADER_ROW
                            }
                        },
                        trailers = null,
                        trailerOnClick = {},
                        canDelete = canDelete,
                        onConfirmDelete = onConfirmDelete,
                        watchTogetherOnClick = watchTogetherOnClick,
                        playOnTvItemId = ep.id.toString(),
                        playOnTvPositionMs = resumePosition.inWholeMilliseconds,
                        chooseVersionParams =
                            remember(chosenStreams, ep, onChooseVersion) {
                                ChooseVersionParams(
                                    chosenStreams = chosenStreams,
                                    mediaSources = ep.data.mediaSources.orEmpty(),
                                    onChooseVersion = onChooseVersion,
                                )
                            },
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(bottom = if (inPane) 0.dp else 16.dp)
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
                                .padding(horizontal = GlassTokens.screenInset, vertical = 4.dp),
                    ) {
                        GlassPanel(
                            modifier = Modifier.fillMaxWidth(if (isPhoneLayout()) 1f else 0.66f),
                            scrim = 1f,
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(0.dp),
                                modifier =
                                    Modifier
                                        .padding(horizontal = 20.dp, vertical = 18.dp)
                                        .bringIntoViewRequester(bringIntoViewRequester),
                            ) {
                                CopyAndActions(true)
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
                            verticalArrangement = Arrangement.spacedBy(0.dp),
                            modifier =
                                Modifier
                                    .fillMaxWidth(if (isPhoneLayout()) 1f else 0.66f)
                                    .clip(ExpressiveTokens.panelShape)
                                    .expressiveEnter(fromScale = 0.96f)
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f))
                                    .padding(horizontal = 20.dp, vertical = 18.dp)
                                    .bringIntoViewRequester(bringIntoViewRequester),
                        ) {
                            CopyAndActions(true)
                        }
                    }
                } else {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .bringIntoViewRequester(bringIntoViewRequester),
                    ) {
                        CopyAndActions(false)
                    }
                }
            }
        }
    }
}
