package com.github.damontecres.wholphin.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import androidx.tv.material3.surfaceColorAtElevation
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.ui.detail.livetv.DvrSchedule
import com.github.damontecres.wholphin.ui.detail.livetv.GuideInfoHeader
import com.github.damontecres.wholphin.ui.detail.livetv.LiveTvChannelsTab
import com.github.damontecres.wholphin.ui.detail.livetv.LiveTvFilters
import com.github.damontecres.wholphin.ui.detail.livetv.LiveTvNowTab
import com.github.damontecres.wholphin.ui.detail.livetv.LiveTvSportsTab
import com.github.damontecres.wholphin.ui.detail.livetv.LiveTvState
import com.github.damontecres.wholphin.ui.detail.livetv.LiveTvViewModel
import com.github.damontecres.wholphin.ui.detail.livetv.TvChannel
import com.github.damontecres.wholphin.ui.detail.livetv.TvGuideGrid
import com.github.damontecres.wholphin.ui.detail.livetv.TvProgram
import com.github.damontecres.wholphin.ui.detail.livetv.isLiveAt
import com.github.damontecres.wholphin.ui.detail.livetv.sportPrograms
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.ExpressiveType
import com.github.damontecres.wholphin.ui.theme.LocalWholphinTokens
import com.github.damontecres.wholphin.ui.theme.expressiveScale
import com.github.damontecres.wholphin.ui.theme.wholphinFocusRim
import android.text.format.DateFormat
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Date
import java.util.UUID

private enum class LiveTab(val labelRes: Int) {
    Sports(R.string.live_hub_sports),
    OnNow(R.string.live_hub_on_now),
    Guide(R.string.live_hub_guide),
    Channels(R.string.live_hub_channels),
    Dvr(R.string.live_hub_dvr),
}

/**
 * The Expressive Live hub: one header with status pills and actions, a five-pill tab strip, and
 * the existing Sports, On now, Guide, Channels and DVR surfaces underneath.
 */
@Composable
fun ExpressiveLiveTvHub(
    preferences: UserPreferences,
    viewModel: LiveTvViewModel,
    state: LiveTvState,
    liveById: Map<UUID, TvProgram>,
    channelsById: Map<UUID, TvChannel>,
    filteredChannels: List<TvChannel>,
    filteredIds: Set<UUID>,
    recentChannelIds: List<UUID>,
    lastChannelId: UUID?,
    filters: LiveTvFilters,
    now: LocalDateTime,
    headerProgram: TvProgram?,
    onFocusedProgramChange: (TvProgram?) -> Unit,
    onOpenFilters: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenProgram: (TvProgram) -> Unit,
    onOpenChannelActions: (TvChannel) -> Unit,
    onClearFilters: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val tokens = LocalWholphinTokens.current
    val context = LocalContext.current
    val sportPrograms = remember(state.sportFixtures, state.programs.programs) { state.sportPrograms }
    val sportCount = sportPrograms.size
    val liveSportCount = remember(sportPrograms, now) { sportPrograms.count { it.isLiveAt(now) } }
    val liveCount = liveById.size
    val tabs = LiveTab.entries
    var chosenTab by rememberSaveable { mutableStateOf<LiveTab?>(null) }
    val tab = chosenTab ?: if (sportCount > 0) LiveTab.Sports else LiveTab.OnNow
    val contentTabFocus = remember { FocusRequester() }
    val lastChannel = lastChannelId?.let { channelsById[it] }
    val headerChannel = headerProgram?.let { channelsById[it.channelId] }
    val nextStart = state.startingSoon.minOfOrNull { it.start } ?: sportPrograms.firstOrNull { it.start > now }?.start
    val nextStartLabel =
        nextStart?.let { start ->
            DateFormat.getTimeFormat(context).format(Date.from(start.atZone(ZoneId.systemDefault()).toInstant()))
        }

    Column(modifier.fillMaxSize()) {
        // Header: 64dp title row with pills, actions and the 112dp clock slot.
        Row(
            modifier = Modifier.fillMaxWidth().height(64.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.live_hub_title),
                style = MaterialTheme.typography.headlineLarge,
                color = scheme.onSurface,
                maxLines = 1,
            )
            if (liveCount > 0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier =
                        Modifier
                            .height(32.dp)
                            .clip(ExpressiveTokens.pillShape)
                            .background(tokens.color.live)
                            .padding(horizontal = 12.dp),
                ) {
                    Box(Modifier.size(7.dp).background(tokens.color.onLive, CircleShape))
                    Text(
                        text = stringResource(R.string.live_hub_live_count, liveCount),
                        style = ExpressiveType.cardMeta,
                        color = tokens.color.onLive,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            if (liveCount == 0) {
                Text(
                    text =
                        if (nextStartLabel != null) {
                            stringResource(R.string.live_hub_nothing_live, nextStartLabel)
                        } else {
                            stringResource(R.string.live_hub_nothing_live_plain)
                        },
                    style = ExpressiveType.cardMeta,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            if (liveSportCount > 0) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                        Modifier
                            .height(32.dp)
                            .clip(ExpressiveTokens.pillShape)
                            .background(scheme.tertiaryContainer)
                            .padding(horizontal = 12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.live_hub_sport_count, liveSportCount),
                        style = ExpressiveType.cardMeta,
                        color = scheme.onTertiaryContainer,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            if (lastChannel != null) {
                HubPill(
                    text = stringResource(R.string.live_hub_watch_last),
                    icon = Icons.Default.PlayArrow,
                    onClick = { viewModel.tuneChannel(lastChannel) },
                )
            }
            HubPill(
                icon = Icons.Default.Search,
                contentDescription = stringResource(R.string.search),
                onClick = onOpenSearch,
                modifier = Modifier.width(44.dp),
                contentPadding = 0.dp,
            )
            HubPill(
                text =
                    if (filters.activeCount > 0) {
                        stringResource(R.string.live_hub_filters) + " · ${filters.activeCount}"
                    } else {
                        stringResource(R.string.live_hub_filters)
                    },
                selected = filters.activeCount > 0,
                onClick = onOpenFilters,
            )
            // Clock slot: 112dp reserved. The Expressive shell paints the one clock pill over
            // this slot, so the page leaves it empty instead of drawing a second clock.
            Spacer(Modifier.width(tokens.size.clockSlot).height(40.dp))
        }

        Spacer(Modifier.height(8.dp))

        // Tab strip: 48dp pills.
        Row(
            modifier = Modifier.fillMaxWidth().height(48.dp).focusGroup(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            tabs.forEach { entry ->
                HubPill(
                    text = stringResource(entry.labelRes),
                    selected = entry == tab,
                    onClick = { chosenTab = entry },
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        Box(Modifier.fillMaxWidth().weight(1f)) {
            when (tab) {
                LiveTab.Sports -> {
                    LiveTvSportsTab(
                        onClickProgram = onOpenProgram,
                        onClickChannel = { viewModel.tuneChannel(it) },
                        onLongClickProgram = onOpenProgram,
                        modifier = Modifier.fillMaxSize(),
                        focusRequester = contentTabFocus,
                        channelFilter = { it.id in filteredIds },
                        liveOnly = false,
                        viewModel = viewModel,
                    )
                }

                LiveTab.OnNow -> {
                    LiveTvNowTab(
                        channels = filteredChannels,
                        channelsById = channelsById,
                        livePrograms = liveById,
                        startingSoonPrograms = state.startingSoon.filter { it.channelId in filteredIds },
                        recentChannelIds = recentChannelIds,
                        now = now,
                        onTuneChannel = { viewModel.tuneChannel(it) },
                        onProgramActions = onOpenProgram,
                        modifier = Modifier.fillMaxSize(),
                        focusRequester = contentTabFocus,
                    )
                }

                LiveTab.Guide -> {
                    Column(Modifier.fillMaxSize()) {
                        GuideInfoHeader(
                            program = headerProgram,
                            channel = headerChannel,
                            filters = filters,
                            now = now,
                            onOpenFilters = onOpenFilters,
                            modifier = Modifier.fillMaxWidth(),
                            filterFocusRequester = contentTabFocus,
                        )
                        TvGuideGrid(
                            preferences = preferences,
                            modifier = Modifier.fillMaxSize().weight(1f),
                            viewModel = viewModel,
                            channelFilter = { it.id in filteredIds },
                            initialChannelId = lastChannelId,
                            tabFocusRequester = contentTabFocus,
                            onFocusedProgramChange = onFocusedProgramChange,
                            showToolbar = false,
                            dense = true,
                            onProgramActions = onOpenProgram,
                            onChannelActions = onOpenChannelActions,
                        )
                    }
                }

                LiveTab.Channels -> {
                    LiveTvChannelsTab(
                        onClickChannel = { viewModel.tuneChannel(it) },
                        onLongClickChannel = onOpenChannelActions,
                        onClearFilters = onClearFilters,
                        modifier = Modifier.fillMaxSize(),
                        focusRequester = contentTabFocus,
                        tabFocusRequester = contentTabFocus,
                        channelFilter = { it.id in filteredIds },
                        categoryForChannel = { channelId ->
                            state.currentPrograms[channelId]?.category
                        },
                        viewModel = viewModel,
                    )
                }

                LiveTab.Dvr -> {
                    DvrSchedule(
                        requestFocusAfterLoading = true,
                        tabFocusRequester = contentTabFocus,
                        onOpenGuide = { chosenTab = LiveTab.Guide },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

@Composable
private fun HubPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    text: String? = null,
    icon: ImageVector? = null,
    contentDescription: String? = null,
    selected: Boolean = false,
    contentPadding: Dp = 16.dp,
) {
    val scheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = ExpressiveTokens.pillShape
    val container =
        when {
            selected && focused -> scheme.primary
            selected -> scheme.primaryContainer
            focused -> scheme.secondaryContainer
            else -> scheme.surfaceVariant.copy(alpha = 0.55f)
        }
    val content =
        when {
            selected && focused -> scheme.onPrimary
            selected -> scheme.onPrimaryContainer
            focused -> scheme.onSecondaryContainer
            else -> scheme.onSurfaceVariant
        }
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = ClickableSurfaceDefaults.shape(shape),
        modifier =
            modifier
                .height(44.dp)
                .expressiveScale(
                    interactionSource = interactionSource,
                    focusedScale = 1.04f,
                    pressedScale = ExpressiveTokens.pressScale,
                ).wholphinFocusRim(focused, selected = selected, shape = shape),
        scale = ClickableSurfaceDefaults.scale(scale = 1f, focusedScale = 1f, pressedScale = 1f),
        glow = ClickableSurfaceDefaults.glow(Glow.None, Glow.None, Glow.None),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = container,
                contentColor = content,
                focusedContainerColor = container,
                focusedContentColor = content,
                pressedContainerColor = scheme.primaryContainer,
                pressedContentColor = scheme.onPrimaryContainer,
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            modifier = Modifier.height(44.dp).padding(horizontal = contentPadding),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = content,
                    modifier = Modifier.size(20.dp),
                )
            }
            if (text != null) {
                Text(
                    text = text,
                    style = ExpressiveType.tab,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    color = content,
                    maxLines = 1,
                )
            }
        }
    }
}
