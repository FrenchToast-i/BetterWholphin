package com.github.damontecres.wholphin.ui.detail.series

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.ChosenStreams
import com.github.damontecres.wholphin.data.ExtrasItem
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.Person
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.ui.AspectRatios
import com.github.damontecres.wholphin.ui.cards.BannerCard
import com.github.damontecres.wholphin.ui.cards.ExtrasRow
import com.github.damontecres.wholphin.ui.cards.PersonRow
import com.github.damontecres.wholphin.ui.components.ErrorMessage
import com.github.damontecres.wholphin.ui.components.HeaderUtils
import com.github.damontecres.wholphin.ui.components.LoadingPage
import com.github.damontecres.wholphin.ui.components.TabDetails
import com.github.damontecres.wholphin.ui.components.TabRow
import com.github.damontecres.wholphin.ui.components.TitleOrLogo
import com.github.damontecres.wholphin.ui.formatSeasonNumber
import com.github.damontecres.wholphin.ui.ifElse
import com.github.damontecres.wholphin.ui.logTab
import com.github.damontecres.wholphin.ui.playback.isPlayKeyUp
import com.github.damontecres.wholphin.ui.onFocusEnter
import com.github.damontecres.wholphin.ui.rememberInt
import com.github.damontecres.wholphin.ui.requestFocusWhenReady
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.GlassPanel
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.expressiveEffectsSpec
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.StringStringProvider
import com.github.damontecres.wholphin.ui.util.rememberDelayedNestedScroll
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.MediaSourceInfo
import org.jellyfin.sdk.model.api.PersonKind
import kotlin.time.Duration
import com.github.damontecres.wholphin.ui.components.isPhoneLayout

@Composable
fun SeriesOverviewContent(
    preferences: UserPreferences,
    series: BaseItem,
    seasons: List<BaseItem?>,
    episodes: EpisodeList,
    seasonExtras: List<ExtrasItem>,
    chosenStreams: ChosenStreams?,
    peopleInEpisode: List<Person>,
    position: SeriesOverviewPosition,
    firstItemFocusRequester: FocusRequester,
    episodeRowFocusRequester: FocusRequester,
    castCrewRowFocusRequester: FocusRequester,
    guestStarRowFocusRequester: FocusRequester,
    extrasRowFocusRequester: FocusRequester,
    onChangeSeason: (Int) -> Unit,
    onFocusEpisode: (Int) -> Unit,
    onClick: (BaseItem) -> Unit,
    onLongClick: (BaseItem) -> Unit,
    playOnClick: (Duration) -> Unit,
    watchOnClick: () -> Unit,
    favoriteOnClick: () -> Unit,
    moreOnClick: () -> Unit,
    overviewOnClick: () -> Unit,
    personOnClick: (Person) -> Unit,
    canDelete: (BaseItem) -> Boolean,
    onConfirmDelete: (BaseItem) -> Unit,
    onClickExtra: (Int, ExtrasItem) -> Unit,
    onChooseVersion: (BaseItem, MediaSourceInfo) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    // The episode row scrolls itself into view: the whole header block above it is taller than
    // the screen, so bringing that block into view left the focused episode cut off at the edge.
    val episodeRowBringIntoView = remember { BringIntoViewRequester() }
    // Top of the focused-episode pane inside the scrolling column. The page is taller than the
    // screen, so the initial focus on the episode row used to scroll just far enough to show the
    // row and sliced the pane above it into a thin strip of clipped overview text. Anchoring the
    // scroll to the pane's top shows the whole pane and the focused row together.
    var headerPaneTop by remember { mutableIntStateOf(0) }
    val scrollState = rememberScrollState()
    var selectedTabIndex by rememberSaveable(position.seasonTabIndex) { mutableIntStateOf(position.seasonTabIndex) }
    LaunchedEffect(selectedTabIndex) {
        logTab("series_overview", selectedTabIndex)
    }
    val tabRowFocusRequester = remember { FocusRequester() }

    val focusedEpisode =
        (episodes as? EpisodeList.Success)?.episodes?.getOrNull(position.episodeRowIndex)
    var pageHasFocus by remember { mutableStateOf(false) }
    var cardRowHasFocus by remember { mutableStateOf(false) }
    // Anchor the focused episode pane at the top of the viewport, for the episode row and for
    // the pane's own controls. Without this the focus system's bring-into-view aligned the
    // episode cards (and later the Play button) to the viewport edge, slicing the focused card
    // in half or scrolling the episode title and synopsis out of view. The cast and guest rows
    // arrive after the row first gets focus, so this runs again when they land.
    LaunchedEffect(cardRowHasFocus, peopleInEpisode.isNotEmpty()) {
        if (cardRowHasFocus) {
            // Let the focus bring-into-view pass finish first, then put the anchor back.
            withFrameNanos { }
            if (headerPaneTop > 0) {
                scrollState.animateScrollTo(headerPaneTop)
            } else {
                episodeRowBringIntoView.bringIntoView()
            }
        }
    }
    val expressive = LocalMaterialExpressive.current
    val dimming by
        animateFloatAsState(
            targetValue = if (pageHasFocus && !cardRowHasFocus) .4f else 1f,
            animationSpec = if (expressive) expressiveEffectsSpec() else androidx.compose.animation.core.spring(),
            label = "pageDimming",
        )

    val scrollConnection = rememberDelayedNestedScroll()
    var requestFocusAfterSeason by remember { mutableStateOf(false) }

    val tabFocusRequesters = remember(seasons) { List(seasons.size) { FocusRequester() } }
    val contentFocusRequesters = remember(seasons) { List(seasons.size) { FocusRequester() } }
    val tabs =
        seasons.mapIndexed { index, season ->
            TabDetails(
                title =
                    StringStringProvider(
                        season?.name
                            ?: season?.data?.indexNumber?.let { formatSeasonNumber(it) }
                            ?: "",
                    ),
                tabFocusRequester = tabFocusRequesters[index],
                contentFocusRequester = contentFocusRequesters[index],
            )
        }

    val currentOnChangeSeason by rememberUpdatedState(onChangeSeason)

    Box(
        modifier =
            modifier
                .fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(vertical = 16.dp)
                    .focusGroup()
                    .nestedScroll(scrollConnection)
                    .verticalScroll(scrollState)
                    .onFocusChanged { pageHasFocus = it.hasFocus },
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier =
                    Modifier
                        .focusGroup()
                        .bringIntoViewRequester(bringIntoViewRequester),
            ) {
                val phoneHeader = isPhoneLayout()
                val paddingValues =
                    remember(preferences.appPreferences.interfacePreferences.showClock, phoneHeader) {
                        if (preferences.appPreferences.interfacePreferences.showClock && !phoneHeader) {
                            PaddingValues(start = 0.dp, end = 184.dp)
                        } else {
                            PaddingValues(start = 0.dp, end = 16.dp)
                        }
                    }
                TitleOrLogo(
                    item = series,
                    showLogo = preferences.appPreferences.interfacePreferences.showLogos,
                    modifier = Modifier.padding(start = HeaderUtils.startPadding),
                )
                // Seasons belong to the show, so they sit under the show's own logo rather
                // than above it. Above the title they read as a second row of page chrome;
                // here they read as a picker for the episode list underneath.
                TabRow(
                    selectedTabIndex = selectedTabIndex,
                    tabs = tabs,
                    onClick =
                        remember {
                            {
                                selectedTabIndex = it
                                currentOnChangeSeason(it)
                                requestFocusAfterSeason = true
                            }
                        },
                    modifier =
                        Modifier
                            .focusRequester(tabRowFocusRequester)
                            .padding(paddingValues)
                            .padding(top = 6.dp, bottom = 4.dp)
                            // Glass mode hugs its tabs; only the classic strip needs the width.
                            .then(if (LocalLiquidGlass.current) Modifier else Modifier.fillMaxWidth()),
                )
                val glassPane = LocalLiquidGlass.current
                val anchorPane: () -> Unit = {
                    scope.launch {
                        if (headerPaneTop > 0) {
                            scrollState.animateScrollTo(headerPaneTop)
                        } else {
                            bringIntoViewRequester.bringIntoView()
                        }
                    }
                }
                val episodeOverviewOnFocus: (FocusState) -> Unit = {
                    if (it.isFocused) {
                        anchorPane()
                    }
                }
                // The actions belong above the episode row. Below it they sat past the bottom
                // of a 1080p screen: the viewer opened a show and saw artwork, episode cards
                // cut off at the edge, and no Play button at all. In glass mode the copy and
                // the actions share one pane, the same arrangement the series and movie pages
                // use, instead of the buttons floating on bare artwork.
                val episodeActions: @Composable () -> Unit = {
                    focusedEpisode?.let { ep ->
                        FocusedEpisodeFooter(
                            preferences = preferences,
                            ep = ep,
                            chosenStreams = chosenStreams,
                            playOnClick = playOnClick,
                            moreOnClick = moreOnClick,
                            watchOnClick = {
                                watchOnClick.invoke()
                                episodeRowFocusRequester.tryRequestFocus()
                            },
                            favoriteOnClick = favoriteOnClick,
                            buttonOnFocusChanged = {},
                            canDelete = canDelete.invoke(ep),
                            onConfirmDelete = { onConfirmDelete.invoke(ep) },
                            onChooseVersion = { onChooseVersion.invoke(ep, it) },
                            modifier =
                                Modifier
                                    .padding(top = if (glassPane) 0.dp else 4.dp)
                                    .fillMaxWidth()
                                    .focusGroup()
                                    .onFocusEnter {
                                        anchorPane()
                                    },
                        )
                    }
                }
                if (glassPane) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = if (isPhoneLayout()) 0.dp else GlassTokens.screenInset,
                                    end = if (isPhoneLayout()) 0.dp else GlassTokens.screenInset,
                                    top = 8.dp,
                                    bottom = 10.dp,
                                ).onGloballyPositioned {
                                        headerPaneTop = it.positionInParent().y.toInt()
                                    },
                    ) {
                        GlassPanel(
                            modifier = Modifier.fillMaxWidth(if (isPhoneLayout()) 1f else 0.66f),
                            scrim = 1f,
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier =
                                    Modifier
                                        .padding(horizontal = 20.dp, vertical = 18.dp)
                                        .bringIntoViewRequester(bringIntoViewRequester),
                            ) {
                                FocusedEpisodeHeader(
                                    preferences = preferences,
                                    ep = focusedEpisode,
                                    chosenStreams = chosenStreams,
                                    overviewOnClick = overviewOnClick,
                                    overviewOnFocus = episodeOverviewOnFocus,
                                    modifier = Modifier.fillMaxWidth(),
                                    inPane = true,
                                )
                                episodeActions()
                            }
                        }
                    }
                } else {
                    FocusedEpisodeHeader(
                        preferences = preferences,
                        ep = focusedEpisode,
                        chosenStreams = chosenStreams,
                        overviewOnClick = overviewOnClick,
                        overviewOnFocus = episodeOverviewOnFocus,
                        // The pane's own drop shadow would otherwise fill the column's 4dp gap and
                        // fuse it to the season strip above and the episode row below.
                        modifier =
                            Modifier
                                .fillMaxWidth(.6f)
                                .padding(top = 8.dp, bottom = 10.dp)
                                .onGloballyPositioned {
                                    headerPaneTop = it.positionInParent().y.toInt()
                                },
                    )
                    episodeActions()
                }

//                key(position.seasonTabIndex) {
                when (val eps = episodes) {
                    EpisodeList.Loading -> {
                        LoadingPage()
                    }

                    is EpisodeList.Error -> {
                        ErrorMessage(eps.message, eps.exception)
                    }

                    is EpisodeList.Success -> {
                        // A new season is a new row: its scroll position and focus start at the
                        // season's focused episode instead of the old season's scroll offset.
                        key(eps.seasonId) {
                        if (requestFocusAfterSeason) {
                            // Changing seasons, so move focus once the new episodes are loaded
                            LaunchedEffect(Unit) {
                                firstItemFocusRequester.requestFocusWhenReady()
                                requestFocusAfterSeason = false
                            }
                        }
                        val state = rememberLazyListState(position.episodeRowIndex)
                        var epPosition by rememberInt(position.episodeRowIndex)
                        LazyRow(
                            state = state,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            modifier =
                                Modifier
                                    .bringIntoViewRequester(episodeRowBringIntoView)
                                    .focusRestorer(episodeRowFocusRequester)
//                                    .focusRequester(episodeRowFocusRequester)
                                    .onFocusChanged {
                                        cardRowHasFocus = it.hasFocus
                                    },
                        ) {
                            itemsIndexed(eps.episodes) { episodeIndex, episode ->
                                val interactionSource = remember { MutableInteractionSource() }
                                if (interactionSource.collectIsFocusedAsState().value) {
                                    onFocusEpisode.invoke(episodeIndex)
                                }
                                BannerCard(
                                    name = episode?.name,
                                    item = episode,
                                    aspectRatio =
                                        episode
                                            ?.aspectRatio
                                            ?.coerceAtLeast(AspectRatios.FOUR_THREE)
                                            ?: (AspectRatios.WIDE),
                                    cornerText = episode?.ui?.episodeCornerText,
                                    played = episode?.data?.userData?.played ?: false,
                                    playPercent =
                                        episode?.data?.userData?.playedPercentage
                                            ?: 0.0,
                                    onClick = {
                                        epPosition = episodeIndex
                                        if (episode != null) onClick.invoke(episode)
                                    },
                                    onLongClick = {
                                        epPosition = episodeIndex
                                        if (episode != null) onLongClick.invoke(episode)
                                    },
                                    modifier =
                                        Modifier
                                            .ifElse(
                                                episodeIndex == position.episodeRowIndex,
                                                Modifier
                                                    .focusRequester(firstItemFocusRequester),
                                            ).ifElse(
                                                episodeIndex == epPosition,
                                                Modifier.focusRequester(episodeRowFocusRequester),
                                            ).background(
                                                // A black backing is invisible against the classic
                                                // page and a black brick over artwork: glass mode
                                                // lets the dimming alone carry the unfocused cards.
                                                // Expressive uses a tonal card backing instead.
                                                when {
                                                    LocalLiquidGlass.current -> Color.Transparent
                                                    episodeIndex == position.episodeRowIndex -> Color.Transparent
                                                    LocalMaterialExpressive.current ->
                                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                                    else -> Color.Black
                                                },
                                                shape =
                                                    if (LocalMaterialExpressive.current) {
                                                        ExpressiveTokens.cardShape
                                                    } else {
                                                        RoundedCornerShape(8.dp)
                                                    },
                                            ).graphicsLayer {
                                                alpha =
                                                    if (episodeIndex != position.episodeRowIndex) {
                                                        dimming
                                                    } else {
                                                        1f
                                                    }
                                            }.onKeyEvent {
                                                if (episode != null && isPlayKeyUp(it)) {
                                                    onClick.invoke(episode)
                                                    return@onKeyEvent true
                                                }
                                                return@onKeyEvent false
                                            },
                                    interactionSource = interactionSource,
                                    cardHeight = 120.dp,
                                    useSeriesForPrimary = false,
                                )
                            }
                        }
                        }
                    }
//                    }
                }

            }

            val (guestStars, castAndCrew) =
                remember(peopleInEpisode) {
                    peopleInEpisode.partition { it.type == PersonKind.GUEST_STAR }
                }

            AnimatedVisibility(
                visible = peopleInEpisode.isNotEmpty(),
                enter = if (expressive) fadeIn(animationSpec = expressiveEffectsSpec()) else fadeIn(),
                exit = if (expressive) fadeOut(animationSpec = expressiveEffectsSpec()) else fadeOut(),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (castAndCrew.isNotEmpty()) {
                        PersonRow(
                            title = R.string.cast_and_crew,
                            people = castAndCrew,
                            onClick = personOnClick,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .focusRequester(castCrewRowFocusRequester),
                        )
                    }
                    if (guestStars.isNotEmpty()) {
                        PersonRow(
                            title = R.string.guest_stars,
                            people = guestStars,
                            onClick = personOnClick,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .focusRequester(guestStarRowFocusRequester),
                        )
                    }
                }
            }
            AnimatedVisibility(
                visible = seasonExtras.isNotEmpty(),
                enter = if (expressive) fadeIn(animationSpec = expressiveEffectsSpec()) else fadeIn(),
                exit = if (expressive) fadeOut(animationSpec = expressiveEffectsSpec()) else fadeOut(),
            ) {
                ExtrasRow(
                    extras = seasonExtras,
                    onClickItem = onClickExtra,
                    onLongClickItem = { _, _ -> },
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .focusRequester(extrasRowFocusRequester),
                )
            }
        }
    }
}
