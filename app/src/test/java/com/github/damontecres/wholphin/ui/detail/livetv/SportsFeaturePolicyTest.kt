package com.github.damontecres.wholphin.ui.detail.livetv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.util.UUID
import kotlin.time.Duration.Companion.minutes

class SportsFeaturePolicyTest {
    private val now = LocalDateTime.of(2026, 12, 13, 11, 0)

    private fun program(
        name: String,
        start: LocalDateTime,
        durationMinutes: Int,
        category: ProgramCategory? = ProgramCategory.SPORTS,
    ) = TvProgram(
        id = UUID.randomUUID(),
        channelId = UUID.randomUUID(),
        start = start,
        end = start.plusMinutes(durationMinutes.toLong()),
        startHours = 0f,
        endHours = 0f,
        duration = durationMinutes.minutes,
        name = name,
        subtitle = null,
        seasonEpisode = null,
        isRecording = false,
        isSeriesRecording = false,
        isRepeat = false,
        category = category,
    )

    @Test
    fun `the latest real game beats a 48-hour filler`() {
        val filler = program("NFL GameDay", now.minusHours(19), 48 * 60)
        val earlyGame = program("Alcorn State at FGCU", now.minusHours(2), 135)
        val lateGame = program("Western Carolina at Virginia", now.minusHours(1), 135)

        val featured = SportsFeaturePolicy.pick(listOf(filler, earlyGame, lateGame), emptyList())

        assertEquals(lateGame, featured)
    }

    @Test
    fun `a huge programme that is not a game is not the feature`() {
        val filler = program("NFL GameDay", now.minusHours(19), 48 * 60)
        val game = program("Alcorn State at FGCU", now.minusHours(1), 135)

        assertEquals(game, SportsFeaturePolicy.pick(listOf(filler, game), emptyList()))
    }

    @Test
    fun `all-long live programmes keep their old first-live answer`() {
        val filler = program("NFL GameDay", now.minusHours(19), 48 * 60)

        assertEquals(filler, SportsFeaturePolicy.pick(listOf(filler), emptyList()))
    }

    @Test
    fun `with nothing live the next fixture is the feature`() {
        val next = program("Alcorn State at FGCU", now.plusHours(2), 135)

        assertEquals(next, SportsFeaturePolicy.pick(emptyList(), listOf(next)))
    }

    @Test
    fun `an empty page has no feature`() {
        assertNull(SportsFeaturePolicy.pick(emptyList(), emptyList()))
    }

    @Test
    fun `a fake programme is not a feature`() {
        val fake = program("No data", now.minusHours(1), 60, category = ProgramCategory.FAKE)
        val game = program("Alcorn State at FGCU", now.minusHours(2), 135)

        assertEquals(game, SportsFeaturePolicy.pick(listOf(fake, game), emptyList()))
    }
}
