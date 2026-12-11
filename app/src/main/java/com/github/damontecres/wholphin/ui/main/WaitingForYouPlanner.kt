package com.github.damontecres.wholphin.ui.main

import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.HomeRowConfig
import com.github.damontecres.wholphin.ui.data.RowColumn
import com.github.damontecres.wholphin.util.HomeRowLoadingState
import org.jellyfin.sdk.model.api.BaseItemKind
import java.util.UUID

/**
 * "Waiting for you": the shows whose next episode is already in the library.
 *
 * When nothing is mid-watch, the home page used to lead with whatever was added most recently. That
 * is the one moment the honest answer is different: the viewer is not inside anything, and the
 * shows they were part-way through have an episode sitting there unwatched. Recommending a new
 * title at that point asks them to start something instead of to carry on.
 *
 * Two conditions gate it, and both matter:
 *
 * - No Continue Watching / Next Up row may hold anything. If something is mid-watch, the resume
 *   lead is already the right lead, and this would be a second question above it. A row that has
 *   not loaded is not passed here at all: loading means "we do not know yet", which is not the
 *   same as an empty answer.
 * - At least [MIN_SHOWS] distinct series must be waiting. One show waiting is a resume in all but
 *   name and is better said by Keep Going; the offer here is a choice, so it needs a few.
 *
 * The planner is pure so the rule can be tested: what a viewer notices is the page saying "shows
 * have new episodes" at the wrong moment.
 */
object WaitingForYouPlanner {
    /** Below this the page keeps its normal lead: one show is not a choice. */
    const val MIN_SHOWS = 2

    /** At most this many buttons, so the row fits one line of a 204dp lead. */
    const val MAX_SHOWS = 3

    /**
     * Choose the shows to offer.
     *
     * @param watchRows the Continue Watching / Next Up rows that have loaded, with their items.
     * @param nextUp the episodes the Next Up row returned, in page order.
     * @return the shows to offer, or an empty list when the page should lead as it always has.
     */
    fun plan(
        watchRows: List<List<BaseItem?>>,
        nextUp: List<NextUpItem>,
    ): List<WaitingShow> {
        if (watchRows.isEmpty() || watchRows.any { row -> row.any { it != null } }) return emptyList()
        if (nextUp.size < MIN_SHOWS) return emptyList()
        // Two episodes of one series are one show: the button names the show, not the episode.
        return nextUp
            .distinctBy { it.item.data.seriesId ?: it.item.data.id }
            .take(MAX_SHOWS)
            .map { it.asWaitingShow() }
    }

    /** An episode the Next Up row returned, and where the page found it. */
    data class NextUpItem(
        val item: BaseItem,
        val position: RowColumn,
    )

    /** One show with an episode waiting, and the episode a button would start. */
    data class WaitingShow(
        /** Null for a title that is not a series; it still gets a button, it just cannot be merged. */
        val seriesId: UUID?,
        val title: String,
        val episode: String?,
        val item: BaseItem,
        val position: RowColumn,
    )

    /** Whether a configured home row is the Next Up row. */
    fun isNextUpRow(row: HomeRowLoadingState): Boolean =
        (row as? HomeRowLoadingState.Success)?.rowType is HomeRowConfig.NextUp

    /**
     * The Next Up row's items, as the planner wants them.
     *
     * Next Up can answer with the series itself or with its next episode; both name the show the
     * same way, and both play from the Play button without a detour through the detail page
     * (`Destination.Playback(seriesId)` already starts the next unwatched episode).
     */
    fun nextUpItems(rows: List<HomeRowLoadingState>): List<NextUpItem> =
        rows
            .withIndex()
            .filter { (_, row) -> isNextUpRow(row) }
            .flatMap { (index, row) ->
                val success = row as? HomeRowLoadingState.Success ?: return@flatMap emptyList()
                success.items.withIndex().mapNotNull { (column, item) ->
                    item?.let { NextUpItem(it, RowColumn(index, column)) }
                }
            }

    private fun NextUpItem.asWaitingShow(): WaitingShow {
        val title = item.title?.takeIf { it.isNotBlank() } ?: item.name.orEmpty()
        val episode =
            when (item.type) {
                BaseItemKind.EPISODE -> item.name?.takeIf { it.isNotBlank() && it != title }
                BaseItemKind.SERIES -> null
                else -> item.subtitle?.takeIf { it.isNotBlank() }
            }
        return WaitingShow(
            seriesId = item.data.seriesId,
            title = title,
            episode = episode,
            item = item,
            position = position,
        )
    }
}
