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

/** The two ends of the bar's left-to-right row of controls. */
enum class BarEdge {
    /** The profile disc, furthest left. */
    Left,

    /** Settings, furthest right (the clock is a readout, not a control). */
    Right,
}

/**
 * The edge an arrow press at [at] wraps to on the glass bar, or null when the press is not one
 * that needs arranging.
 *
 * Left and Right both end in nothing: past the profile there is only the screen edge, and past
 * Settings only the far screen edge, so the leftmost and rightmost controls were the easiest on
 * the bar to lose.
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
): Int? =
    when {
        itemCount <= 0 -> null
        selectedIndex in 0..<itemCount -> selectedIndex
        selectedIndex == HOME_INDEX || selectedIndex == NOW_PLAYING_INDEX -> 0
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
