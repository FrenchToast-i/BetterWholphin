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
    fun `Home and Now playing are entered at the first pill`() {
        assertEquals(0, barEntryPill(selectedIndex = HOME_INDEX, itemCount = 4))
        assertEquals(0, barEntryPill(selectedIndex = NOW_PLAYING_INDEX, itemCount = 4))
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
