package com.github.damontecres.wholphin.ui.multiview

import com.github.damontecres.wholphin.services.LiveSportsService
import java.time.LocalDateTime
import java.util.Locale
import java.util.UUID

/**
 * The choices behind the split games wall, kept pure and unit tested.
 *
 * The wall itself is only a grid of players; what makes it feel right is which games reach the
 * grid and what happens when one of them is changed. A tuner publishes filler beside real
 * fixtures, a fixture can be simulcast on two channels, and a remembered choice can end while
 * the viewer is away. These rules answer all three without a ViewModel or a player.
 */
object SplitGamesPlanner {
    /**
     * The three wall views chosen on the Sports page. [capacity] is how many live games the view
     * may pick: the carousel keeps the next games ready to scroll through, while the grids cap
     * their tiles so the screen never runs more players than it can show.
     */
    enum class WallMode(val capacity: Int) {
        ONE_TO_TWO(12),
        TWO_BY_TWO(4),
        THREE_BY_THREE(9),
    }

    /** Most games a viewer can check for the horizontal view's picked list. */
    const val HORIZONTAL_PICK_LIMIT = 10

    /**
     * The horizontal view's picked list, in the viewer's own order.
     *
     * Unlike [restoreWall], this never fills empty slots from the live pool: the viewer chose
     * exactly these games, so the carousel shows those (skipping ones whose game has ended).
     */
    fun pickedWall(
        pickedChannelIds: List<UUID>,
        live: List<LiveSportsService.SportsGame>,
        limit: Int = HORIZONTAL_PICK_LIMIT,
    ): List<LiveSportsService.SportsGame> {
        val cap = limit.coerceAtLeast(0)
        if (cap == 0) return emptyList()
        val byChannel = live.associateBy { it.channelId }
        val chosen = mutableListOf<LiveSportsService.SportsGame>()
        val seen = mutableSetOf<UUID>()
        for (channelId in pickedChannelIds) {
            if (chosen.size >= cap) break
            if (!seen.add(channelId)) continue
            byChannel[channelId]?.let { chosen += it }
        }
        return chosen
    }

    /**
     * Every game that is on air now, best candidates first.
     *
     * Real fixtures come before multi-hour filler, and within each group the most recent kickoff
     * leads so the focused tile is the game that just started. One programme per channel is kept.
     * The list is the pool for both the auto-filled wall and the change-game picker.
     */
    fun liveGames(
        games: List<LiveSportsService.SportsGame>,
        now: LocalDateTime,
    ): List<LiveSportsService.SportsGame> =
        games
            .filter { it.isLiveAt(now) }
            .sortedWith(
                compareBy<LiveSportsService.SportsGame> { it.isPlaceholder }
                    .thenByDescending { it.start }
                    .thenBy { it.title.lowercase(Locale.ROOT) }
                    .thenBy { it.channelId.toString() },
            ).distinctBy { it.channelId }

    /**
     * The default wall: up to [limit] live games, preferring one channel per fixture. A second
     * channel with the same game only pads the wall after every distinct fixture has a tile,
     * because a wall with fewer pictures is better than a wall that repeats one game.
     */
    fun initialWall(
        live: List<LiveSportsService.SportsGame>,
        limit: Int = 4,
    ): List<LiveSportsService.SportsGame> {
        val cap = limit.coerceAtLeast(0)
        if (cap == 0) return emptyList()
        val chosen = mutableListOf<LiveSportsService.SportsGame>()
        val channels = mutableSetOf<UUID>()
        val fixtures = mutableSetOf<String>()
        for (game in live) {
            if (chosen.size >= cap) break
            if (game.channelId in channels) continue
            if (!fixtures.add(fixtureKey(game))) continue
            channels += game.channelId
            chosen += game
        }
        if (chosen.size < cap) {
            for (game in live) {
                if (chosen.size >= cap) break
                if (!channels.add(game.channelId)) continue
                chosen += game
            }
        }
        return chosen
    }

    /**
     * Rebuilds the viewer's wall after returning from fullscreen or the home screen.
     *
     * Remembered games that are still live keep their slots and order, so a tile the viewer
     * deliberately changed does not silently revert. Games that have ended are dropped and the
     * empty slots are filled from the rest of the live pool.
     */
    fun restoreWall(
        rememberedChannelIds: List<UUID>,
        live: List<LiveSportsService.SportsGame>,
        limit: Int = 4,
    ): List<LiveSportsService.SportsGame> {
        val cap = limit.coerceAtLeast(0)
        if (cap == 0) return emptyList()
        val byChannel = live.associateBy { it.channelId }
        val chosen = mutableListOf<LiveSportsService.SportsGame>()
        val channels = mutableSetOf<UUID>()
        val fixtures = mutableSetOf<String>()
        for (channelId in rememberedChannelIds) {
            if (chosen.size >= cap) break
            if (!channels.add(channelId)) continue
            val game = byChannel[channelId] ?: continue
            chosen += game
            fixtures += fixtureKey(game)
        }
        for (game in live) {
            if (chosen.size >= cap) break
            if (game.channelId in channels) continue
            if (!fixtures.add(fixtureKey(game))) continue
            channels += game.channelId
            chosen += game
        }
        if (chosen.size < cap) {
            for (game in live) {
                if (chosen.size >= cap) break
                if (!channels.add(game.channelId)) continue
                chosen += game
            }
        }
        return chosen
    }

    /**
     * Puts [newGame] in the slot currently showing [slotChannelId].
     *
     * If the picked game is already on another tile the two exchange places, so a pick never
     * puts the same channel on two tiles and never drops a game the viewer still wants. Neither
     * channel present is a no-op, which makes a stale pick harmless.
     */
    fun swap(
        current: List<LiveSportsService.SportsGame>,
        slotChannelId: UUID,
        newGame: LiveSportsService.SportsGame,
    ): List<LiveSportsService.SportsGame> {
        val slotIndex = current.indexOfFirst { it.channelId == slotChannelId }
        if (slotIndex < 0) return current
        if (newGame.channelId == slotChannelId) return current
        val existingIndex = current.indexOfFirst { it.channelId == newGame.channelId }
        return current.toMutableList().apply {
            this[slotIndex] = newGame
            if (existingIndex >= 0) {
                this[existingIndex] = current[slotIndex]
            }
        }
    }

    /** How many live pictures the grid can show and how to arrange them. */
    enum class WallLayout { SINGLE, SIDE_BY_SIDE, FEATURE_LEFT, GRID }

    /**
     * Two games split the screen in half, three give the first game the large left tile and
     * stack the other two beside it, and four form the classic 2×2 grid. No arrangement leaves
     * an empty quadrant.
     */
    fun layoutFor(tileCount: Int): WallLayout =
        when {
            tileCount <= 1 -> WallLayout.SINGLE
            tileCount == 2 -> WallLayout.SIDE_BY_SIDE
            tileCount == 3 -> WallLayout.FEATURE_LEFT
            else -> WallLayout.GRID
        }

    private fun fixtureKey(game: LiveSportsService.SportsGame): String {
        val title =
            game.title
                .trim()
                .lowercase(Locale.ROOT)
                .replace(Regex("\\s+"), " ")
        return "$title|${game.start.toLocalDate()}"
    }
}
