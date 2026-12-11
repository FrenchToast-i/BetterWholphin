package com.github.damontecres.wholphin.ui.theme

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * The Christmas mood, as numbers rather than pictures.
 *
 * The theme palette alone changes colours. These decide the page-level dress that makes the
 * season felt without a single new asset: snow drifting through the front panel, the greeting the
 * page says instead of nothing, how long until the tree comes down, and the holiday shelf that
 * gathers the winter films the library already owns.
 *
 * The schedule is a window, not a date, and it wraps the new year: the season runs from the first
 * of December to the sixth of January, which is Twelfth Night. A theme that only lasted to
 * December 25th would end the party on Christmas morning.
 */
object ChristmasMode {
    /** The month the season opens (December, 1-based, as `java.time.Month`). */
    const val START_MONTH = 12

    const val START_DAY = 1

    /** The month the season closes (January). */
    const val END_MONTH = 1

    const val END_DAY = 6

    /**
     * Whether [month] and [day] fall inside the season.
     *
     * Written as two closed ranges so the December-to-January wrap is the data, not a special
     * case: December 1st opens it and January 6th is the last day of it.
     */
    fun isSeason(
        month: Int,
        day: Int,
    ): Boolean =
        when (month) {
            START_MONTH -> day >= START_DAY
            END_MONTH -> day <= END_DAY
            else -> false
        }

    /**
     * Where the calendar stands in the season, or null outside it.
     *
     * The day of the season, counted from the first of December, is what lets the page say "9
     * sleeps to go" and stop saying it at midnight. January is counted onward rather than
     * restarted, so Twelfth Night is still the thirty-seventh day.
     */
    fun season(today: LocalDate): Season? {
        if (!isSeason(today.monthValue, today.dayOfMonth)) return null
        val days =
            when (today.monthValue) {
                START_MONTH -> today.dayOfMonth - START_DAY + 1
                END_MONTH -> 31 + today.dayOfMonth
                else -> return null
            }
        return Season(today.monthValue, today.dayOfMonth, days)
    }

    /** How many sleeps to Christmas morning, or null once it has gone. */
    fun sleepsToChristmas(
        month: Int,
        day: Int,
    ): Int? =
        when {
            month == 12 && day < 25 -> 25 - day
            month == 12 && day == 25 -> 0
            month == 1 -> 0
            else -> null
        }

    /** The days of the season left, counting today. Null outside it. */
    fun daysLeft(
        month: Int,
        day: Int,
    ): Int? {
        if (!isSeason(month, day)) return null
        return when (month) {
            END_MONTH -> END_DAY - day + 1
            else -> 31 - day + END_DAY + 1
        }
    }

    /** The days between two dates, for the shelf copy ("every Christmas film, 27 to go"). */
    fun sleepsBetween(
        today: LocalDate,
        target: LocalDate,
    ): Long = ChronoUnit.DAYS.between(today, target)

    /**
     * The greeting on the page, by what day it is.
     *
     * - The eve and the day itself are named, because those are the two days the viewer knows.
     * - New Year's Eve is its own night.
     * - Otherwise "Happy Holidays": a greeting that fits every household in the season, which is
     *   the one thing a shared television owes everybody watching it.
     */
    fun greeting(
        month: Int,
        day: Int,
    ): Greeting =
        when {
            // The season is Christmas, so the season test is the outer one.
            !isSeason(month, day) -> Greeting.None
            month == 12 && day == 24 -> Greeting.ChristmasEve
            month == 12 && day == 25 -> Greeting.ChristmasDay
            month == 12 && day == 31 -> Greeting.NewYearsEve
            month == 1 && day == 1 -> Greeting.NewYearsDay
            else -> Greeting.Season
        }

    /** Whether the holiday shelf has anything worth offering on this day. */
    fun wantsHolidayShelf(
        month: Int,
        day: Int,
    ): Boolean = isSeason(month, day)

    /** A position in the season: the date, the day counted from December 1st, and what is left. */
    data class Season(
        val month: Int,
        val day: Int,
        /** December 1st is day 1; January 6th is day 37. */
        val dayOfSeason: Int,
    ) {
        /** How many sleeps to Christmas morning; zero once it has come. */
        val sleepsToChristmas: Int? get() = ChristmasMode.sleepsToChristmas(month, day)

        /** The days of the season still to come, counting today. */
        val daysLeft: Int get() = ChristmasMode.daysLeft(month, day) ?: 0
    }

    enum class Greeting {
        None,
        Season,
        ChristmasEve,
        ChristmasDay,
        NewYearsEve,
        NewYearsDay,
    }
}
