package com.github.damontecres.wholphin.ui.main

import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.HomeRowConfig
import com.github.damontecres.wholphin.ui.util.StringStringProvider
import com.github.damontecres.wholphin.util.HomeRowLoadingState
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.UserItemDataDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.util.UUID

/** Pins the Expressive home's content decisions: owned library first, live sport second, no repeats. */
class ExpressiveHomeModelTest {
    private val now = LocalDateTime.of(2026, 11, 16, 19, 0)

    private fun id(value: Int): UUID = UUID(0, value.toLong())

    private fun movie(value: Int, name: String = "Movie $value"): BaseItem =
        BaseItem(
            BaseItemDto(
                id = id(value),
                type = BaseItemKind.MOVIE,
                name = name,
                productionYear = 2020 + value,
            ),
        )

    private fun series(value: Int): BaseItem =
        BaseItem(
            BaseItemDto(
                id = id(1_000 + value),
                type = BaseItemKind.SERIES,
                name = "Series $value",
            ),
        )

    private fun episode(
        value: Int,
        series: Int,
        progress: Double = 35.0,
    ): BaseItem =
        BaseItem(
            BaseItemDto(
                id = id(value),
                type = BaseItemKind.EPISODE,
                name = "Episode $value",
                seriesId = id(series),
                seriesName = "Series $series",
                userData =
                    UserItemDataDto(
                        playbackPositionTicks = 0L,
                        playCount = 0,
                        isFavorite = false,
                        lastPlayedDate = null,
                        played = false,
                        key = "",
                        itemId = id(value),
                        playedPercentage = progress,
                    ),
            ),
        )

    private fun program(
        value: Int,
        sports: Boolean = true,
        start: LocalDateTime = now.minusMinutes(20),
        end: LocalDateTime = now.plusMinutes(40),
    ): BaseItem =
        BaseItem(
            BaseItemDto(
                id = id(value),
                type = BaseItemKind.PROGRAM,
                name = "Program $value",
                channelId = id(9_000 + value),
                isSports = sports,
                startDate = start,
                endDate = end,
            ),
        )

    private fun success(
        title: String,
        config: HomeRowConfig,
        items: List<BaseItem?>,
    ): HomeRowLoadingState.Success =
        HomeRowLoadingState.Success(
            title = StringStringProvider(title),
            items = items,
            viewOptions = config.viewOptions,
            rowType = config,
        )

    @Test
    fun `continue watching leads ahead of live and discovery-like rows`() {
        val resume = episode(1, series = 50)
        val nextUpSameShow = episode(2, series = 50, progress = 0.0)
        val otherShow = episode(3, series = 51, progress = 0.0)
        val live = program(10)
        val configs =
            listOf(
                HomeRowConfig.TvPrograms(),
                HomeRowConfig.ContinueWatchingCombined(),
                HomeRowConfig.RecentlyAdded(id(100)),
                HomeRowConfig.Favorite(BaseItemKind.MOVIE),
            )

        val model =
            buildExpressiveHome(
                homeRows =
                    listOf(
                        success("On now", configs[0], listOf(live)),
                        success("Continue", configs[1], listOf(resume, nextUpSameShow, otherShow)),
                        success("Recently added", configs[2], emptyList()),
                        success("Favorites", configs[3], emptyList()),
                    ),
                rowConfigs = configs,
                now = now,
            )

        assertEquals(ExpressiveHeroKind.CONTINUE, model.hero?.kind)
        assertEquals(resume.id, model.hero?.feedItem?.item?.id)
        val keepGoing = model.shelves.first() as ExpressiveHomeShelf.Curated
        assertEquals(ExpressiveShelfKind.KEEP_GOING, keepGoing.kind)
        assertEquals(listOf(otherShow.id), keepGoing.items.map { it.item.id })
        val liveShelf = model.shelves[1] as ExpressiveHomeShelf.Curated
        assertEquals(ExpressiveShelfKind.LIVE_SPORT, liveShelf.kind)
        assertEquals(listOf(live.id), liveShelf.items.map { it.item.id })
    }

    @Test
    fun `live shelf keeps only sports when any sports programme is live`() {
        val sport = program(1, sports = true)
        val news = program(2, sports = false)
        val upcoming = program(3, sports = true, start = now.plusMinutes(30), end = now.plusMinutes(90))
        val config = HomeRowConfig.TvPrograms()
        val model =
            buildExpressiveHome(
                homeRows = listOf(success("On now", config, listOf(sport, news, upcoming))),
                rowConfigs = listOf(config),
                now = now,
            )

        val liveShelf = model.shelves.single() as ExpressiveHomeShelf.Curated
        assertEquals(ExpressiveShelfKind.LIVE_SPORT, liveShelf.kind)
        assertEquals(listOf(sport.id), liveShelf.items.map { it.item.id })
    }

    @Test
    fun `new mixes recently added films and shows and library rows do not repeat them`() {
        val movies = (1..6).map { movie(it) }
        val showNew = series(2)
        val movieConfig = HomeRowConfig.RecentlyAdded(id(200))
        val showConfig = HomeRowConfig.RecentlyAdded(id(201))
        val model =
            buildExpressiveHome(
                homeRows =
                    listOf(
                        success("Movies", movieConfig, movies),
                        success("Shows", showConfig, listOf(showNew)),
                    ),
                rowConfigs = listOf(movieConfig, showConfig),
                now = now,
            )

        val newShelf = model.shelves.single { it is ExpressiveHomeShelf.Curated } as ExpressiveHomeShelf.Curated
        assertEquals(ExpressiveHeroKind.NEW, model.hero?.kind)
        assertEquals(movies.first().id, model.hero?.feedItem?.item?.id)
        assertEquals(ExpressiveShelfKind.NEW, newShelf.kind)
        assertEquals(
            listOf(movies[1].id, movies[2].id, movies[3].id, showNew.id),
            newShelf.items.map { it.item.id },
        )

        val movieLibrary = model.shelves.filterIsInstance<ExpressiveHomeShelf.Library>().single()
        assertEquals(0, movieLibrary.index)
        assertEquals(listOf(movies[4].id, movies[5].id), movieLibrary.items.map { it.item.id })
    }

    @Test
    fun `pending rows show a skeleton and a page with no rows and no work is empty`() {
        val pending = buildExpressiveHome(
            homeRows = listOf(HomeRowLoadingState.Pending(StringStringProvider("Movies"))),
            rowConfigs = listOf(HomeRowConfig.RecentlyAdded(id(1))),
            now = now,
        )
        assertTrue(pending.pending)
        assertFalse(pending.isEmpty)
        assertNull(pending.hero)

        val empty = buildExpressiveHome(emptyList(), emptyList(), now)
        assertFalse(empty.pending)
        assertTrue(empty.isEmpty)
        assertTrue(empty.shelves.isEmpty())
    }
}
