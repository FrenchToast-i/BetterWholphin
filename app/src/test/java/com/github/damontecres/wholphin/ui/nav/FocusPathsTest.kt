package com.github.damontecres.wholphin.ui.nav

import androidx.compose.ui.focus.FocusDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Where the D-pad's presses go at the edges of the bar and the classic drawer.
 *
 * These are the presses that used to be swallowed (a wrap with nowhere to go) or land on a control
 * the viewer was not aiming at.
 */
class FocusPathsTest {
    @Test
    fun `Bar ends wrap to each other`() {
        assertEquals(BarEdge.Right, barWrapTarget(BarEdge.Left, FocusDirection.Right))
        assertEquals(BarEdge.Left, barWrapTarget(BarEdge.Right, FocusDirection.Left))
    }

    @Test
    fun `Bar ends do not wrap vertically`() {
        assertNull(barWrapTarget(BarEdge.Left, FocusDirection.Up))
        assertNull(barWrapTarget(BarEdge.Left, FocusDirection.Down))
        assertNull(barWrapTarget(BarEdge.Right, FocusDirection.Up))
        // The inward directions are ordinary movement along the row.
        assertNull(barWrapTarget(BarEdge.Left, FocusDirection.Left))
        assertNull(barWrapTarget(BarEdge.Right, FocusDirection.Right))
    }

    @Test
    fun `The bar is entered at the current library's pill`() {
        assertEquals(3, barEntryPill(selectedIndex = 3, itemCount = 6))
        assertEquals(0, barEntryPill(selectedIndex = 0, itemCount = 6))
        assertEquals(5, barEntryPill(selectedIndex = 5, itemCount = 6))
    }

    @Test
    fun `Home is the first pill and Now playing keeps its own pill`() {
        assertEquals(0, barEntryPill(selectedIndex = HOME_INDEX, itemCount = 4))
        // Now Playing is not the first pill when the Home pill is drawn ahead of it.
        assertNull(barEntryPill(selectedIndex = NOW_PLAYING_INDEX, itemCount = 4))
        assertEquals(
            1,
            barEntryPill(
                selectedIndex = NOW_PLAYING_INDEX,
                itemCount = 4,
                pillOffset = 2,
                hasHomePill = true,
                hasNowPlayingPill = true,
                libraryCount = 2,
            ),
        )
    }

    @Test
    fun `A library's pill sits after the Home and Now playing pills`() {
        val stops = barStops(showProfile = true, pillCount = 5, showSearch = true, showSettings = true)
        // Home (0), Now playing (1), three libraries (2, 3, 4).
        assertEquals(
            BarStop.Pill(2),
            barEntryStop(stops, selectedIndex = 0, pillCount = 5, pillOffset = 2, hasHomePill = true, hasNowPlayingPill = true, libraryCount = 3),
        )
        assertEquals(
            BarStop.Pill(4),
            barEntryStop(stops, selectedIndex = 2, pillCount = 5, pillOffset = 2, hasHomePill = true, hasNowPlayingPill = true, libraryCount = 3),
        )
        assertEquals(
            BarStop.Pill(0),
            barEntryStop(stops, HOME_INDEX, 5, pillOffset = 2, hasHomePill = true, hasNowPlayingPill = true, libraryCount = 3),
        )
        assertEquals(
            BarStop.Pill(1),
            barEntryStop(stops, NOW_PLAYING_INDEX, 5, pillOffset = 2, hasHomePill = true, hasNowPlayingPill = true, libraryCount = 3),
        )
        // With Home hidden the libraries start at the first pill, and a hidden Home pill has no
        // pill to enter at.
        assertEquals(
            0,
            barEntryPill(0, 3, pillOffset = 0, hasHomePill = false, hasNowPlayingPill = false, libraryCount = 3),
        )
        assertNull(
            barEntryPill(HOME_INDEX, 3, pillOffset = 0, hasHomePill = false, hasNowPlayingPill = false, libraryCount = 3),
        )
        // A stale library index past the drawn libraries does not point at More or Search.
        assertNull(
            barEntryPill(3, 5, pillOffset = 2, hasHomePill = true, hasNowPlayingPill = true, libraryCount = 3),
        )
    }

    @Test
    fun `Pages outside the capsule have no pill to enter at`() {
        // Settings, Search and the "nothing current" index are controls in their own right.
        assertNull(barEntryPill(selectedIndex = NO_INDEX, itemCount = 4))
        assertNull(barEntryPill(selectedIndex = SEARCH_INDEX, itemCount = 4))
        // A library index that outlived its library must not point at a pill that is not drawn.
        assertNull(barEntryPill(selectedIndex = 9, itemCount = 4))
        assertEquals(0, barEntryPill(selectedIndex = 0, itemCount = 1))
        assertNull(barEntryPill(selectedIndex = 0, itemCount = 0))
    }

    @Test
    fun `A page without a pill enters the bar at the end that owns it`() {
        assertEquals(BarEdge.Right, barEntryEdge(NO_INDEX))
        assertEquals(BarEdge.Left, barEntryEdge(SEARCH_INDEX))
        assertEquals(BarEdge.Left, barEntryEdge(HOME_INDEX))
        assertEquals(BarEdge.Left, barEntryEdge(2))
    }

    @Test
    fun `The bar's stops follow the order they are drawn in`() {
        val stops =
            barStops(
                showProfile = true,
                pillCount = 3,
                showSearch = true,
                showSettings = true,
            )
        assertEquals(
            listOf(
                BarStop.Profile,
                BarStop.Pill(0),
                BarStop.Pill(1),
                BarStop.Pill(2),
                BarStop.Search,
                BarStop.Settings,
            ),
            stops,
        )
        // A switched-off control is not a stop at all.
        assertEquals(
            listOf(BarStop.Pill(0), BarStop.Settings),
            barStops(
                showProfile = false,
                pillCount = 1,
                showSearch = false,
                showSettings = true,
            ),
        )
    }

    @Test
    fun `Right moves to the next control, wraps at the profile and clamps at settings`() {
        val stops = barStops(showProfile = true, pillCount = 2, showSearch = true, showSettings = true)
        assertEquals(1, barNeighbour(stops, 0, FocusDirection.Right))
        assertEquals(2, barNeighbour(stops, 1, FocusDirection.Right))
        // Settings is the right end and is sticky: a Right there must not cycle back to the
        // profile, which is what made the gear easy to overshoot.
        assertNull(barNeighbour(stops, stops.lastIndex, FocusDirection.Right))
        // Left from settings walks back along the row, and past the profile the far end still
        // wraps: the profile end was never the problem.
        assertEquals(stops.lastIndex - 1, barNeighbour(stops, stops.lastIndex, FocusDirection.Left))
        assertEquals(stops.lastIndex, barNeighbour(stops, 0, FocusDirection.Left))
        // Up and Down are not the row's business.
        assertNull(barNeighbour(stops, 1, FocusDirection.Up))
        assertNull(barNeighbour(stops, 1, FocusDirection.Down))
        // A bar with a single control has nowhere to move.
        assertNull(barNeighbour(listOf(BarStop.Settings), 0, FocusDirection.Right))
    }

    @Test
    fun `The pills are counted the same way the capsule draws them`() {
        // Home, then the three libraries.
        assertEquals(4, barPillCount(showHome = true, nowPlaying = false, items = 3, more = false, moreItems = 0))
        assertEquals(0, barPillCount(showHome = false, nowPlaying = false, items = 0, more = false, moreItems = 0))
        // Home, Now playing, three libraries, More and two revealed items.
        assertEquals(
            8,
            barPillCount(showHome = true, nowPlaying = true, items = 3, more = true, moreItems = 2),
        )
        // A collapsed More is the More pill alone.
        assertEquals(1, barPillCount(showHome = false, nowPlaying = false, items = 0, more = true, moreItems = 0))
    }

    @Test
    fun `Up stays on the bar and Down leaves it`() {
        assertEquals(false, barVerticalLeaves(FocusDirection.Up))
        assertEquals(true, barVerticalLeaves(FocusDirection.Down))
        assertEquals(false, barVerticalLeaves(FocusDirection.Left))
        assertEquals(false, barVerticalLeaves(FocusDirection.Right))
    }

    @Test
    fun `The bar is entered at the current page's own control`() {
        val stops = barStops(true, 3, true, true)
        assertEquals(BarStop.Pill(2), barEntryStop(stops, selectedIndex = 2, pillCount = 3))
        assertEquals(BarStop.Pill(0), barEntryStop(stops, selectedIndex = HOME_INDEX, pillCount = 3))
        assertEquals(BarStop.Settings, barEntryStop(stops, selectedIndex = NO_INDEX, pillCount = 3))
        assertEquals(BarStop.Profile, barEntryStop(stops, selectedIndex = SEARCH_INDEX, pillCount = 3))
        // With the profile switched off, Search enters at the first pill instead.
        assertEquals(
            BarStop.Pill(0),
            barEntryStop(barStops(false, 3, false, false), SEARCH_INDEX, 3),
        )
        assertNull(barEntryStop(emptyList(), SEARCH_INDEX, 0))
    }

    @Test
    fun `The drawer wraps between its last item and the profile`() {
        assertEquals(DrawerStop.Profile, drawerWrapTarget(DrawerStop.Settings, FocusDirection.Down))
        assertEquals(DrawerStop.Settings, drawerWrapTarget(DrawerStop.Profile, FocusDirection.Up))
    }

    @Test
    fun `The drawer does not wrap horizontally or the other way round`() {
        assertNull(drawerWrapTarget(DrawerStop.Settings, FocusDirection.Right))
        assertNull(drawerWrapTarget(DrawerStop.Settings, FocusDirection.Up))
        assertNull(drawerWrapTarget(DrawerStop.Profile, FocusDirection.Down))
        assertNull(drawerWrapTarget(DrawerStop.Profile, FocusDirection.Left))
    }
}
