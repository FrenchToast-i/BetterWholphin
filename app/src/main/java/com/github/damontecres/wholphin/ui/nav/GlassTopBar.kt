package com.github.damontecres.wholphin.ui.nav

import com.github.damontecres.wholphin.ui.components.phoneTouchClick
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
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
import com.github.damontecres.wholphin.ui.setup.UserIconCardImage
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.glassCapsule
import com.github.damontecres.wholphin.ui.theme.glassInteractive
import com.github.damontecres.wholphin.ui.theme.glassSelectionLens
import com.github.damontecres.wholphin.ui.util.LocalClock
import com.github.damontecres.wholphin.util.splitClockFace
import timber.log.Timber

/**
 * The bar's silhouette: a rounded square, not a full pill.
 *
 * Each capsule is the same material as ArchiveTune's liquid glass bar, but square shoulders give
 * the lens straight faces to bend along and corners to gather the specular rim into, instead of
 * two semicircular caps meeting in the middle of the bar. [BarItemShape] is the slightly tighter
 * rounded square for the pills and the selection lens that sit inside a capsule.
 */
private val BarPillShape = GlassTokens.barShape
private val BarItemShape = GlassTokens.barItemShape

/**
 * The top bar's focus target, provided by the glass scaffold so a page can send focus up to the
 * bar (Home's hero sends Up here). Requesting it makes the bar enter at the current page's own
 * pill, the same stop a geometric Up from a normal page lands on.
 */
val LocalGlassTopBarFocus = staticCompositionLocalOf<FocusRequester?> { null }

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
    settingsSelected: Boolean,
    onProfileClick: () -> Unit,
    onNowPlayingClick: () -> Unit,
    onHomeClick: () -> Unit,
    onSelect: (Int, NavDrawerItem) -> Unit,
    onMoreClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onSearchClick: () -> Unit,
    /**
     * Leaves the bar for the page the current pill belongs to. A pill for the page you are already
     * on cannot navigate anywhere, and every destination press resets the back stack to Home first,
     * so without this a repeated press rebuilds the same page instead of letting the viewer back
     * into its content.
     */
    onCurrentClick: () -> Unit = {},
    /**
     * Moves focus from the bar down into the page beneath it.
     *
     * Down is not left to the focus tree's geometric search: from the bar's capsules that search
     * can come back empty (it did from every stop on Home, the gear included), which trapped the
     * viewer on the bar and made the page unreachable except by restarting. The scaffold answers
     * with the page's own requester, so Down always lands on the first control of the content.
     */
    onDownFromBar: () -> Unit = {},
    /** The shrunken Live TV bar: same controls, less vertical room for the schedule. */
    miniBar: Boolean = false,
    /** Phone shell: 50dp icon controls and a Remote disc, destinations in a scrollable row. */
    phone: Boolean = false,
    /** Attached to the bar's focus group so a page can request focus onto the bar. */
    barFocusRequester: FocusRequester? = null,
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
            items = items.size,
            more = moreItems.isNotEmpty(),
            moreItems = if (moreExpanded) moreItems.size else 0,
        )
    val pillFocusRequesters = remember(pillCount) { List(pillCount) { FocusRequester() } }
    val profileFocusRequester = remember { FocusRequester() }
    val searchFocusRequester = remember { FocusRequester() }
    val settingsFocusRequester = remember { FocusRequester() }
    val stops =
        barStops(
            showProfile = showProfile,
            pillCount = pillCount,
            showSearch = showSearch,
            showSettings = showSettings,
        )
    // Destination indices are library-relative, but the pills are drawn after the Home and Now
    // Playing pills. Without the offset Up from a library page landed on Home (or on the previous
    // library), and the page's own pill requester was attached to the wrong pill.
    val nowPlayingPill = nowPlayingEnabled && showNowPlaying
    val pillOffset = (if (showHome) 1 else 0) + (if (nowPlayingPill) 1 else 0)
    fun entryStop(): BarStop? =
        barEntryStop(
            stops = stops,
            selectedIndex = selectedIndex,
            pillCount = pillCount,
            pillOffset = pillOffset,
            hasHomePill = showHome,
            hasNowPlayingPill = nowPlayingPill,
            libraryCount = items.size,
        )
    val enterStop = entryStop()
    // The entry stop owns the caller's requester instead of the row's focus group: requesting the
    // group focused its first child (the profile disc) on every Up from the hero, no matter which
    // page the viewer was on. Attached to the stop itself, Up lands on the page's own pill.
    fun requesterFor(stop: BarStop): FocusRequester =
        when {
            barFocusRequester != null && stop == enterStop -> barFocusRequester
            stop == BarStop.Profile -> profileFocusRequester
            stop is BarStop.Pill -> pillFocusRequesters[stop.index]
            stop == BarStop.Search -> searchFocusRequester
            else -> settingsFocusRequester
        }
    fun focusStop(stop: BarStop?): Boolean {
        if (stop == null) return false
        val requester = requesterFor(stop)
        return runCatching { requester.requestFocus() }.fold(
            onSuccess = { it },
            onFailure = { ex ->
                // A pill outside the scrolling capsule's composed window has no node yet, so the
                // viewer keeps their press rather than having it swallowed at a dead stop.
                Timber.v(ex, "Bar request for %s had no node", stop)
                false
            },
        )
    }
    val listState = rememberLazyListState()
    // The scrolling destinations capsule only composes the pills on screen. A stop that is not
    // composed has no focus node yet, so arrow handling skips it instead of requesting a dead
    // requester (which would log a warning and drop the press to geometric focus search).
    fun canFocusStop(stop: BarStop): Boolean =
        stop !is BarStop.Pill || listState.layoutInfo.visibleItemsInfo.any { it.index == stop.index }
    // Which pill holds focus, if any. The capsule scrolls to keep the focused pill at a clean
    // start (never a half label at the left edge), and returns to the selected pill's position
    // when the page changes.
    var focusedPillIndex by remember { mutableStateOf<Int?>(null) }
    // The stop just before the gear, for the gear's own Left. Requested on the disc itself so the
    // focus search never has to answer it geometrically: the clock is a readout between them, so
    // "the nearest focusable to my left" is a guess and sometimes a different capsule entirely.
    val stopBeforeSettings = stops.indexOf(BarStop.Settings).takeIf { it > 0 }?.let { stops[it - 1] }

    /**
     * The bar's own arrow handling, attached to every stop.
     *
     * A key that moves along the row and cannot be honoured is still consumed: letting it fall
     * through to the focus tree is exactly how a press at an end ends up on whatever capsule the
     * tree finds next. Down is handed to [onDownFromBar] so it always enters the page, and Up is
     * consumed because there is nothing above the bar.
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
                        // Walk past stops that are off screen in the scrolling capsule and land on
                        // the nearest composed neighbour. Only swallow the press when it moved.
                        var index = from
                        var moved = false
                        while (true) {
                            val next = barNeighbour(stops, index, direction) ?: break
                            if (next == from) break
                            val target = stops[next]
                            if (canFocusStop(target) && focusStop(target)) {
                                moved = true
                                break
                            }
                            index = next
                        }
                        moved
                    }

                    FocusDirection.Up -> true
                    FocusDirection.Down -> {
                        onDownFromBar()
                        true
                    }

                    else -> false
                }
            }
        }

    val time = LocalClock.current.timeString.value
    // The numeric face and the day period are found by shape, not by position: a locale can put
    // the day period first, or write the time with no space at all.
    val (face, meridiem) = splitClockFace(time)

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        if (phone) {
            val pill = GlassTokens.pillHeight
            val destCapsule: @Composable (Modifier) -> Unit = { mod ->
                GlassCapsule(
                    modifier = mod.height(if (phone) 48.dp else 38.dp),
                    contentPadding = PaddingValues(horizontal = 5.dp, vertical = 3.dp),
                ) {
                    LazyRow(
                        state = listState,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                                .drawWithContent {
                                    drawContent()
                                    val fade = 18.dp.toPx().coerceAtMost(size.width / 3f)
                                    drawRect(
                                        brush =
                                            Brush.horizontalGradient(
                                                0f to Color.Transparent,
                                                fade / size.width to Color.Black,
                                                (size.width - fade) / size.width to Color.Black,
                                                1f to Color.Transparent,
                                            ),
                                        blendMode = BlendMode.DstIn,
                                    )
                                },
                    ) {
                        itemsIndexed(barItems, key = { _, item -> item.key }) { index, item ->
                            BarPill(
                                label = item.label,
                                selected = item.selected,
                                onClick = item.onClick,
                                padding = 10.dp,
                                compact = true,
                                fontSize = 13,
                                modifier =
                                    Modifier
                                        .focusRequester(requesterFor(BarStop.Pill(index)))
                                        .onFocusChanged { if (it.isFocused) focusedPillIndex = index }
                                        .barArrows(BarStop.Pill(index)),
                            )
                        }
                    }
                }
            }
            val profileDisc: @Composable () -> Unit = {
                if (showProfile) {
                    GlassCapsule(
                        modifier =
                            Modifier
                                .size(pill)
                                .barArrows(BarStop.Profile),
                    ) {
                        ProfileButton(
                            user = user,
                            imageUrl = userImageUrl,
                            onClick = onProfileClick,
                            avatarSize = 30.dp,
                            modifier = Modifier.focusRequester(requesterFor(BarStop.Profile)),
                        )
                    }
                }
            }
            val remoteDisc: @Composable () -> Unit = {
                com.github.damontecres.wholphin.ui.phone.PhoneRemoteTopBarIcon()
            }
            val searchDisc: @Composable () -> Unit = {
                if (showSearch) {
                    GlassCapsule(modifier = Modifier.size(pill)) {
                        IconPill(
                            icon = Icons.Default.Search,
                            description = stringResource(R.string.search),
                            onClick = onSearchClick,
                            size = pill,
                            modifier = Modifier.focusRequester(requesterFor(BarStop.Search)),
                        )
                    }
                }
            }
            val settingsDisc: @Composable () -> Unit = {
                if (showSettings) {
                    GlassCapsule(
                        modifier =
                            Modifier
                                .size(pill)
                                .then(
                                    if (stopBeforeSettings != null) {
                                        Modifier.focusProperties { left = requesterFor(stopBeforeSettings) }
                                    } else {
                                        Modifier
                                    },
                                ).barArrows(BarStop.Settings),
                    ) {
                        IconPill(
                            icon = Icons.Default.Settings,
                            description = stringResource(R.string.settings),
                            onClick = onSettingsClick,
                            selected = settingsSelected,
                            size = pill,
                            modifier = Modifier.focusRequester(requesterFor(BarStop.Settings)),
                        )
                    }
                }
            }
            if (maxWidth < 430.dp) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        profileDisc()
                        Spacer(Modifier.weight(1f))
                        remoteDisc()
                        searchDisc()
                        settingsDisc()
                    }
                    if (barItems.isNotEmpty()) {
                        destCapsule(Modifier.fillMaxWidth())
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(pill),
                ) {
                    profileDisc()
                    if (barItems.isNotEmpty()) {
                        destCapsule(Modifier.weight(1f))
                    }
                    remoteDisc()
                    searchDisc()
                    settingsDisc()
                }
            }
        } else {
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
        val pillHeight = if (miniBar && !phone) 38.dp else GlassTokens.pillHeight
        val barHeight = if (miniBar && !phone) 38.dp else GlassTokens.barHeight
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
            // A small safety margin per label keeps rounding in the text measurer from shrinking
            // the capsule below what the pills actually draw (which clipped the first and last
            // labels instead of letting the capsule scroll).
            val safety = 2.dp * barItems.size
            return pills + pillGap * (barItems.size - 1) + capsulePadding * 2 + safety
        }

        val discCount =
            listOf(showProfile, showSearch, showSettings).count { it }
        val capsuleCount = if (barItems.isEmpty()) 0 else 1
        val clockCount = if (showClock) 1 else 0
        val slots = discCount + clockCount + capsuleCount
        // The gear's slot is wider than a disc (mark plus word), so the width budget measures it
        // rather than counting it as one pillHeight; otherwise the bar claims to fit and clips.
        val settingsWidth = if (showSettings) (if (miniBar) SettingsDiscWidth else SettingsDiscWidth + 6.dp) else 0.dp
        val discWidth = if (showSettings) pillHeight * (discCount - 1) + settingsWidth else pillHeight * discCount
        val fullClockWidth = measure(time, GlassType.clock) + 26.dp

        // The non-scrolling row carries an extra Spacer child to hold the trailing cluster against
        // the edge, and Arrangement.spacedBy puts a gap on both sides of it. Counting the gaps from
        // the capsule and disc slots alone under-measured the row by one gap, which is what let the
        // right-hand cluster run past the screen edge and sit on top of the clock.
        fun total(
            compact: Boolean,
            clockWidth: Dp,
            scrolling: Boolean,
        ): Dp {
            val extraChild = if (!scrolling && barItems.isNotEmpty()) 1 else 0
            val gaps = (slots - 1 + extraChild).coerceAtLeast(0)
            return capsuleWidth(compact) +
                discWidth +
                clockWidth * clockCount +
                barGap * gaps
        }

        // Spacious until the labels stop fitting, compact until even the smaller type stops
        // fitting, and only then a capsule that scrolls. A television with every control turned
        // off gets one small capsule hugging three labels rather than a bar-wide sheet of glass.
        val available = if (maxWidth.value.isFinite()) maxWidth else Dp.Infinity
        val spacious =
            !miniBar && total(compact = false, clockWidth = fullClockWidth, scrolling = false) <= available
        val compact = miniBar || !spacious
        val scrolling =
            !spacious &&
                total(compact = true, clockWidth = if (showClock) pillHeight else 0.dp, scrolling = false) > available
        val watchFace = compact && meridiem.isNotEmpty()

        val selectedItemIndex = barItems.indexOfFirst { it.selected }
        // A page change re-anchors the capsule on the new page's pill, not the last pill focused.
        LaunchedEffect(selectedItemIndex) { focusedPillIndex = null }
        // Widths of the compact pills, used to pick a clean left edge for the scrolling capsule.
        // The selected label uses the heavier face, so measure each item with the style it draws.
        fun compactItemWidth(index: Int): Dp {
            val item = barItems[index]
            val style =
                if (item.selected) GlassType.tabSelected.copy(fontSize = 14.sp) else compactTab
            return measure(item.label, style) + 20.dp
        }

        fun widthFrom(start: Int): Dp {
            var total = 0.dp
            for (i in start until barItems.size) {
                if (i > start) total += 4.dp
                total += compactItemWidth(i)
            }
            return total
        }

        // Width available inside the scrolling capsule for its pills.
        val scrollViewport =
            (
                available -
                    discWidth -
                    (if (showClock) pillHeight else 0.dp) * clockCount -
                    barGap * (slots - 1).coerceAtLeast(0) -
                    10.dp
            ).coerceAtLeast(1.dp)
        // When the tail from the tab before the anchor fits with room to spare, the lazy row
        // clamps at the end and leaves the previous label sliced at the left edge (the "er" of
        // Discover on the Live TV page). Move the start further left while the whole tail still
        // fits, and add a trailing spacer equal to the spare room so the anchor sits flush at
        // the start with no half label beside it. When the tail overflows to the right, keep one
        // neighbour before the anchor and let the edge fade cover the clipped label.
        fun cleanScrollTarget(index: Int): Int {
            var target = (index - 1).coerceAtLeast(0)
            if (widthFrom(target) <= scrollViewport) {
                while (target > 0 && widthFrom(target - 1) <= scrollViewport) {
                    target--
                }
            }
            return target
        }
        // The focused pill is the anchor while the viewer walks the bar, so a stopped arrow press
        // also lands on a clean left edge; otherwise the page's own pill anchors the row.
        val scrollAnchor = focusedPillIndex ?: selectedItemIndex
        val scrollTarget = if (scrollAnchor in barItems.indices) cleanScrollTarget(scrollAnchor) else 0
        val trailingSpace =
            if (scrolling && scrollAnchor in barItems.indices && widthFrom(scrollTarget) < scrollViewport) {
                scrollViewport - widthFrom(scrollTarget)
            } else {
                0.dp
            }
        // A tab bar that scrolls has to keep the current tab on screen, otherwise the bar drifts
        // away from the page it is describing.
        LaunchedEffect(scrollAnchor, barItems.size, scrolling, scrollTarget, trailingSpace) {
            if (scrolling && scrollAnchor in barItems.indices) {
                listState.animateScrollToItem(scrollTarget)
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
                                if (barVerticalLeaves(requestedFocusDirection)) return@enter
                                // A programmatic request (Enter) already names its bar control.
                                // Moving from a disc into the scrolling destinations capsule enters
                                // the capsule's own focus group, which fires this handler again; an
                                // entry stop here would pull focus off the requested pill.
                                if (requestedFocusDirection == FocusDirection.Enter) return@enter
                                val stop = entryStop()
                                val entry = stop?.takeIf { canFocusStop(it) } ?: stops.firstOrNull { canFocusStop(it) }
                                if (!focusStop(entry)) {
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
                            .barArrows(BarStop.Profile),
                ) {
                    ProfileButton(
                        user = user,
                        imageUrl = userImageUrl,
                        onClick = onProfileClick,
                        avatarSize = if (miniBar) 28.dp else 38.dp,
                        modifier = Modifier.focusRequester(requesterFor(BarStop.Profile)),
                    )
                }
            }
            if (barItems.isNotEmpty()) {
                GlassCapsule(
                    modifier =
                        (
                            if (scrolling) {
                                Modifier.weight(1f).height(pillHeight)
                            } else {
                                Modifier.width(capsuleWidth(compact)).height(pillHeight)
                            }
                        ),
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
                        modifier =
                            if (scrolling) {
                                // Soft edges instead of a hard clip: a destination sliced mid-label at
                                // the capsule edge reads as a rendering fault, while a short fade
                                // reads as a row with more to the left or right.
                                Modifier
                                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                                    .drawWithContent {
                                        drawContent()
                                        val fade = 24.dp.toPx().coerceAtMost(size.width / 3f)
                                        drawRect(
                                            brush =
                                                Brush.horizontalGradient(
                                                    0f to Color.Transparent,
                                                    fade / size.width to Color.Black,
                                                    (size.width - fade) / size.width to Color.Black,
                                                    1f to Color.Transparent,
                                                ),
                                            blendMode = BlendMode.DstIn,
                                        )
                                    }
                            } else {
                                Modifier
                            },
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
                                        .focusRequester(requesterFor(BarStop.Pill(index)))
                                        .onFocusChanged { if (it.isFocused) focusedPillIndex = index }
                                        .barArrows(BarStop.Pill(index)),
                            )
                        }
                        if (trailingSpace > 0.dp) {
                            item(key = "trailing-space") {
                                Spacer(Modifier.width(trailingSpace))
                            }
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
            if (showSearch) {
                // Search lives in the bar rather than floating over the page: a control that
                // hovers over the last poster in a grid is both an obstruction and outside the
                // focus path, so the D-pad could not reliably reach it. In the bar it is one press
                // from anywhere and still visually separate from the library destinations.
                GlassCapsule(
                    modifier =
                        Modifier
                            .size(pillHeight)
                            .barArrows(BarStop.Search),
                ) {
                    IconPill(
                        icon = Icons.Default.Search,
                        description = stringResource(R.string.search),
                        onClick = onSearchClick,
                        size = pillHeight,
                        mini = miniBar,
                        modifier = Modifier.focusRequester(requesterFor(BarStop.Search)),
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
                        modifier = Modifier.focusRequester(requesterFor(BarStop.Settings)),
                    )
                }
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
    modifier: Modifier = Modifier,
) {
    val source = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = source,
        modifier =
            modifier
                .fillMaxSize()
                .phoneTouchClick(onClick = onClick)
                .glassInteractive(
                    interactionSource = source,
                    shape = BarPillShape,
                    focusScale = 1.05f,
                    pressScale = 0.94f,
                ),
        shape = ClickableSurfaceDefaults.shape(shape = BarPillShape),
        colors = BarColors(),
        scale = ClickableSurfaceDefaults.scale(scale = 1f, focusedScale = 1f, pressedScale = 1f),
        glow = NoGlow,
        border = BarFocusedBorder(BarPillShape),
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
    modifier: Modifier = Modifier,
) {
    val source = remember { MutableInteractionSource() }
    // Focus fills the pill white, so the gear and its label switch to dark ink with it.
    val focused by source.collectIsFocusedAsState()
    val ink =
        when {
            focused -> Color.Black
            selected -> Color.White
            else -> Color.White.copy(alpha = 0.92f)
        }
    Box(
        modifier = Modifier.width(width).height(size),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            // ArchiveTune's SelectionLens material marks the current page; the Surface stays
            // clear so the lens shows through and around the label.
            Box(Modifier.matchParentSize().glassSelectionLens(shape = BarPillShape))
        }
        Surface(
            onClick = onClick,
            interactionSource = source,
            modifier =
                modifier
                    .fillMaxSize()
                    .phoneTouchClick(onClick = onClick)
                    .glassInteractive(
                        interactionSource = source,
                        shape = BarPillShape,
                        focusScale = if (selected) 1.08f else 1.05f,
                        pressScale = 0.95f,
                    ),
            shape = ClickableSurfaceDefaults.shape(shape = BarPillShape),
            colors = BarColors(),
            scale = ClickableSurfaceDefaults.scale(scale = 1f, focusedScale = 1f, pressedScale = 1f),
            glow = NoGlow,
            border = BarFocusedBorder(BarPillShape),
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
                    tint = ink,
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
                    color = ink,
                    maxLines = 1,
                )
            }
        }
    }
}

/** The gear's fixed slot width: a disc plus a short label. */
private val SettingsDiscWidth = 104.dp

@Composable
private fun IconPill(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    selected: Boolean = false,
    size: Dp,
    mini: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val source = remember { MutableInteractionSource() }
    // Focus fills the pill white, so the icon switches to dark ink with it.
    val focused by source.collectIsFocusedAsState()
    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        if (selected) {
            Box(Modifier.matchParentSize().glassSelectionLens(shape = BarPillShape))
        }
        Surface(
            onClick = onClick,
            interactionSource = source,
            modifier =
                modifier
                    .fillMaxSize()
                    .phoneTouchClick(onClick = onClick)
                    .glassInteractive(
                        interactionSource = source,
                        shape = BarPillShape,
                        focusScale = if (selected) 1.08f else 1.05f,
                        pressScale = 0.94f,
                    ),
            shape = ClickableSurfaceDefaults.shape(shape = BarPillShape),
            colors = BarColors(),
            scale = ClickableSurfaceDefaults.scale(scale = 1f, focusedScale = 1f, pressedScale = 1f),
            glow = NoGlow,
            border = BarFocusedBorder(BarPillShape),
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = description,
                    tint = if (focused) Color.Black else if (selected) Color.White else Color.White.copy(alpha = 0.92f),
                    modifier = Modifier.size(if (mini) 18.dp else 21.dp),
                )
            }
        }
    }
}

/**
 * A destination, as plain text inside a capsule the way tvOS draws its tabs. Text only: glyphs add
 * ~25dp each, which is the difference between every destination fitting on screen and the last one
 * being clipped.
 *
 * The current destination is ArchiveTune's SelectionLens material with white type, inset inside
 * the destinations capsule (see [PillInset]). It grows only a couple of percent when focused, so
 * the chip never spills past the glass it sits in.
 */
@Composable
private fun BarPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    padding: Dp,
    compact: Boolean,
    modifier: Modifier = Modifier,
    fontSize: Int = 14,
) {
    val style =
        when {
            compact && selected -> GlassType.tabSelected.copy(fontSize = fontSize.sp)
            compact -> GlassType.tab.copy(fontSize = fontSize.sp)
            selected -> GlassType.tabSelected
            else -> GlassType.tab
        }
    val source = remember { MutableInteractionSource() }
    // The selection lens and its underline sit behind the Surface, like every other selected bar
    // control. Drawn inside the Surface they were painted over its focused white fill, so a
    // focused selected pill was black type on the dark lens instead of a white chip with dark ink.
    Box(
        modifier =
            modifier
                .fillMaxHeight(),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            // ArchiveTune's SelectionLens material, the same lens as the sub-tab selection
            // pill. It is drawn in place: no drop-in or pulse.
            Box(
                modifier =
                    Modifier
                        .matchParentSize()
                        .glassSelectionLens(shape = BarItemShape),
            )
            // A small light bar under the label gives the selected destination a clear
            // marker even over busy artwork, where the clear lens alone is subtle.
            Box(
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = if (compact) 4.dp else 5.dp)
                        .width(16.dp)
                        .height(2.5.dp)
                        .background(Color.White.copy(alpha = 0.92f), RoundedCornerShape(50)),
            )
        }
        Surface(
            onClick = onClick,
            interactionSource = source,
            // Fills the capsule's inner height rather than sitting at a size of its own, so the
            // selected tab occupies the full inset band and reads as the current page rather than
            // as a label that happens to be lit.
            modifier =
                Modifier
                    .fillMaxHeight()
                    .phoneTouchClick(onClick = onClick)
                    .glassInteractive(
                        interactionSource = source,
                        shape = BarItemShape,
                        focusScale = 1.03f,
                        pressScale = 0.96f,
                    ),
            shape = ClickableSurfaceDefaults.shape(shape = BarItemShape),
            colors = BarPillColors(selected = selected),
            // Scale and jelly come from glassInteractive; the built-in tween is disabled.
            scale = ClickableSurfaceDefaults.scale(scale = 1f, focusedScale = 1f, pressedScale = 1f),
            glow = NoGlow,
            border = BarFocusedBorder(BarItemShape),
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
}

/**
 * Destination pills keep their Surface clear so the selected lens behind the label is visible.
 * The lens is the only selected fill, in ArchiveTune's dark SelectionLens material, so the
 * selected label stays white.
 */
@Composable
private fun BarPillColors(selected: Boolean) =
    ClickableSurfaceDefaults.colors(
        containerColor = Color.Transparent,
        contentColor = if (selected) Color.White else Color.White.copy(alpha = 0.86f),
        // Focus is the app's white-fill/dark-ink signal: a solid white chip with black type.
        // It replaces the old translucent white wash, which looked mauve and muddy over glass.
        focusedContainerColor = Color.White,
        focusedContentColor = Color.Black,
        pressedContainerColor = Color.White.copy(alpha = 0.88f),
        pressedContentColor = Color.Black,
    )

/**
 * Unselected bar controls: clear Surface over the capsule, with the same solid white focus
 * chip and dark glyph every other glass control uses. Selected controls draw ArchiveTune's
 * SelectionLens behind the Surface while unfocused.
 */
@Composable
private fun BarColors() =
    ClickableSurfaceDefaults.colors(
        containerColor = Color.Transparent,
        contentColor = Color.White.copy(alpha = 0.86f),
        focusedContainerColor = Color.White,
        focusedContentColor = Color.Black,
        pressedContainerColor = Color.White.copy(alpha = 0.88f),
        pressedContentColor = Color.Black,
    )

@Composable
private fun BarFocusedBorder(shape: Shape) =
    ClickableSurfaceDefaults.border(
        // The focused fill is already a solid white chip, so an outline would only add a second
        // edge to the shape.
        focusedBorder = Border.None,
    )

private val NoGlow =
    ClickableSurfaceDefaults.glow(
        glow = Glow.None,
        focusedGlow = Glow.None,
        pressedGlow = Glow.None,
    )
