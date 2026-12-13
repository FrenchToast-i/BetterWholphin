package com.github.damontecres.wholphin.ui.util

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Time copy for a live programme.
 *
 * A tuner can carry a programme that crosses midnight (a film, an overnight game, or a
 * placeholder), and a time-only range then reads as a zero-length programme: "6:00 PM – 6:00 PM".
 * The date is only shown when the two ends are on different days, so ordinary listings stay short.
 */
object ProgramTime {
    fun range(
        start: LocalDateTime,
        end: LocalDateTime,
        formatTime: (LocalDateTime) -> String,
        formatDay: (LocalDate) -> String,
    ): String {
        if (!end.isAfter(start)) return formatTime(start)
        return if (start.toLocalDate() == end.toLocalDate()) {
            "${formatTime(start)} – ${formatTime(end)}"
        } else {
            "${formatDay(start.toLocalDate())} ${formatTime(start)} – " +
                "${formatDay(end.toLocalDate())} ${formatTime(end)}"
        }
    }

    /**
     * A duration as hours and minutes, for a label that has room for two units.
     *
     * Minutes alone turn a 48-hour placeholder into "1849m left"; a 124-minute game is easier to
     * read as "2h 4m".
     */
    fun shortDuration(duration: Duration): String {
        val totalMinutes = duration.toMinutes().coerceAtLeast(0)
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return when {
            hours > 0 && minutes > 0 -> "${hours}h ${minutes}m"
            hours > 0 -> "${hours}h"
            else -> "${minutes}m"
        }
    }

    fun shortMinutes(minutes: Long): String = shortDuration(Duration.ofMinutes(minutes.coerceAtLeast(0)))
}
