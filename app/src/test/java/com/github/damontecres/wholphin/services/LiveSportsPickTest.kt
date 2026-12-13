package com.github.damontecres.wholphin.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.util.UUID

/**
 * What the one-press button offers.
 *
 * The cases are the ones a real tuner produces: a 48-hour filler beside real fixtures, a game
 * that has just kicked off, and a quiet afternoon with only a kickoff later.
 */
class LiveSportsPickTest {
    private val now = LocalDateTime.of(2026, 11, 22, 15, 0)

    private fun game(
        title: String,
        startHours: Long,
        endHours: Long,
        channel: UUID = UUID.randomUUID(),
    ): LiveSportsService.SportsGame =
        LiveSportsService.SportsGame(
            programId = UUID.randomUUID(),
            channelId = channel,
            title = title,
            channelName = "Channel",
            channelNumber = "1",
            start = now.plusHours(startHours),
            end = now.plusHours(endHours),
            imageUrl = null,
            channelImageUrl = null,
        )

    @Test
    fun `live game beats the 48-hour filler`() {
        val filler = game("NFL GameDay", -21, 27)
        val real = game("Chiefs at Bills", -1, 2)
        assertEquals(real, LiveSportsPick.spotlight(listOf(filler, real), now))
    }

    @Test
    fun `the latest real kickoff leads`() {
        val early = game("Early game", -2, 1)
        val late = game("Late game", -1, 2)
        assertEquals(late, LiveSportsPick.spotlight(listOf(early, late), now))
    }

    @Test
    fun `a filler alone is better than nothing`() {
        val filler = game("NFL GameDay", -21, 27)
        assertEquals(filler, LiveSportsPick.spotlight(listOf(filler), now))
    }

    @Test
    fun `nothing live falls back to the next kickoff`() {
        val next = game("Knicks at Heat", 1, 4)
        assertEquals(next, LiveSportsPick.spotlight(listOf(next), now))
        assertNull(LiveSportsPick.spotlight(emptyList(), now))
    }

    @Test
    fun `the wall never repeats a channel and caps at four`() {
        val channel = UUID.randomUUID()
        val games =
            listOf(
                game("A", -1, 1, channel),
                game("B", -1, 1, channel),
                game("C", -1, 1),
                game("D", -1, 1),
                game("E", -1, 1),
                game("F", 1, 3),
            )
        val wall = LiveSportsPick.wall(games, now)
        assertEquals(4, wall.size)
        assertEquals(4, wall.map { it.channelId }.distinct().size)
        assertFalse(wall.any { it.title == "F" })
    }

    @Test
    fun `starting soon is a forward window only`() {
        assertTrue(LiveSportsPick.startingSoon(game("Soon", 0, 3), now, minutes = 15))
        assertTrue(LiveSportsPick.startingSoon(game("Soon", 1, 3), now, minutes = 61))
        assertFalse(LiveSportsPick.startingSoon(game("Later", 2, 4), now, minutes = 15))
        assertFalse(LiveSportsPick.startingSoon(game("Started", -1, 2), now, minutes = 15))
    }
}
