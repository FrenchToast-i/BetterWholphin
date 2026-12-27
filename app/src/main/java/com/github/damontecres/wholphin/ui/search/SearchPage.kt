package com.github.damontecres.wholphin.ui.search

import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.ui.cards.DiscoverItemCard
import com.github.damontecres.wholphin.ui.cards.GridCard
import com.github.damontecres.wholphin.ui.cards.ItemRow
import com.github.damontecres.wholphin.ui.cards.ItemRowTitle
import com.github.damontecres.wholphin.ui.components.TabDetails
import com.github.damontecres.wholphin.ui.components.TabRow
import com.github.damontecres.wholphin.ui.components.rememberContextMenu
import com.github.damontecres.wholphin.ui.data.RowColumn
import com.github.damontecres.wholphin.ui.detail.CardGrid
import com.github.damontecres.wholphin.ui.detail.CardGridItem
import com.github.damontecres.wholphin.ui.detail.GridItemDetails
import com.github.damontecres.wholphin.ui.detail.livetv.ProgramDialog
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.onMain
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.glassSurface
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.expressiveAnimateItem
import com.github.damontecres.wholphin.ui.theme.expressiveSpatialSpec
import com.github.damontecres.wholphin.ui.titleStringRes
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.WholphinDispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jellyfin.sdk.model.api.BaseItemKind
import timber.log.Timber
import kotlin.time.Duration.Companion.milliseconds

internal const val SEARCH_ROW = 0
internal const val TAB_ROW = SEARCH_ROW + 1
internal const val SEERR_ROW = TAB_ROW + 1
internal const val COMBINED_ROW = SEERR_ROW
internal const val RESULTS_START = SEERR_ROW + 1

@Composable
fun SearchPage(
    initialQuery: String,
    userPreferences: UserPreferences,
    modifier: Modifier = Modifier,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val glass = LocalLiquidGlass.current
    val state by viewModel.state.collectAsState()
    val programDialogState by viewModel.programDialogState.collectAsState()
    val recentSearches by viewModel.recentSearches.collectAsState()

    // Start with current preferences, but collect updates when view options change
    val prefs =
        viewModel.userPreferencesService.flow
            .collectAsState(userPreferences)
            .value.appPreferences.interfacePreferences.searchPreferences
    val combinedMode = prefs.combinedSearchResults
    val voiceSearchButtonVisible = prefs.showVoiceSearchButton

//    val query = rememberTextFieldState()
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    // The field's value is read when the page is disposed (leaving Search is the moment the
    // viewer has committed to a query), so the callback must not close over a stale one.
    val latestQuery by rememberUpdatedState(query)
    DisposableEffect(Unit) {
        onDispose { viewModel.recordSearch(latestQuery) }
    }
    val focusRequesters =
        remember(state.includedSearchableTypes.size) { List(RESULTS_START + state.includedSearchableTypes.size) { FocusRequester() } }
    // The discovery shelf that appears where the library had nothing. It is the only focusable
    // content on an otherwise empty results page.
    val tmdbShelfFocusRequester = remember { FocusRequester() }
    // A fixture the query named. The guide's card is what can actually play a game, so this is
    // the one result on an empty page that leads straight to the thing the viewer asked for.
    // The newest remembered query, so down from the field lands on a search rather than on Clear.
    val recentSearchFocusRequester = remember { FocusRequester() }
    // The first trending poster, so Down from an empty field reaches the only shelf on the page.
    val trendingFocusRequester = remember { FocusRequester() }
    // The field is the anchor for Down into results and Up out of the top result row.
    val textFieldFocusRequester = remember { FocusRequester() }

    val seerrActive by viewModel.seerrActive.collectAsState()
    // Living room mode removes the Discover tab and its result row without touching this
    // profile's own search options: the switch is about the television, not the person.
    val discoverVisible = seerrActive && state.discoverEnabled && !userPreferences.livingRoom
    var selectedTab by rememberSaveable(seerrActive, state.discoverEnabled) { mutableIntStateOf(0) }
    var showViewOptions by rememberSaveable { mutableStateOf(false) }
    var showFilterTypeDialog by rememberSaveable { mutableStateOf(false) }
    // Set by an explicit search (Enter or a recent chip) and cleared once focus is handed off.
    // It is deliberately not keyed on the query: changing the query is the search itself, and
    // keying the flag on it reset the handoff before the results arrived.
    var pendingResultFocus by remember { mutableStateOf(false) }
    var immediateSearchQuery by rememberSaveable { mutableStateOf<String?>(null) }
    var showProgramDialog by remember { mutableStateOf(false) }

    val position by viewModel.position.collectAsState()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    fun setPosition(pos: RowColumn) {
        Timber.v("pos=%s", pos)
        viewModel.position.value = pos
    }

    val contextMenu = rememberContextMenu(userPreferences, viewModel)

    LifecycleResumeEffect(Unit) {
        onPauseOrDispose {
            viewModel.voiceInputManager.stopListening()
        }
    }

    fun triggerImmediateSearch(searchQuery: String) {
        immediateSearchQuery = searchQuery
        pendingResultFocus = true
        viewModel.recordSearch(searchQuery)
        viewModel.search(searchQuery, combinedMode)
    }


    LaunchedEffect(query, combinedMode) {
        when {
            immediateSearchQuery == query -> {
                immediateSearchQuery = null
            }

            else -> {
                delay(750.milliseconds)
                viewModel.search(query, combinedMode)
            }
        }
    }
    LaunchedEffect(Unit) {
        focusRequesters.getOrNull(position.row)?.tryRequestFocus()
    }
    val onClickItem = { _: Int, item: BaseItem ->
        Timber.v("Clicked %s, type=%s", item.id, item.type)
        if (item.type == BaseItemKind.TV_PROGRAM || item.type == BaseItemKind.PROGRAM || item.type == BaseItemKind.LIVE_TV_PROGRAM) {
            viewModel.fetchProgramForDialog(item.id)
            showProgramDialog = true
        } else {
            viewModel.navigationManager.navigateTo(item.destination())
        }
    }
    val onLongClickItem = { rowIndex: Int, index: Int, item: BaseItem ->
        setPosition(RowColumn(rowIndex, index))
        contextMenu.showContextMenu(index, item)
    }
    val onPlayItem = { _: Int, item: BaseItem ->
        viewModel.navigationManager.navigateTo(Destination.Playback(item))
    }

    val onClickDiscover = { _: Int, item: DiscoverItem ->
        val dest =
            if (item.jellyfinItemId != null && item.type.baseItemKind != null) {
                Destination.MediaItem(
                    itemId = item.jellyfinItemId,
                    type = item.type.baseItemKind,
                )
            } else {
                Destination.DiscoveredItem(item)
            }
        viewModel.navigationManager.navigateTo(dest)
    }

    var showHeader by rememberSaveable { mutableStateOf(true) }
    val positionCallback = { columns: Int, index: Int ->
        showHeader = index < columns
    }
    val showTabs =
        seerrActive && state.discoverEnabled && query.isNotBlank() && showHeader && combinedMode
    val isLibraryTab = selectedTab == 0
    // Tapping the active Search tab scrolls the discovery page back to the top.
    val phoneTabReselect = com.github.damontecres.wholphin.ui.components.LocalPhoneTabReselect.current
    val discoveryScroll = rememberScrollState()
    val resultListState = rememberLazyListState()
    LaunchedEffect(phoneTabReselect) {
        if (phoneTabReselect > 0) {
            discoveryScroll.animateScrollTo(0)
            resultListState.animateScrollToItem(0)
        }
    }
    // On a phone the keyboard opening shrinks the results viewport, and the result list could
    // keep a scrolled offset from that resize so the first row started halfway under the
    // search field. Pin the list to its first item whenever the phone results change; the
    // viewer can still scroll normally once the list is stable.
    val phoneResults =
        com.github.damontecres.wholphin.ui.components.isPhoneLayout() && query.isNotBlank()
    LaunchedEffect(phoneResults, query, state.results, state.combinedResults) {
        if (phoneResults) {
            resultListState.scrollToItem(0)
        }
    }

    LaunchedEffect(seerrActive, query) {
        if (!seerrActive || query.isBlank()) {
            selectedTab = 0
        }
    }

    LaunchedEffect(
        pendingResultFocus,
        state,
        combinedMode,
        selectedTab,
        seerrActive,
        discoverVisible,
        isLibraryTab,
    ) {
        if (!pendingResultFocus) return@LaunchedEffect
        when (
            val landing =
                searchFocusLanding(
                    isLibraryTab = isLibraryTab,
                    combinedMode = combinedMode,
                    includedSearchableTypes = state.includedSearchableTypes,
                    results = state.results,
                    combinedResult = state.combinedResults,
                    seerrResult = state.seerrResults,
                    discoverVisible = discoverVisible,
                )
        ) {
            SearchFocusLanding.Waiting -> Unit
            is SearchFocusLanding.ResultRow -> {
                // The result card composes over a few frames on a slow television. Request
                // focus on it directly (not tryRequestFocus, which returns without moving
                // when the node is not attached yet) until it lands.
                // Move Down from the focused field, the same path a D-pad Down takes: its down
                // target is resolved from the drawn results and falls back to geometry, so it
                // lands on the first card once the rows compose. The keyboard opened by the
                // field must not keep the handoff.
                for (attempt in 0 until 48) {
                    if (focusManager.moveFocus(FocusDirection.Down)) break
                    withFrameNanos { }
                }
                keyboardController?.hide()
                pendingResultFocus = false
            }
            SearchFocusLanding.TmdbShelf -> {
                for (attempt in 0 until 48) {
                    if (focusManager.moveFocus(FocusDirection.Down)) break
                    withFrameNanos { }
                }
                keyboardController?.hide()
                pendingResultFocus = false
            }
            SearchFocusLanding.Nothing -> pendingResultFocus = false
        }
    }

    val tabs =
        remember(discoverVisible) {
            buildList {
                add(TabDetails(R.string.library))
                if (discoverVisible) {
                    add(TabDetails(R.string.discover))
                }
            }
        }

    val phoneSearch = com.github.damontecres.wholphin.ui.components.isPhoneLayout()
    // A touch scroll through results should put the keyboard away instead of leaving half a
    // screen of keys over the results the viewer is browsing.
    val hideKeyboardOnScroll =
        remember(phoneSearch, keyboardController) {
            if (phoneSearch) {
                object : NestedScrollConnection {
                    override fun onPreScroll(
                        available: Offset,
                        source: NestedScrollSource,
                    ): Offset {
                        if (available.y != 0f) keyboardController?.hide()
                        return Offset.Zero
                    }
                }
            } else {
                null
            }
        }
    val phoneSearchLandscape =
        phoneSearch &&
            androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >
            androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(if (phoneSearchLandscape) 6.dp else 12.dp),
    ) {
        Column(
            // Search opens on an empty screen, so glass mode composes it as a centred invitation:
            // a page title, a line explaining what is searchable, and one wide field. Left-aligning
            // it made the page look like a form that had lost its results. In phone landscape
            // the title/hint are hidden and the field takes about 60% width so results can show
            // beside and below it without the top bar and header eating the screen.
            horizontalAlignment = if (phoneSearchLandscape) Alignment.Start else Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth(),
        ) {
            // Down from the field goes to what is actually on screen below it: the first row
            // of results, or the newest chip / trending shelf when the field is empty. The
            // target is resolved from the drawn state, so it follows combined vs per-type mode
            // and never points at a row that is not composed.
            val downFromField =
                when (
                    val target =
                        searchDownTarget(
                            query = query,
                            isLibraryTab = isLibraryTab,
                            combinedMode = combinedMode,
                            includedSearchableTypes = state.includedSearchableTypes,
                            results = state.results,
                            combinedResult = state.combinedResults,
                            seerrResult = state.seerrResults,
                            discoverVisible = discoverVisible,
                            hasRecentSearches = recentSearches.isNotEmpty(),
                            livingRoom = userPreferences.livingRoom,
                        )
                ) {
                    SearchDownTarget.RecentSearch -> recentSearchFocusRequester
                    SearchDownTarget.Trending -> trendingFocusRequester
                    SearchDownTarget.TmdbShelf -> tmdbShelfFocusRequester
                    is SearchDownTarget.ResultRow -> focusRequesters.getOrNull(target.rowIndex)
                    null -> null
                }

            // Opening Search should put the caret in the field. Navigating in from the bar used
            // to leave focus on the bar capsule, so the first thing a viewer had to do was find
            // the field with the D-pad before they could type.
            LaunchedEffect(glass) {
                if (glass) {
                    textFieldFocusRequester.tryRequestFocus()
                }
            }

            if (glass && !phoneSearchLandscape) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(bottom = if (phoneSearch) 6.dp else 22.dp),
                ) {
                    // The phone top bar already says "Search"; the page drew a second title
                    // directly under it. On the phone keep the hint and the field only.
                    if (!phoneSearch) {
                        Text(
                            text = stringResource(R.string.search),
                            style = GlassType.pageTitle,
                            color = Color.White,
                        )
                    }
                    Text(
                        text = stringResource(R.string.glass_search_hint),
                        style =
                            if (phoneSearch) {
                                GlassType.meta.copy(fontSize = 13.sp, lineHeight = 17.sp)
                            } else {
                                GlassType.meta
                            },
                        color = Color.White.copy(alpha = if (phoneSearch) 0.78f else 0.64f),
                        modifier = Modifier.padding(top = if (phoneSearch) 0.dp else 5.dp),
                    )
                }
            }

            SearchFieldRow(
                query = query,
                onQueryChange = { query = it },
                onSearch = { triggerImmediateSearch(query) },
                voiceInputManager = viewModel.voiceInputManager,
                focusRequester = textFieldFocusRequester,
                glass = glass,
                showVoiceSearch = voiceSearchButtonVisible,
                downFocusRequester = downFromField,
                onOpenViewOptions = { showViewOptions = true },
                modifier =
                    Modifier
                        // The shell already insets the page in glass mode; adding the classic
                        // 16dp here would push the row out of line with every other page.
                        .then(
                            if (phoneSearchLandscape) {
                                Modifier
                                    .fillMaxWidth(0.62f)
                                    .align(Alignment.Start)
                            } else {
                                Modifier
                            },
                        ).padding(
                            start = if (glass) 0.dp else 16.dp,
                            end = if (glass) 0.dp else 16.dp,
                            top = if (glass) 0.dp else 16.dp,
                        ),
            )
        }
        val expressive = LocalMaterialExpressive.current
        AnimatedVisibility(
            visible = showTabs,
            enter =
                if (expressive) {
                    expandVertically(animationSpec = expressiveSpatialSpec())
                } else {
                    expandVertically()
                },
            exit =
                if (expressive) {
                    shrinkVertically(animationSpec = expressiveSpatialSpec())
                } else {
                    shrinkVertically()
                },
        ) {
            TabRow(
                selectedTabIndex = selectedTab,
                tabs = tabs,
                onClick = {
                    selectedTab = it
                    val row =
                        when (selectedTab) {
                            0 -> COMBINED_ROW
                            else -> SEERR_ROW
                        }
                    setPosition(RowColumn(row, 0))
                },
                modifier =
                    Modifier
                        // Glass mode hugs its tabs, so it must not be forced to the page width.
                        .then(if (LocalLiquidGlass.current) Modifier else Modifier.fillMaxWidth())
                        .padding(start = 16.dp, end = 16.dp)
                        .onFocusChanged {
                            if (it.hasFocus) setPosition(RowColumn(TAB_ROW, 0))
                        },
            )
        }
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .then(
                        if (hideKeyboardOnScroll != null) {
                            Modifier.imePadding().nestedScroll(hideKeyboardOnScroll)
                        } else {
                            Modifier
                        },
                    ),
        ) {
//            SideEffect {
//                Timber.v("isLibraryTab=%s, combinedMode=%s", isLibraryTab, combinedMode)
//            }
            if (query.isBlank()) {
                // Nothing typed means nothing to search, so the page becomes discovery instead
                // of a blank canvas. The shelf draws nothing at all without a TMDB key, which
                // leaves the page exactly as it was.
                Column(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(discoveryScroll)
                            .padding(
                                start = if (glass) 0.dp else 16.dp,
                                end = if (glass) 0.dp else 16.dp,
                                top = 8.dp,
                            ),
                ) {
                    // Personal history first: discovery is what to watch next, but the viewer who
                    // came back for yesterday's search does not have to type it again.
                    RecentSearches(
                        searches = recentSearches,
                        onSelect = { search ->
                            query = search
                            triggerImmediateSearch(search)
                            // Keep focus in the page while the query replaces the chips; the
                            // pending handoff moves it to the results once they arrive.
                            textFieldFocusRequester.tryRequestFocus()
                        },
                        onClear = viewModel::clearRecentSearches,
                        firstChipFocusRequester = recentSearchFocusRequester,
                        upFocusRequester = textFieldFocusRequester,
                    )
                    // Trending is discovery: a living room that is only for watching should
                    // not suggest titles it cannot play.
                    if (!userPreferences.livingRoom) {
                        TmdbTrendingSection(
                            // A discovered title is not in the library, so the only way to act on it
                            // is to look for it there. This turns the shelf into a real search
                            // instead of a dead end.
                            onFindInLibrary = { item ->
                                viewModel.navigationManager.navigateTo(Destination.Search(item.displayTitle))
                            },
                            firstFocusRequester = trendingFocusRequester,
                        )
                    }
                }
            } else when {
                isLibraryTab && combinedMode -> {
                    SearchCombinedResults(
                        result = state.combinedResults,
                        query = query,
                        // Requests stay a shelf of their own, above the library grid.
                        seerrResult =
                            if (discoverVisible) {
                                state.seerrResults
                            } else {
                                SearchResult.NoQuery
                            },
                        upFocusRequester =
                            if (
                                !showTabs &&
                                !(discoverVisible && (state.seerrResults as? SearchResult.SuccessSeerr)?.items?.isNotEmpty() == true)
                            ) {
                                textFieldFocusRequester
                            } else {
                                null
                            },
                        tmdbFocusRequester = tmdbShelfFocusRequester,
                        onFindInLibrary = { item ->
                            viewModel.navigationManager.navigateTo(
                                Destination.Search(item.displayTitle),
                            )
                        },
                        focusRequester = focusRequesters[COMBINED_ROW],
                        onClickItem = onClickItem,
                        onLongClickItem = { index, item ->
                            onLongClickItem(COMBINED_ROW, index, item)
                        },
                        onPlayItem = onPlayItem,
                        onClickPosition = { setPosition(it) },
                        onClickDiscover = onClickDiscover,
                        positionCallback = positionCallback,
                        onFocusItem = { viewModel.updateBackdrop(it) },
                        onFocusDiscoverItem = { viewModel.updateBackdrop(it) },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                !isLibraryTab && combinedMode -> {
                    SearchCombinedResults(
                        result = state.seerrResults,
                        query = query,
                        upFocusRequester = if (!showTabs) textFieldFocusRequester else null,
                        focusRequester = focusRequesters[SEERR_ROW],
                        onClickItem = onClickItem,
                        onLongClickItem = { _, _ -> },
                        onPlayItem = onPlayItem,
                        onClickPosition = { setPosition(it) },
                        onClickDiscover = onClickDiscover,
                        positionCallback = positionCallback,
                        onFocusItem = { viewModel.updateBackdrop(it) },
                        onFocusDiscoverItem = { viewModel.updateBackdrop(it) },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                isLibraryTab -> {
                    // Every type finished and every one is empty. Without this the page is a
                    // blank canvas, which reads as a broken search rather than an honest "you
                    // don't have this" — especially when the query arrived from a discovery
                    // card, where not owning the title is the common case.
                    val allTypesEmpty =
                        state.includedSearchableTypes.isNotEmpty() &&
                            state.includedSearchableTypes.all { type ->
                                (state.results[type] as? SearchResult.Success)?.items?.isEmpty() == true
                            }
                    val firstResultRow =
                        state.includedSearchableTypes
                            .indexOfFirst { type ->
                                (state.results[type] as? SearchResult.Success)?.items?.isNotEmpty() == true
                            }.takeIf { it >= 0 }
                            ?.let { RESULTS_START + it }
                    // Only the rows that draw something become LazyColumn items. An empty type
                    // used to leave a zero-height item in the list, and Compose's beyond-bounds
                    // focus search only lays out a couple of items past the focused one: those
                    // empty items used up the budget, so Down on the TMDB shelf stopped before
                    // the Discover shelf below it.
                    val resultRows =
                        state.includedSearchableTypes.mapIndexedNotNull { index, type ->
                            val result = state.results.getOrDefault(type, SearchResult.Searching)
                            if (result.drawsRow()) IndexedValue(index, type) else null
                        }
                    LazyColumn(
                        contentPadding =
                            PaddingValues(
                                // In glass mode the shell supplies the page inset; a second
                                // 16dp would make search results sit 16dp right of the home rows.
                                start = if (glass) 0.dp else 16.dp,
                                end = if (glass) 0.dp else 16.dp,
                                top = 8.dp,
                                bottom = 44.dp,
                            ),
                        state = resultListState,
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                        modifier = Modifier.focusGroup(),
                    ) {
                        if (allTypesEmpty) {
                            // One item, deliberately. "Not in your library" is only half an
                            // answer; the other half is what TMDB has for the query, with the
                            // credit its terms require. Splitting the sentence and the shelf
                            // into two list items let the focus handoff scroll the credit off
                            // the top, which is the one line on this page that may not be
                            // clipped. Kept together, the section is the whole page and the
                            // message reads as its lead-in.
                            item {
                                Column(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(top = 8.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.search_no_results_message, query),
                                        style = if (glass) GlassType.meta else MaterialTheme.typography.titleMedium,
                                        color = if (glass) Color.White.copy(alpha = 0.72f) else MaterialTheme.colorScheme.onBackground,
                                        modifier = Modifier.padding(bottom = 12.dp),
                                    )
                                    TmdbSearchSection(
                                        query = query,
                                        firstFocusRequester = tmdbShelfFocusRequester,
                                        singleRow = true,
                                        onFindInLibrary = { item ->
                                            viewModel.navigationManager.navigateTo(
                                                Destination.Search(item.displayTitle),
                                            )
                                        },
                                    )
                                }
                            }
                        }
                        items(resultRows, key = { it.index }) { (index, type) ->
                            val rowIndex = RESULTS_START + index
                            val result = state.results.getOrDefault(type, SearchResult.Searching)
                            val focusRequester =
                                remember(state.includedSearchableTypes.size) {
                                    focusRequesters.getOrNull(rowIndex) ?: FocusRequester()
                                }
                            SearchRowResult(
                                title = type.titleStringRes,
                                result = result,
                                rowIndex = rowIndex,
                                position = position,
                                focusRequester = focusRequester,
                                upFocusRequester = if (rowIndex == firstResultRow) textFieldFocusRequester else null,
                                onClickItem = onClickItem,
                                onLongClickItem = { index, item ->
                                    onLongClickItem(rowIndex, index, item)
                                },
                                onClickPosition = { setPosition(it) },
                                modifier = Modifier.fillMaxWidth(),
                                cardContent = { index, item, mod, onClick, onLongClick ->
                                    SearchPageCard(
                                        item = item,
                                        type = type,
                                        onClick = {
                                            setPosition(RowColumn(rowIndex, index))
                                            onClick.invoke()
                                        },
                                        onLongClick = onLongClick,
                                        modifier = mod,
                                    )
                                },
                            )
                        }

                        // TMDB matches sit beside the library results, not only when the
                        // library has none: an owned title does not make the other matches
                        // uninteresting. Same shelf shape, same poster size, scrollable.
                        // It goes before the Discover shelf so Down from the last result row
                        // walks TMDB, then Discover, and never stops on TMDB with Discover
                        // still below it.
                        if (!allTypesEmpty) {
                            item(key = "tmdb_search_shelf") {
                                TmdbSearchSection(
                                    query = query,
                                    onFindInLibrary = { item ->
                                        viewModel.navigationManager.navigateTo(
                                            Destination.Search(item.displayTitle),
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                                )
                            }
                        }
                        if (discoverVisible) {
                            item {
                                SearchRowResult(
                                    title = R.string.discover,
                                    result = state.seerrResults,
                                    rowIndex = SEERR_ROW,
                                    position = position,
                                    focusRequester = focusRequesters[SEERR_ROW],
                                    onClickItem = onClickItem,
                                    onLongClickItem = { _, _ -> },
                                    onClickDiscover = onClickDiscover,
                                    onClickPosition = { setPosition(it) },
                                    cardContent = { _, _, _, _, _ -> },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }
        }
        contextMenu.Compose()
    }

    if (showViewOptions) {
        SearchViewOptionsDialog(
            combinedResults = combinedMode,
            onCombinedResultsChange = viewModel::setCombinedResults,
            voiceSearchButtonVisible = voiceSearchButtonVisible,
            onVoiceSearchButtonVisibleChange = viewModel::setVoiceSearchButtonVisible,
            onClickFilterTypes = { showFilterTypeDialog = true },
            onDismissRequest = { showViewOptions = false },
        )
    }

    if (showFilterTypeDialog) {
        SearchTypeOptionsDialog(
            onDismissRequest = { showFilterTypeDialog = false },
            searchableTypes = state.possibleSearchableTypes,
            excludedSearchableTypes = state.excludedSearchableTypes,
            discoverAvailable = seerrActive,
            discoverEnabled = state.discoverEnabled,
            onClick = viewModel::onClickExcludeSearchableType,
            onClickDiscover = viewModel::onClickExcludeDiscover,
        )
    }

    if (showProgramDialog) {
        val context = LocalContext.current
        val onDismissRequest = { showProgramDialog = false }
        ProgramDialog(
            state = programDialogState.loading,
            canRecord = true,
            onDismissRequest = onDismissRequest,
            onWatch = {
                onDismissRequest.invoke()
                val channelId = it.data.channelId
                if (channelId != null) {
                    viewModel.navigationManager.navigateTo(
                        Destination.Playback(
                            itemId = channelId,
                            positionMs = 0L,
                        ),
                    )
                } else {
                    Toast.makeText(context, "Program has no channel ID", Toast.LENGTH_LONG).show()
                }
            },
            onRecord = { program, series ->
                viewModel.record(
                    programId = program.id,
                    series = series,
                )
                onDismissRequest.invoke()
            },
            onCancelRecord = { program, series ->
                viewModel.cancelRecording(
                    series = series,
                    timerId = if (series) program.data.seriesTimerId else program.data.timerId,
                )
                onDismissRequest.invoke()
            },
        )
    }
}

@Composable
fun SearchCombinedResults(
    result: SearchResult,
    query: String = "",
    focusRequester: FocusRequester,
    /** Routes Up from the top result row to the search field when nothing else sits above the grid. */
    upFocusRequester: FocusRequester? = null,
    /** Where focus lands on the TMDB shelf when the library has no matches. */
    tmdbFocusRequester: FocusRequester? = null,
    /** Turns a TMDB match into a library search for its title. */
    onFindInLibrary: ((com.github.damontecres.wholphin.services.TmdbItem) -> Unit)? = null,
    /**
     * What Seerr has for the same query. It is drawn as its own shelf above the library grid,
     * never merged into it: a title the household does not own is a request, and mixing the two
     * kinds of result in one grid makes the viewer read every poster twice to work out which is
     * which.
     */
    seerrResult: SearchResult = SearchResult.NoQuery,
    onClickItem: (Int, BaseItem) -> Unit,
    onLongClickItem: (Int, BaseItem) -> Unit,
    onPlayItem: (Int, BaseItem) -> Unit,
    onClickPosition: (RowColumn) -> Unit,
    onClickDiscover: (Int, DiscoverItem) -> Unit,
    positionCallback: (columns: Int, position: Int) -> Unit,
    modifier: Modifier = Modifier,
    /** Focused library result, so the page's backdrop follows the card the viewer is on. */
    onFocusItem: (BaseItem) -> Unit = {},
    /** The discovery equivalent, for a page whose results are Seerr items. */
    onFocusDiscoverItem: (DiscoverItem) -> Unit = {},
) {
    when (result) {
        SearchResult.NoQuery -> {}

        SearchResult.Searching -> {
            SearchResultPlaceholder(
                title = stringResource(R.string.results),
                message = stringResource(R.string.searching),
                modifier = modifier.padding(16.dp),
            )
        }

        is SearchResult.Error -> {
            SearchResultPlaceholder(
                title = stringResource(R.string.results),
                message = stringResource(R.string.search_failed),
                messageColor = MaterialTheme.colorScheme.error,
                modifier = modifier.padding(16.dp),
            )
        }

        is SearchResult.Success -> {
            if (result.items.isEmpty()) {
                // Combined mode is also where a TMDB bridge lands ("Search your library"),
                // and those titles are mostly not owned: name the query so the empty state
                // reads as an answer instead of a broken search.
                // Scrolled: the placeholder, the TMDB shelf and the Seerr shelf can be taller
                // than the television, and without a scroll container Down on the TMDB shelf
                // could not bring the shelf below it into view.
                Column(modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    SearchResultPlaceholder(
                        title = stringResource(R.string.results),
                        message =
                            if (query.isNotBlank()) {
                                stringResource(R.string.search_no_results_message, query)
                            } else {
                                stringResource(R.string.no_results)
                            },
                        modifier = Modifier.padding(16.dp),
                    )
                    if (query.isNotBlank()) {
                        TmdbSearchSection(
                            query = query,
                            firstFocusRequester = tmdbFocusRequester,
                            singleRow = true,
                            onFindInLibrary = onFindInLibrary,
                            modifier = Modifier,
                        )
                    }
                    // The library has nothing, but Seerr may be able to fetch it: keeping the
                    // shelf here turns a dead end into a request instead of a sentence.
                    SeerrSearchShelf(
                        result = seerrResult,
                        onClickDiscover = onClickDiscover,
                        onFocusDiscoverItem = onFocusDiscoverItem,
                        firstFocusRequester = remember { FocusRequester() },
                    )
                }
            } else {
                val discoveryShelfFocus = remember { FocusRequester() }
                SearchGrid(
                    items = result.items,
                    focusRequester = focusRequester,
                    upFocusRequester = upFocusRequester,
                    header = {
                        SeerrSearchShelf(
                            result = seerrResult,
                            onClickDiscover = onClickDiscover,
                            onFocusDiscoverItem = onFocusDiscoverItem,
                            firstFocusRequester = discoveryShelfFocus,
                        )
                    },
                    // The library grid comes first, so the TMDB shelf sits under it here too,
                    // matching the per-type search where it follows the library rows.
                    footer = {
                        if (query.isNotBlank()) {
                            TmdbSearchSection(
                                query = query,
                                firstFocusRequester = tmdbFocusRequester,
                                onFindInLibrary = onFindInLibrary,
                                modifier = Modifier.padding(vertical = 4.dp),
                            )
                        }
                    },
                    onClickItem = onClickItem,
                    onLongClickItem = onLongClickItem,
                    onPlayItem = onPlayItem,
                    onClickPosition = onClickPosition,
                    positionCallback = positionCallback,
                    cardContent = { details ->
                        GridCard(
                            item = details.item,
                            onClick = details.onClick,
                            onLongClick = details.onLongClick,
                            modifier =
                                details.mod.onFocusChanged {
                                    if (it.isFocused) details.item?.let(onFocusItem)
                                },
                            fillWidth = details.widthPx,
                        )
                    },
                    modifier = modifier,
                )
            }
        }

        is SearchResult.SuccessSeerr -> {
            if (result.items.isEmpty()) {
                SearchResultPlaceholder(
                    title = stringResource(R.string.results),
                    message =
                        if (query.isNotBlank()) {
                            stringResource(R.string.search_no_results_message, query)
                        } else {
                            stringResource(R.string.no_results)
                        },
                    modifier = modifier.padding(16.dp),
                )
            } else {
                SearchGrid(
                    items = result.items,
                    focusRequester = focusRequester,
                    upFocusRequester = upFocusRequester,
                    onClickItem = onClickDiscover,
                    onLongClickItem = { _, _ -> },
                    onPlayItem = { _, _ -> },
                    onClickPosition = onClickPosition,
                    positionCallback = positionCallback,
                    cardContent = { details ->
                        DiscoverItemCard(
                            item = details.item,
                            onClick = details.onClick,
                            onLongClick = details.onLongClick,
                            modifier =
                                details.mod.onFocusChanged {
                                    if (it.isFocused) details.item?.let(onFocusDiscoverItem)
                                },
                        )
                    },
                    modifier = modifier,
                )
            }
        }
    }
}

@Composable
private fun <T : CardGridItem> SearchGrid(
    items: List<T?>,
    focusRequester: FocusRequester,
    upFocusRequester: FocusRequester? = null,
    onClickItem: (Int, T) -> Unit,
    onLongClickItem: (Int, T) -> Unit,
    onPlayItem: (Int, T) -> Unit,
    onClickPosition: (RowColumn) -> Unit,
    cardContent: @Composable (GridItemDetails<T>) -> Unit,
    positionCallback: (columns: Int, position: Int) -> Unit,
    modifier: Modifier = Modifier,
    header: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(0.dp),
        modifier = modifier,
    ) {
        header?.invoke()
        ItemRowTitle(stringResource(R.string.results))

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            CardGrid(
                pager = items,
                onClickItem = { index, item ->
                    onClickPosition.invoke(RowColumn(COMBINED_ROW, index))
                    onClickItem.invoke(index, item)
                },
                onLongClickItem = onLongClickItem,
                onClickPlay = { index, item ->
                    onClickPosition.invoke(RowColumn(COMBINED_ROW, index))
                    onPlayItem.invoke(index, item)
                },
                letterPosition = { -1 },
                gridFocusRequester = focusRequester,
                upFocusRequester = upFocusRequester,
                showJumpButtons = false,
                showLetterButtons = false,
                positionCallback = positionCallback,
                modifier = Modifier.fillMaxSize(),
                cardContent = cardContent,
            )
        }
        footer?.invoke()
    }
}

/**
 * The external half of a search: what Seerr could fetch if the viewer asked for it.
 *
 * A horizontal shelf rather than part of the result grid. It is allowed to be scrolled past —
 * library results are the answer to "do I have this?", and the request shelf answers the next
 * question without pretending to be part of the first.
 */
@Composable
private fun SeerrSearchShelf(
    result: SearchResult,
    onClickDiscover: (Int, DiscoverItem) -> Unit,
    onFocusDiscoverItem: (DiscoverItem) -> Unit,
    firstFocusRequester: FocusRequester,
) {
    val items = (result as? SearchResult.SuccessSeerr)?.items.orEmpty()
    if (items.isEmpty()) return
    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        ItemRowTitle(stringResource(R.string.requests_and_discovery))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(vertical = 6.dp),
            modifier = Modifier.fillMaxWidth().focusGroup(),
        ) {
            // TMDB ids are separate for films and TV shows, so a film and a show can share an
            // id in one search result; the key includes the type or the LazyRow crashes.
            itemsIndexed(items, key = { _, item -> "${item.type}-${item.id}" }) { index, item ->
                DiscoverItemCard(
                    item = item,
                    onClick = { onClickDiscover(index, item) },
                    onLongClick = {},
                    modifier =
                        Modifier
                            .expressiveAnimateItem(this)
                            .then(
                                if (index == 0) {
                                    Modifier.focusRequester(firstFocusRequester)
                                } else {
                                    Modifier
                                },
                            ).onFocusChanged {
                                if (it.isFocused) onFocusDiscoverItem(item)
                            },
                )
            }
        }
    }
}

@Composable
fun SearchRowResult(
    @StringRes title: Int,
    result: SearchResult,
    rowIndex: Int,
    position: RowColumn,
    focusRequester: FocusRequester,
    /** Routes Up from every card in the top result row back to the field. */
    upFocusRequester: FocusRequester? = null,
    onClickItem: (Int, BaseItem) -> Unit,
    onLongClickItem: (Int, BaseItem) -> Unit,
    onClickPosition: (RowColumn) -> Unit,
    modifier: Modifier = Modifier,
    onClickDiscover: ((Int, DiscoverItem) -> Unit)? = null,
    cardContent: @Composable (
        index: Int,
        item: BaseItem?,
        modifier: Modifier,
        onClick: () -> Unit,
        onLongClick: () -> Unit,
    ) -> Unit,
) {
    when (val r = result) {
        is SearchResult.Error -> {
            SearchResultPlaceholder(
                title = stringResource(title),
                message = stringResource(R.string.search_failed),
                messageColor = MaterialTheme.colorScheme.error,
                modifier = Modifier,
            )
        }

        SearchResult.NoQuery -> {
            // no-op
        }

        SearchResult.Searching -> {
            SearchResultPlaceholder(
                title = stringResource(title),
                message = stringResource(R.string.searching),
                modifier = modifier,
            )
        }

        is SearchResult.Success -> {
            if (r.items.isNotEmpty()) {
                ItemRow(
                    title = stringResource(title),
                    items = r.items,
                    onClickItem = onClickItem,
                    onLongClickItem = onLongClickItem,
                    modifier = modifier,
                    firstCardFocusRequester = focusRequester,
                    upFocusRequester = upFocusRequester,
                    cardContent = cardContent,
                )
            }
        }

        is SearchResult.SuccessSeerr -> {
            if (r.items.isNotEmpty()) {
                ItemRow(
                    title = stringResource(title),
                    items = r.items,
                    onClickItem = { index, item ->
                        onClickPosition.invoke(RowColumn(rowIndex, index))
                        onClickDiscover?.invoke(index, item)
                    },
                    onLongClickItem = { _, _ -> },
                    modifier = modifier,
                    firstCardFocusRequester = focusRequester,
                    upFocusRequester = upFocusRequester,
                    cardContent = { index: Int, item: DiscoverItem?, mod: Modifier, onClick: () -> Unit, onLongClick: () -> Unit ->
                        DiscoverItemCard(
                            item = item,
                            onClick = onClick,
                            onLongClick = onLongClick,
                            showOverlay = true,
                            modifier = mod,
                        )
                    },
                )
            }
        }
    }
}

@Composable
fun SearchResultPlaceholder(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    messageColor: Color = MaterialTheme.colorScheme.onBackground,
) {
    val glass = LocalLiquidGlass.current
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier =
            modifier
                .then(
                    if (glass) {
                        Modifier.glassSurface(
                            shape = GlassTokens.panelShape,
                            tint = GlassTokens.emptyStateTint,
                            elevation = GlassTokens.islandElevation,
                            scrim = 1f,
                        )
                    } else {
                        Modifier
                    },
                ).padding(
                    start = if (glass) 22.dp else 0.dp,
                    end = if (glass) 22.dp else 0.dp,
                    top = if (glass) 16.dp else 0.dp,
                    bottom = if (glass) 16.dp else 32.dp,
                ),
    ) {
        Text(
            text = title,
            style = if (glass) GlassType.rowTitle else MaterialTheme.typography.titleLarge,
            color = if (glass) Color.White else MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = message,
            style = if (glass) GlassType.meta else MaterialTheme.typography.titleMedium,
            color = if (glass) Color.White.copy(alpha = 0.64f) else messageColor,
        )
    }
}
