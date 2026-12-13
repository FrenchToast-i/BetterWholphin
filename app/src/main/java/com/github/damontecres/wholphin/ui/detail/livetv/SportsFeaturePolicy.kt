package com.github.damontecres.wholphin.ui.detail.livetv

import java.time.Duration

/**
 * Which live game the Sports page should put in its feature card.
 *
 * A tuner can carry a 48-hour placeholder ("NFL GameDay") that started before every real fixture,
 * and guide order then makes the placeholder the page's lead while the games sit underneath it.
 * A real game is a bounded event: prefer a live programme that ends within a normal game window,
 * and among those prefer the one that started most recently. If there is no such programme, keep
 * the old answer rather than hiding sport the tuner really does carry.
 */
object SportsFeaturePolicy {
    private val MAX_LIVE_GAME = Duration.ofHours(6)

    fun pick(
        onNow: List<TvProgram>,
        later: List<TvProgram>,
    ): TvProgram? {
        val bounded =
            onNow.filter { program ->
                !program.isFake &&
                    program.end.isAfter(program.start) &&
                    Duration.between(program.start, program.end) <= MAX_LIVE_GAME
            }
        return bounded.maxByOrNull { it.start } ?: onNow.firstOrNull() ?: later.firstOrNull()
    }
}
