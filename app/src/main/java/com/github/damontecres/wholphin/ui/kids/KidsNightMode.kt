package com.github.damontecres.wholphin.ui.kids

import java.time.LocalDateTime

/**
 * The Kids page after bedtime.
 *
 * A children's app is used at two different times of day. At four in the afternoon a child wants
 * the show they already love and a rail of anything new; at half past seven that same child is one
 * episode away from a fight over the remote. The page does not change shape for that — the same
 * shelf, the same hero — but it stops leading with the longest thing on it.
 *
 * The rule is the running time of the videos the catalog publishes, not a curated list: a show is
 * calm when its typical episode is under [CALM_EPISODE_SECONDS]. That is a fact about the show
 * that PBS reports, so it follows the catalog instead of going stale in a table in this file.
 *
 * [isNightMode] is the only clock in here. Everything else is a pure function of its arguments, so
 * the ordering can be tested without waiting until evening.
 */
object KidsNightMode {
    /** Local time the page starts leading with calmer shows. */
    const val CUTOFF_HOUR = 19

    const val CUTOFF_MINUTE = 30

    /** A typical episode under this is a calm show. Twenty minutes. */
    const val CALM_EPISODE_SECONDS = 20 * 60

    /** How many recent videos [averageSeconds] looks at. */
    const val SAMPLE = 6

    /** Whether [now] is at or after the cutoff. */
    fun isNightMode(now: LocalDateTime): Boolean {
        val minutes = now.hour * 60 + now.minute
        return minutes >= CUTOFF_HOUR * 60 + CUTOFF_MINUTE
    }

    /**
     * The typical length of a show's episodes, in seconds, or null when nothing published a length.
     *
     * The middle value rather than the mean: a show that posts one long special among six short
     * episodes is still a short show, and an average would drag it over the line. A median ignores
     * that one special.
     */
    fun averageSeconds(durations: List<Int?>): Int? {
        val known = durations.filterNotNull().filter { it > 0 }.sorted().takeLast(SAMPLE)
        if (known.isEmpty()) return null
        val middle = known.size / 2
        return if (known.size % 2 == 1) known[middle] else (known[middle - 1] + known[middle]) / 2
    }

    /** Whether a show with these episode lengths is a calm one. Unknown lengths are not calm. */
    fun isCalm(durations: List<Int?>): Boolean = (averageSeconds(durations) ?: Int.MAX_VALUE) < CALM_EPISODE_SECONDS

    /**
     * The order the shelf should be drawn in at [now].
     *
     * Calm shows first in the evening, in the site's own order inside each half — the page is a
     * shelf, and a shelf that reshuffles every evening teaches a child where nothing is. Outside
     * the evening the order is unchanged.
     */
    fun <T> order(
        shows: List<T>,
        durationsOf: (T) -> List<Int?>,
        now: LocalDateTime,
    ): List<T> {
        if (!isNightMode(now)) return shows
        val (calm, rest) = shows.partition { isCalm(durationsOf(it)) }
        return calm + rest
    }

    /**
     * The hero rotation at [now].
     *
     * The hero is the one thing a child presses without looking, so in the evening it should be a
     * calm show too. When nothing is calm — a Sunday afternoon catalogue of long films — the whole
     * list stays in place rather than leaving the hero empty.
     */
    fun <T> featured(
        featured: List<T>,
        durationsOf: (T) -> List<Int?>,
        now: LocalDateTime,
    ): List<T> = order(featured, durationsOf, now)
}
