package com.github.damontecres.wholphin.ui.main

import android.text.format.DateFormat
import com.github.damontecres.wholphin.preferences.AppThemeColors
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.valentinilk.shimmer.ShimmerBounds
import com.valentinilk.shimmer.rememberShimmer
import com.valentinilk.shimmer.shimmer
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.HomeRowConfig
import com.github.damontecres.wholphin.services.TmdbItem
import com.github.damontecres.wholphin.ui.Cards
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.cards.ItemRow
import com.github.damontecres.wholphin.ui.cards.glassCardBorder
import com.github.damontecres.wholphin.ui.cards.glassCardGlow
import com.github.damontecres.wholphin.ui.cards.glassCardMotion
import com.github.damontecres.wholphin.ui.cards.glassCardScale
import com.github.damontecres.wholphin.ui.cards.glassCardShape
import com.github.damontecres.wholphin.ui.data.RowColumn
import com.github.damontecres.wholphin.ui.detail.livetv.LiveRed
import com.github.damontecres.wholphin.ui.detail.music.StarRadioRowCard
import com.github.damontecres.wholphin.ui.formatDuration
import com.github.damontecres.wholphin.ui.playback.isPlayKeyUp
import com.github.damontecres.wholphin.ui.playback.playable
import com.github.damontecres.wholphin.ui.roundMinutes
import com.github.damontecres.wholphin.ui.theme.ChristmasMode
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.ExpressiveType
import com.github.damontecres.wholphin.ui.theme.GlassPanel
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.LiveMaterialShape
import com.github.damontecres.wholphin.ui.theme.LivePulseDot
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.LocalReduceMotion
import com.github.damontecres.wholphin.ui.theme.LocalTheme
import com.github.damontecres.wholphin.ui.theme.PhoneTokens
import com.github.damontecres.wholphin.ui.theme.expressiveEffectsSpec
import com.github.damontecres.wholphin.ui.theme.expressiveScale
import com.github.damontecres.wholphin.ui.theme.glassAnimateItem
import com.github.damontecres.wholphin.ui.theme.expressiveSpatialSpec
import com.github.damontecres.wholphin.ui.util.ProgramTime
import com.github.damontecres.wholphin.util.HomeRowLoadingState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.ImageType
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import com.github.damontecres.wholphin.ui.components.LocalPhoneTabReselect
import com.github.damontecres.wholphin.ui.components.phoneTouchClick
import com.github.damontecres.wholphin.ui.components.isPhoneLayout

/**
 * The new home surface.
 *
 * The page is deliberately a small number of distinct shapes rather than a stack of identical
 * rows: one full-screen carousel, a live rail, one landscape Keep Going rail, one mixed New
 * shelf, the library's own recommendation rail, then the viewer's configured library rows. The
 * carousel fills the opening screen and the rows wait one press down; that rhythm is what makes
 * the page readable from the sofa before any card is focused.
 *
 * Every item is real. The live rail is fed only by actual `TvPrograms` rows with a channel id;
 * there is no synthetic schedule, no on-air channel, and no score placeholder. If the tuner has
 * nothing on, the rail is absent and the page becomes shorter rather than inventing a broadcast.
 */
@Composable
internal fun RenovatedHomeContent(
    homeRows: List<HomeRowLoadingState>,
    rowConfigs: List<HomeRowConfig>,
    onFocusPosition: (RowColumn) -> Unit,
    onClickItem: (RowColumn, BaseItem) -> Unit,
    onLongClickItem: (RowColumn, BaseItem) -> Unit,
    onPlayItem: (BaseItem) -> Unit,
    onOpenItem: (BaseItem) -> Unit,
    onUpdateBackdrop: (BaseItem) -> Unit,
    forYouState: ForYouViewModel.State,
    showViewMore: Boolean,
    onClickViewMore: (RowColumn, HomeRowLoadingState.Success) -> Unit,
    /** The season's shelf. Already empty outside December and the first days of January. */
    holidayItems: List<BaseItem> = emptyList(),
    /**
     * Whether the page draws the For You shelf. Off in living room mode, where the page is a
     * set of things to watch and not a set of suggestions.
     */
    forYouEnabled: Boolean = true,
    /** Optional My List shelf, drawn below New and hidden by the shelf itself when empty. */
    myListShelf: (@Composable () -> Unit)? = null,
    /** "Because you're watching ..." from TMDB; hidden when there is no key or no seed. */
    tmdbHomeState: TmdbHomeViewModel.State = TmdbHomeViewModel.State.Hidden,
    onTmdbHomeFocus: (TmdbItem) -> Unit = {},
    /** TMDB's weekly Top 10; hidden when there is no key. */
    tmdbTopTenState: TmdbTopTenViewModel.State = TmdbTopTenViewModel.State.Hidden,
    onTmdbTopTenFocus: (TmdbItem) -> Unit = {},
    /** Seerr requests still being fetched; hidden when Seerr is not connected or idle. */
    seerrRequestsState: SeerrRequestsViewModel.State = SeerrRequestsViewModel.State.Hidden,
    onSeerrFocus: (TmdbItem) -> Unit = {},
    onFindTmdbInLibrary: (TmdbItem) -> Unit = {},
    /** Opens the Star 102.5 station page from the leading card of a Music row. */
    onOpenStarRadio: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val glass = LocalLiquidGlass.current
    val expressive = LocalMaterialExpressive.current
    // Home is full-bleed so the hero carousel's artwork and scrims reach the television edges.
    // The shelves below keep the same page inset the hero copy and the top bar use.
    // Phone shelves and the hero share one 16dp side margin, so their left edges line up.
    val phone = isPhoneLayout()
    val phonePortrait = com.github.damontecres.wholphin.ui.components.isPhonePortrait()
    val shelfInset =
        when {
            phone -> Modifier.padding(horizontal = PhoneTokens.side)
            glass -> Modifier.padding(horizontal = GlassTokens.screenInset)
            else -> Modifier
        }
    val now = rememberTickingNow()
    val feed = remember(homeRows, rowConfigs, now) { buildHomeFeed(homeRows, rowConfigs, now) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val reduceMotion = LocalReduceMotion.current
    // Tapping the active Home tab brings the page back to the hero instead of reloading it.
    val phoneTabReselect = LocalPhoneTabReselect.current
    LaunchedEffect(phoneTabReselect) {
        if (phoneTabReselect > 0) {
            if (reduceMotion) listState.scrollToItem(0) else listState.animateScrollToItem(0)
        }
    }
    // Height of the compact hero item, used to pull it clear of the top bar after a collapse.
    val compactHeroPx = with(LocalDensity.current) { GlassHeroCompactTotalHeight.toPx().toInt() }
    val defaultBringIntoViewSpec = LocalBringIntoViewSpec.current
    // Space a shelf card is aligned to when focus moves inside the shelves: the top bar's
    // reserved contentTop plus the room a shelf heading and subtitle need above its cards.
    val shelfAbovePx =
        with(LocalDensity.current) { ((if (phone) 0.dp else GlassTokens.contentTop) + 72.dp).toPx() }
    val homeBringIntoViewSpec =
        remember(defaultBringIntoViewSpec, shelfAbovePx) {
            HomeBringIntoViewSpec(shelfAbovePx, defaultBringIntoViewSpec)
        }
    val leadFocus = remember { FocusRequester() }
    var initialFocusTaken by remember { mutableStateOf(false) }
    // Kept here, not inside the carousel item: scrolling the hero out of the LazyColumn and back
    // must return to the same title instead of resetting to the first slide.
    var activeSlideKey by rememberSaveable { mutableStateOf<String?>(null) }
    // Glass collapses the full-screen hero into a compact row at the top of the shelves while the
    // viewer is in the shelves, and expands it again when focus returns to the hero.
    var heroExpanded by rememberSaveable { mutableStateOf(true) }
    // Whether a control inside the hero (its Play button) currently holds focus. The first-focus
    // effect below waits for this instead of trusting requestFocus(): on a cold start the hero item
    // may not be laid out yet, and focus otherwise stayed on the top bar's profile disc.
    var heroFocused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    // "Waiting for you": when nothing is mid-watch, the shows with an episode already in the
    // library lead the page instead of the newest arrival. See [WaitingForYouPlanner].
    val waitingForYou =
        remember(homeRows) {
            val watchRows =
                homeRows
                    .filterIsInstance<HomeRowLoadingState.Success>()
                    .filter { row ->
                        val type = row.rowType
                        type is HomeRowConfig.ContinueWatching ||
                            type is HomeRowConfig.ContinueWatchingCombined ||
                            type is HomeRowConfig.NextUp
                    }.map { it.items }
            WaitingForYouPlanner.plan(watchRows, WaitingForYouPlanner.nextUpItems(homeRows))
        }
    val waitingShows = if (waitingForYou.isNotEmpty() && feed.leadKind != HomeLeadKind.LIVE) waitingForYou else emptyList()
    // The full-screen carousel is the page's opening frame: things to watch now, led by the shows
    // with an episode waiting, then the feed's own lead, Keep Going, live and new titles. Rows
    // below stay exactly where they were.
    val carouselSlides = remember(feed, waitingShows) { buildCarouselSlides(feed, waitingShows) }
    val firstSlideId = carouselSlides.firstOrNull()?.item?.id

    LaunchedEffect(firstSlideId) {
        if (firstSlideId == null) return@LaunchedEffect
        // The page opens on the action, not on a poster. A viewer sitting down should be able to
        // press Select once and start the thing the page is recommending.
        if (!initialFocusTaken) {
            // A page restored after a round trip can carry the previous scroll offset. Reset it
            // before asking for focus: the carousel fills the first screen, so a leftover offset
            // would tuck its copy under the floating bar.
            listState.scrollToItem(0)
            // Keep asking until the hero actually reports focus. A single request can fail to
            // land while the first snapshot is still arriving on a slow cold start, and the top
            // bar's profile disc would then keep focus, leaving the carousel unreachable by
            // left/right. The loop also stops as soon as the viewer moves into the shelves.
            repeat(80) {
                if (heroFocused) {
                    initialFocusTaken = true
                    listState.scrollToItem(0)
                    return@LaunchedEffect
                }
                if (initialFocusTaken) {
                    // A shelf took focus instead (the viewer moved into the page before the
                    // hero reported focus). Leave the list where the viewer is instead of
                    // pulling it back to the top.
                    return@LaunchedEffect
                }
                runCatching { leadFocus.requestFocus() }
                delay(60)
            }
            // Focus never landed (restoration took it elsewhere); still do not leave the list
            // wherever the previous visit left it.
            listState.scrollToItem(0)
        }
    }

    val excludeIds =
        remember(feed.lead, feed.keepGoing, waitingShows) {
            buildSet {
                feed.lead?.item?.let { add(it.data.seriesId ?: it.id) }
                waitingShows.forEach { show -> show.seriesId?.let { add(it) } }
                feed.keepGoing.forEach { add(it.item.data.seriesId ?: it.item.id) }
                feed.newItems.forEach { add(it.item.data.seriesId ?: it.item.id) }
            }
        }
    // The season is said in the hero copy: the greeting and countdown sit above the logo in the
    // carousel's frame, so the season and the first thing to watch share one full screen. The
    // old full-width ChristmasScene banner no longer sits above the carousel.
    val season = ChristmasMode.season(now.toLocalDate())
    val christmas = LocalTheme.current == AppThemeColors.CHRISTMAS
    val inSeason = christmas && season != null
    val greeting = if (season != null && inSeason) christmasGreeting(season) else null
    val greetingSubtitle = if (greeting != null && season != null) christmasSubtitle(season) else null
    val liveRail =
        if (feed.leadKind == HomeLeadKind.LIVE) {
            feed.live.filterNot { it.item.id == feed.lead?.item?.id }
        } else {
            feed.live
        }
    val forYouItems =
        remember(forYouState, excludeIds) {
            (forYouState as? ForYouViewModel.State.Ready)
                ?.visibleItems(excludeIds)
                .orEmpty()
        }

    fun LazyListScope.emitShelves() {
            // Shelves restore the platform bring-into-view spec for their horizontal rows; the
            // outer LazyColumn keeps the shelf-aligned spec that clears the top bar.
            fun shelf(key: String, content: @Composable LazyItemScope.() -> Unit) {
                item(key = key) {
                    val itemScope = this
                    // A little air above each shelf on the phone: after the hero scrolls away a
                    // row heading sat flush under the top bar capsule.
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(top = if (phonePortrait) 8.dp else 0.dp),
                    ) {
                        CompositionLocalProvider(LocalBringIntoViewSpec provides defaultBringIntoViewSpec) {
                            itemScope.content()
                        }
                    }
                }
            }
            if (liveRail.isNotEmpty()) {
                shelf("live") {
                    LiveNowSection(
                        items = liveRail,
                        now = now,
                        onFocusPosition = onFocusPosition,
                        onClick = onClickItem,
                        onUpdateBackdrop = onUpdateBackdrop,
                        modifier = homeItemMotion().then(shelfInset),
                    )
                }
            }

            // The season sits above Keep Going: in December the viewer's own Christmas films
            // are the more wanted answer than the episode they left unfinished in October.
            if (holidayItems.isNotEmpty()) {
                shelf("holiday") {
                    HolidayShelf(
                        items = holidayItems,
                        onClickItem = onOpenItem,
                        onPlayItem = onPlayItem,
                        onFocusItem = { item -> item?.let(onUpdateBackdrop) },
                        modifier = Modifier.fillMaxWidth().then(shelfInset).then(homeItemMotion()),
                    )
                }
            }

            if (feed.keepGoing.isNotEmpty()) {
                shelf("keep_going") {
                    KeepGoingSection(
                        items = feed.keepGoing,
                        onFocusPosition = onFocusPosition,
                        onClick = onClickItem,
                        onLongClick = onLongClickItem,
                        onPlay = onPlayItem,
                        onUpdateBackdrop = onUpdateBackdrop,
                        modifier = homeItemMotion().then(shelfInset),
                    )
                }
            }

            if (feed.newItems.isNotEmpty()) {
                shelf("new") {
                    NewSection(
                        items = feed.newItems,
                        onFocusPosition = onFocusPosition,
                        onClick = onClickItem,
                        onLongClick = onLongClickItem,
                        onPlay = onPlayItem,
                        onUpdateBackdrop = onUpdateBackdrop,
                        modifier = homeItemMotion().then(shelfInset),
                    )
                }
            }

            if (myListShelf != null) {
                shelf("my_list") {
                    Box(modifier = Modifier.fillMaxWidth().then(shelfInset).then(homeItemMotion())) { myListShelf() }
                }
            }

            // For You is local library material; it hides itself when there is not enough history
            // or fewer than four suitable titles. Keeping it here, below New, means the page's
            // recommendations never push the household's own shelves below the fold. Checking
            // the visible count here also avoids emitting an empty lazy item and its spacing.
            if (forYouEnabled && forYouState is ForYouViewModel.State.Ready && forYouItems.size >= FOR_YOU_MIN_VISIBLE) {
                shelf("for_you") {
                    ForYouShelf(
                        state = forYouState,
                        excludeIds = excludeIds,
                        onClickItem = onOpenItem,
                        onPlayItem = onPlayItem,
                        onFocusItem = { item -> item?.let(onUpdateBackdrop) },
                        modifier = Modifier.fillMaxWidth().then(shelfInset).then(homeItemMotion()),
                    )
                }
            }

            if (tmdbHomeState is TmdbHomeViewModel.State.Ready) {
                shelf("tmdb_home") {
                    TmdbHomeShelf(
                        state = tmdbHomeState,
                        onFindInLibrary = onFindTmdbInLibrary,
                        onFocusItem = onTmdbHomeFocus,
                        onFocusSeed = { item -> item?.let(onUpdateBackdrop) },
                        modifier = Modifier.fillMaxWidth().then(shelfInset).then(homeItemMotion()),
                    )
                }
            }

            if (seerrRequestsState is SeerrRequestsViewModel.State.Ready) {
                shelf("seerr_requests") {
                    SeerrRequestShelf(
                        state = seerrRequestsState,
                        onFindInLibrary = onFindTmdbInLibrary,
                        onFocusItem = onSeerrFocus,
                        modifier = Modifier.fillMaxWidth().then(shelfInset).then(homeItemMotion()),
                    )
                }
            }

            if (feed.library.isNotEmpty()) {
                item(key = "library_label") {
                    CompositionLocalProvider(LocalBringIntoViewSpec provides defaultBringIntoViewSpec) {
                    HomeSectionHeader(
                        title = stringResource(R.string.your_library),
                        subtitle = null,
                        modifier = Modifier.padding(top = if (phonePortrait) 8.dp else 4.dp).then(shelfInset),
                    )
                    }
                }
                items(
                    items = feed.library,
                    key = { "library_${it.index}" },
                ) { libraryRow ->
                    CompositionLocalProvider(LocalBringIntoViewSpec provides defaultBringIntoViewSpec) {
                        LibraryShelf(
                            entry = libraryRow,
                            showViewMore = showViewMore,
                            onClickItem = onClickItem,
                            onLongClickItem = onLongClickItem,
                            onPlayItem = onPlayItem,
                            onFocusPosition = onFocusPosition,
                            onUpdateBackdrop = onUpdateBackdrop,
                            onClickViewMore = onClickViewMore,
                            onOpenStarRadio = onOpenStarRadio,
                            modifier = homeItemMotion().then(shelfInset),
                        )
                    }
                }
            }

            if (tmdbTopTenState is TmdbTopTenViewModel.State.Ready) {
                shelf("tmdb_top_ten") {
                    TmdbTopTenShelf(
                        state = tmdbTopTenState,
                        onFindInLibrary = onFindTmdbInLibrary,
                        onFocusItem = onTmdbTopTenFocus,
                        modifier = Modifier.fillMaxWidth().then(shelfInset).then(homeItemMotion()),
                    )
                }
            }

            item(key = "bottom") {
                // The phone shell already keeps the page above the bottom bar, so the list needs
                // only a small tail of air instead of a full card height.
                Spacer(Modifier.height(if (phone) PhoneTokens.side else Cards.height2x3 + 24.dp))
            }
    }

    val shelfSpacing =
        when {
            phonePortrait -> 16.dp
            expressive -> 20.dp
            else -> 18.dp
        }
    if (glass) {
        // A focus scroll that leaves the collapsed hero as the leading item part-way under the
        // floating bar hides its title. Once scrolling settles, pull the list back to offset 0;
        // once the list has moved past the hero item it scrolls off the top as before.
        LaunchedEffect(listState, heroExpanded, reduceMotion, compactHeroPx) {
            if (heroExpanded) return@LaunchedEffect
            snapshotFlow {
                Triple(
                    listState.isScrollInProgress,
                    listState.firstVisibleItemIndex,
                    listState.firstVisibleItemScrollOffset,
                )
            }.collectLatest { (scrolling, index, offset) ->
                if (scrolling || !shouldResetCompactHeroScroll(index, offset, compactHeroPx)) {
                    return@collectLatest
                }
                // Let any follow-up focus scroll land before deciding where the list rests.
                delay(if (reduceMotion) 0 else 90)
                if (
                    !listState.isScrollInProgress &&
                    shouldResetCompactHeroScroll(
                        listState.firstVisibleItemIndex,
                        listState.firstVisibleItemScrollOffset,
                        compactHeroPx,
                    )
                ) {
                    // Launch the reset outside this collector: the animation changes the list
                    // state, so collectLatest would cancel it on its own first frame and the
                    // compact hero would stay part-scrolled under the bar.
                    scope.launch {
                        if (reduceMotion) {
                            listState.scrollToItem(0)
                        } else {
                            listState.animateScrollToItem(0)
                        }
                    }
                }
            }
        }
        // The hero is the first LazyColumn item, not a fixed panel above the list. When focus
        // moves down it collapses to the compact row height and then scrolls off the top with
        // the shelves like any other row; pressing Up brings it back and expands it.
        BoxWithConstraints(modifier = modifier.fillMaxSize()) {
            val viewportHeight = maxHeight
            if (phonePortrait) {
                // Phone portrait shelves read over the page's artwork; a soft dark wash below the
                // hero keeps white row titles and cards legible without a hard-edged panel.
                Box(
                    modifier =
                        Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    0.45f to Color.Black.copy(alpha = 0.28f),
                                    1f to Color.Black.copy(alpha = 0.58f),
                                ),
                            ),
                )
            }
            CompositionLocalProvider(LocalBringIntoViewSpec provides homeBringIntoViewSpec) {
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(shelfSpacing),
                contentPadding = PaddingValues(0.dp),
                modifier =
                    Modifier
                        .fillMaxSize()
                        // Focus landing on a shelf (not the hero) means the first focus is resolved,
                        // so the initial-focus retry loop must not pull it back up to the hero.
                        .onFocusChanged { if (it.hasFocus && !heroFocused) initialFocusTaken = true },
            ) {
                if (carouselSlides.isNotEmpty()) {
                    item(key = "hero") {
                        CompositionLocalProvider(LocalBringIntoViewSpec provides defaultBringIntoViewSpec) {
                        GlassHomeHeroStage(
                            slides = carouselSlides,
                            activeSlideKey = activeSlideKey,
                            onActiveSlideKeyChange = { activeSlideKey = it },
                            expanded = heroExpanded,
                            onHeroFocusChange = { focused ->
                                heroFocused = focused
                                heroExpanded = focused
                                homeBringIntoViewSpec.alignShelvesToTop = !focused
                                if (focused) {
                                    // Always re-anchor on return: even when the collapsed row rested
                                    // at offset 0, expanding it to the full hero can leave the list
                                    // part-scrolled and tuck the copy under the top bar.
                                    scope.launch {
                                        if (reduceMotion) {
                                            listState.scrollToItem(0)
                                        } else {
                                            listState.animateScrollToItem(0)
                                        }
                                    }
                                }
                            },
                            onRequestFocusDown = {
                                // Collapse first, then wait for the shelf rows to rise under the
                                // compact row and move focus into the first shelf card. The spec
                                // aligns the focused shelf below the bar as it scrolls; the
                                // settled leading compact hero is then pulled back to offset 0.
                                heroExpanded = false
                                homeBringIntoViewSpec.alignShelvesToTop = true
                                scope.launch {
                                    for (attempt in 0 until 48) {
                                        if (focusManager.moveFocus(FocusDirection.Down)) break
                                        delay(24)
                                    }
                                }
                            },
                            now = now,
                            greeting = greeting,
                            greetingSubtitle = greetingSubtitle,
                            focusRequester = leadFocus,
                            onPlay = onPlayItem,
                            onDetails = onOpenItem,
                            onUpdateBackdrop = onUpdateBackdrop,
                            fullHeight = viewportHeight,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        }
                    }
                } else {
                    item(key = "lead_fallback") {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(top = if (phone) 0.dp else GlassTokens.contentTop)
                                .then(shelfInset),
                        ) {
                            when {
                                homeRows.any { it is HomeRowLoadingState.Pending || it is HomeRowLoadingState.Loading } ->
                                    HomeLeadSkeleton()
                                else -> HomeEmptyState()
                            }
                        }
                    }
                }
                emitShelves()
            }
            }
        }
    } else {
        Box(modifier = modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(shelfSpacing),
                // No content padding: fillParentMaxHeight subtracts it, so any bottom padding would
                // shrink the "full-screen" hero below the screen height and let rows peek in. The
                // bottom clearance lives in the trailing spacer item instead.
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
            item(key = "lead") {
                if (carouselSlides.isNotEmpty()) {
                    HomeHeroCarousel(
                        slides = carouselSlides,
                        activeSlideKey = activeSlideKey,
                        onActiveSlideKeyChange = { activeSlideKey = it },
                        now = now,
                        greeting = greeting,
                        greetingSubtitle = greetingSubtitle,
                        focusRequester = leadFocus,
                        onPlay = onPlayItem,
                        onDetails = onOpenItem,
                        onUpdateBackdrop = onUpdateBackdrop,
                        onHeroFocusChange = { focused ->
                            // Returning to the hero from the shelves used to leave the list
                            // part-scrolled, tucking the greeting, kicker and logo of the focused
                            // hero control under the floating top bar. Anchor the carousel again
                            // so the full hero copy is in view.
                            if (
                                focused &&
                                (listState.firstVisibleItemIndex != 0 || listState.firstVisibleItemScrollOffset != 0)
                            ) {
                                scope.launch {
                                    if (reduceMotion) {
                                        listState.scrollToItem(0)
                                    } else {
                                        listState.animateScrollToItem(0)
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().fillParentMaxHeight(),
                    )
                } else {
                    val topInset = if (glass) { if (phone) 0.dp else GlassTokens.contentTop } else 8.dp
                    Box(Modifier.fillMaxWidth().padding(top = topInset).then(shelfInset)) {
                        when {
                            homeRows.any { it is HomeRowLoadingState.Pending || it is HomeRowLoadingState.Loading } -> HomeLeadSkeleton()
                            else -> HomeEmptyState()
                        }
                    }
                }
            }

                emitShelves()
            }
        }
    }
}

/**
 * List item motion for the home shelves.
 *
 * Expressive keeps its own Material item springs. Glass shelves arrive one by one as their
 * requests finish, so each one fades and slides in on [glassAnimateItem]'s slightly under-damped
 * spring instead of appearing between two frames; a row that reorders settles on the same spring.
 * Classic and reduced motion leave the list still.
 */
@Composable
private fun LazyItemScope.homeItemMotion(): Modifier =
    when {
        LocalReduceMotion.current -> Modifier
        LocalMaterialExpressive.current ->
            Modifier.animateItem(
                fadeInSpec = expressiveEffectsSpec(),
                placementSpec = expressiveSpatialSpec(),
                fadeOutSpec = expressiveEffectsSpec(),
            )
        LocalLiquidGlass.current -> glassAnimateItem()
        // Phone Classic keeps the shelves just as calm: each shelf fades up as it arrives and
        // settles into place on the same light spring instead of popping in.
        isPhoneLayout() ->
            Modifier.animateItem(
                fadeInSpec = androidx.compose.animation.core.tween(220),
                placementSpec =
                    androidx.compose.animation.core.spring(
                        dampingRatio = 0.86f,
                        stiffness = 420f,
                        visibilityThreshold = androidx.compose.ui.unit.IntOffset(1, 1),
                    ),
                fadeOutSpec = androidx.compose.animation.core.tween(140),
            )
        else -> Modifier
    }

@Composable
private fun LiveNowSection(
    items: List<HomeFeedItem>,
    now: LocalDateTime,
    onFocusPosition: (RowColumn) -> Unit,
    onClick: (RowColumn, BaseItem) -> Unit,
    onUpdateBackdrop: (BaseItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val phonePortrait = com.github.damontecres.wholphin.ui.components.isPhonePortrait()
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when {
                LocalMaterialExpressive.current -> LiveMaterialShape(Modifier)
                LocalLiquidGlass.current -> LivePulseDot(modifier = Modifier.size(8.dp), color = LiveRed)
                else -> Box(Modifier.size(7.dp).background(LiveRed, CircleShape))
            }
            Text(
                text = stringResource(R.string.live_tv_sports_on_now).uppercase(),
                style = homeSectionLabelStyle(),
                color = Color.White.copy(alpha = 0.84f),
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.1.sp,
            )
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(if (phonePortrait) 8.dp else 12.dp),
            contentPadding = PaddingValues(end = 16.dp),
        ) {
            items(items, key = { it.item.id }) { live ->
                LiveNowCard(
                    feedItem = live,
                    now = now,
                    onFocusPosition = onFocusPosition,
                    onClick = onClick,
                    onUpdateBackdrop = onUpdateBackdrop,
                )
            }
        }
    }
}

@Composable
private fun LiveNowCard(
    feedItem: HomeFeedItem,
    now: LocalDateTime,
    onFocusPosition: (RowColumn) -> Unit,
    onClick: (RowColumn, BaseItem) -> Unit,
    onUpdateBackdrop: (BaseItem) -> Unit,
) {
    val expressive = LocalMaterialExpressive.current
    val glass = LocalLiquidGlass.current
    val phonePortrait = com.github.damontecres.wholphin.ui.components.isPhonePortrait()
    val portraitHeight = com.github.damontecres.wholphin.ui.cards.phonePortraitCardHeight()
    val item = feedItem.item
    val timeRange = rememberLocalTimeRange(item.data.startDate, item.data.endDate)
    val title = item.name ?: item.title.orEmpty()
    val interactionSource = remember { MutableInteractionSource() }
    Card(
        onClick = { onClick(feedItem.position, item) },
        onLongClick = {},
        interactionSource = interactionSource,
        modifier =
            Modifier
                .phoneTouchClick(onClick = { onClick(feedItem.position, item) })
                .width(
                    when {
                        // A program's only art is a 16:9 logo tile with its title baked in.
                        // Cropping that into a 2:3 card put its baked title directly under
                        // the card's own title, reading as a ghosted duplicate. Phone
                        // portrait uses the 16:9 shape the art was made for.
                        phonePortrait -> 220.dp
                        expressive -> 220.dp
                        else -> 280.dp
                    },
                ).height(
                    when {
                        phonePortrait -> 124.dp
                        expressive -> 124.dp
                        else -> 158.dp
                    },
                ).then(
                    if (expressive) {
                        Modifier.expressiveScale(
                            interactionSource = interactionSource,
                            focusedScale = ExpressiveTokens.cardFocusScale,
                            pressedScale = ExpressiveTokens.pressScale,
                        )
                    } else {
                        Modifier.glassCardMotion(interactionSource)
                    },
                ).onFocusChanged {
                    if (it.isFocused) {
                        onFocusPosition(feedItem.position)
                        onUpdateBackdrop(item)
                    }
                }
                .onKeyEvent { event ->
                    if (isPlayKeyUp(event)) {
                        onClick(feedItem.position, item)
                        true
                    } else {
                        false
                    }
                },
        shape = glassCardShape(),
        border = glassCardBorder(),
        glow = glassCardGlow(),
        scale =
            if (expressive || glass) {
                CardDefaults.scale(scale = 1f, focusedScale = 1f, pressedScale = 1f)
            } else {
                glassCardScale()
            },
        colors = CardDefaults.colors(containerColor = Color.Black.copy(alpha = if (expressive) 0.42f else 0.34f)),
    ) {
        if (expressive) {
            // A guide programme's only art is its square primary (the team-logo tile the tuner
            // publishes), so ask for that directly, like the other looks do. A THUMB URL without
            // a tag is a 404 and left the card a dark brick while it loaded.
            val imageUrl =
                if (item.type == org.jellyfin.sdk.model.api.BaseItemKind.PROGRAM ||
                    item.type == org.jellyfin.sdk.model.api.BaseItemKind.TV_PROGRAM
                ) {
                    val imageService = LocalImageUrlService.current
                    remember(item.id) {
                        imageService.getItemImageUrl(
                            item = item,
                            imageType = ImageType.PRIMARY,
                            fillWidth = 560,
                        )
                    }
                } else {
                    rememberItemImage(item, ImageType.THUMB, fillWidth = 560, wideFallback = true)
                }
            val progress =
                remember(item.data.startDate, item.data.endDate, now) {
                    val start = item.data.startDate
                    val end = item.data.endDate
                    if (start != null && end != null) {
                        val total = java.time.Duration.between(start, end).toMillis().coerceAtLeast(1L)
                        val elapsed = java.time.Duration.between(start, now).toMillis().coerceIn(0L, total)
                        elapsed.toFloat() / total
                    } else {
                        0f
                    }
                }
            Box(Modifier.fillMaxSize()) {
                // Same live-tinted bed as the other looks, under the art, so the card keeps its
                // colour while the poster loads or if the channel has no image.
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF35202B), Color(0xFF17121C)),
                            ),
                        ),
                )
                if (imageUrl != null) {
                    AsyncImage(
                        model = imageUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alpha = 0.78f,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.10f),
                                    Color.Black.copy(alpha = 0.30f),
                                    Color.Black.copy(alpha = 0.88f),
                                ),
                            ),
                        ),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier                    .align(Alignment.TopStart)
                    .padding(if (phonePortrait) 8.dp else 10.dp),
                ) {
                    Box(Modifier.size(8.dp).background(LiveRed, CircleShape))
                    Text(
                        text = stringResource(R.string.sports_live).uppercase(),
                        style = ExpressiveType.cardMeta,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                    )
                    item.data.channelName?.let {
                        Text(
                            text = it,
                            style = ExpressiveType.cardMeta,
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier =
                        Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(
                                start = if (phonePortrait) 8.dp else 12.dp,
                                end = if (phonePortrait) 8.dp else 12.dp,
                                bottom = if (phonePortrait) 10.dp else 12.dp,
                            ),
                ) {
                    Text(
                        text = title,
                        style =
                            if (phonePortrait) {
                                ExpressiveType.cardTitle.copy(fontSize = 13.sp, lineHeight = 16.sp)
                            } else {
                                ExpressiveType.cardTitle
                            },
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text =
                            if (phonePortrait) {
                                remainingLiveLabel(item, now) ?: timeRange.orEmpty()
                            } else {
                                listOfNotNull(timeRange, remainingLiveLabel(item, now)).joinToString(" · ")
                            },
                        style =
                            if (phonePortrait) {
                                ExpressiveType.cardMeta.copy(fontSize = 10.sp, lineHeight = 13.sp)
                            } else {
                                ExpressiveType.cardMeta
                            },
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (progress > 0f) {
                    Box(
                        Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(4.dp)
                            .background(Color.White.copy(alpha = 0.20f)),
                    ) {
                        Box(
                            Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(progress.coerceIn(0f, 1f))
                                .background(LiveRed),
                        )
                    }
                }
            }
        } else {
            // The same 16:9 card rhythm as Keep Going and New. A guide programme's only art is
            // its square primary (the team-logo tile the tuner publishes), so ask for that
            // directly; a thumb URL without a tag is a 404. The live-tinted bed and the scrim
            // keep the title readable over it. The old 76dp text-only strip read as three black
            // bricks across the top of the page.
            val imageUrl =
                if (item.type == org.jellyfin.sdk.model.api.BaseItemKind.PROGRAM ||
                    item.type == org.jellyfin.sdk.model.api.BaseItemKind.TV_PROGRAM
                ) {
                    val imageService = LocalImageUrlService.current
                    remember(item.id) {
                        imageService.getItemImageUrl(
                            item = item,
                            imageType = ImageType.PRIMARY,
                            fillWidth = 560,
                        )
                    }
                } else {
                    rememberItemImage(item, ImageType.THUMB, fillWidth = 560, wideFallback = true)
                }
            val progress =
                remember(item.data.startDate, item.data.endDate, now) {
                    val start = item.data.startDate
                    val end = item.data.endDate
                    if (start != null && end != null) {
                        val total = java.time.Duration.between(start, end).toMillis().coerceAtLeast(1L)
                        val elapsed = java.time.Duration.between(start, now).toMillis().coerceIn(0L, total)
                        elapsed.toFloat() / total
                    } else {
                        0f
                    }
                }
            Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF35202B), Color(0xFF17121C)),
                            ),
                        ),
                )
                if (imageUrl != null) {
                    AsyncImage(
                        model = imageUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alpha = 0.78f,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.10f),
                                0.45f to Color.Black.copy(alpha = 0.34f),
                                1f to Color.Black.copy(alpha = 0.92f),
                            ),
                        ),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier =
                        Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp)
                            .background(Color.Black.copy(alpha = 0.52f), RoundedCornerShape(percent = 50))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    // One pulse per page is enough (the ON NOW heading and the bar's live pill);
                    // six pulsing badges in a row would read as noise, so card badges stay still.
                    Box(Modifier.size(7.dp).background(LiveRed, CircleShape))
                    Text(
                        text = stringResource(R.string.sports_live).uppercase(),
                        style = homePosterBadgeStyle(),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                    )
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier =
                        Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(
                                start = 14.dp,
                                end = 14.dp,
                                bottom = 12.dp,
                                top = if (progress > 0f) 16.dp else 12.dp,
                            ),
                ) {
                    // A portrait live card is narrow. The channel name above the title meant
                    // the time line "Sat 6:00 PM – 10:00 PM" was cut to "Sat 6:00 PM – ...".
                    // On that shape keep the title and the time left, which fits.
                    if (!phonePortrait) {
                        item.data.channelName?.let {
                            Text(
                                text = it.uppercase(),
                                style = homePosterBadgeStyle(),
                                color = Color.White.copy(alpha = 0.68f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Text(
                        text = title,
                        style = homeTabStyle().copy(fontWeight = FontWeight.SemiBold, fontSize = 17.sp),
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text =
                            if (phonePortrait) {
                                remainingLiveLabel(item, now) ?: timeRange.orEmpty()
                            } else {
                                listOfNotNull(timeRange, remainingLiveLabel(item, now)).joinToString(" · ")
                            },
                        style = homePosterBadgeStyle(),
                        color = Color.White.copy(alpha = 0.74f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (progress > 0f) {
                    Box(
                        modifier =
                            Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .height(3.dp)
                                .background(Color.White.copy(alpha = 0.20f)),
                    ) {
                        Box(
                            Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(progress.coerceIn(0f, 1f))
                                .background(LiveRed),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KeepGoingSection(
    items: List<HomeFeedItem>,
    onFocusPosition: (RowColumn) -> Unit,
    onClick: (RowColumn, BaseItem) -> Unit,
    onLongClick: (RowColumn, BaseItem) -> Unit,
    onPlay: (BaseItem) -> Unit,
    onUpdateBackdrop: (BaseItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        HomeSectionHeader(
            title = stringResource(R.string.home_keep_going),
            subtitle = stringResource(R.string.home_pick_up),
        )
        LazyRow(
            horizontalArrangement =
                Arrangement.spacedBy(
                    when {
                        com.github.damontecres.wholphin.ui.components.isPhonePortrait() -> 8.dp
                        LocalMaterialExpressive.current -> 16.dp
                        else -> 14.dp
                    },
                ),
            contentPadding = PaddingValues(end = 16.dp, top = 4.dp, bottom = 4.dp),
        ) {
            items(items, key = { it.item.data.seriesId ?: it.item.id }) { feedItem ->
                KeepGoingCard(
                    feedItem = feedItem,
                    onFocusPosition = onFocusPosition,
                    onClick = onClick,
                    onLongClick = onLongClick,
                    onPlay = onPlay,
                    onUpdateBackdrop = onUpdateBackdrop,
                )
            }
        }
    }
}

@Composable
private fun KeepGoingCard(
    feedItem: HomeFeedItem,
    onFocusPosition: (RowColumn) -> Unit,
    onClick: (RowColumn, BaseItem) -> Unit,
    onLongClick: (RowColumn, BaseItem) -> Unit,
    onPlay: (BaseItem) -> Unit,
    onUpdateBackdrop: (BaseItem) -> Unit,
) {
    val item = feedItem.item
    val phonePortrait = com.github.damontecres.wholphin.ui.components.isPhonePortrait()
    val portraitHeight = com.github.damontecres.wholphin.ui.cards.phonePortraitCardHeight()
    val imageUrl =
        if (phonePortrait) {
            rememberItemImage(item, ImageType.PRIMARY, fillWidth = 240, wideFallback = true)
        } else {
            rememberItemImage(item, ImageType.THUMB, fillWidth = 560, wideFallback = true)
        }
    val expressive = LocalMaterialExpressive.current
    val glass = LocalLiquidGlass.current
    val series = item.title.orEmpty()
    val episode = item.name?.takeIf { it != series }
    val corner = item.ui.episodeCornerText
    val timeLeft = rememberTimeLeft(item.timeRemainingOrRuntime)
    val progress = ((item.data.userData?.playedPercentage ?: 0.0) / 100.0).toFloat()
    val interactionSource = remember { MutableInteractionSource() }
    Card(
        onClick = { onClick(feedItem.position, item) },
        onLongClick = { onLongClick(feedItem.position, item) },
        interactionSource = interactionSource,
        modifier =
            Modifier
                .phoneTouchClick(
                    onClick = { onClick(feedItem.position, item) },
                    onLongClick = { onLongClick(feedItem.position, item) },
                )
                .width(
                    when {
                        phonePortrait -> portraitHeight * (2f / 3f)
                        expressive -> 220.dp
                        else -> 280.dp
                    },
                ).height(
                    when {
                        phonePortrait -> portraitHeight
                        expressive -> 124.dp
                        else -> 158.dp
                    },
                ).then(
                    if (LocalMaterialExpressive.current) {
                        Modifier.expressiveScale(
                            interactionSource = interactionSource,
                            focusedScale = ExpressiveTokens.cardFocusScale,
                            pressedScale = ExpressiveTokens.pressScale,
                        )
                    } else {
                        Modifier.glassCardMotion(interactionSource)
                    },
                ).onFocusChanged {
                    if (it.isFocused) {
                        onFocusPosition(feedItem.position)
                        onUpdateBackdrop(item)
                    }
                }
                .onKeyEvent { event ->
                    if (isPlayKeyUp(event) && item.playable) {
                        onPlay(item)
                        true
                    } else {
                        false
                    }
                },
        shape = glassCardShape(),
        border = glassCardBorder(),
        glow = glassCardGlow(),
        scale =
            if (expressive || glass) {
                CardDefaults.scale(scale = 1f, focusedScale = 1f, pressedScale = 1f)
            } else {
                glassCardScale()
            },
        colors = CardDefaults.colors(containerColor = Color.Black.copy(alpha = 0.30f)),
    ) {
        Box(Modifier.fillMaxSize()) {
            if (imageUrl != null) {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF292532), Color(0xFF121116)),
                            ),
                        ),
                )
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.10f),
                                Color.Black.copy(alpha = 0.78f),
                            ),
                        ),
                    ),
            )
            if (corner != null) {
                Text(
                    text = corner,
                    style = homePosterBadgeStyle(),
                    color = Color.White,
                    modifier =
                        Modifier
                            .align(Alignment.TopStart)
                            .padding(if (phonePortrait) 7.dp else 10.dp)
                            .background(Color.Black.copy(alpha = 0.58f), RoundedCornerShape(50))
                            .padding(horizontal = if (phonePortrait) 6.dp else 8.dp, vertical = 3.dp),
                )
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier =
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(
                            start = if (phonePortrait) 8.dp else 12.dp,
                            end = if (phonePortrait) 8.dp else 12.dp,
                            bottom = if (phonePortrait) 10.dp else if (expressive) 12.dp else 10.dp,
                        ),
            ) {
                Text(
                    text = series,
                    style =
                        when {
                            phonePortrait -> homeTabStyle().copy(fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            expressive -> ExpressiveType.cardTitle
                            else -> homeTabStyle().copy(fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        },
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = listOfNotNull(episode, timeLeft).joinToString(" · "),
                    style = if (expressive) ExpressiveType.cardMeta else homePosterBadgeStyle(),
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (progress > 0f) {
                Box(
                    modifier =
                        Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(if (expressive) 4.dp else 3.dp)
                            .background(Color.White.copy(alpha = 0.20f)),
                ) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progress.coerceIn(0f, 1f))
                            .background(if (expressive) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.92f)),
                    )
                }
            }
        }
    }
}

@Composable
private fun NewSection(
    items: List<HomeFeedItem>,
    onFocusPosition: (RowColumn) -> Unit,
    onClick: (RowColumn, BaseItem) -> Unit,
    onLongClick: (RowColumn, BaseItem) -> Unit,
    onPlay: (BaseItem) -> Unit,
    onUpdateBackdrop: (BaseItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        HomeSectionHeader(
            title = stringResource(R.string.home_new),
            subtitle = stringResource(R.string.home_new_subtitle),
        )
        LazyRow(
            horizontalArrangement =
                Arrangement.spacedBy(
                    when {
                        com.github.damontecres.wholphin.ui.components.isPhonePortrait() -> 8.dp
                        LocalMaterialExpressive.current -> 16.dp
                        else -> 12.dp
                    },
                ),
            contentPadding = PaddingValues(end = 16.dp, top = 4.dp, bottom = 4.dp),
        ) {
            itemsIndexed(items, key = { _, item -> item.item.id }) { index, feedItem ->
                NewCard(
                    feedItem = feedItem,
                    featured = index == 0,
                    onFocusPosition = onFocusPosition,
                    onClick = onClick,
                    onLongClick = onLongClick,
                    onPlay = onPlay,
                    onUpdateBackdrop = onUpdateBackdrop,
                )
            }
        }
    }
}

@Composable
private fun NewCard(
    feedItem: HomeFeedItem,
    featured: Boolean,
    onFocusPosition: (RowColumn) -> Unit,
    onClick: (RowColumn, BaseItem) -> Unit,
    onLongClick: (RowColumn, BaseItem) -> Unit,
    onPlay: (BaseItem) -> Unit,
    onUpdateBackdrop: (BaseItem) -> Unit,
) {
    val item = feedItem.item
    val phonePortrait = com.github.damontecres.wholphin.ui.components.isPhonePortrait()
    val portraitHeight = com.github.damontecres.wholphin.ui.cards.phonePortraitCardHeight()
    val imageType = if (phonePortrait || !featured) ImageType.PRIMARY else ImageType.THUMB
    val imageUrl =
        rememberItemImage(
            item,
            imageType,
            fillWidth = if (phonePortrait) 240 else if (featured) 600 else 220,
            wideFallback = phonePortrait || featured,
        )
    val title = item.title.orEmpty()
    val meta = item.subtitleLong ?: item.subtitle
    val expressive = LocalMaterialExpressive.current
    val glass = LocalLiquidGlass.current
    val interactionSource = remember { MutableInteractionSource() }
    Card(
        onClick = { onClick(feedItem.position, item) },
        onLongClick = { onLongClick(feedItem.position, item) },
        interactionSource = interactionSource,
        modifier =
            Modifier
                .phoneTouchClick(
                    onClick = { onClick(feedItem.position, item) },
                    onLongClick = { onLongClick(feedItem.position, item) },
                )
                .width(
                    if (phonePortrait) {
                        portraitHeight * (2f / 3f)
                    } else if (featured) {
                        if (expressive) 260.dp else 300.dp
                    } else {
                        if (expressive) 112.dp else 100.dp
                    },
                ).height(
                    if (phonePortrait) {
                        portraitHeight
                    } else if (featured) {
                        if (expressive) 146.dp else 169.dp
                    } else {
                        if (expressive) 168.dp else 169.dp
                    },
                )
                .then(
                    if (expressive) {
                        Modifier.expressiveScale(
                            interactionSource = interactionSource,
                            focusedScale = ExpressiveTokens.cardFocusScale,
                            pressedScale = ExpressiveTokens.pressScale,
                        )
                    } else {
                        Modifier.glassCardMotion(interactionSource)
                    },
                ).onFocusChanged {
                    if (it.isFocused) {
                        onFocusPosition(feedItem.position)
                        onUpdateBackdrop(item)
                    }
                }
                .onKeyEvent { event ->
                    if (isPlayKeyUp(event) && item.playable) {
                        onPlay(item)
                        true
                    } else {
                        false
                    }
                },
        shape = glassCardShape(),
        border = glassCardBorder(),
        glow = glassCardGlow(),
        scale =
            if (expressive || glass) {
                CardDefaults.scale(scale = 1f, focusedScale = 1f, pressedScale = 1f)
            } else {
                glassCardScale()
            },
        colors = CardDefaults.colors(containerColor = Color.Black.copy(alpha = 0.28f)),
    ) {
        Box(Modifier.fillMaxSize()) {
            if (imageUrl != null) {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF2B2734), Color(0xFF111015)),
                            ),
                        ),
                )
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Transparent,
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.78f),
                            ),
                        ),
                    ),
            )
            if (featured) {
                Text(
                    text = stringResource(R.string.home_new).uppercase(),
                    style = homePosterBadgeStyle(),
                    color = Color.White,
                    modifier =
                        Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                            .background(LiveRed.copy(alpha = 0.90f), RoundedCornerShape(50))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            // On glass the smaller posters are wordless like the For You shelf: the printed title
            // is already the caption, and a second overlaid title read as clutter. Phone portrait
            // cards are narrower and taller, so they carry their title on the poster.
            if (featured || phonePortrait || (!expressive && !glass)) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier =
                        Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(
                                start = if (phonePortrait) 8.dp else if (featured) 14.dp else 8.dp,
                                end = if (phonePortrait) 8.dp else if (featured) 14.dp else 8.dp,
                                bottom = if (phonePortrait) 9.dp else if (expressive) 12.dp else 10.dp,
                            ),
                ) {
                    Text(
                        text = title,
                        style =
                            if (phonePortrait) {
                                homeTabStyle().copy(fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            } else if (featured) {
                                if (expressive) {
                                    ExpressiveType.cardTitle
                                } else {
                                    homeTabStyle().copy(fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                                }
                            } else {
                                homePosterBadgeStyle().copy(fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                            },
                        color = Color.White,
                        maxLines = if (featured) 2 else 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (featured && meta != null) {
                        Text(
                            text = meta,
                            style = if (expressive) ExpressiveType.cardMeta else homePosterBadgeStyle(),
                            color = Color.White.copy(alpha = if (expressive) 0.78f else 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryShelf(
    entry: HomeLibraryRow,
    showViewMore: Boolean,
    onClickItem: (RowColumn, BaseItem) -> Unit,
    onLongClickItem: (RowColumn, BaseItem) -> Unit,
    onPlayItem: (BaseItem) -> Unit,
    onFocusPosition: (RowColumn) -> Unit,
    onUpdateBackdrop: (BaseItem) -> Unit,
    onClickViewMore: (RowColumn, HomeRowLoadingState.Success) -> Unit,
    onOpenStarRadio: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val row = entry.row
    val viewOptions = row.viewOptions
    val isMusicRow =
        row.items.any { item ->
            item?.type == org.jellyfin.sdk.model.api.BaseItemKind.MUSIC_ALBUM ||
                item?.type == org.jellyfin.sdk.model.api.BaseItemKind.AUDIO ||
                item?.type == org.jellyfin.sdk.model.api.BaseItemKind.MUSIC_ARTIST
        }
    ItemRow(
        title = row.title.getString(),
        items = row.items,
        leadingContent =
            if (isMusicRow) {
                { cardModifier -> StarRadioRowCard(onClick = onOpenStarRadio, modifier = cardModifier) }
            } else {
                null
            },
        onClickItem = { index, item ->
            val position = RowColumn(entry.index, index)
            onFocusPosition(position)
            onClickItem(position, item)
        },
        onLongClickItem = { index, item ->
            val position = RowColumn(entry.index, index)
            onFocusPosition(position)
            onLongClickItem(position, item)
        },
        showViewMore = showViewMore && row.showViewMore,
        horizontalPadding = viewOptions.spacing.dp,
        modifier = modifier.fillMaxWidth(),
        cardContent = { index, item, cardModifier, onClick, onLongClick ->
            val position = RowColumn(entry.index, index)
            HomePageCardContent(
                index = index,
                item = item,
                onClick = onClick,
                onLongClick = onLongClick,
                viewOptions = viewOptions,
                modifier =
                    cardModifier
                        .onFocusChanged {
                            if (it.isFocused) {
                                onFocusPosition(position)
                                item?.let(onUpdateBackdrop)
                            }
                        }
                        .onKeyEvent { event ->
                            if (isPlayKeyUp(event) && item?.playable == true) {
                                onPlayItem(requireNotNull(item))
                                true
                            } else {
                                false
                            }
                        },
            )
        },
        viewMoreCardContent = { cardModifier ->
            HomePageViewMoreCard(
                isEpisode = row.items.lastOrNull()?.type == org.jellyfin.sdk.model.api.BaseItemKind.EPISODE,
                onClick = { onClickViewMore(RowColumn(entry.index, row.items.size), row) },
                onLongClick = {},
                viewOptions = viewOptions,
                modifier =
                    cardModifier.onFocusChanged {
                        if (it.isFocused) onFocusPosition(RowColumn(entry.index, row.items.size))
                    },
            )
        },
    )
}

@Composable
private fun HomeSectionHeader(
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(1.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Text(
            text = title,
            style = homeRowTitleStyle(),
            color = homeInk(1f),
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                style =
                    if (LocalMaterialExpressive.current) {
                        MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium)
                    } else {
                        homeChipStyle().copy(fontSize = 13.sp)
                    },
                color = homeInk(if (LocalMaterialExpressive.current) 0.72f else 0.58f),
            )
        }
    }
}

@Composable
private fun HomeLeadSkeleton() {
    val expressive = LocalMaterialExpressive.current
    val reduced = LocalReduceMotion.current
    val shimmer = rememberShimmer(shimmerBounds = ShimmerBounds.View)
    val shimmerMod = if (reduced) Modifier else Modifier.shimmer(shimmer)
    if (LocalLiquidGlass.current) {
        GlassPanel(
            modifier =
                Modifier
                    .fillMaxWidth(0.62f)
                    .height(196.dp),
            scrim = 1f,
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.align(Alignment.CenterStart).then(shimmerMod).padding(24.dp),
            ) {
                Box(Modifier.width(72.dp).height(10.dp).background(Color.White.copy(alpha = 0.16f), RoundedCornerShape(50)))
                Box(Modifier.width(280.dp).height(28.dp).background(Color.White.copy(alpha = 0.12f), RoundedCornerShape(6.dp)))
                Box(Modifier.width(210.dp).height(12.dp).background(Color.White.copy(alpha = 0.10f), RoundedCornerShape(50)))
                Box(Modifier.width(130.dp).height(38.dp).background(Color.White.copy(alpha = 0.14f), RoundedCornerShape(percent = 50)))
            }
        }
        return
    }
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(if (expressive) 240.dp else 204.dp)
                .clip(if (expressive) RoundedCornerShape(32.dp) else RoundedCornerShape(24.dp))
                .background(
                    if (expressive) {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    } else {
                        Color.White.copy(alpha = 0.06f)
                    },
                ),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.align(Alignment.CenterStart).then(shimmerMod).padding(24.dp),
        ) {
            Box(Modifier.width(72.dp).height(10.dp).background(Color.White.copy(alpha = 0.16f), RoundedCornerShape(50)))
            Box(
                Modifier
                    .width(320.dp)
                    .height(30.dp)
                    .background(
                        Color.White.copy(alpha = 0.12f),
                        if (LocalMaterialExpressive.current) ExpressiveTokens.pillShape else RoundedCornerShape(6.dp),
                    ),
            )
            Box(Modifier.width(220.dp).height(12.dp).background(Color.White.copy(alpha = 0.10f), RoundedCornerShape(50)))
            Box(Modifier.width(150.dp).height(38.dp).background(Color.White.copy(alpha = 0.14f), RoundedCornerShape(50)))
        }
    }
}

@Composable
private fun HomeEmptyState() {
    val glass = LocalLiquidGlass.current
    val content: @Composable () -> Unit = {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(24.dp),
        ) {
            Text(
                text = stringResource(R.string.home_empty_title),
                style = homeRowTitleStyle(),
                color = homeInk(1f),
            )
            Text(
                text = stringResource(R.string.home_empty_body),
                style = homeMetaStyle(),
                color = homeInk(0.64f),
            )
        }
    }
    if (glass) {
        GlassPanel(
            modifier = Modifier.fillMaxWidth().height(if (LocalMaterialExpressive.current) 160.dp else 132.dp),
            scrim = 1f,
        ) { content() }
    } else {
        Box(
            Modifier
                .fillMaxWidth()
                .height(if (LocalMaterialExpressive.current) 160.dp else 132.dp)
                .background(
                    if (LocalMaterialExpressive.current) {
                        MaterialTheme.colorScheme.surfaceVariant
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                    },
                    shape =
                        if (LocalMaterialExpressive.current) {
                            ExpressiveTokens.panelShape
                        } else {
                            RoundedCornerShape(18.dp)
                        },
                ),
        ) { content() }
    }
}

/**
 * The season's greeting from the theme's string resources.
 *
 * One function for both heroes, so the home front panel and a library page cannot greet the
 * viewer differently on the same evening.
 */
@Composable
internal fun christmasGreeting(season: ChristmasMode.Season): String {
    val date = java.time.LocalDate.now()
    return when (ChristmasMode.greeting(date.monthValue, date.dayOfMonth)) {
        ChristmasMode.Greeting.None,
        ChristmasMode.Greeting.Season,
        -> stringResource(R.string.christmas_greeting)

        ChristmasMode.Greeting.ChristmasEve -> stringResource(R.string.christmas_greeting_eve)
        ChristmasMode.Greeting.ChristmasDay -> stringResource(R.string.christmas_greeting_day)
        ChristmasMode.Greeting.NewYearsEve -> stringResource(R.string.christmas_greeting_new_year_eve)
        ChristmasMode.Greeting.NewYearsDay -> stringResource(R.string.christmas_greeting_new_year)
    }
}

/**
 * The quiet second line under the greeting: what the season is doing right now.
 *
 * A countdown until Christmas Day, then the days of the season left until Twelfth Night, so the
 * front panel always says something true rather than a decorative sentence.
 */
@Composable
internal fun christmasSubtitle(season: ChristmasMode.Season): String {
    val sleeps = season.sleepsToChristmas
    return when {
        sleeps == null -> stringResource(R.string.christmas_season_sleeping)
        sleeps > 1 -> stringResource(R.string.christmas_sleeps_many, sleeps)
        sleeps == 1 -> stringResource(R.string.christmas_sleep_one)
        sleeps == 0 && season.daysLeft > 1 -> stringResource(R.string.christmas_days_left, season.daysLeft)
        else -> stringResource(R.string.christmas_last_day)
    }
}

@Composable
internal fun homeSectionLabelStyle() =
    if (LocalMaterialExpressive.current) ExpressiveType.kicker else GlassType.sectionLabel

@Composable
internal fun homeMetaStyle() =
    if (LocalMaterialExpressive.current) ExpressiveType.stageMeta else GlassType.meta

@Composable
private fun homeRowTitleStyle() =
    if (LocalMaterialExpressive.current) ExpressiveType.shelfTitle else GlassType.rowTitle

@Composable
private fun homeChipStyle() =
    if (LocalMaterialExpressive.current) MaterialTheme.typography.labelMedium else GlassType.chip

@Composable
private fun homeTabStyle() =
    if (LocalMaterialExpressive.current) ExpressiveType.cardTitle else GlassType.tab

@Composable
private fun homePosterBadgeStyle() =
    if (LocalMaterialExpressive.current) ExpressiveType.cardMeta else GlassType.posterBadge

@Composable
private fun homeInk(alpha: Float): Color =
    if (LocalLiquidGlass.current) Color.White.copy(alpha = alpha) else MaterialTheme.colorScheme.onBackground.copy(alpha = alpha)

@Composable
internal fun rememberTickingNow(): LocalDateTime {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            now = LocalDateTime.now()
        }
    }
    return now
}

@Composable
internal fun rememberLocalTimeRange(
    start: LocalDateTime?,
    end: LocalDateTime?,
): String? {
    val context = LocalContext.current
    return remember(start, end) {
        if (start == null || end == null) {
            null
        } else {
            val formatter = DateFormat.getTimeFormat(context)
            val day = DateTimeFormatter.ofPattern("EEE", Locale.getDefault())
            fun formatTime(value: LocalDateTime): String =
                formatter.format(Date.from(value.atZone(ZoneId.systemDefault()).toInstant()))
            ProgramTime.range(
                start = start,
                end = end,
                formatTime = ::formatTime,
                formatDay = { day.format(it) },
            )
        }
    }
}

@Composable
internal fun rememberTimeLeft(duration: Duration?): String? {
    val resources = LocalContext.current.resources
    return remember(duration) {
        duration
            ?.roundMinutes
            ?.takeIf { it > Duration.ZERO }
            ?.let { resources.getString(R.string.time_left, resources.formatDuration(it)) }
    }
}

@Composable
internal fun remainingLiveLabel(
    item: BaseItem,
    now: LocalDateTime,
): String? {
    val end = item.data.endDate ?: return null
    val minutes = java.time.Duration.between(now, end).toMinutes().coerceAtLeast(0)
    if (minutes <= 0) return null
    val resources = LocalContext.current.resources
    return resources.getString(
        R.string.time_left,
        ProgramTime.shortMinutes(minutes),
    )
}

@Composable
internal fun rememberItemImage(
    item: BaseItem,
    imageType: ImageType,
    fillWidth: Int,
    wideFallback: Boolean,
): String? {
    val imageService = LocalImageUrlService.current
    return remember(item.id, imageType, fillWidth, wideFallback) {
        item.imageUrlOverride
            ?: imageService.getItemImageUrl(
                item = item,
                imageType = imageType,
                fillWidth = fillWidth,
                useSeriesForPrimary = true,
            )
            ?: if (wideFallback) {
                imageService.getItemImageUrl(
                    item = item,
                    imageType = ImageType.BACKDROP,
                    fillWidth = fillWidth,
                    useSeriesForPrimary = true,
                )
            } else {
                null
            }
    }
}
