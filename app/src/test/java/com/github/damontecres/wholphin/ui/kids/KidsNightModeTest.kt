package com.github.damontecres.wholphin.ui.kids

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class KidsNightModeTest {
    private val evening = LocalDateTime.of(2026, 12, 11, 19, 30)
    private val afternoon = LocalDateTime.of(2026, 12, 11, 16, 0)

    private fun at(
        hour: Int,
        minute: Int,
    ) = LocalDateTime.of(2026, 12, 11, hour, minute)

    @Test
    fun nightModeStartsAtTheCutoff() {
        assertFalse(KidsNightMode.isNightMode(at(19, 29)))
        assertTrue(KidsNightMode.isNightMode(at(19, 30)))
        assertTrue(KidsNightMode.isNightMode(at(23, 59)))
        assertFalse(KidsNightMode.isNightMode(at(7, 0)))
    }

    @Test
    fun averageIgnoresUnpublishedLengths() {
        assertEquals(1_500, KidsNightMode.averageSeconds(listOf(1_500, null, null)))
        assertNull(KidsNightMode.averageSeconds(listOf(null, null)))
        assertNull(KidsNightMode.averageSeconds(emptyList()))
        // A zero is a missing length, not an instant episode.
        assertNull(KidsNightMode.averageSeconds(listOf(0)))
    }

    @Test
    fun averageIsAMedianSoOneSpecialDoesNotDragAShortShowOverTheLine() {
        val shortShow = listOf(720, 730, 735, 740, 745, 3_600)
        assertTrue(KidsNightMode.isCalm(shortShow))
    }

    @Test
    fun calmIsUnderTwentyMinutes() {
        assertTrue(KidsNightMode.isCalm(listOf(1_199)))
        assertFalse(KidsNightMode.isCalm(listOf(1_200)))
        // Nothing published means nothing to judge by, so the show keeps its place.
        assertFalse(KidsNightMode.isCalm(listOf(null)))
    }

    @Test
    fun eveningPutsCalmShowsFirstAndKeepsSiteOrderInsideEachHalf() {
        val durations = mapOf("a" to 1_500, "b" to 700, "c" to 2_000, "d" to 600)
        val shows = listOf("a", "b", "c", "d")
        assertEquals(
            listOf("b", "d", "a", "c"),
            KidsNightMode.order(shows, { durations[it].let { s -> listOf(s) } }, evening),
        )
        assertEquals(shows, KidsNightMode.order(shows, { durations[it].let { s -> listOf(s) } }, afternoon))
    }

    @Test
    fun eveningKeepsTheHeroFullWhenNothingIsCalm() {
        val durations = mapOf("a" to 3_600, "b" to 2_400)
        assertEquals(listOf("a", "b"), KidsNightMode.featured(listOf("a", "b"), { durations[it].let { s -> listOf(s) } }, evening))
    }
}
