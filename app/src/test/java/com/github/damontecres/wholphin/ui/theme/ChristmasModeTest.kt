package com.github.damontecres.wholphin.ui.theme

import com.github.damontecres.wholphin.ui.theme.ChristmasMode.Greeting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChristmasModeTest {
    @Test
    fun `the season opens on December 1st and closes on Twelfth Night`() {
        assertTrue(ChristmasMode.isSeason(12, 1))
        assertTrue(ChristmasMode.isSeason(12, 25))
        assertTrue(ChristmasMode.isSeason(1, 6))
        assertFalse(ChristmasMode.isSeason(11, 30))
        assertFalse(ChristmasMode.isSeason(1, 7))
        assertFalse(ChristmasMode.isSeason(7, 25))
    }

    @Test
    fun `the two known days are named and the rest of the season is a wish`() {
        assertEquals(Greeting.ChristmasEve, ChristmasMode.greeting(12, 24))
        assertEquals(Greeting.ChristmasDay, ChristmasMode.greeting(12, 25))
        assertEquals(Greeting.NewYearsEve, ChristmasMode.greeting(12, 31))
        assertEquals(Greeting.NewYearsDay, ChristmasMode.greeting(1, 1))
        assertEquals(Greeting.Season, ChristmasMode.greeting(12, 14))
        assertEquals(Greeting.None, ChristmasMode.greeting(6, 14))
    }

    @Test
    fun `there is no holiday shelf outside the season`() {
        assertFalse(ChristmasMode.wantsHolidayShelf(3, 1))
        assertTrue(ChristmasMode.wantsHolidayShelf(12, 24))
    }
}
