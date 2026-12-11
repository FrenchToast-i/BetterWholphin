package com.github.damontecres.wholphin.services

import java.time.LocalTime

/**
 * Whether the thing the viewer is about to play will end before the evening does.
 *
 * This is the answer the app never gave: the player knows the runtime and the position, the app
 * knows the bedtime, and nobody put the two together. A pill over the play button that says "Ends
 * at 11:05 · before bed" turns an anxious guess into a fact, and "20m over · until 11:50" is the
 * one line that stops a viewer starting a film they will abandon.
 *
 * Pure and unit tested: the interesting part is the midnight wrap and the case where there is no
 * bedtime at all, not where the text sits.
 */
object FinishLinePlanner {
    /** How close to bedtime still counts as "before bed". */
    const val COMFORT_MINUTES = 5

    /** Past this overrun the line stops being advice and becomes a warning in the accent. */
    const val WARNING_MINUTES = 30

    enum class Verdict {
        /** The title ends with time to spare. */
        FITS,

        /** The title ends at, or a few minutes past, the bedtime. */
        TIGHT,

        /** The title runs well past the bedtime. */
        OVERRUN,

        /** There is nothing to compare: no bedtime, no runtime, or the title is already over. */
        UNKNOWN,
    }

    data class Finish(
        val verdict: Verdict,
        /** Minutes from the bedtime to the end: negative when the title ends early. */
        val overByMinutes: Int,
    ) {
        val known: Boolean get() = verdict != Verdict.UNKNOWN
    }

    /**
     * The verdict for a title that starts [startMinutes] after midnight today and lasts
     * [remainingMinutes].
     *
     * Both are minutes in a local day, so a film that crosses midnight needs no date: the
     * bedtime's own midnight wrap is handled by comparing in a 24-hour modular arithmetic, which
     * is what makes 11:30 PM to 00:40 AM a 70-minute gap rather than a 22-hour one.
     */
    fun finish(
        startMinutes: Int,
        remainingMinutes: Int?,
        bedtimeMinutes: Int?,
    ): Finish {
        if (remainingMinutes == null || remainingMinutes <= 0 || bedtimeMinutes == null) {
            return Finish(Verdict.UNKNOWN, 0)
        }
        val end = (startMinutes + remainingMinutes) % MINUTES_PER_DAY
        val over = modularDifference(end, bedtimeMinutes)
        return when {
            over <= -COMFORT_MINUTES -> Finish(Verdict.FITS, over)
            over <= 0 -> Finish(Verdict.TIGHT, over)
            over >= WARNING_MINUTES -> Finish(Verdict.OVERRUN, over)
            else -> Finish(Verdict.TIGHT, over)
        }
    }

    /** The static half, for tests and for the pill's colour. */
    fun finish(
        now: LocalTime,
        remaining: Long,
        bedtimeMinutes: Int?,
    ): Finish =
        finish(
            startMinutes = now.hour * 60 + now.minute,
            remainingMinutes = remaining.toInt().takeIf { it > 0 },
            bedtimeMinutes = bedtimeMinutes,
        )

    /**
     * Minutes from the bedtime to the end, in `-720..720`.
     *
     * Signed so the same function answers both questions. A bedtime past midnight is stored as
     * a value above 1440 (see [com.github.damontecres.wholphin.preferences.AppPreference.BEDTIME_OPTIONS]),
     * so it is folded into the day first; a positive difference over half a day is the wrap.
     */
    internal fun modularDifference(
        endMinutes: Int,
        bedtimeMinutes: Int,
    ): Int {
        val bedtime = ((bedtimeMinutes % MINUTES_PER_DAY) + MINUTES_PER_DAY) % MINUTES_PER_DAY
        var difference = endMinutes - bedtime
        if (difference > MINUTES_PER_DAY / 2) difference -= MINUTES_PER_DAY
        if (difference < -MINUTES_PER_DAY / 2) difference += MINUTES_PER_DAY
        return difference
    }

    const val MINUTES_PER_DAY = 24 * 60
}
