package com.github.damontecres.wholphin.ui.nav

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.JellyfinUser
import com.github.damontecres.wholphin.ui.FontAwesome
import com.github.damontecres.wholphin.ui.setup.UserIconCardImage
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.glassCapsule
import com.github.damontecres.wholphin.ui.util.LocalClock
import com.github.damontecres.wholphin.util.splitClockFace
import timber.log.Timber

private val BarPillShape = RoundedCornerShape(percent = 50)

/**
 * Gap between the bar's capsules.
 *
 * Tight enough that a full bar — profile, every destination, the two global actions, the clock and
 * settings — still fits on a 960dp television without clipping the last destination's label.
 */
private val BarGap = 8.dp

/**
 * Vertical inset of a selected destination inside the destinations capsule.
 *
 * The pill used to fill the capsule's full height and grow when focused, so the white chip spilled
 * past the glass on both edges and the row read as a set of overlapping shapes. Inset by a few dp,
 * the selection is a chip *in* the material, the way a tvOS tab is, and the focus scale has room
 * to grow without leaving the capsule.
 */
private val PillInset = 4.dp

/**
 * The navigation bar used by Liquid Glass mode: one horizontal row of floating glass capsules
 * across the top of the screen, the way tvOS lays out its tabs.
 *
 * A top bar is the right shape for a 16:9 television. A left rail permanently spends ~230dp of
 * horizontal space that shelves need, and it makes every page look like a settings menu; running
 * the destinations along the top gives the artwork the full frame and keeps every destination a
 * single D-pad press away.
 *
 * The row is: identity, one capsule holding every destination, then the global actions, the clock
 * and settings. The capsules are separate bubbles so the artwork shows between them.
 *
 * Every destination in that middle capsule comes from the nav drawer's pinned items, so the bar is
 * toggled and reordered with the same Settings control as the classic sidebar. The controls that are
 * not destinations (identity, Home, Now Playing, Search, Settings, the clock) each have their own
 * switch under Interface preferences, so a viewer who wants nothing but libraries gets a bar of
 * nothing but libraries.
 *
 * **The bar measures itself.** Which controls are switched on changes how much room the row has,
 * so the layout is chosen from the labels' own widths rather than from a guess about the number of
 * destinations: a short bar gets generous spacing and a capsule that hugs its labels, a fuller one
 * steps down to the compact type size and a watch-face clock instead of dropping the time, and only
 * a bar that genuinely cannot fit falls back to scrolling the destination capsule. Every capsule
 * stays the same height in all three, and a trailing spacer keeps the right-hand cluster against
 * the screen edge whether the middle capsule is wide or narrow.
 */
@Composable
fun GlassTopBar(
    items: List<NavDrawerItem>,
    moreItems: List<NavDrawerItem>,
    selectedIndex: Int,
    moreExpanded: Boolean,
    nowPlayingEnabled: Boolean,
    nowPlayingTitle: String?,
    user: JellyfinUser,
    userImageUrl: String?,
    showClock: Boolean,
    showHome: Boolean,
    showNowPlaying: Boolean,
    showSettings: Boolean,
    showProfile: Boolean,
    showSearch: Boolean,
    showPlaySomething: Boolean,
    /** The live game worth one press, or null when nothing is on. */
    liveGameLabel: String? = null,
    /** Draw the red dot: the game is on air rather than merely next. */
    liveGameLive: Boolean = false,
    settingsSelected: Boolean,
    onProfileClick: () -> Unit,
    onNowPlayingClick: () -> Unit,
    onHomeClick: () -> Unit,
    onSelect: (Int, NavDrawerItem) -> Unit,
    onMoreClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onSearchClick: () -> Unit,
    onPlaySomethingClick: () -> Unit,
    onLiveGameClick: () -> Unit = {},
    /**
     * Leaves the bar for the page the current pill belongs to. A pill for the page you are already
     * on cannot navigate anywhere, and every destination press resets the back stack to Home first,
     * so without this a repeated press rebuilds the same page instead of letting the viewer back
     * into its content.
     */
    onCurrentClick: () -> Unit = {},
    /** The shrunken Live TV bar: same controls, less vertical room for the schedule. */
    miniBar: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val barItems =
        buildList {
            if (showHome) {
                add(
                    BarItem(
                        key = "home",
                        label = stringResource(R.string.home),
                        selected = selectedIndex == HOME_INDEX,
                        onClick = onHomeClick,
                    ),
                )
            }
            if (nowPlayingEnabled && showNowPlaying) {
                add(
                    BarItem(
                        key = "now_playing",
                        label = nowPlayingTitle ?: stringResource(R.string.now_playing),
                        selected = selectedIndex == NOW_PLAYING_INDEX,
                        // A second press on the page you are on goes back into it.
                        onClick = {
                            if (selectedIndex == NOW_PLAYING_INDEX) onCurrentClick() else onNowPlayingClick()
                        },
                    ),
                )
            }
            items.forEachIndexed { index, item ->
                // On air is not a library: its own disc carries it, so it never takes a
                // destination pill here.
                if (item is NavDrawerItem.Nightly) return@forEachIndexed
                add(
                    BarItem(
                        key = "library_$index",
                        label = item.name(context),
                        selected = selectedIndex == index,
                        onClick = {
                            if (selectedIndex == index) onCurrentClick() else onSelect(index, item)
                        },
                    ),
                )
            }
            if (moreItems.isNotEmpty()) {
                add(
                    BarItem(
                        key = "more",
                        label = stringResource(R.string.more),
                        selected = selectedIndex == items.size,
                        onClick = onMoreClick,
                    ),
                )
                if (moreExpanded) {
                    moreItems.forEachIndexed { index, item ->
                        if (item is NavDrawerItem.Nightly) return@forEachIndexed
                        val adjustedIndex = items.size + index
                        add(
                            BarItem(
                                key = "more_$index",
                                label = item.name(context),
                                selected = selectedIndex == adjustedIndex,
                                onClick = { onSelect(adjustedIndex, item) },
                            ),
                        )
                    }
                }
            }
        }

    // The row as it is actually drawn, and one requester per stop. Arrows move along these stops
    // instead of the focus tree's geometric search, which visits a capsule's pills in a different
    // order: a Right from one destination skipped its neighbours and jumped to the next capsule.
    // The pills get their own list too, because the scrolling capsule only composes the pills on
    // screen, so the stop list and the capsule are counted from the same number.
    val pillCount =
        barPillCount(
            showHome = showHome,
            nowPlaying = nowPlayingEnabled && showNowPlaying,
            items = items.count { it !is NavDrawerItem.Nightly },
            more = moreItems.isNotEmpty(),
            moreItems = if (moreExpanded) moreItems.count { it !is NavDrawerItem.Nightly } else 0,
        )
    val pillFocusRequesters = remember(pillCount) { List(pillCount) { FocusRequester() } }
    val profileFocusRequester = remember { FocusRequester() }
    val playSomethingFocusRequester = remember { FocusRequester() }
    val liveGameFocusRequester = remember { FocusRequester() }
    val searchFocusRequester = remember { FocusRequester() }
    val settingsFocusRequester = remember { FocusRequester() }
    val stops =
        barStops(
            showProfile = showProfile,
            pillCount = pillCount,
            showPlaySomething = showPlaySomething,
            showSearch = showSearch,
            showSettings = showSettings,
            showLiveGame = liveGameLabel != null,
        )
    fun requesterFor(stop: BarStop): FocusRequester =
        when (stop) {
            BarStop.Profile -> profileFocusRequester
            is BarStop.Pill -> pillFocusRequesters[stop.index]
            BarStop.PlaySomething -> playSomethingFocusRequester
            BarStop.LiveGame -> liveGameFocusRequester
            BarStop.Search -> searchFocusRequester
            BarStop.Settings -> settingsFocusRequester
        }
    fun focusStop(stop: BarStop?): Boolean {
        if (stop == null) return false
        val requester = requesterFor(stop)
        return runCatching { requester.requestFocus() }.fold(
            onSuccess = { true },
            onFailure = { ex ->
                // A pill outside the scrolling capsule's composed window has no node yet, so the
                // viewer keeps their press rather than having it swallowed at a dead stop.
                Timber.v(ex, "Bar request for %s had no node", stop)
                false
            },
        )
    }
    val enterStop = barEntryStop(stops, selectedIndex, pillCount)
    // The stop just before the gear, for the gear's own Left. Requested on the disc itself so the
    // focus search never has to answer it geometrically: the clock is a readout between them, so
    // "the nearest focusable to my left" is a guess and sometimes a different capsule entirely.
    val stopBeforeSettings = stops.indexOf(BarStop.Settings).takeIf { it > 0 }?.let { stops[it - 1] }

    /**
     * The bar's own arrow handling, attached to every stop.
     *
     * A key that moves along the row and cannot be honoured is still consumed: letting it fall
     * through to the focus tree is exactly how a press at an end ends up on whatever capsule the
     * tree finds next. Down is left for the page, and Up is consumed because there is nothing
     * above the bar.
     */
    fun Modifier.barArrows(stop: BarStop): Modifier =
        onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) {
                false
            } else {
                // On the gear itself, Right leaves along the bar instead of round to the profile.
                // [barNeighbour] clamps for the bar's shared handler, but this disc owns its own
                // Right so the path never wraps even when the row's handler is bypassed.
                if (stop == BarStop.Settings && event.focusDirection() == FocusDirection.Right) {
                    return@onPreviewKeyEvent true
                }
                when (val direction = event.focusDirection()) {
                    FocusDirection.Left, FocusDirection.Right -> {
                        val from = stops.indexOf(stop)
                        if (from < 0) return@onPreviewKeyEvent false
                        val target = barNeighbour(stops, from, direction)?.let(stops::get)
                        // Only swallow the press when it actually moved: at a stop whose
                        // neighbour is not on screen, falling through keeps the row usable.
                        focusStop(target)
                    }

                    FocusDirection.Up -> true
                    FocusDirection.Down -> false
                    else -> false
                }
            }
        }

    val time = LocalClock.current.timeString.value
    // The numeric face and the day period are found by shape, not by position: a locale can put
    // the day period first, or write the time with no space at all.
    val (face, meridiem) = splitClockFace(time)

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val textMeasurer = rememberTextMeasurer()
        fun measure(
            text: String,
            style: TextStyle,
        ): Dp = with(density) { textMeasurer.measure(text = text, style = style).size.width.toDp() }

        // One measurement of a label is a few hundred microseconds, and it only reruns when the
        // labels or the enabled controls change, so the bar can afford to know its own width
        // instead of guessing from a count.
        val compactTab = GlassType.tab.copy(fontSize = 14.sp)
        val pillHeight = if (miniBar) 38.dp else GlassTokens.pillHeight
        val barHeight = if (miniBar) 38.dp else GlassTokens.barHeight
        val barGap = if (miniBar) 6.dp else BarGap

        fun capsuleWidth(compact: Boolean): Dp {
            if (barItems.isEmpty()) return 0.dp
            // Must be the same inset BarPill receives below (10dp in compact). Using 8dp here
            // under-measured the capsule by 4dp per destination, so the last tab was clipped
            // ("Sho") even though the bar reported that all labels fit.
            val pillPadding = if (compact) 10.dp else GlassTokens.pillPadding
            val pillGap = if (compact) 4.dp else 6.dp
            val capsulePadding = if (compact) 5.dp else 8.dp
            val pills =
                barItems.fold(0.dp) { total, item ->
                    // The selected label uses the heavier selected face. Measuring every item
                    // with the regular face under-measured the capsule by the selected pill's
                    // width, which is how the last destination lost its final letter.
                    val style =
                        when {
                            compact && item.selected -> GlassType.tabSelected.copy(fontSize = 14.sp)
                            compact -> compactTab
                            item.selected -> GlassType.tabSelected
                            else -> GlassType.tab
                        }
                    total + measure(item.label, style) + pillPadding * 2
                }
            return pills + pillGap * (barItems.size - 1) + capsulePadding * 2
        }

        val discCount =
            listOf(showProfile, showPlaySomething, showSearch, showSettings).count { it }
        val capsuleCount = if (barItems.isEmpty()) 0 else 1
        val clockCount = if (showClock) 1 else 0
        val liveGameCount = if (liveGameLabel != null) 1 else 0
        val slots = discCount + clockCount + capsuleCount + liveGameCount
        // The gear's slot is wider than a disc (mark plus word), so the width budget measures it
        // rather than counting it as one pillHeight; otherwise the bar claims to fit and clips.
        val settingsWidth = if (showSettings) (if (miniBar) SettingsDiscWidth else SettingsDiscWidth + 6.dp) else 0.dp
        val discWidth = if (showSettings) pillHeight * (discCount - 1) + settingsWidth else pillHeight * discCount
        val gaps = (slots - 1).coerceAtLeast(0)
        val fullClockWidth = measure(time, GlassType.clock) + 26.dp

        fun total(
            compact: Boolean,
            clockWidth: Dp,
        ): Dp =
            capsuleWidth(compact) +
                discWidth +
                clockWidth * clockCount +
                if (liveGameCount > 0) LiveGameWidth else 0.dp +
                barGap * gaps

        // Spacious until the labels stop fitting, compact until even the smaller type stops
        // fitting, and only then a capsule that scrolls. A television with every control turned
        // off gets one small capsule hugging three labels rather than a bar-wide sheet of glass.
        val available = if (maxWidth.value.isFinite()) maxWidth else Dp.Infinity
        val spacious =
            !miniBar && total(compact = false, clockWidth = fullClockWidth) <= available
        val compact = miniBar || !spacious
        val scrolling =
            !spacious && total(compact = true, clockWidth = if (showClock) pillHeight else 0.dp) > available
        val watchFace = compact && meridiem.isNotEmpty()

        val listState = rememberLazyListState()
        val selectedItemIndex = barItems.indexOfFirst { it.selected }
        // A tab bar that scrolls has to keep the current tab on screen, otherwise the bar drifts
        // away from the page it is describing.
        LaunchedEffect(selectedItemIndex, barItems.size, scrolling) {
            if (scrolling && selectedItemIndex >= 0) {
                // Align the tab *before* the current one to the edge. Landing the selected tab
                // exactly on the edge leaves the previous label sliced in half ("earch"), which
                // reads as a rendering bug rather than as a row that scrolls.
                listState.animateScrollToItem((selectedItemIndex - 1).coerceAtLeast(0))
            }
        }

        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(barHeight)
                    // One group, entered at the current destination's pill, so Up from a page
                    // lands on the page's own label rather than on whichever capsule happened to
                    // sit above the last focused control.
                    .focusGroup()
                    .focusProperties {
                        onEnter =
                            enter@{
                                // Down never means the bar: every bar control sits above the
                                // page, so a Down aimed at it is the viewer heading for content.
                                if (!barVerticalLeaves(requestedFocusDirection)) return@enter
                                val stop = barEntryStop(stops, selectedIndex, pillCount)
                                if (!focusStop(stop)) {
                                    // The pill of the current page may not be composed yet (a
                                    // scrolling capsule), so fall back to the nearest control.
                                    focusStop(stops.firstOrNull())
                                }
                            }
                    },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(barGap),
        ) {
            if (showProfile) {
                GlassCapsule(
                    modifier =
                        Modifier
                            .size(pillHeight)
                            .focusRequester(profileFocusRequester)
                            .barArrows(BarStop.Profile),
                ) {
                    ProfileButton(
                        user = user,
                        imageUrl = userImageUrl,
                        onClick = onProfileClick,
                        avatarSize = if (miniBar) 28.dp else 38.dp,
                    )
                }
            }
            if (barItems.isNotEmpty()) {
                GlassCapsule(
                    modifier =
                        if (scrolling) {
                            Modifier.weight(1f).height(pillHeight)
                        } else {
                            Modifier.width(capsuleWidth(compact)).height(pillHeight)
                        },
                    contentPadding =
                        PaddingValues(
                            horizontal = if (compact) 5.dp else 8.dp,
                            vertical = if (miniBar) 3.dp else PillInset,
                        ),
                ) {
                    LazyRow(
                        state = listState,
                        horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        itemsIndexed(barItems, key = { _, item -> item.key }) { index, item ->
                            BarPill(
                                label = item.label,
                                selected = item.selected,
                                onClick = item.onClick,
                                padding = if (compact) 10.dp else GlassTokens.pillPadding,
                                compact = compact,
                                modifier =
                                    Modifier
                                        .focusRequester(pillFocusRequesters.getOrElse(index) { pillFocusRequesters.first() })
                                        .barArrows(BarStop.Pill(index)),
                            )
                        }
                    }
                }
                if (!scrolling) {
                    // Holds the trailing cluster against the screen edge however narrow the
                    // destinations capsule is, so turning controls off never leaves the clock
                    // floating in the middle of the bar.
                    Spacer(Modifier.weight(1f))
                }
            }
            if (showPlaySomething) {
                // The one control that answers "what should I watch?" without opening a page: it
                // picks from the whole library in the viewer's taste and starts playing. It sits
                // beside search because both are global actions rather than places.
                GlassCapsule(
                    modifier =
                        Modifier
                            .size(pillHeight)
                            .focusRequester(playSomethingFocusRequester)
                            .barArrows(BarStop.PlaySomething),
                ) {
                    GlyphPill(
                        glyph = stringResource(R.string.fa_shuffle),
                        description = stringResource(R.string.play_something),
                        onClick = onPlaySomethingClick,
                        size = pillHeight,
                        mini = miniBar,
                    )
                }
            }
            if (liveGameLabel != null) {
                // One press to the game. The label carries the fixture because "there is sport"
                // is not the question a viewer asks; "which game, and is it on?" is.
                GlassCapsule(
                    modifier =
                        Modifier
                            .width(LiveGameWidth)
                            .height(pillHeight)
                            .focusRequester(liveGameFocusRequester)
                            .barArrows(BarStop.LiveGame),
                ) {
                    Surface(
                        onClick = onLiveGameClick,
                        modifier = Modifier.fillMaxSize(),
                        shape = ClickableSurfaceDefaults.shape(shape = BarPillShape),
                        colors = BarColors(selected = false),
                        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
                        glow = NoGlow,
                        border = BarFocusedBorder(),
                    ) {
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (liveGameLive) {
                                Box(
                                    Modifier
                                        .size(7.dp)
                                        .background(LiveBarRed, RoundedCornerShape(percent = 50)),
                                )
                            }
                            Text(
                                text = liveGameLabel,
                                style = if (miniBar) compactTab else GlassType.tab,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            if (showSearch) {
                // Search lives in the bar rather than floating over the page: a control that
                // hovers over the last poster in a grid is both an obstruction and outside the
                // focus path, so the D-pad could not reliably reach it. In the bar it is one press
                // from anywhere and still visually separate from the library destinations.
                GlassCapsule(
                    modifier =
                        Modifier
                            .size(pillHeight)
                            .focusRequester(searchFocusRequester)
                            .barArrows(BarStop.Search),
                ) {
                    IconPill(
                        icon = Icons.Default.Search,
                        description = stringResource(R.string.search),
                        onClick = onSearchClick,
                        size = pillHeight,
                        mini = miniBar,
                    )
                }
            }
            if (showClock) {
                if (watchFace) {
                    // A full bar cannot spend ~120dp on the clock, but a television that hides the
                    // time whenever the viewer owns six libraries is worse than a smaller readout.
                    // A watch face — time over its meridiem — keeps it in a 50dp disc, the same
                    // width as every control around it. 24-hour locales carry no day period and
                    // take the single-line branch below.
                    GlassCapsule(modifier = Modifier.size(pillHeight)) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = face,
                                style =
                                    GlassType.clock.copy(
                                        fontSize = 14.sp,
                                        lineHeight = 15.sp,
                                    ),
                                color = Color.White.copy(alpha = 0.94f),
                            )
                            Text(
                                text = meridiem,
                                style =
                                    GlassType.clock.copy(
                                        fontSize = 8.sp,
                                        lineHeight = 9.sp,
                                        letterSpacing = 0.6.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                color = Color.White.copy(alpha = 0.72f),
                            )
                        }
                    }
                } else if (compact) {
                    // No day period to stack: the time is one short line, and a disc keeps the row
                    // of equal shapes.
                    GlassCapsule(modifier = Modifier.size(pillHeight)) {
                        Text(
                            text = time,
                            style = GlassType.clock.copy(fontSize = 13.sp),
                            color = Color.White.copy(alpha = 0.94f),
                            maxLines = 1,
                        )
                    }
                } else {
                    GlassCapsule(
                        modifier = Modifier.height(pillHeight),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                    ) {
                        Text(
                            text = time,
                            style = GlassType.clock,
                            color = Color.White.copy(alpha = 0.94f),
                        )
                    }
                }
            }
            if (showSettings) {
                // The gear has a slot of its own and is the widest disc on the bar: Settings is the
                // one control a viewer scrolls Right to reach, and a 50dp disc at the very end of
                // the row was both a small target and easy to cycle past (Right there wrapped to
                // the profile). It now clamps at the right edge, and its Left is pinned to the
                // stop beside it rather than left to the focus search.
                GlassCapsule(
                    modifier =
                        Modifier
                            .height(pillHeight)
                            .width(if (miniBar) SettingsDiscWidth else SettingsDiscWidth + 6.dp)
                            .focusRequester(settingsFocusRequester)
                            .then(
                                if (stopBeforeSettings != null) {
                                    Modifier.focusProperties { left = requesterFor(stopBeforeSettings) }
                                } else {
                                    Modifier
                                },
                            ).barArrows(BarStop.Settings),
                ) {
                    SettingsPill(
                        description = stringResource(R.string.settings),
                        // Settings is a page, so the bar says so: the gear lights up like any
                        // other selected destination. Without it the last library pill stayed lit
                        // while the viewer was three sub-pages deep in settings.
                        selected = settingsSelected,
                        onClick = onSettingsClick,
                        width = if (miniBar) SettingsDiscWidth else SettingsDiscWidth + 6.dp,
                        size = pillHeight,
                        mini = miniBar,
                    )
                }
            }
        }
    }
}

private data class BarItem(
    val key: String,
    val label: String,
    val selected: Boolean,
    val onClick: () -> Unit,
)

/**
 * One capsule in the bar. Shared radius, material and shadow so the row reads as one substance even
 * though it is drawn as separate bubbles.
 */
@Composable
private fun GlassCapsule(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable () -> Unit,
) {
    Box(
        modifier =
            modifier
                .glassCapsule(shape = BarPillShape)
                .padding(contentPadding),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun ProfileButton(
    user: JellyfinUser,
    imageUrl: String?,
    onClick: () -> Unit,
    avatarSize: Dp,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxSize(),
        shape = ClickableSurfaceDefaults.shape(shape = BarPillShape),
        colors = BarColors(selected = false),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
        glow = NoGlow,
        border = BarFocusedBorder(),
    ) {
        // The TV Surface does not centre its slot: content is measured at its natural size and
        // pinned to the top-left. Filling the slot is what puts a glyph in the middle of a pill.
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            UserIconCardImage(
                id = user.id,
                name = user.name,
                imageUrl = imageUrl,
                alpha = 1f,
                modifier = Modifier.size(avatarSize),
            )
        }
    }
}

/**
 * The gear's slot: a capsule wider than every other disc, with the mark and the word.
 *
 * The gear is the only control a viewer scrolls the whole bar to reach, so it is drawn as the
 * widest target there rather than a 50dp dot at the edge. The label rides the glyph inside the
 * capsule (8dp is the bar's own gap), so the slot is still one object and the trailing margin to
 * the screen edge does not change.
 */
@Composable
private fun SettingsPill(
    description: String,
    onClick: () -> Unit,
    width: Dp,
    size: Dp,
    selected: Boolean,
    mini: Boolean,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.width(width).height(size),
        shape = ClickableSurfaceDefaults.shape(shape = BarPillShape),
        colors = BarColors(selected = selected),
        scale = ClickableSurfaceDefaults.scale(focusedScale = if (selected) 1.08f else 1.05f),
        glow = NoGlow,
        border = BarFocusedBorder(),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.Settings,
                contentDescription = description,
                tint = if (selected) Color.Black else Color.White.copy(alpha = 0.92f),
                modifier = Modifier.size(if (mini) 18.dp else 21.dp),
            )
            Text(
                text = description,
                style =
                    if (mini) {
                        GlassType.tab.copy(fontSize = 11.sp)
                    } else {
                        GlassType.tabSelected.copy(fontSize = 13.sp)
                    },
                color = if (selected) Color.Black else Color.White.copy(alpha = 0.92f),
                maxLines = 1,
            )
        }
    }
}

/** The gear's fixed slot width: a disc plus a short label. */
private val SettingsDiscWidth = 96.dp

/**
 * The live game's slot. Wide enough for "Chiefs at Bills" and a red dot, narrow enough that a bar
 * with three libraries still fits a 960dp television.
 */
private val LiveGameWidth = 176.dp

/** The app's live red, kept local so the bar does not depend on the Sports page's palette. */
private val LiveBarRed = Color(0xFFE5484D)

@Composable
private fun IconPill(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    selected: Boolean = false,
    size: Dp,
    mini: Boolean = false,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.size(size),
        shape = ClickableSurfaceDefaults.shape(shape = BarPillShape),
        colors = BarColors(selected = selected),
        scale = ClickableSurfaceDefaults.scale(focusedScale = if (selected) 1.08f else 1.05f),
        glow = NoGlow,
        border = BarFocusedBorder(),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = description,
                tint = if (selected) Color.Black else Color.White.copy(alpha = 0.92f),
                modifier = Modifier.size(if (mini) 18.dp else 21.dp),
            )
        }
    }
}

/**
 * An icon capsule whose glyph comes from the bundled Font Awesome font.
 *
 * The material icons are a small set, and the shuffle mark is not in it; the font is already in
 * the build for the drawer and filter glyphs, so the bar uses it rather than adding a dependency
 * for one symbol.
 */
@Composable
private fun GlyphPill(
    glyph: String,
    description: String,
    onClick: () -> Unit,
    selected: Boolean = false,
    size: Dp,
    mini: Boolean = false,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.size(size),
        shape = ClickableSurfaceDefaults.shape(shape = BarPillShape),
        colors = BarColors(selected = selected),
        scale = ClickableSurfaceDefaults.scale(focusedScale = if (selected) 1.08f else 1.05f),
        glow = NoGlow,
        border = BarFocusedBorder(),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = glyph,
                fontFamily = FontAwesome,
                fontSize = if (mini) 16.sp else 18.sp,
                // A selected disc is white, so the glyph flips like every other selected control.
                color = if (selected) Color.Black else Color.White.copy(alpha = 0.92f),
                // A glyph's baseline sits high in its line box, which leaves the mark ~1dp above
                // the capsule's centre; nudge it back or the disc looks off against the icons
                // drawn as vectors beside it.
                modifier = Modifier.offset(y = 1.dp),
            )
        }
    }
}

/**
 * A destination, as plain text inside a capsule the way tvOS draws its tabs. Text only: glyphs add
 * ~25dp each, which is the difference between every destination fitting on screen and the last one
 * being clipped.
 *
 * The current destination is a lit white capsule with dark type — the only pure white on screen.
 * It is inset inside the destinations capsule (see [PillInset]) and grows only a couple of percent
 * when focused, so the chip never spills past the glass it sits in.
 */
@Composable
private fun BarPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    padding: Dp,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val style =
        when {
            compact && selected -> GlassType.tabSelected.copy(fontSize = 14.sp)
            compact -> GlassType.tab.copy(fontSize = 14.sp)
            selected -> GlassType.tabSelected
            else -> GlassType.tab
        }
    Surface(
        onClick = onClick,
        // Fills the capsule's inner height rather than sitting at a size of its own, so the
        // selected tab occupies the full inset band and reads as the current page rather than as a
        // label that happens to be lit.
        modifier = modifier.fillMaxHeight(),
        shape = ClickableSurfaceDefaults.shape(shape = BarPillShape),
        colors = BarColors(selected = selected),
        // The selected tab is already white, so focus cannot be signalled by light alone: it gains
        // a dark rim and grows just enough to feel pressed toward the viewer. The growth is small
        // because [PillInset] is only 4dp — a 10% scale, as the old bar used, walked the chip out
        // over the capsule's edge.
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f),
        glow = NoGlow,
        border = BarFocusedBorder(),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            // Fill the slot: the content is centred by this box, not by the Surface.
            modifier =
                Modifier
                    .fillMaxHeight()
                    .padding(horizontal = padding),
        ) {
            Text(
                text = label,
                style = style,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun BarColors(selected: Boolean) =
    ClickableSurfaceDefaults.colors(
        containerColor = if (selected) Color.White else Color.Transparent,
        contentColor = if (selected) Color.Black else Color.White.copy(alpha = 0.86f),
        // Focus adds light on top of the selection instead of replacing it, so the current page
        // stays readable after the viewer has moved into the content.
        focusedContainerColor = if (selected) Color.White else Color.White.copy(alpha = 0.26f),
        focusedContentColor = if (selected) Color.Black else Color.White,
        pressedContainerColor = if (selected) Color.White.copy(alpha = 0.82f) else Color.White.copy(alpha = 0.34f),
        pressedContentColor = if (selected) Color.Black else Color.White,
    )

@Composable
private fun BarFocusedBorder() =
    ClickableSurfaceDefaults.border(
        // Dark, never white: a bright outline reads as a drawn border on clear glass. The rim
        // plus the light focus fill gives focus on both bright and dark artwork.
        focusedBorder =
            Border(
                border = BorderStroke(2.dp, Color.Black.copy(alpha = 0.38f)),
                shape = BarPillShape,
            ),
    )

private val NoGlow =
    ClickableSurfaceDefaults.glow(
        glow = Glow.None,
        focusedGlow = Glow.None,
        pressedGlow = Glow.None,
    )
