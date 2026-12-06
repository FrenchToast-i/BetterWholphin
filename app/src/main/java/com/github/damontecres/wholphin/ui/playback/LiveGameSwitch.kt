package com.github.damontecres.wholphin.ui.playback

import java.time.Duration
import java.time.LocalDateTime
import java.util.UUID

/**
 * One game that is on the air, in the shape the player's switcher needs.
 *
 * A sports tuner is a row of fixtures, so the card that is most useful while watching one is the
 * next game rather than the next programme: the title (the fixture), the channel carrying it and
 * the window it runs for. The guide's own [com.github.damontecres.wholphin.ui.detail.livetv.TvProgram]
 * carries a grid's worth of geometry; this is only what a strip of switches draws.
 */
data class LiveGame(
    val channelId: UUID,
    val title: String,
    val channelName: String?,
    val start: LocalDateTime,
    val end: LocalDateTime,
    val imageUrl: String? = null,
) {
    fun isLiveAt(now: LocalDateTime): Boolean = !start.isAfter(now) && now.isBefore(end)

    fun progressAt(now: LocalDateTime): Float {
        val total = Duration.between(start, end).toMillis().coerceAtLeast(1L)
        val elapsed = Duration.between(start, now).toMillis().coerceIn(0L, total)
        return elapsed.toFloat() / total.toFloat()
    }

    fun minutesLeftAt(now: LocalDateTime): Long =
        Duration.between(now, end).toMinutes().coerceAtLeast(0L)
}

/**
 * Which games the switcher offers, and where the D-pad should land.
 *
 * Switching has to be one press, not a page: a viewer flicking between four NFL games on a Sunday
 * is looking for the one that is close, and every extra stop costs them the play they were
 * watching. The rules here are pure so they can be tested without a tuner or a player.
 */
object LiveGameSwitch {
    /**
     * The games on the air at [now], earliest start first.
     *
     * A game that has not kicked off yet has no stream to switch to, and a finished one has
     * nothing left to watch, so the strip is only ever what can be tuned right now. The order is
     * the guide's, not the switcher's: a list that reshuffles around the current channel moves the
     * next card under the viewer's thumb after every switch.
     */
    fun onAir(
        games: List<LiveGame>,
        now: LocalDateTime,
    ): List<LiveGame> = games.filter { it.isLiveAt(now) }.sortedBy { it.start }

    /**
     * The strip with the channel on the screen in it.
     *
     * The audience for a sports tuner is watching a game that the guide does name as sport, but a
     * channel can be carrying a game the server did not categorise (an XMLTV feed without a
     * `<category>sports</category>`, or a pre-game show). Without this the one card that leads back
     * to what the viewer just left would be missing from the strip.
     */
    fun withCurrent(
        games: List<LiveGame>,
        current: LiveGame?,
    ): List<LiveGame> {
        if (current == null) return games
        if (games.any { it.channelId == current.channelId }) return games
        return listOf(current) + games
    }

    /**
     * The game one step from [channelId], wrapping around the ends.
     *
     * Wrapping is what makes a channel up/down flick through every game and arrive back where it
     * started instead of stopping at the last one.
     */
    fun neighbour(
        games: List<LiveGame>,
        channelId: UUID?,
        forward: Boolean,
    ): LiveGame? {
        if (games.size < 2) return null
        val index = games.indexOfFirst { it.channelId == channelId }
        val current = if (index >= 0) index else if (forward) -1 else 0
        val next =
            if (forward) {
                wrap(current + 1, games.size)
            } else {
                wrap(current - 1, games.size)
            }
        return games.getOrNull(next)?.takeIf { it.channelId != channelId }
    }

    /**
     * Where the strip should put focus when it opens: the next game.
     *
     * Opening the switcher and pressing select is then one switch, and the viewer never has to
     * step over the card for the channel they are already watching. The first focus is also the
     * first thing a held direction key walks from, so it has to be a card, not the current one.
     */
    fun startIndex(
        games: List<LiveGame>,
        channelId: UUID?,
    ): Int {
        if (games.isEmpty()) return 0
        val index = games.indexOfFirst { it.channelId == channelId }
        return if (index >= 0) wrap(index + 1, games.size) else 0
    }

    /** A positive modulo: `Int.mod` is easy to misread as a remainder, which goes negative here. */
    private fun wrap(
        index: Int,
        size: Int,
    ): Int = ((index % size) + size) % size
}
