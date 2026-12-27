package com.github.damontecres.wholphin.ui.detail.livetv

import com.github.damontecres.wholphin.ui.components.isPhoneLayout
import com.github.damontecres.wholphin.ui.components.phoneTouchClick

import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.expressiveScale
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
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
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import androidx.tv.material3.surfaceColorAtElevation
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.FontAwesome
import com.github.damontecres.wholphin.ui.cards.glassCardBorder
import com.github.damontecres.wholphin.ui.cards.glassCardGlow
import com.github.damontecres.wholphin.ui.cards.glassCardMotion
import com.github.damontecres.wholphin.ui.cards.glassCardScale
import com.github.damontecres.wholphin.ui.cards.glassCardShape
import com.github.damontecres.wholphin.ui.components.ExpandableFaButton
import com.github.damontecres.wholphin.ui.components.LoadingPage
import com.github.damontecres.wholphin.ui.components.TextButton
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.PhoneTokens
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.LoadingState
import java.time.LocalDateTime
import java.util.UUID
import kotlin.math.roundToInt

private enum class ChannelSort {
    NUMBER,
    NAME,
    RECENT,
}

/**
 * Live TV when there is nothing to schedule.
 *
 * A tuner that has just been added has channels and no guide. The grid below is the answer: every
 * channel plays immediately, and the copy names the missing piece instead of leaving forty-eight
 * hours of "No data" on screen.
 */
@Composable
fun LiveTvChannelsTab(
    onClickChannel: (TvChannel) -> Unit,
    onLongClickChannel: (TvChannel) -> Unit = {},
    onClearFilters: () -> Unit = {},
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    tabFocusRequester: FocusRequester,
    channelFilter: (TvChannel) -> Boolean = { true },
    categoryForChannel: (UUID) -> ProgramCategory? = { null },
    /** Leading controls shown at the start of the toolbar (phone portrait puts Filters/Search here). */
    leadingActions: (@Composable androidx.compose.foundation.layout.RowScope.() -> Unit)? = null,
    viewModel: LiveTvViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val recentIds by viewModel.recentChannelIds.collectAsState()
    when (val loading = state.loading) {
        LoadingState.Pending,
        LoadingState.Loading,
        -> LoadingPage(modifier)

        is LoadingState.Error -> {
            NoChannelsMessage(
                message = stringResource(R.string.live_tv_channels_error),
                modifier = modifier,
            )
        }

        LoadingState.Success -> {
            val channels =
                remember(state.channels, channelFilter) {
                    state.channels.filter(channelFilter)
                }
            if (channels.isEmpty()) {
                NoChannelsMessage(
                    message =
                        if (state.channels.isEmpty()) {
                            stringResource(R.string.live_tv_no_channels_message)
                        } else {
                            stringResource(R.string.live_tv_filter_empty)
                        },
                    modifier = modifier,
                    action = if (state.channels.isEmpty()) null else onClearFilters,
                )
            } else {
                val now = rememberTickingNow()
                val liveById =
                    remember(state.currentPrograms, state.programs.programsByChannel, now) {
                        liveProgramsByChannel(state.currentPrograms, state.programs.programsByChannel, now)
                    }
                var showList by rememberSaveable { mutableStateOf<Boolean?>(null) }
                val list = showList ?: (channels.size > 60)
                var sort by rememberSaveable { mutableStateOf(ChannelSort.NUMBER) }
                // The sort controls sit at the far right of the toolbar while the first cards are
                // under its empty left half, so the D-pad's geometric focus search skipped them
                // and jumped to the tab strip. Cards and rows now name this requester as their Up
                // target, which guarantees the toolbar is one press away from every item.
                val listActionsFocus = remember { FocusRequester() }
                val sorted =
                    remember(channels, sort, recentIds, liveById) {
                        when (sort) {
                            ChannelSort.NUMBER ->
                                channels.sortedWith(
                                    compareBy(
                                        { it.number?.toDoubleOrNull() ?: Double.MAX_VALUE },
                                        { it.number.orEmpty() },
                                        { it.name.orEmpty() },
                                    ),
                                )
                            ChannelSort.NAME -> channels.sortedBy { it.name.orEmpty().lowercase() }
                            ChannelSort.RECENT ->
                                channels.sortedWith(
                                    compareBy(
                                        { recentIds.indexOf(it.id).takeIf { index -> index >= 0 } ?: Int.MAX_VALUE },
                                        { it.number?.toDoubleOrNull() ?: Double.MAX_VALUE },
                                    ),
                                )
                        }
                    }
                val phonePortrait =
                    isPhoneLayout() &&
                        LocalConfiguration.current.let { it.screenHeightDp >= it.screenWidthDp }
                Column(modifier = modifier) {
                    if (phonePortrait) {
                        // One toolbar row that fits the phone width: Filters/Search come in from the
                        // page, then the sort cycle and the grid/list toggle.
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, bottom = 6.dp),
                        ) {
                            if (leadingActions != null) {
                                leadingActions.invoke(this)
                            }
                            Spacer(Modifier.weight(1f))
                            TextButton(
                                onClick = {
                                    sort =
                                        when (sort) {
                                            ChannelSort.NUMBER -> ChannelSort.NAME
                                            ChannelSort.NAME -> ChannelSort.RECENT
                                            ChannelSort.RECENT -> ChannelSort.NUMBER
                                        }
                                },
                                contentHeight = 48.dp,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier =
                                    Modifier
                                        .focusRequester(listActionsFocus)
                                        .focusProperties { up = tabFocusRequester },
                            ) {
                                Text(
                                    text = "${stringResource(R.string.live_tv_sort)}: ${sortLabel(sort)}",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontSize = 13.sp,
                                )
                            }
                            ExpandableFaButton(
                                title = if (list) R.string.live_tv_grid else R.string.live_tv_list,
                                iconStringRes = if (list) R.string.fa_table_cells_large else R.string.fa_list_ul,
                                onClick = { showList = !list },
                                size = 48.dp,
                                expandLabel = false,
                                modifier = Modifier.focusProperties { up = tabFocusRequester },
                            )
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(start = pageStartPadding(), end = 24.dp, bottom = 10.dp),
                        ) {
                            Spacer(Modifier.weight(1f))
                            Text(
                                text = sortLabel(sort),
                                style = if (LocalLiquidGlass.current) GlassType.meta else MaterialTheme.typography.bodySmall,
                                color = copyColor(0.55f),
                            )
                            TextButton(
                                onClick = {
                                    sort =
                                        when (sort) {
                                            ChannelSort.NUMBER -> ChannelSort.NAME
                                            ChannelSort.NAME -> ChannelSort.RECENT
                                            ChannelSort.RECENT -> ChannelSort.NUMBER
                                        }
                                },
                                modifier =
                                    Modifier
                                        .focusRequester(listActionsFocus)
                                        .focusProperties { up = tabFocusRequester },
                            ) {
                                Text(stringResource(R.string.live_tv_sort))
                            }
                            ExpandableFaButton(
                                title = if (list) R.string.live_tv_grid else R.string.live_tv_list,
                                iconStringRes = if (list) R.string.fa_table_cells_large else R.string.fa_list_ul,
                                onClick = { showList = !list },
                                size = 40.dp,
                                expandLabel = true,
                                modifier = Modifier.focusProperties { up = tabFocusRequester },
                            )
                        }
                    }
                    if (list) {
                        ChannelList(
                            channels = sorted,
                            liveById = liveById,
                            programsByChannel = state.programs.programsByChannel,
                            now = now,
                            categoryForChannel = categoryForChannel,
                            onClickChannel = onClickChannel,
                            onLongClickChannel = onLongClickChannel,
                            focusRequester = focusRequester,
                            upFocusRequester = listActionsFocus,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        TvChannelGrid(
                            channels = sorted,
                            onClickChannel = onClickChannel,
                            onLongClickChannel = onLongClickChannel,
                            modifier = Modifier.fillMaxSize(),
                            focusRequester = focusRequester,
                            upFocusRequester = listActionsFocus,
                            nowById = liveById,
                            now = now,
                            nextById =
                                remember(state.programs.programsByChannel, now) {
                                    sorted.associate { channel ->
                                        channel.id to nextProgramForChannel(state.programs.programsByChannel, channel.id, now)
                                    }
                                },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelList(
    channels: List<TvChannel>,
    liveById: Map<UUID, TvProgram>,
    programsByChannel: Map<UUID, List<TvProgram>>,
    now: LocalDateTime,
    categoryForChannel: (UUID) -> ProgramCategory?,
    onClickChannel: (TvChannel) -> Unit,
    onLongClickChannel: (TvChannel) -> Unit,
    focusRequester: FocusRequester?,
    upFocusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier,
) {
    val grouped =
        remember(channels, categoryForChannel) {
            channels.groupBy { categoryForChannel(it.id) }
        }
    val order = listOf(ProgramCategory.SPORTS, ProgramCategory.NEWS, ProgramCategory.KIDS, ProgramCategory.MOVIE, null)
    val groups = order.mapNotNull { category -> grouped[category]?.let { category to it } }
    val listState = rememberLazyListState()
    val phoneTabReselect = com.github.damontecres.wholphin.ui.components.LocalPhoneTabReselect.current
    val reducedMotion = com.github.damontecres.wholphin.ui.theme.LocalReduceMotion.current
    LaunchedEffect(phoneTabReselect) {
        if (phoneTabReselect > 0) {
            if (reducedMotion) listState.scrollToItem(0) else listState.animateScrollToItem(0)
        }
    }
    LazyColumn(
        state = listState,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        contentPadding = PaddingValues(start = pageStartPadding(), end = 24.dp, bottom = 32.dp),
        modifier = modifier,
    ) {
        groups.forEachIndexed { groupIndex, (category, groupChannels) ->
            if (groups.size > 1) {
                item(key = "header_${category?.name ?: "other"}") {
                    Text(
                        text = category?.let { categoryLabel(it) } ?: stringResource(R.string.live_tv_category_other),
                        style = if (LocalLiquidGlass.current) GlassType.rowTitle else MaterialTheme.typography.titleMedium,
                        color = copyColor(0.9f),
                        modifier = Modifier.padding(top = if (groupIndex == 0) 2.dp else 14.dp, bottom = 4.dp),
                    )
                }
            }
            itemsIndexed(groupChannels, key = { _, channel -> channel.id }) { index, channel ->
                ChannelListRow(
                    channel = channel,
                    current = liveById[channel.id],
                    next = nextProgramForChannel(programsByChannel, channel.id, now),
                    now = now,
                    onClick = { onClickChannel(channel) },
                    onLongClick = { onLongClickChannel(channel) },
                    modifier =
                        Modifier
                            .then(
                                if (groupIndex == 0 && index == 0 && focusRequester != null) {
                                    Modifier.focusRequester(focusRequester)
                                } else {
                                    Modifier
                                },
                            ).then(
                                if (upFocusRequester != null) {
                                    Modifier.focusProperties { up = upFocusRequester }
                                } else {
                                    Modifier
                                },
                            ),
                )
            }
        }
    }
    if (focusRequester != null && channels.isNotEmpty()) {
        LaunchedEffect(Unit) { focusRequester.tryRequestFocus() }
    }
}

@Composable
private fun ChannelListRow(
    channel: TvChannel,
    current: TvProgram?,
    next: TvProgram?,
    now: LocalDateTime,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = LocalLiquidGlass.current
    val expressive = LocalMaterialExpressive.current
    val interactionSource = remember { MutableInteractionSource() }
    val live = current?.isLiveAt(now) == true
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        interactionSource = interactionSource,
        shape = ClickableSurfaceDefaults.shape(if (expressive) ExpressiveTokens.cardShape else RoundedCornerShape(12.dp)),
        scale = ClickableSurfaceDefaults.scale(1f, 1f, if (expressive) 1f else 0.99f),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor =
                    when {
                        glass -> Color.White.copy(alpha = 0.055f)
                        expressive -> MaterialTheme.colorScheme.surfaceVariant
                        else -> MaterialTheme.colorScheme.surfaceColorAtElevation(1.dp)
                    },
                contentColor = if (expressive) MaterialTheme.colorScheme.onSurface else copyColor(1f),
                focusedContainerColor =
                    when {
                        glass -> Color.White
                        expressive -> MaterialTheme.colorScheme.secondary
                        else -> MaterialTheme.colorScheme.inverseSurface
                    },
                focusedContentColor =
                    when {
                        glass -> Color.Black
                        expressive -> MaterialTheme.colorScheme.onSecondary
                        else -> MaterialTheme.colorScheme.inverseOnSurface
                    },
            ),
        modifier =
            modifier
                .fillMaxWidth()
                .then(
                    if (expressive) {
                        Modifier.expressiveScale(
                            interactionSource = interactionSource,
                            focusedScale = 1.03f,
                            pressedScale = 0.98f,
                        )
                    } else {
                        Modifier
                    },
                )
                .phoneTouchClick(onClick = onClick, onLongClick = onLongClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().height(76.dp).padding(horizontal = 14.dp),
        ) {
            Text(
                text = channel.number.orEmpty(),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = LocalContentColor.current.copy(alpha = 0.7f),
                modifier = Modifier.width(48.dp),
                maxLines = 1,
            )
            Box(
                modifier =
                    Modifier
                        .size(width = 76.dp, height = 46.dp)
                        .clip(if (LocalMaterialExpressive.current) ExpressiveTokens.cardShape else RoundedCornerShape(7.dp))
                        .background(
                            when {
                                glass -> Color.Black.copy(alpha = 0.18f)
                                LocalMaterialExpressive.current -> MaterialTheme.colorScheme.surfaceVariant
                                else -> Color.Black.copy(alpha = 0.08f)
                            },
                        ),
                contentAlignment = Alignment.Center,
            ) {
                if (channel.imageUrl != null) {
                    AsyncImage(
                        model = channel.imageUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(6.dp),
                    )
                } else {
                    Text(
                        text = channel.name.orEmpty().take(2),
                        style = MaterialTheme.typography.titleSmall,
                        // Must follow the row's ink: on glass a focused row is white, and
                        // copyColor() is white in glass mode, so the initials vanished.
                        color = LocalContentColor.current.copy(alpha = 0.7f),
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Text(
                        text = channel.name.orEmpty(),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (channel.favorite) {
                        Text(
                            text = stringResource(R.string.fa_heart),
                            fontFamily = FontAwesome,
                            fontSize = 11.sp,
                            color = LiveRed,
                        )
                    }
                }
                Text(
                    text =
                        when {
                            current == null && next == null -> stringResource(R.string.live_tv_no_guide_for_channel)
                            // Not every channel is on air between programmes. With a next
                            // programme known, "no guide data" was plainly wrong.
                            current == null || !current.isLiveAt(now) -> stringResource(R.string.live_tv_no_live_program)
                            // A sports tuner's channel name is the fixture. Repeating it under
                            // itself said nothing; the time window is the useful second line.
                            current.name.equals(channel.name, ignoreCase = true) -> current.quickDetails.toString()
                            else -> current.name.orEmpty()
                        },
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = LocalContentColor.current.copy(alpha = if (live) 0.92f else 0.55f),
                )
                if (live) {
                    Box(
                        Modifier
                            .fillMaxWidth(current.progressAt(now))
                            .height(if (LocalMaterialExpressive.current) 4.dp else 2.dp)
                            .background(LiveRed, if (LocalMaterialExpressive.current) ExpressiveTokens.pillShape else RoundedCornerShape(1.dp)),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.width(130.dp)) {
                next?.let {
                    Text(
                        text = stringResource(R.string.live_tv_next_at, formatClock(it.start)),
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalContentColor.current.copy(alpha = 0.5f),
                        maxLines = 1,
                    )
                    Text(
                        text = it.name.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = LocalContentColor.current.copy(alpha = 0.68f),
                    )
                }
            }
        }
    }
}

/** Kept alongside the channel browser because the no-guide answer is the channel grid. */
@Composable
fun NoGuideData(
    channels: List<TvChannel>,
    onClickChannel: (TvChannel) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.padding(top = 8.dp),
    ) {
        Text(
            text = stringResource(R.string.live_tv_no_guide_title),
            style = if (LocalLiquidGlass.current) GlassType.pageTitle else MaterialTheme.typography.headlineMedium,
            color = copyColor(1f),
            modifier = Modifier.padding(start = pageStartPadding()),
        )
        Text(
            text = stringResource(R.string.live_tv_no_guide_message, channels.size),
            style = MaterialTheme.typography.bodyLarge,
            color = copyColor(0.75f),
            modifier =
                Modifier
                    .padding(start = pageStartPadding(), end = pageStartPadding())
                    .fillMaxWidth(0.72f),
        )
        TvChannelGrid(
            channels = channels,
            onClickChannel = onClickChannel,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 12.dp),
        )
    }
}

/**
 * Every channel, as a grid of watchable cards.
 *
 * The card carries the now programme when one is available, because a name and a logo do not tell a
 * viewer what they are tuning into. Long press reaches the channel actions; OK still tunes.
 */
@Composable
fun TvChannelGrid(
    channels: List<TvChannel>,
    onClickChannel: (TvChannel) -> Unit,
    modifier: Modifier = Modifier,
    onLongClickChannel: (TvChannel) -> Unit = {},
    focusRequester: FocusRequester? = null,
    upFocusRequester: FocusRequester? = null,
    contentPadding: PaddingValues = PaddingValues(vertical = 8.dp),
    nowById: Map<UUID, TvProgram> = emptyMap(),
    nextById: Map<UUID, TvProgram?> = emptyMap(),
    now: LocalDateTime = LocalDateTime.now(),
) {
    val configuration = LocalConfiguration.current
    val phoneLayout = isPhoneLayout()
    val compactLandscape = phoneLayout && configuration.screenWidthDp > configuration.screenHeightDp
    if (phoneLayout) {
        // Phone portrait: three thin 2:3 channel cards per row. Phone landscape: four 16:9
        // cards per row, sized to the shorter viewport so a whole row clears the bottom bar.
        // Measure the grid first and size the rows to fill it exactly, then snap each fling to
        // a row so no card row is ever left half cut above the bottom bar.
        BoxWithConstraints(modifier) {
            val startPad = 16.dp
            val endPad = 16.dp
            val topPad = contentPadding.calculateTopPadding().coerceAtLeast(4.dp)
            val bottomPad = if (compactLandscape) 16.dp else 12.dp
            val spacing = if (compactLandscape) 10.dp else 12.dp
            val columns = if (compactLandscape) 4 else 3
            val cardWidth =
                ((maxWidth - startPad - endPad - spacing * (columns - 1)) / columns).coerceAtLeast(1.dp)
            val targetHeight = if (compactLandscape) cardWidth * 9f / 16f else cardWidth * 3f / 2f
            val rows =
                ((maxHeight - topPad - bottomPad + spacing) / (targetHeight + spacing))
                    .roundToInt()
                    .coerceAtLeast(1)
            val availableHeight =
                (maxHeight - topPad - bottomPad - spacing * (rows - 1)) / rows
            val cardHeight =
                if (compactLandscape) {
                    availableHeight.coerceAtMost(targetHeight).coerceAtLeast(96.dp)
                } else {
                    availableHeight.coerceAtLeast(132.dp)
                }
            val gridState = rememberLazyGridState()
            val phoneTabReselect = com.github.damontecres.wholphin.ui.components.LocalPhoneTabReselect.current
            val reducedMotion = com.github.damontecres.wholphin.ui.theme.LocalReduceMotion.current
            LaunchedEffect(phoneTabReselect) {
                if (phoneTabReselect > 0) {
                    if (reducedMotion) gridState.scrollToItem(0) else gridState.animateScrollToItem(0)
                }
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                state = gridState,
                flingBehavior = rememberSnapFlingBehavior(gridState, SnapPosition.Start),
                horizontalArrangement = Arrangement.spacedBy(spacing),
                verticalArrangement = Arrangement.spacedBy(spacing),
                contentPadding =
                    PaddingValues(
                        start = startPad,
                        end = endPad,
                        top = topPad,
                        bottom = bottomPad,
                    ),
                modifier = Modifier.fillMaxSize(),
            ) {
                itemsIndexed(channels, key = { _, channel -> channel.id }) { index, channel ->
                    TvChannelCard(
                        channel = channel,
                        current = nowById[channel.id],
                        next = nextById[channel.id],
                        now = now,
                        onClick = { onClickChannel(channel) },
                        onLongClick = { onLongClickChannel(channel) },
                        modifier =
                            Modifier
                                .then(
                                    if (index == 0 && focusRequester != null) {
                                        Modifier.focusRequester(focusRequester)
                                    } else {
                                        Modifier
                                    },
                                ).then(
                                    if (upFocusRequester != null) {
                                        Modifier.focusProperties { up = upFocusRequester }
                                    } else {
                                        Modifier
                                    },
                                ),
                        fixedHeight = cardHeight,
                        portraitCard = !compactLandscape,
                    )
                }
            }
        }
    } else {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 232.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            contentPadding =
                PaddingValues(
                    start = pageStartPadding(),
                    end = 24.dp,
                    top = contentPadding.calculateTopPadding(),
                    // On a phone the bottom bar sits at the foot of the shell; keep one bar-height of
                    // scroll clearance so the last channel card can come fully clear of it.
                    bottom = if (isPhoneLayout()) PhoneTokens.bottomBarHeight else 32.dp,
                ),
            modifier = modifier,
        ) {
            itemsIndexed(channels, key = { _, channel -> channel.id }) { index, channel ->
                TvChannelCard(
                    channel = channel,
                    current = nowById[channel.id],
                    next = nextById[channel.id],
                    now = now,
                    onClick = { onClickChannel(channel) },
                    onLongClick = { onLongClickChannel(channel) },
                    modifier =
                        Modifier
                            .then(
                                if (index == 0 && focusRequester != null) {
                                    Modifier.focusRequester(focusRequester)
                                } else {
                                    Modifier
                                },
                            ).then(
                                if (upFocusRequester != null) {
                                    Modifier.focusProperties { up = upFocusRequester }
                                } else {
                                    Modifier
                                },
                            ),
                )
            }
        }
    }
    if (focusRequester != null && channels.isNotEmpty()) {
        LaunchedEffect(Unit) {
            focusRequester.tryRequestFocus()
        }
    }
}

@Composable
private fun TvChannelCard(
    channel: TvChannel,
    current: TvProgram?,
    next: TvProgram?,
    now: LocalDateTime,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    fixedHeight: Dp? = null,
    /** Phone portrait: a thin channel card with a badge and readable number and name. */
    portraitCard: Boolean = false,
) {
    val context = LocalContext.current
    val glass = LocalLiquidGlass.current
    val expressive = LocalMaterialExpressive.current
    val scheme = MaterialTheme.colorScheme
    val live = current != null
    val phone = isPhoneLayout()
    val interactionSource = remember { MutableInteractionSource() }
    Card(
        onClick = onClick,
        modifier =
            modifier
                .then(
                    if (portraitCard) {
                        Modifier.fillMaxWidth().height(fixedHeight ?: 172.dp)
                    } else if (fixedHeight != null) {
                        Modifier.height(fixedHeight)
                    } else {
                        Modifier.aspectRatio(16f / 9f)
                    },
                ).glassCardMotion(interactionSource)
                .phoneTouchClick(onClick = onClick, onLongClick = onLongClick),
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
        if (portraitCard) {
            TvChannelPortraitCardBody(
                channel = channel,
                current = current,
                next = next,
                now = now,
                live = live,
                expressive = expressive,
            )
            return@Card
        }
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .then(
                        if (phone) {
                            Modifier.background(
                                if (expressive) {
                                    Brush.linearGradient(
                                        listOf(scheme.surfaceVariant, scheme.surfaceVariant.copy(alpha = 0.82f)),
                                    )
                                } else {
                                    Brush.linearGradient(listOf(Color(0xFF232A31), Color(0xFF101418)))
                                },
                            )
                        } else {
                            Modifier.background(
                                if (expressive) {
                                    Color.Transparent
                                } else {
                                    Color.Black.copy(alpha = if (glass) 0.30f else 0.55f)
                                },
                            )
                        },
                    ),
        ) {
            if (phone) {
                // Phones show one small logo badge. The channel image is often a wide wordmark
                // logo, which at full-card size became a giant background word behind the text.
                val badgeShape = RoundedCornerShape(10.dp)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                        Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                            .size(42.dp)
                            .clip(badgeShape)
                            .background(
                                if (expressive) scheme.surface.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.14f),
                            ),
                ) {
                    if (channel.imageUrl != null) {
                        AsyncImage(
                            model =
                                ImageRequest
                                    .Builder(context)
                                    .data(channel.imageUrl)
                                    .crossfade(true)
                                    .build(),
                            contentDescription = channel.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(5.dp),
                        )
                    } else {
                        val initials =
                            channel.name
                                .orEmpty()
                                .trim()
                                .split(" ")
                                .filter { it.isNotBlank() }
                                .take(2)
                                .joinToString("") { it.take(1) }
                                .uppercase()
                                .ifBlank { channel.number?.let { "#$it" }.orEmpty() }
                        Text(
                            text = initials,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (expressive) scheme.onSurface else Color.White,
                            maxLines = 1,
                        )
                    }
                }
            } else if (channel.imageUrl != null) {
                AsyncImage(
                    model =
                        ImageRequest
                            .Builder(context)
                            .data(channel.imageUrl)
                            .crossfade(true)
                            .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = channel.name.orEmpty(),
                    style = MaterialTheme.typography.titleLarge,
                    color = if (expressive) scheme.onSurface else Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier =
                        Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier =
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .background(
                            if (expressive) {
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, scheme.surfaceVariant.copy(alpha = 0.96f)),
                                )
                            } else {
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.86f)),
                                )
                            },
                        ).padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    channel.number?.let {
                        Text(
                            text = "#$it",
                            style = MaterialTheme.typography.labelMedium,
                            color =
                                if (expressive) {
                                    scheme.onSurfaceVariant
                                } else {
                                    Color.White.copy(alpha = 0.66f)
                                },
                        )
                    }
                    if (live) {
                        Box(Modifier.size(5.dp).background(LiveRed, CircleShape))
                    }
                }
                Text(
                    text = channel.name.orEmpty(),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (expressive) scheme.onSurface else Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val nowName = current?.name?.takeIf { !it.equals(channel.name, ignoreCase = true) }
                val line =
                    nowName
                        ?: current?.takeIf { it.isLiveAt(now) }?.quickDetails?.toString()
                        ?: next?.let { stringResource(R.string.live_tv_next_label, it.name.orEmpty()) }
                line?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color =
                            if (expressive) {
                                scheme.onSurfaceVariant
                            } else {
                                Color.White.copy(alpha = 0.78f)
                            },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (live) {
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth(current.progressAt(now))
                        .height(if (expressive) 3.dp else 2.dp)
                        .background(LiveRed),
                )
            }
        }
    }
}

/**
 * The phone portrait channel card: a thin 2:3 tile with a small logo or initials badge at the
 * top and the channel number, name and current programme at the bottom.
 */
@Composable
private fun TvChannelPortraitCardBody(
    channel: TvChannel,
    current: TvProgram?,
    next: TvProgram?,
    now: LocalDateTime,
    live: Boolean,
    expressive: Boolean,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val ink = if (expressive) scheme.onSurface else Color.White
    val inkDim = if (expressive) scheme.onSurfaceVariant else Color.White.copy(alpha = 0.76f)
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(
                    if (expressive) {
                        Brush.linearGradient(
                            listOf(scheme.surfaceVariant, scheme.surfaceVariant.copy(alpha = 0.82f)),
                        )
                    } else {
                        Brush.linearGradient(listOf(Color(0xFF232A31), Color(0xFF101418)))
                    },
                ),
    ) {
        // The logo badge sits in the empty upper area of the tall card, centred and nearly
        // twice its old 34dp size. At 34dp in the corner the card was a large blank square
        // with a stamp in one corner.
        val badgeShape = RoundedCornerShape(14.dp)
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 16.dp)
                    .size(62.dp)
                    .clip(badgeShape)
                    .background(
                        if (expressive) scheme.surface.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.14f),
                    ),
        ) {
            if (channel.imageUrl != null) {
                AsyncImage(
                    model =
                        ImageRequest
                            .Builder(context)
                            .data(channel.imageUrl)
                            .crossfade(true)
                            .build(),
                    contentDescription = channel.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(7.dp),
                )
            } else {
                val initials =
                    channel.name
                        .orEmpty()
                        .trim()
                        .split(" ")
                        .filter { it.isNotBlank() }
                        .take(2)
                        .joinToString("") { it.take(1) }
                        .uppercase()
                        .ifBlank { channel.number?.let { "#$it" }.orEmpty() }
                Text(
                    text = initials,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = ink,
                    maxLines = 1,
                )
            }
        }
        if (live) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .size(8.dp)
                    .background(LiveRed, CircleShape),
            )
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier =
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    // 12dp of air under the programme line so it does not sit on the progress
                    // bar at the card's bottom edge.
                    .padding(start = 10.dp, end = 10.dp, bottom = 12.dp),
        ) {
            channel.number?.let {
                Text(
                    text = "#$it",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 14.sp),
                    color = inkDim,
                    maxLines = 1,
                )
            }
            Text(
                text = channel.name.orEmpty(),
                style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp, lineHeight = 17.sp),
                fontWeight = FontWeight.SemiBold,
                color = ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val nowName = current?.name?.takeIf { !it.equals(channel.name, ignoreCase = true) }
            val line =
                nowName
                    ?: current?.takeIf { it.isLiveAt(now) }?.quickDetails?.toString()
                    ?: next?.let { stringResource(R.string.live_tv_next_label, it.name.orEmpty()) }
            line?.let {
                // 10sp was below the phone type scale's 12sp floor and unreadable at arm's length.
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 14.sp),
                    color = inkDim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (live && current != null) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth(current.progressAt(now))
                    .height(if (expressive) 3.dp else 3.dp)
                    .background(LiveRed),
            )
        }
    }
}

@Composable
private fun NoChannelsMessage(
    message: String,
    modifier: Modifier = Modifier,
    action: (() -> Unit)? = null,
) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(0.7f).padding(pageStartPadding()),
        ) {
            Text(
                text = stringResource(R.string.live_tv_no_channels_title),
                style = if (LocalLiquidGlass.current) GlassType.pageTitle else MaterialTheme.typography.headlineSmall,
                color = copyColor(1f),
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = copyColor(0.75f),
            )
            action?.let {
                TextButton(onClick = it) {
                    Text(stringResource(R.string.live_tv_clear_filters))
                }
            }
        }
    }
}

/** Glass pages put copy straight on artwork, so it has to be white; classic pages keep the ink. */
@Composable
internal fun copyColor(alpha: Float): Color =
    if (LocalLiquidGlass.current) {
        Color.White.copy(alpha = alpha)
    } else {
        MaterialTheme.colorScheme.onBackground.copy(alpha = alpha)
    }

/** The page inset shared by the channel grid and its headings. */
@Composable
internal fun pageStartPadding() = if (LocalLiquidGlass.current) GlassTokens.screenInset else 24.dp

@Composable
private fun sortLabel(sort: ChannelSort): String =
    when (sort) {
        ChannelSort.NUMBER -> stringResource(R.string.live_tv_sort_number)
        ChannelSort.NAME -> stringResource(R.string.live_tv_sort_name)
        ChannelSort.RECENT -> stringResource(R.string.live_tv_sort_recent)
    }

private fun formatClock(time: LocalDateTime): String =
    time.format(java.time.format.DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.getDefault()))
