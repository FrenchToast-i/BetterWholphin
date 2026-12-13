package com.github.damontecres.wholphin.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class ScoreMatcherTest {
    private fun score(
        home: String,
        away: String,
        homeAbbr: String = home.take(3).uppercase(),
        awayAbbr: String = away.take(3).uppercase(),
        live: Boolean = true,
    ) = ScoreboardService.GameScore(
        home = ScoreboardService.TeamScore(home, homeAbbr, 21),
        away = ScoreboardService.TeamScore(away, awayAbbr, 17),
        detail = "Q3 4:12",
        isLive = live,
        isFinal = !live,
    )

    @Test
    fun `nicknames in a fixture title match the full team names`() {
        val game = score("Kansas City Chiefs", "Buffalo Bills", "KC", "BUF")
        assertEquals(game, ScoreMatcher.scoreFor("Chiefs at Bills", listOf(game)))
    }

    @Test
    fun `a score from another day does not match`() {
        val day = LocalDate.of(2026, 12, 13)
        val game = score("Kansas City Chiefs", "Buffalo Bills", "KC", "BUF").copy(day = day)
        assertEquals(game, ScoreMatcher.scoreFor("Chiefs at Bills", listOf(game), day))
        assertNull(ScoreMatcher.scoreFor("Chiefs at Bills", listOf(game), day.plusDays(7)))
    }

    @Test
    fun `both teams are required`() {
        val game = score("Kansas City Chiefs", "Buffalo Bills", "KC", "BUF")
        assertNull(ScoreMatcher.scoreFor("Chiefs at Dolphins", listOf(game)))
        assertNull(ScoreMatcher.scoreFor("Kansas City at Home", listOf(game)))
    }

    @Test
    fun `abbreviations match a compact title`() {
        val game = score("Kansas City Chiefs", "Buffalo Bills", "KC", "BUF")
        assertEquals(game, ScoreMatcher.scoreFor("KC vs BUF", listOf(game)))
    }

    @Test
    fun `a filler title gets no score`() {
        val game = score("Kansas City Chiefs", "Buffalo Bills", "KC", "BUF")
        assertNull(ScoreMatcher.scoreFor("NFL GameDay", listOf(game)))
        assertNull(ScoreMatcher.scoreFor(null, listOf(game)))
    }

    @Test
    fun `the line carries the score and the clock`() {
        val game = score("Kansas City Chiefs", "Buffalo Bills", "KC", "BUF")
        assertEquals("BUF 17 – KC 21 · Q3 4:12", game.line())
        val final = score("Kansas City Chiefs", "Buffalo Bills", "KC", "BUF", live = false)
        assertEquals("Final · BUF 17 – KC 21", final.line())
    }
}
