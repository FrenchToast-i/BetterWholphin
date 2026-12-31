package com.github.damontecres.wholphin.ui.detail.livetv

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.services.ScoreboardService
import com.github.damontecres.wholphin.services.ScoreMatcher
import com.github.damontecres.wholphin.ui.cards.glassCardBorder
import com.github.damontecres.wholphin.ui.cards.glassCardGlow
import com.github.damontecres.wholphin.ui.cards.glassCardMotion
import com.github.damontecres.wholphin.ui.cards.glassCardScale
import com.github.damontecres.wholphin.ui.cards.glassCardShape
import com.github.damontecres.wholphin.ui.components.LoadingPage
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.LoadingState
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.time.Duration.Companion.seconds

/**
 * The Sports surface inside Live TV.
 *
 * A sports guide needs no sports service of its own: Jellyfin already carries the fixtures as
 * programmes with `IsSports` (an XMLTV `<category>sports</category>` becomes it after a guide
 * refresh), and the channel that carries each one. What the viewer wants is the summary the grid
 * cannot give — what is on now, what is next, and what day it is on — laid out as a page rather
 * than as a 48-hour spreadsheet.
 *
 * It reads the guide data the Live TV page has already loaded, so opening the tab costs nothing
 * and there is one story about what is live. A card opens `Destination.Playback(channelId)`, the
 * same path a channel takes from the guide, so there is one player and one resume behaviour.
 *
 * Before the guide has been refreshed the channel list is real and the programmes are not; the
 * tab says so and shows the channels, because that is the part that works.
 */
@Composable
fun LiveTvSportsTab(
    onClickProgram: (TvProgram) -> Unit,
    onClickChannel: (TvChannel) -> Unit,
    onLongClickProgram: ((TvProgram) -> Unit)? = null,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    /** The Live TV band's shared channel filter, applied to the fixtures as well as the channels. */
    channelFilter: (TvChannel) -> Boolean = { true },
    /** The Live TV band's "live now" filter: only the fixtures airing at this moment. */
    liveOnly: Boolean = false,
    viewModel: LiveTvViewModel = hiltViewModel(),
    scoreboardViewModel: ScoreboardViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val scores by scoreboardViewModel.scores.collectAsState()
    val scoreFor: (String?, LocalDate?) -> ScoreboardService.GameScore? = { title, day ->
        // A score belongs to a day. Without this, Friday's final appeared on next week's
        // fixture with the same team names.
        ScoreMatcher.scoreFor(title, scores, day)
    }
    when (val loading = state.loading) {
        LoadingState.Pending,
        LoadingState.Loading,
        -> LoadingPage(modifier)

        is LoadingState.Error -> {
            SportsMessage(
                text = stringResource(R.string.live_tv_channels_error),
                focusRequester = focusRequester,
                modifier = modifier,
            )
        }

        LoadingState.Success -> {
            val now = rememberTickingNow()
            val channelsById = remember(state.channels) { state.channels.associateBy { it.id } }
            val allSports =
                remember(state.sportFixtures, state.programs.programs) { state.sportPrograms }
            val sports =
                remember(allSports, channelFilter, liveOnly, channelsById, now) {
                    allSports
                        .filter { program -> channelsById[program.channelId]?.let(channelFilter) == true }
                        .filter { !liveOnly || (it.start <= now && now.isBefore(it.end)) }
                }
            val visibleChannels = remember(state.channels, channelFilter) { state.channels.filter(channelFilter) }
            if (sports.isEmpty() && liveOnly && allSports.isNotEmpty()) {
                // "Live now" with nothing on is an honest answer, not a missing guide.
                SportsMessage(
                    text = stringResource(R.string.live_tv_filter_live_empty),
                    focusRequester = focusRequester,
                    modifier = modifier,
                )
            } else if (sports.isEmpty() && allSports.isNotEmpty() && visibleChannels.size < state.channels.size) {
                // There is sport, but none of it is on a channel the filters allow. Saying so is
                // the difference between a filter that worked and a page that lost its data.
                SportsMessage(
                    text = stringResource(R.string.live_tv_filter_empty_sports),
                    focusRequester = focusRequester,
                    modifier = modifier,
                )
            } else if (sports.isEmpty()) {
                SportsWithoutListings(
                    channels = visibleChannels,
                    // Two different answers: a guide with no listings at all is a tuner that has
                    // not been refreshed, while a guide full of soaps and news is a tuner that
                    // simply does not carry sport. Sending the second viewer to refresh the
                    // guide is advice that cannot work.
                    hasAnyListings = state.programs.programs.any { !it.isFake },
                    onClickChannel = onClickChannel,
                    modifier = modifier,
                    focusRequester = focusRequester,
                )
            } else {
                // A 48-hour filler block ("NFL GameDay") is on air, not a game: the live
                // shelves and the feature are for real fixtures only.
                val onNow =
                    remember(sports, now) {
                        sports.filter {
                            !it.isSportsPlaceholder() && it.start <= now && now.isBefore(it.end)
                        }
                    }
                val later = remember(sports, now) { sports.filter { it.start.isAfter(now) } }
                val featured = SportsFeaturePolicy.pick(onNow, later)
                val featureIsLive = featured != null && onNow.any { it.id == featured.id }
                // The page submits its own art as soon as it opens, so the glass shell never
                // shows the previous page's backdrop behind the fixtures.
                LaunchedEffect(featured?.id) {
                    featured?.let { viewModel.showSportsBackdrop(it) }
                }
                // The feature card already *is* the first live game, so the shelf underneath
                // carries the rest. Repeating the same fixture one tile lower reads as a page
                // that does not know what it has already shown.
                val otherLive = remember(onNow, featured) { onNow.filterNot { it.id == featured?.id } }
                val upcoming = remember(later, featured) { later.filterNot { it.id == featured?.id } }
                // One row per day rather than one long shelf: a week of fixtures is a calendar,
                // and "Sunday" is the bit a viewer scans for. Days are the grouping the guide
                // grid already uses, so the two views agree about when a game is on.
                val days =
                    remember(upcoming) {
                        upcoming
                            .groupBy { it.start.toLocalDate() }
                            .toSortedMap()
                            .map { (day, games) -> day to games }
                    }
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    contentPadding = PaddingValues(bottom = 32.dp),
                    modifier = modifier,
                ) {
                    if (featured != null) {
                        item(key = "feature") {
                            SportsFeature(
                                program = featured,
                                channel = channelsById[featured.channelId],
                                now = now,
                                score = scoreFor(featured.name, featured.start.toLocalDate()),
                                onClick = { onClickProgram(featured) },
                                onLongClick = { onLongClickProgram?.invoke(featured) },
                                onFocus = {
                                    viewModel.warmChannel(featured.channelId)
                                    viewModel.showSportsBackdrop(featured)
                                },
                                focusRequester = focusRequester,
                            )
                        }
                    }
                    if (otherLive.isNotEmpty()) {
                        item(key = "on_now") {
                            SportsRow(
                                title =
                                    stringResource(
                                        if (featureIsLive) R.string.live_tv_sports_also_live else R.string.live_tv_sports_on_now,
                                    ),
                                programs = otherLive,
                                channelsById = channelsById,
                                scoreFor = scoreFor,
                                onClick = onClickProgram,
                                onLongClick = onLongClickProgram,
                                onFocusProgram = {
                                    viewModel.warmChannel(it.channelId)
                                    viewModel.showSportsBackdrop(it)
                                },
                                now = now,
                                live = true,
                            )
                        }
                    }
                    days.forEach { (day, games) ->
                        item(key = "day_$day") {
                            SportsRow(
                                title = dayLabel(day, now.toLocalDate()),
                                programs = games,
                                channelsById = channelsById,
                                scoreFor = scoreFor,
                                onClick = onClickProgram,
                                onLongClick = onLongClickProgram,
                                onFocusProgram = {
                                    viewModel.warmChannel(it.channelId)
                                    viewModel.showSportsBackdrop(it)
                                },
                                now = now,
                                live = false,
                            )
                        }
                    }
                    if (onNow.isEmpty() && later.isEmpty()) {
                        item(key = "later") {
                            SportsLater(
                                firstStart = sports.firstOrNull { it.start.isAfter(now) }?.start,
                                focusRequester = focusRequester,
                            )
                        }
                    }
                }
                if (focusRequester != null) {
                    LaunchedEffect(Unit) { focusRequester.tryRequestFocus() }
                }
            }
        }
    }
}

/** A sports listing longer than a game is filler; it is on air but it is not a live game. */
private fun TvProgram.isSportsPlaceholder(): Boolean =
    java.time.Duration.between(start, end) > java.time.Duration.ofHours(6)

/**
 * The one game worth the biggest tile: live now if anything is, otherwise the next kickoff.
 *
 * A page of equal-sized cards makes the viewer read the whole page to find the thing that is
 * happening, and on a sports page that is always the same question. The feature card answers it
 * before any shelf does, and carries the two facts a sofa needs — whether it is live, and when
 * coverage starts.
 */
@Composable
private fun SportsFeature(
    program: TvProgram,
    channel: TvChannel?,
    now: LocalDateTime,
    score: ScoreboardService.GameScore?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onFocus: () -> Unit,
    focusRequester: FocusRequester?,
) {
    val context = LocalContext.current
    val live = program.start <= now && now.isBefore(program.end)
    val glass = LocalLiquidGlass.current
    val expressive = LocalMaterialExpressive.current
    val scheme = MaterialTheme.colorScheme
    val ink = if (expressive) scheme.onSurface else Color.White
    val inkDim = if (expressive) scheme.onSurfaceVariant else Color.White.copy(alpha = 0.8f)
    val interactionSource = remember { MutableInteractionSource() }
    Card(
        onClick = onClick,
        modifier =
            Modifier
                .padding(horizontal = sportsInset())
                .fillMaxWidth()
                .height(FEATURE_HEIGHT)
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                // Focus is the earliest honest sign that this game is the one about to be
                // pressed, so the stream is opened now instead of after the press.
                .onFocusChanged { if (it.isFocused) onFocus() }
                .glassCardMotion(interactionSource),
        onLongClick = onLongClick,
        interactionSource = interactionSource,
        shape = glassCardShape(),
        border = glassCardBorder(),
        glow = glassCardGlow(),
        scale = glassCardScale(),
        colors =
            CardDefaults.colors(
                containerColor = if (expressive) scheme.surfaceVariant else Color.Transparent,
            ),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(
                        if (expressive) {
                            scheme.surfaceVariant
                        } else {
                            Color.Black.copy(alpha = if (glass) 0.28f else 0.55f)
                        },
                    ),
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxHeight()
                        .aspectRatio(16f / 9f),
            ) {
                if (program.imageUrl != null) {
                    AsyncImage(
                        model =
                            ImageRequest
                                .Builder(context)
                                .data(program.imageUrl)
                                .crossfade(true)
                                .build(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        text = program.name.orEmpty(),
                        style = MaterialTheme.typography.titleLarge,
                        color = ink,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier =
                            Modifier
                                .align(Alignment.Center)
                                .padding(20.dp),
                    )
                }
                // The art is two team logos on a bright field, so the copy gets its own dark
                // wedge rather than trusting the picture to be quiet where the type lands.
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .background(
                                if (expressive) {
                                    Brush.horizontalGradient(
                                        listOf(
                                            Color.Transparent,
                                            scheme.surfaceVariant.copy(alpha = 0.55f),
                                        ),
                                    )
                                } else {
                                    Brush.horizontalGradient(
                                        listOf(
                                            Color.Transparent,
                                            Color.Black.copy(alpha = if (glass) 0.30f else 0.55f),
                                        ),
                                    )
                                },
                            ),
                )
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (live) {
                        LiveBadge()
                    } else {
                        Text(
                            text =
                                if (now.toLocalDate() == program.start.toLocalDate()) {
                                    stringResource(R.string.live_tv_sports_next_up)
                                } else {
                                    dayLabel(program.start.toLocalDate(), now.toLocalDate())
                                },
                            style = if (glass) GlassType.sectionLabel else MaterialTheme.typography.labelMedium,
                            color = if (expressive) inkDim else Color.White.copy(alpha = 0.7f),
                        )
                    }
                }
                Text(
                    text = program.name.orEmpty(),
                    style = if (glass) GlassType.sectionTitle else MaterialTheme.typography.headlineSmall,
                    color = ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (score != null) score.line() else program.quickDetails.toString(),
                    style = if (glass) GlassType.meta else MaterialTheme.typography.bodyMedium,
                    color = if (expressive) inkDim else if (score != null) Color.White else Color.White.copy(alpha = 0.8f),
                    fontWeight = if (score != null) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.weight(1f))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // A watch affordance, not a second control: the whole card is the target, so
                    // this is drawn as part of the billboard rather than as a focusable pill
                    // inside one (two stops for one action).
                    Box(
                        modifier =
                            Modifier
                                .clip(RoundedCornerShape(percent = 50))
                                .background(if (expressive) scheme.primary else Color.White)
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.live_tv_sports_watch),
                            style = if (glass) GlassType.button else MaterialTheme.typography.labelLarge,
                            color = if (expressive) scheme.onPrimary else Color.Black,
                        )
                    }
                    channel?.name
                        ?.takeIf { !it.equals(program.name, ignoreCase = true) }
                        ?.let {
                            Text(
                                text = it,
                                style = if (glass) GlassType.meta else MaterialTheme.typography.bodySmall,
                                color = if (expressive) inkDim else Color.White.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                }
                // A live game is a length, not a state: the thin rule under the billboard is
                // the only thing on the page that says how far through the fixture the viewer
                // would be joining. It matches the progress rule the guide draws in its cells.
                if (live) {
                    val totalMs =
                        java.time.Duration
                            .between(program.start, program.end)
                            .toMillis()
                            .coerceAtLeast(1)
                    val elapsedMs =
                        java.time.Duration
                            .between(program.start, now)
                            .toMillis()
                            .coerceIn(0, totalMs)
                    val progressShape = if (expressive) ExpressiveTokens.pillShape else RoundedCornerShape(2.dp)
                    Box(
                        modifier =
                            Modifier
                                .padding(top = 6.dp)
                                .fillMaxWidth()
                                .height(if (expressive) 6.dp else 3.dp)
                                .background(
                                    if (expressive) {
                                        scheme.onSurface.copy(alpha = 0.18f)
                                    } else {
                                        Color.White.copy(alpha = 0.22f)
                                    },
                                    progressShape,
                                ),
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth(elapsedMs.toFloat() / totalMs)
                                    .height(if (expressive) 6.dp else 3.dp)
                                    .background(LiveRed, progressShape),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Sports programmes exist, none of them is on yet, and the guide has nothing later inside the
 * window. Saying when coverage starts is the whole point: an empty tab reads as a broken page,
 * and a game that starts at 8:15 is an answer.
 */
@Composable
private fun SportsLater(
    firstStart: LocalDateTime?,
    focusRequester: FocusRequester? = null,
) {
    LaunchedEffect(firstStart) { focusRequester?.tryRequestFocus() }
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier =
            Modifier
                .padding(start = sportsInset(), end = sportsInset())
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester).focusable() else Modifier),
    ) {
        Text(
            text = stringResource(R.string.live_tv_sports_no_games_now),
            style = if (LocalLiquidGlass.current) GlassType.pageTitle else MaterialTheme.typography.headlineSmall,
            color = copyColor(1f),
        )
        firstStart?.let {
            Text(
                text = stringResource(R.string.live_tv_sports_coverage_starts, formatTime(it)),
                style = MaterialTheme.typography.titleMedium,
                color = copyColor(0.82f),
            )
        }
    }
}

/**
 * The tab before there is anything to schedule.
 *
 * The channel grid is not a consolation prize: on a tuner like Jellysports every channel is a
 * fixture, and pressing one is exactly what a sports surface would do anyway. The copy names the
 * guide as the missing piece so a viewer knows the tuner is working — the failure they would
 * otherwise diagnose is their own setup.
 */
@Composable
private fun SportsWithoutListings(
    channels: List<TvChannel>,
    hasAnyListings: Boolean,
    onClickChannel: (TvChannel) -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(
                start = sportsInset(),
                end = sportsInset(),
                top = 4.dp,
            ),
        ) {
            Text(
                text = stringResource(if (hasAnyListings) R.string.live_tv_sports_none_title else R.string.live_tv_sports_empty_title),
                style = if (LocalLiquidGlass.current) GlassType.pageTitle else MaterialTheme.typography.headlineSmall,
                color = copyColor(1f),
            )
            Text(
                text =
                    stringResource(
                        if (hasAnyListings) R.string.live_tv_sports_none_message else R.string.live_tv_sports_empty_message,
                    ),
                style = MaterialTheme.typography.bodyLarge,
                color = copyColor(0.75f),
                modifier = Modifier.fillMaxWidth(0.68f),
            )
        }
        if (channels.isNotEmpty()) {
            TvChannelGrid(
                channels = channels,
                onClickChannel = onClickChannel,
                modifier = Modifier.fillMaxSize(),
                focusRequester = focusRequester,
                contentPadding = PaddingValues(top = 10.dp),
            )
        }
    }
}

/**
 * One shelf of games.
 *
 * The focused card is pulled into view by Compose, which is why the heading stays outside the
 * LazyRow: a heading that scrolls away is a shelf with no name. The card is fixed height so a
 * shelf of mixed titles still has one baseline.
 */
@Composable
private fun SportsRow(
    title: String,
    programs: List<TvProgram>,
    channelsById: Map<UUID, TvChannel>,
    scoreFor: (String?, LocalDate?) -> ScoreboardService.GameScore?,
    onClick: (TvProgram) -> Unit,
    onLongClick: ((TvProgram) -> Unit)?,
    onFocusProgram: ((TvProgram) -> Unit)?,
    now: LocalDateTime,
    live: Boolean,
) {
    val listState = rememberLazyListState()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = if (LocalLiquidGlass.current) GlassType.rowTitle else MaterialTheme.typography.titleLarge,
            color = copyColor(1f),
            modifier = Modifier.padding(start = sportsInset()),
        )
        LazyRow(
            state = listState,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding =
                PaddingValues(
                    start = sportsInset(),
                    end = 24.dp,
                    bottom = 6.dp,
                    top = 2.dp,
                ),
        ) {
            itemsIndexed(programs, key = { _, program -> program.id }) { _, program ->
                SportsProgramCard(
                    program = program,
                    channel = channelsById[program.channelId],
                    score = scoreFor(program.name, program.start.toLocalDate()),
                    live = live || (program.start <= now && now.isBefore(program.end)),
                    onClick = { onClick(program) },
                    onLongClick = { onLongClick?.invoke(program) },
                    onFocus = { onFocusProgram?.invoke(program) },
                )
            }
        }
    }
}

@Composable
private fun SportsProgramCard(
    program: TvProgram,
    channel: TvChannel?,
    score: ScoreboardService.GameScore?,
    live: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onFocus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val glass = LocalLiquidGlass.current
    val expressive = LocalMaterialExpressive.current
    val scheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    Card(
        onClick = onClick,
        modifier =
            modifier
                .width(CARD_WIDTH)
                .aspectRatio(16f / 9f)
                .onFocusChanged { if (it.isFocused) onFocus() }
                .glassCardMotion(interactionSource),
        onLongClick = onLongClick,
        interactionSource = interactionSource,
        shape = glassCardShape(),
        border = glassCardBorder(),
        glow = glassCardGlow(),
        scale = glassCardScale(),
        colors =
            CardDefaults.colors(
                containerColor = if (expressive) scheme.surfaceVariant else Color.Transparent,
            ),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    // A programme has no artwork of its own in an XMLTV tuner, so the card is a
                    // dark bed for type with the channel's own colour underneath when it has one.
                    .background(
                        brush =
                            if (expressive) {
                                Brush.linearGradient(
                                    listOf(
                                        scheme.surfaceVariant.copy(alpha = 0.35f),
                                        scheme.surfaceVariant.copy(alpha = 0.95f),
                                    ),
                                )
                            } else {
                                Brush.linearGradient(
                                    listOf(
                                        Color.Black.copy(alpha = if (glass) 0.22f else 0.55f),
                                        Color.Black.copy(alpha = if (glass) 0.46f else 0.74f),
                                    ),
                                )
                            },
                    ),
        ) {
            if (program.imageUrl != null) {
                // The logo is the only artwork a fixture has before it airs, so it is the card's
                // image rather than a faint watermark: dimming it to nothing leaves a black tile
                // with a sentence in the corner, which is what a broken card looks like.
                AsyncImage(
                    model =
                        ImageRequest
                            .Builder(context)
                            .data(program.imageUrl)
                            .crossfade(true)
                            .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alpha = 0.6f,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (live) {
                LiveBadge(
                    modifier =
                        Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp),
                )
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier =
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .background(
                            if (expressive) {
                                Brush.verticalGradient(
                                    listOf(
                                        Color.Transparent,
                                        scheme.surfaceVariant.copy(alpha = 0.92f),
                                    ),
                                )
                            } else {
                                // A dark foot under the copy keeps the title and meta readable
                                // over artwork that carries its own large lettering (channel
                                // logos, show art), instead of white text on white title art.
                                Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    0.30f to Color.Black.copy(alpha = 0.32f),
                                    1f to Color.Black.copy(alpha = 0.88f),
                                )
                            },
                        ).padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Text(
                    text = program.name.orEmpty(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (expressive) scheme.onSurface else Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (score != null) score.line() else program.quickDetails.toString(),
                    style = MaterialTheme.typography.bodySmall,
                    color =
                        if (expressive) {
                            if (score != null) scheme.onSurface else scheme.onSurfaceVariant
                        } else {
                            if (score != null) Color.White else Color.White.copy(alpha = 0.78f)
                        },
                    fontWeight = if (score != null) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                // A sports tuner names a channel after the fixture ("Away at Home"), so the
                // channel line is usually the title again. Printing it twice costs a third of the
                // card for no information; only a genuinely different channel name is worth it.
                val channelName = channel?.name?.takeIf { !it.equals(program.name, ignoreCase = true) }
                channelName?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelMedium,
                        color =
                            if (expressive) {
                                scheme.onSurfaceVariant
                            } else {
                                Color.White.copy(alpha = 0.62f)
                            },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * The live mark, in the one red the rest of the app uses.
 *
 * It is a filled dot with a word rather than a red card: a whole tile tinted red is an alarm, and
 * two of them on a shelf is a page that looks angry. The dot carries at a glance from the sofa;
 * the word carries when the dot is too small.
 */
@Composable
fun LiveBadge(modifier: Modifier = Modifier) {
    val expressive = LocalMaterialExpressive.current
    val scheme = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .clip(ExpressiveTokens.pillShape)
                .background(
                    if (expressive) {
                        scheme.secondaryContainer
                    } else {
                        Color.Black.copy(alpha = 0.62f)
                    },
                ).padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
        Box(
            Modifier
                .size(7.dp)
                .background(LiveRed, CircleShape),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.sports_live),
            color = if (expressive) scheme.onSecondaryContainer else Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = if (expressive) 0.4.sp else 1.sp,
        )
    }
}

/**
 * "Today", "Tomorrow", then the date.
 *
 * A shelf headed "Sunday 15 November" is correct and forgettable; the two days a viewer actually
 * thinks in are Today and Tomorrow, and the date only matters after that. Uses the platform's own
 * weekday/date formatting so a non-English locale gets its own words.
 */
@Composable
private fun dayLabel(
    day: LocalDate,
    today: LocalDate,
): String {
    val days = java.time.temporal.ChronoUnit.DAYS.between(today, day)
    return when (days) {
        0L -> stringResource(R.string.live_tv_sports_today)
        1L -> stringResource(R.string.live_tv_sports_tomorrow)
        else ->
            remember(day) {
                day.format(
                    DateTimeFormatter.ofPattern(
                        android.text.format.DateFormat.getBestDateTimePattern(
                            Locale.getDefault(),
                            "EEEEdMMM",
                        ),
                    ),
                )
            }
    }
}

/** A clock that ticks so "On now" ages correctly while the page stays open. */
@Composable
internal fun rememberTickingNow(): LocalDateTime {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(TICK)
            now = LocalDateTime.now()
        }
    }
    return now
}

private fun formatTime(time: LocalDateTime): String =
    android.text.format.DateUtils.formatDateTime(
        com.github.damontecres.wholphin.WholphinApplication.instance,
        time.atZone(java.time.ZoneId.systemDefault()).toInstant().epochSecond * 1000,
        android.text.format.DateUtils.FORMAT_SHOW_TIME,
    )


/**
 * The Sports destination is drawn inside the padded page shell, so its shelves add only the
 * page's own inset instead of the full-bleed page inset a second time.
 */
internal val LocalSportsInset = staticCompositionLocalOf<Dp?> { null }

@Composable
private fun sportsInset(): Dp = LocalSportsInset.current ?: pageStartPadding()

/**
 * A centred message that holds focus when the page has nothing else to offer. An empty filter
 * result with focus nowhere made the remote feel dead: the page was open but the D-pad did
 * nothing until Back.
 */
@Composable
private fun SportsMessage(
    text: String,
    focusRequester: FocusRequester?,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(text) { focusRequester?.tryRequestFocus() }
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .fillMaxSize()
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester).focusable() else Modifier),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = copyColor(0.75f),
        )
    }
}

private val CARD_WIDTH = 300.dp
private val FEATURE_HEIGHT = 176.dp
private val TICK = 30.seconds
