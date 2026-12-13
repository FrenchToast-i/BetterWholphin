package com.github.damontecres.wholphin.ui.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

class HomeLiveLeadPolicyTest {
    private val now = LocalDateTime.of(2026, 12, 13, 11, 0)

    private data class Candidate(
        val name: String,
        val start: LocalDateTime?,
        val end: LocalDateTime?,
    )

    private fun pick(items: List<Candidate>) =
        HomeLiveLeadPolicy.pick(items, start = { it.start }, end = { it.end })

    @Test
    fun `a short live programme leads over a 48-hour placeholder`() {
        val filler = Candidate("NFL GameDay", now.minusHours(19), now.plusHours(29))
        val film = Candidate("The Lorax", now.minusMinutes(30), now.plusMinutes(90))

        assertEquals(film, pick(listOf(filler, film)))
    }

    @Test
    fun `a 24-hour news channel stays when nothing is shorter`() {
        val news = Candidate("News", now.minusHours(6), now.plusHours(18))

        assertEquals(news, pick(listOf(news)))
    }

    @Test
    fun `a bounded programme outranks a 24-hour channel for the lead`() {
        val news = Candidate("News", now.minusHours(6), now.plusHours(18))
        val sport = Candidate("Alcorn State at FGCU", now.minusHours(1), now.plusMinutes(35))

        assertEquals(sport, pick(listOf(news, sport)))
    }

    @Test
    fun `no dates keeps the first live item`() {
        val first = Candidate("First", null, null)
        val second = Candidate("Second", null, null)

        assertEquals(first, pick(listOf(first, second)))
    }

    @Test
    fun `an empty rail has no lead`() {
        assertNull(pick(emptyList()))
    }
}
