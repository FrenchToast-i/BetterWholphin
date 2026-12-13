package com.github.damontecres.wholphin.ui.util

import java.time.Duration
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class ProgramTimeTest {
    private val time = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
    private val day = DateTimeFormatter.ofPattern("EEE", Locale.US)

    private fun range(
        start: String,
        end: String,
    ) = ProgramTime.range(
        LocalDateTime.parse(start),
        LocalDateTime.parse(end),
        { time.format(it) },
        { day.format(it) },
    )

    @Test
    fun `a same-day range stays time-only`() {
        assertEquals("6:00 PM – 7:15 PM", range("2026-12-13T18:00", "2026-12-13T19:15"))
    }

    @Test
    fun `a range that crosses midnight names both days`() {
        assertEquals("Sat 6:00 PM – Mon 6:00 PM", range("2026-12-12T18:00", "2026-12-14T18:00"))
    }

    @Test
    fun `a zero-length programme does not show the same time twice`() {
        assertEquals("6:00 PM", range("2026-12-13T18:00", "2026-12-13T18:00"))
    }

    @Test
    fun `short durations use hours and minutes`() {
        assertEquals("2h 4m", ProgramTime.shortDuration(Duration.ofMinutes(124)))
        assertEquals("30h 49m", ProgramTime.shortMinutes(1849))
        assertEquals("45m", ProgramTime.shortDuration(Duration.ofMinutes(45)))
        assertEquals("2h", ProgramTime.shortDuration(Duration.ofMinutes(120)))
        assertEquals("0m", ProgramTime.shortDuration(Duration.ofMinutes(-5)))
    }
}
