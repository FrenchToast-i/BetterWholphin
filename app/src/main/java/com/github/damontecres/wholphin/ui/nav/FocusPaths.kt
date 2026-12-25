package com.github.damontecres.wholphin.ui.nav

import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.key

/*
 * Where a D-pad press leads, as pure decisions.
 *
 * Focus in a Compose tree is found geometrically, and a bar, a drawer list and a grid each have
 * edges where geometry points at nothing. Those edges are the paths that feel broken, so they are
 * decided here, once, and unit tested: a press is either swallowed, moves into the content, or
 * wraps to the control that actually sits past the edge.
 */

/**
 * One focusable stop along the glass bar, left to right: the profile disc, then every destination
 * pill, then Search, the clock (a readout, never focusable) and Settings.
 *
 * The bar is entered by arrows, so it has to know its own order. It used to rely on the focus
 * tree's geometric search, which walks the tree in a different order: a Right from one destination
 * skipped the capsule's other labels and jumped out to the next disc, then Today's did the same to
 * Search. [BarStop] keeps the real order and the bar's key handler moves along it.
 */
sealed interface BarStop {
    /** The profile disc, when it is switched on. */
    data object Profile : BarStop

    /** The destination capsule's [index]th pill. */
    data class Pill(
        val index: Int,
    ) : BarStop

    /** The magnifier disc. Hidden on Search and Settings, where it would not mean anything. */
    data object Search : BarStop

    /** The gear. */
    data object Settings : BarStop
}

/** The stops the bar is currently drawing, in on-screen order. */
fun barStops(
    showProfile: Boolean,
    pillCount: Int,
    showSearch: Boolean,
    showSettings: Boolean,
): List<BarStop> =
    buildList {
        if (showProfile) add(BarStop.Profile)
        repeat(pillCount.coerceAtLeast(0)) { add(BarStop.Pill(it)) }
        if (showSearch) add(BarStop.Search)
        if (showSettings) add(BarStop.Settings)
    }

/**
 * Where a Left/Right press at [from] lands, or null when the press must stay put.
 *
 * The profile end wraps: past it there is only the screen edge, so a Left at the profile is
 * better spent on the last control than wasted. The right end does **not** wrap. Settings is the
 * one stop most viewers reach for while scrolling Right along the bar, and wrapping it means a
 * press that was meant to stop on the gear instead lands on the profile at the far left: the
 * viewer "cycled past" settings and has to travel the whole row again. Only the settings stop
 * clamps. Any other rightmost stop keeps the old wrap, so hiding the gear does not change how the
 * rest of the bar feels.
 */
fun barNeighbour(
    stops: List<BarStop>,
    from: Int,
    direction: FocusDirection,
): Int? {
    if (stops.size < 2) return null
    val step =
        when (direction) {
            FocusDirection.Left -> -1
            FocusDirection.Right -> 1
            else -> return null
        }
    if (from == stops.lastIndex && direction == FocusDirection.Right && stops[from] == BarStop.Settings) {
        return null
    }
    return (from + step + stops.size) % stops.size
}

/**
 * How many destination pills the bar draws.
 *
 * Counted separately from the labels because the entry target is an index into the pills, and the
 * capsules around them (profile, search, the gear) are not pills. The
 * capsule's pills can also be laid out by a scrolling list, which only composes the ones on
 * screen; the count and the requested pill both come from this number, so they cannot drift.
 */
fun barPillCount(
    showHome: Boolean,
    nowPlaying: Boolean,
    items: Int,
    more: Boolean,
    moreItems: Int,
): Int = (if (showHome) 1 else 0) + (if (nowPlaying) 1 else 0) + items + (if (more) 1 else 0) + moreItems

/**
 * Where Up and Down leave the bar.
 *
 * Up is the top of the screen: there is nothing above the bar, so it stays where it is. Down is
 * the page, always: every bar control sits above the content, so a Down aimed at the bar is the
 * viewer heading for content.
 */
fun barVerticalLeaves(direction: FocusDirection): Boolean = direction == FocusDirection.Down

/**
 * The stop the bar enters at when focus comes up out of a page, or null when nothing on the bar
 * can take it.
 *
 * The destination the viewer is on has the first claim: Up from a library belongs on that
 * library's label, not on whichever control happened to sit above the last focused poster. Home
 * and Now playing are pills at the start of the capsule, so they answer the same way a Settings
 * page answers with the lit gear. A page with nothing of its own (Search) starts at the leftmost
 * control.
 */
fun barEntryStop(
    stops: List<BarStop>,
    selectedIndex: Int,
    pillCount: Int,
    pillOffset: Int = 0,
    hasHomePill: Boolean = true,
    hasNowPlayingPill: Boolean = false,
    libraryCount: Int = pillCount,
): BarStop? {
    if (stops.isEmpty()) return null
    barEntryPill(
        selectedIndex = selectedIndex,
        itemCount = pillCount,
        pillOffset = pillOffset,
        hasHomePill = hasHomePill,
        hasNowPlayingPill = hasNowPlayingPill,
        libraryCount = libraryCount,
    )?.let { return BarStop.Pill(it) }
    if (selectedIndex == NO_INDEX && BarStop.Settings in stops) return BarStop.Settings
    return stops.first()
}

/**
 * The edge an arrow press at [at] wraps to on the glass bar, or null when the press is not one
 * that needs arranging.
 *
 * Left and Right both end in nothing: past the profile there is only the screen edge, and past
 * Settings only the far screen edge. Kept for callers that only know which end they are on; the
 * bar itself moves along [barStops] with [barNeighbour], because the profile and the gear can be
 * switched off and the end is then a different control.
 */
fun barWrapTarget(
    at: BarEdge,
    direction: FocusDirection,
): BarEdge? =
    when {
        at == BarEdge.Left && direction == FocusDirection.Right -> BarEdge.Right
        at == BarEdge.Right && direction == FocusDirection.Left -> BarEdge.Left
        else -> null
    }

/** One end of the bar's row. */
enum class BarEdge {
    /** The leftmost control. */
    Left,

    /** The rightmost control (the clock is a readout, not a control). */
    Right,
}

/**
 * The destination pill the bar should be entered at when focus comes up out of a page.
 *
 * Every page has its own pill: Up from a library belongs on that library's label, not on whichever
 * capsule happens to be above the last focused poster. Home and Now playing are pills at the start
 * of the capsule, so they answer with the first pill; Settings and Search live outside the capsule
 * and are reached by their own controls, so the bar falls back to the nearest control.
 */
fun barEntryPill(
    selectedIndex: Int,
    itemCount: Int,
    /** Pills drawn before the libraries (Home, then Now Playing when it is shown). */
    pillOffset: Int = 0,
    hasHomePill: Boolean = true,
    hasNowPlayingPill: Boolean = false,
    /** Number of destination pills the library indices run over. */
    libraryCount: Int = itemCount,
): Int? =
    when {
        itemCount <= 0 -> null
        selectedIndex == HOME_INDEX -> if (hasHomePill) 0 else null
        selectedIndex == NOW_PLAYING_INDEX ->
            if (hasNowPlayingPill) {
                (if (hasHomePill) 1 else 0).takeIf { it < itemCount }
            } else {
                null
            }
        // selectedIndex is a destination index (Home and Now Playing use negative sentinels),
        // while the bar draws Home and Now Playing ahead of the libraries, so the library's own
        // pill is its index plus those leading pills.
        selectedIndex in 0..<libraryCount ->
            (selectedIndex + pillOffset).takeIf { it in 0..<itemCount }
        else -> null
    }

/**
 * Which end of the bar Up lands on when the page has no pill of its own.
 *
 * Settings is opened from the gear at the far right, and that gear stays lit while the page is
 * up, so landing on it tells the viewer where they are. Every other pill-less page (Search) has
 * nothing of its own on the bar and starts at the leftmost control.
 */
fun barEntryEdge(selectedIndex: Int): BarEdge =
    if (selectedIndex == NO_INDEX) BarEdge.Right else BarEdge.Left

/** The two focusable stops at the ends of the classic drawer's item list. */
enum class DrawerStop {
    /** The last list item, above the pinned profile. */
    Settings,

    /** The profile capsule, pinned at the very bottom of the drawer. */
    Profile,
}

/**
 * Where an arrow at [stop] wraps to, or null if the press is not at that edge.
 *
 * The classic drawer's order on screen is Search, Home, libraries, More, Settings, and then the
 * profile capsule. So the profile is reached by going *down* from the last item, and the last item
 * by going up. Without this, Down on Settings found nothing (the list had no more focusable
 * children) and the profile could only be reached out of the top of the list.
 */
fun drawerWrapTarget(
    stop: DrawerStop,
    direction: FocusDirection,
): DrawerStop? =
    when {
        stop == DrawerStop.Profile && direction == FocusDirection.Up -> DrawerStop.Settings
        stop == DrawerStop.Settings && direction == FocusDirection.Down -> DrawerStop.Profile
        else -> null
    }

/**
 * The arrow a key event stands for, or null for any other key.
 */
fun KeyEvent?.focusDirection(): FocusDirection? =
    when (this?.key) {
        Key.DirectionUp -> FocusDirection.Up
        Key.DirectionDown -> FocusDirection.Down
        Key.DirectionLeft -> FocusDirection.Left
        Key.DirectionRight -> FocusDirection.Right
        else -> null
    }
