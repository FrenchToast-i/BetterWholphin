package com.github.damontecres.wholphin.ui.theme

/**
 * The Christmas mood, as numbers rather than pictures.
 *
 * The theme palette alone changes colours. These decide the page-level dress that makes the
 * season felt without a single new asset: snow drifting over the home header, the greeting the
 * hero says instead of a genre line, and the holiday shelf that gathers the winter films the
 * library already owns.
 *
 * The schedule is a window, not a date, and it wraps the new year: the season runs from the first
 * of December to the sixth of January, which is Twelfth Night. A theme that only lasted to
 * December 25th would end the party on Christmas morning.
 *
 * No rule here folds cards into advent calendars, makes the snow collect, or plays a jingle.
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
     * The greeting on the hero, by what day it is.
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

    enum class Greeting {
        None,
        Season,
        ChristmasEve,
        ChristmasDay,
        NewYearsEve,
        NewYearsDay,
    }
}
