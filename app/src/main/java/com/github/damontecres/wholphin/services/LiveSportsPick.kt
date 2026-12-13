package com.github.damontecres.wholphin.services

import java.time.LocalDateTime

/**
 * Which game the one-press button offers.
 *
 * Kept pure and tested because the choice is the feature: a sports tuner publishes 48-hour filler
 * programmes ("NFL GameDay") beside the real fixtures, and picking the first live row hands the
 * viewer a placeholder. Live games win, in-bounds games win over filler, and a late kickoff wins
 * over the game that has been on since morning.
 */
object LiveSportsPick {
    /** The game worth one press now: live first, otherwise the next kickoff. */
    fun spotlight(
        games: List<LiveSportsService.SportsGame>,
        now: LocalDateTime,
    ): LiveSportsService.SportsGame? {
        val live = games.filter { it.isLiveAt(now) }
        val real = live.filterNot { it.isPlaceholder }
        return real.maxByOrNull { it.start }
            ?: live.maxByOrNull { it.start }
            ?: next(games, now)
    }

    /** The next kickoff after [now], earliest first. */
    fun next(
        games: List<LiveSportsService.SportsGame>,
        now: LocalDateTime,
    ): LiveSportsService.SportsGame? =
        games
            .filter { it.start.isAfter(now) }
            .minByOrNull { it.start }

    /** Live games the wall can show, real ones first and never more than [limit]. */
    fun wall(
        games: List<LiveSportsService.SportsGame>,
        now: LocalDateTime,
        limit: Int = 4,
    ): List<LiveSportsService.SportsGame> {
        val live = games.filter { it.isLiveAt(now) }
        return (live.filterNot { it.isPlaceholder } + live.filter { it.isPlaceholder })
            .distinctBy { it.channelId }
            .take(limit.coerceIn(1, 4))
    }

    /** True when the game at [game] has just started (or starts within [minutes]). */
    fun startingSoon(
        game: LiveSportsService.SportsGame,
        now: LocalDateTime,
        minutes: Long = 15,
    ): Boolean {
        val untilStart = java.time.Duration.between(now, game.start)
        return !untilStart.isNegative && untilStart <= java.time.Duration.ofMinutes(minutes)
    }
}
