package com.github.damontecres.wholphin.ui.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.util.UUID

/**
 * Which games the player's switcher offers and where the D-pad lands.
 *
 * The interesting cases are all about a Sunday: a set of games that start and end at different
 * times, a viewer already watching one of them, and a strip that has to make the next switch one
 * press rather than three.
 */
class LiveGameSwitchTest {
    private val now = LocalDateTime.of(2026, 11, 22, 15, 0)

    private fun game(
        name: String,
        startMinutes: Long,
        endMinutes: Long,
        id: UUID = UUID.randomUUID(),
    ) = LiveGame(
        channelId = id,
        title = name,
        channelName = name,
        start = now.plusMinutes(startMinutes),
        end = now.plusMinutes(endMinutes),
    )

    @Test
    fun `only games that are on the air`() {
        val running = game("Running", -30, 90)
        val finished = game("Finished", -180, -30)
        val later = game("Later", 120, 240)

        val onAir = LiveGameSwitch.onAir(listOf(later, running, finished), now)

        assertEquals(listOf(running), onAir)
    }

    @Test
    fun `the strip is in guide order, not around the current game`() {
        val first = game("First", -10, 100)
        val second = game("Second", -5, 100)
        val third = game("Third", 0, 100)

        assertEquals(
            listOf(first, second, third),
            LiveGameSwitch.onAir(listOf(third, first, second), now),
        )
    }

    @Test
    fun `a game the guide did not categorise stays in the strip`() {
        val other = game("Other", 0, 100)
        val current = game("Current", 0, 100)

        assertEquals(
            listOf(current, other),
            LiveGameSwitch.withCurrent(listOf(other), current),
        )
    }

    @Test
    fun `a current game already in the list is not drawn twice`() {
        val other = game("Other", 0, 100)
        val current = game("Current", 0, 100)

        assertEquals(
            listOf(current, other),
            LiveGameSwitch.withCurrent(listOf(current, other), current),
        )
        assertEquals(listOf(other), LiveGameSwitch.withCurrent(listOf(other), null))
    }

    @Test
    fun `the next game wraps around the ends`() {
        val a = game("A", 0, 100)
        val b = game("B", 0, 100)
        val c = game("C", 0, 100)
        val games = listOf(a, b, c)

        assertEquals(b, LiveGameSwitch.neighbour(games, a.channelId, forward = true))
        assertEquals(c, LiveGameSwitch.neighbour(games, b.channelId, forward = true))
        assertEquals(a, LiveGameSwitch.neighbour(games, c.channelId, forward = true))
        assertEquals(c, LiveGameSwitch.neighbour(games, a.channelId, forward = false))
        assertEquals(b, LiveGameSwitch.neighbour(games, c.channelId, forward = false))
    }

    @Test
    fun `switching needs somewhere to go`() {
        val only = game("Only", 0, 100)

        assertNull(LiveGameSwitch.neighbour(listOf(only), only.channelId, forward = true))
        assertNull(LiveGameSwitch.neighbour(emptyList(), null, forward = true))
    }

    @Test
    fun `opening the strip focuses the next game`() {
        val a = game("A", 0, 100)
        val b = game("B", 0, 100)
        val games = listOf(a, b)

        assertEquals(1, LiveGameSwitch.startIndex(games, a.channelId))
        assertEquals(0, LiveGameSwitch.startIndex(games, b.channelId))
        assertEquals(0, LiveGameSwitch.startIndex(games, null))
        assertEquals(0, LiveGameSwitch.startIndex(emptyList(), a.channelId))
    }

    @Test
    fun `a game's progress and time left`() {
        val game = game("A", -30, 90)

        assertEquals(90L, game.minutesLeftAt(now))
        assertEquals(0.25f, game.progressAt(now), 0.001f)
    }
}
