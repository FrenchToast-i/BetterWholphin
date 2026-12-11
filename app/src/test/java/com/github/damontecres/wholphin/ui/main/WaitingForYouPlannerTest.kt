package com.github.damontecres.wholphin.ui.main

import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.HomeRowConfig
import com.github.damontecres.wholphin.ui.data.RowColumn
import com.github.damontecres.wholphin.ui.util.StringStringProvider
import com.github.damontecres.wholphin.util.HomeRowLoadingState
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

/**
 * The "waiting for you" lead is only right at one moment, so these tests pin the moment: nothing
 * is mid-watch, and more than one show has an episode sitting in the library.
 */
class WaitingForYouPlannerTest {
    private fun id(value: Int): UUID = UUID(0, value.toLong())

    private fun series(value: Int): BaseItem =
        BaseItem(BaseItemDto(id = id(value), type = BaseItemKind.SERIES, name = "Show $value"))

    private fun episode(
        value: Int,
        series: Int,
        name: String = "Episode $value",
    ): BaseItem =
        BaseItem(
            BaseItemDto(
                id = id(value),
                type = BaseItemKind.EPISODE,
                name = name,
                seriesId = id(series),
                seriesName = "Show $series",
            ),
        )

    private fun nextUp(vararg items: BaseItem?): WaitingForYouPlanner.NextUpItem? =
        WaitingForYouPlanner
            .nextUpItems(listOf(row(HomeRowConfig.NextUp(), items.toList())))
            .singleOrNull()

    private fun row(
        config: HomeRowConfig,
        items: List<BaseItem?>,
    ): HomeRowLoadingState.Success =
        HomeRowLoadingState.Success(
            title = StringStringProvider("row"),
            items = items,
            viewOptions = config.viewOptions,
            rowType = config,
        )

    @Test
    fun `two waiting shows lead the page when nothing is mid-watch`() {
        val shows =
            WaitingForYouPlanner.plan(
                watchRows = listOf(emptyList()),
                nextUp = listOfNotNull(nextUp(episode(1, series = 10)), nextUp(episode(2, series = 20))),
            )

        assertEquals(listOf("Show 10", "Show 20"), shows.map { it.title })
        assertEquals(listOf("Episode 1", "Episode 2"), shows.map { it.episode })
    }

    @Test
    fun `a show mid-watch keeps the resume lead`() {
        val shows =
            WaitingForYouPlanner.plan(
                watchRows = listOf(listOf(episode(9, series = 30))),
                nextUp = listOfNotNull(nextUp(episode(1, series = 10)), nextUp(episode(2, series = 20))),
            )

        assertTrue(shows.isEmpty())
    }

    @Test
    fun `one waiting show is keep going, not a choice`() {
        val shows =
            WaitingForYouPlanner.plan(
                watchRows = listOf(emptyList()),
                nextUp = listOfNotNull(nextUp(episode(1, series = 10))),
            )

        assertTrue(shows.isEmpty())
    }

    @Test
    fun `a row that has not loaded is not an empty answer`() {
        val shows =
            WaitingForYouPlanner.plan(
                watchRows = emptyList(),
                nextUp = listOfNotNull(nextUp(episode(1, series = 10)), nextUp(episode(2, series = 20))),
            )

        assertTrue(shows.isEmpty())
    }

    @Test
    fun `a series is named once however many episodes the row returned`() {
        val shows =
            WaitingForYouPlanner.plan(
                watchRows = listOf(emptyList()),
                nextUp =
                    listOfNotNull(
                        nextUp(episode(1, series = 10)),
                        nextUp(episode(2, series = 10)),
                        nextUp(episode(3, series = 20)),
                        nextUp(episode(4, series = 20)),
                    ),
            )

        assertEquals(listOf(id(10), id(20)), shows.map { it.seriesId })
    }

    @Test
    fun `at most three buttons are offered`() {
        val shows =
            WaitingForYouPlanner.plan(
                watchRows = listOf(emptyList()),
                nextUp = (1..5).mapNotNull { nextUp(episode(it, series = it * 10)) },
            )

        assertEquals(WaitingForYouPlanner.MAX_SHOWS, shows.size)
    }

    @Test
    fun `only the Next Up row feeds the offer`() {
        val rows =
            listOf(
                row(HomeRowConfig.ContinueWatchingCombined(), listOf(episode(1, series = 10))),
                row(HomeRowConfig.RecentlyAdded(id(100)), listOf(episode(2, series = 20))),
                row(HomeRowConfig.NextUp(), listOf(episode(3, series = 30), episode(4, series = 40))),
            )

        val items = WaitingForYouPlanner.nextUpItems(rows)

        assertEquals(listOf(id(30), id(40)), items.map { it.item.data.seriesId })
        assertEquals(listOf(RowColumn(2, 0), RowColumn(2, 1)), items.map { it.position })
    }

    @Test
    fun `a series answered by Next Up still shows its name`() {
        val shows =
            WaitingForYouPlanner.plan(
                watchRows = listOf(emptyList()),
                nextUp = listOfNotNull(nextUp(episode(1, series = 10)), nextUp(episode(2, series = 20))),
            )

        assertEquals(listOf("Show 10", "Show 20"), shows.map { it.title })
    }

    @Test
    fun `a next up answer that is not a series still gets a button`() {
        val shows =
            WaitingForYouPlanner.plan(
                watchRows = listOf(emptyList()),
                nextUp =
                    listOfNotNull(
                        nextUp(episode(1, series = 10)),
                        nextUp(
                            BaseItem(
                                BaseItemDto(id = id(2), type = BaseItemKind.SERIES, name = "Show 20"),
                            ),
                        ),
                    ),
            )

        assertEquals(listOf(id(10), null), shows.map { it.seriesId })
    }
}
