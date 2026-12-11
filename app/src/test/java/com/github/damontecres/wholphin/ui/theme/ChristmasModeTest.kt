package com.github.damontecres.wholphin.ui.theme

import com.github.damontecres.wholphin.ui.theme.ChristmasMode.Greeting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * The calendar rules, pinned: the season window, the day of it, what is left, and the greeting
 * for each day a viewer would name.
 */
class ChristmasModeTest {
    @Test
    fun seasonWrapsTheNewYear() {
        assertTrue(ChristmasMode.isSeason(12, 1))
        assertTrue(ChristmasMode.isSeason(12, 25))
        assertTrue(ChristmasMode.isSeason(1, 6))
        assertFalse(ChristmasMode.isSeason(11, 30))
        assertFalse(ChristmasMode.isSeason(1, 7))
        assertFalse(ChristmasMode.isSeason(7, 25))
    }

    @Test
    fun greetsEachDayByItsName() {
        assertEquals(Greeting.ChristmasEve, ChristmasMode.greeting(12, 24))
        assertEquals(Greeting.ChristmasDay, ChristmasMode.greeting(12, 25))
        assertEquals(Greeting.NewYearsEve, ChristmasMode.greeting(12, 31))
        assertEquals(Greeting.NewYearsDay, ChristmasMode.greeting(1, 1))
        assertEquals(Greeting.Season, ChristmasMode.greeting(12, 14))
        assertEquals(Greeting.None, ChristmasMode.greeting(6, 14))
    }

    @Test
    fun holidayShelfIsForTheSeasonOnly() {
        assertFalse(ChristmasMode.wantsHolidayShelf(3, 1))
        assertTrue(ChristmasMode.wantsHolidayShelf(12, 24))
    }

    @Test
    fun seasonNoneOutsideTheWindow() {
        assertNull(ChristmasMode.season(LocalDate.of(2026, 11, 30)))
        assertNull(ChristmasMode.season(LocalDate.of(2026, 1, 7)))
    }

    @Test
    fun seasonCountsFromDecemberFirstThroughTheNewYear() {
        assertEquals(1, ChristmasMode.season(LocalDate.of(2026, 12, 1))?.dayOfSeason)
        assertEquals(25, ChristmasMode.season(LocalDate.of(2026, 12, 25))?.dayOfSeason)
        // January is counted onward, not restarted: Twelfth Night is still day 37.
        assertEquals(32, ChristmasMode.season(LocalDate.of(2027, 1, 1))?.dayOfSeason)
        assertEquals(37, ChristmasMode.season(LocalDate.of(2027, 1, 6))?.dayOfSeason)
    }

    @Test
    fun sleepsCountToTheMorningAndZeroAfterIt() {
        assertEquals(24, ChristmasMode.sleepsToChristmas(12, 1))
        assertEquals(1, ChristmasMode.sleepsToChristmas(12, 24))
        assertEquals(0, ChristmasMode.sleepsToChristmas(12, 25))
        assertEquals(0, ChristmasMode.sleepsToChristmas(1, 2))
        assertNull(ChristmasMode.sleepsToChristmas(11, 1))
    }

    @Test
    fun daysLeftCountsTodayAsOne() {
        assertEquals(6, ChristmasMode.daysLeft(1, 1))
        assertEquals(1, ChristmasMode.daysLeft(1, 6))
        assertEquals(7, ChristmasMode.daysLeft(12, 31))
        assertNull(ChristmasMode.daysLeft(2, 1))
    }
}
