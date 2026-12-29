package com.github.damontecres.wholphin.ui.multiview

import com.github.damontecres.wholphin.services.LiveSportsService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import java.time.LocalDateTime
import java.util.UUID

/**
 * The wall's selection rules: what fills it, what survives a return, and how one game changes.
 */
class SplitGamesPlannerTest {
    private val now = LocalDateTime.of(2026, 11, 22, 15, 0)

    private fun game(
        title: String,
        startHours: Long,
        endHours: Long,
        channel: UUID = UUID.randomUUID(),
        channelName: String = "Channel",
    ): LiveSportsService.SportsGame =
        LiveSportsService.SportsGame(
            programId = UUID.randomUUID(),
            channelId = channel,
            title = title,
            channelName = channelName,
            channelNumber = "1",
            start = now.plusHours(startHours),
            end = now.plusHours(endHours),
            imageUrl = null,
            channelImageUrl = null,
        )

    @Test
    fun `live games put real fixtures before filler and newest kickoff first`() {
        val filler = game("NFL GameDay", -21, 27)
        val early = game("Early game", -3, 2)
        val late = game("Late game", -1, 2)
        val upcoming = game("Later game", 1, 4)
        val finished = game("Done game", -4, -1)
        val live =
            SplitGamesPlanner.liveGames(
                listOf(filler, early, late, upcoming, finished),
                now,
            )
        assertEquals(listOf(late, early, filler), live)
    }

    @Test
    fun `live games break a start-time tie by title and keep one per channel`() {
        val channel = UUID.randomUUID()
        val olderOnSameChannel = game("First programme", -4, 2, channel)
        val newerOnSameChannel = game("Second programme", -2, 2, channel)
        val a = game("A game", -2, 2)
        val b = game("B game", -2, 2)
        val live =
            SplitGamesPlanner.liveGames(
                listOf(olderOnSameChannel, b, newerOnSameChannel, a),
                now,
            )
        assertEquals(3, live.size)
        assertEquals(listOf("A game", "B game", "Second programme"), live.map { it.title })
    }

    @Test
    fun `initial wall skips a second channel carrying the same fixture and caps at four`() {
        val live =
            listOf(
                game("Chiefs at Bills", -1, 2),
                game(" chiefs   AT bills ", -1, 2),
                game("Jets at Pats", -1, 2),
                game("Knicks at Heat", -1, 2),
                game("Lakers at Suns", -1, 2),
                game("Bruins at Rangers", -1, 2),
            )
        val wall = SplitGamesPlanner.initialWall(live)
        assertEquals(4, wall.size)
        assertEquals(4, wall.map { it.channelId }.distinct().size)
        assertEquals(1, wall.count { it.title.lowercase().contains("chiefs") })
        assertEquals(
            listOf("Chiefs at Bills", "Jets at Pats", "Knicks at Heat", "Lakers at Suns"),
            wall.map { it.title },
        )
        assertEquals(2, SplitGamesPlanner.initialWall(live, limit = 2).size)
        assertEquals(emptyList<LiveSportsService.SportsGame>(), SplitGamesPlanner.initialWall(live, limit = 0))
    }

    @Test
    fun `initial wall pads with a duplicate fixture only after every distinct game has a tile`() {
        val chiefsOne = game("Chiefs at Bills", -1, 2)
        val chiefsTwo = game("Chiefs at Bills", -1, 2)
        val other = game("Jets at Pats", -1, 2)
        val wall = SplitGamesPlanner.initialWall(listOf(chiefsOne, chiefsTwo, other), limit = 4)
        assertEquals(listOf(chiefsOne, other, chiefsTwo), wall)
        assertEquals(
            listOf(chiefsOne, other),
            SplitGamesPlanner.initialWall(listOf(chiefsOne, chiefsTwo, other), limit = 2),
        )
    }

    @Test
    fun `restore wall keeps remembered order drops stale channels and fills holes`() {
        val a = game("A game", -1, 2)
        val b = game("B game", -1, 2)
        val c = game("C game", -1, 2)
        val d = game("D game", -1, 2)
        val live = listOf(a, b, c, d)
        val restored =
            SplitGamesPlanner.restoreWall(
                rememberedChannelIds = listOf(c.channelId, UUID.randomUUID(), a.channelId, c.channelId),
                live = live,
                limit = 3,
            )
        assertEquals(listOf(c, a, b), restored)
    }

    @Test
    fun `restore wall keeps explicit picks and skips duplicate fixtures when filling`() {
        val chiefsOne = game("Chiefs at Bills", -1, 2)
        val chiefsTwo = game("Chiefs at Bills", -1, 2)
        val other = game("Jets at Pats", -1, 2)
        val extra = game("Bruins at Rangers", -1, 2)
        val live = listOf(chiefsOne, chiefsTwo, other, extra)
        val restored =
            SplitGamesPlanner.restoreWall(
                rememberedChannelIds = listOf(chiefsOne.channelId),
                live = live,
                limit = 2,
            )
        assertEquals(listOf(chiefsOne, other), restored)
        assertEquals(
            listOf(chiefsOne, other, extra),
            SplitGamesPlanner.restoreWall(emptyList(), live, limit = 3),
        )
    }

    @Test
    fun `swap replaces the slot when the new game is not on the wall`() {
        val a = game("A game", -1, 2)
        val b = game("B game", -1, 2)
        val c = game("C game", -1, 2)
        val d = game("D game", -1, 2)
        val current = listOf(a, b, c)
        assertEquals(
            listOf(a, d, c),
            SplitGamesPlanner.swap(current, slotChannelId = b.channelId, newGame = d),
        )
    }

    @Test
    fun `swap exchanges the two tiles when the new game is already on the wall`() {
        val a = game("A game", -1, 2)
        val b = game("B game", -1, 2)
        val c = game("C game", -1, 2)
        val current = listOf(a, b, c)
        assertEquals(
            listOf(c, b, a),
            SplitGamesPlanner.swap(current, slotChannelId = a.channelId, newGame = c),
        )
    }

    @Test
    fun `swap does nothing for the same or a missing slot`() {
        val a = game("A game", -1, 2)
        val b = game("B game", -1, 2)
        val current = listOf(a, b)
        assertSame(
            current,
            SplitGamesPlanner.swap(current, slotChannelId = a.channelId, newGame = a),
        )
        assertSame(
            current,
            SplitGamesPlanner.swap(current, slotChannelId = UUID.randomUUID(), newGame = game("C", -1, 2)),
        )
    }

    @Test
    fun `picked wall keeps the viewer's order skips missing channels and caps the list`() {
        val a = game("A game", -1, 2)
        val b = game("B game", -1, 2)
        val c = game("C game", -1, 2)
        val live = listOf(a, b, c)
        val picked =
            SplitGamesPlanner.pickedWall(
                pickedChannelIds =
                    listOf(
                        c.channelId,
                        UUID.randomUUID(),
                        a.channelId,
                        c.channelId,
                        b.channelId,
                    ),
                live = live,
            )
        assertEquals(listOf(c, a, b), picked)
        assertEquals(
            listOf(c, a),
            SplitGamesPlanner.pickedWall(listOf(c.channelId, a.channelId, b.channelId), live, limit = 2),
        )
        assertEquals(emptyList<LiveSportsService.SportsGame>(), SplitGamesPlanner.pickedWall(listOf(a.channelId), live, limit = 0))
        assertEquals(emptyList<LiveSportsService.SportsGame>(), SplitGamesPlanner.pickedWall(emptyList(), live))
    }

    @Test
    fun `wall modes set how many live games they pick`() {
        assertEquals(12, SplitGamesPlanner.WallMode.ONE_TO_TWO.capacity)
        assertEquals(4, SplitGamesPlanner.WallMode.TWO_BY_TWO.capacity)
        assertEquals(9, SplitGamesPlanner.WallMode.THREE_BY_THREE.capacity)
    }

    @Test
    fun `layout fits the number of live pictures`() {
        assertEquals(SplitGamesPlanner.WallLayout.SINGLE, SplitGamesPlanner.layoutFor(0))
        assertEquals(SplitGamesPlanner.WallLayout.SINGLE, SplitGamesPlanner.layoutFor(1))
        assertEquals(SplitGamesPlanner.WallLayout.SIDE_BY_SIDE, SplitGamesPlanner.layoutFor(2))
        assertEquals(SplitGamesPlanner.WallLayout.FEATURE_LEFT, SplitGamesPlanner.layoutFor(3))
        assertEquals(SplitGamesPlanner.WallLayout.GRID, SplitGamesPlanner.layoutFor(4))
        assertEquals(SplitGamesPlanner.WallLayout.GRID, SplitGamesPlanner.layoutFor(5))
    }
}
