package com.github.damontecres.wholphin.ui.main

import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.HomeRowConfig
import com.github.damontecres.wholphin.ui.data.RowColumn
import com.github.damontecres.wholphin.ui.playback.playable
import com.github.damontecres.wholphin.util.HomeRowLoadingState
import org.jellyfin.sdk.model.api.BaseItemKind
import java.time.LocalDateTime
import java.util.UUID

/**
 * The Expressive home page's content model.
 *
 * The page is built around the household's own library and its live sport, in that order:
 * continue watching leads the Stage, then Keep going, live sport, a mixed New shelf, and finally
 * the remaining configured library rows. Discovery rails (For You, My List, requests) do not
 * belong on this page.
 */
internal enum class ExpressiveHeroKind {
    CONTINUE,
    UP_NEXT,
    NEW,
    LIBRARY,
}

internal data class ExpressiveHero(
    val feedItem: HomeFeedItem,
    val kind: ExpressiveHeroKind,
)

internal enum class ExpressiveShelfKind {
    KEEP_GOING,
    LIVE_SPORT,
    LIVE_TV,
    NEW,
}

internal sealed interface ExpressiveHomeShelf {
    val key: String
    val items: List<HomeFeedItem>

    data class Curated(
        val kind: ExpressiveShelfKind,
        override val items: List<HomeFeedItem>,
    ) : ExpressiveHomeShelf {
        override val key: String get() = "curated_${kind.name.lowercase()}"
    }

    data class Library(
        val index: Int,
        val row: HomeRowLoadingState.Success,
        override val items: List<HomeFeedItem>,
    ) : ExpressiveHomeShelf {
        override val key: String get() = "library_$index"
    }
}

internal data class ExpressiveHomeModel(
    val hero: ExpressiveHero?,
    val shelves: List<ExpressiveHomeShelf>,
    val pending: Boolean,
) {
    val hasContent: Boolean get() = hero != null || shelves.isNotEmpty()
    val isEmpty: Boolean get() = !hasContent && !pending
}

private data class ExpressiveSource(
    val index: Int,
    val row: HomeRowLoadingState.Success,
    val config: HomeRowConfig?,
) {
    fun items(): List<HomeFeedItem> =
        row.items.mapIndexedNotNull { column, item ->
            item?.let { HomeFeedItem(it, RowColumn(index, column)) }
        }

    fun isWatchRow(): Boolean =
        config is HomeRowConfig.ContinueWatching ||
            config is HomeRowConfig.NextUp ||
            config is HomeRowConfig.ContinueWatchingCombined
}

private const val MAX_KEEP_GOING = 10
private const val MAX_LIVE = 6
private const val MAX_NEW = 8
private const val MAX_RECENT_PER_LIBRARY = 4

/**
 * Build the Expressive home content from the rows that have loaded.
 *
 * This is pure so the editorial decisions stay testable: a single lead, one Keep going card per
 * series, live sport ahead of general live TV, a mixed New shelf drawn from the Movies and Shows
 * rows, and library shelves that never repeat something already shown higher on the page.
 */
internal fun buildExpressiveHome(
    homeRows: List<HomeRowLoadingState>,
    rowConfigs: List<HomeRowConfig>,
    now: LocalDateTime,
): ExpressiveHomeModel {
    val pending = homeRows.any { it is HomeRowLoadingState.Pending || it is HomeRowLoadingState.Loading }
    val loaded =
        homeRows.mapIndexedNotNull { index, state ->
            val success = state as? HomeRowLoadingState.Success ?: return@mapIndexedNotNull null
            ExpressiveSource(index, success, rowConfigs.getOrNull(index) ?: success.rowType)
        }

    val watchItems =
        loaded
            .filter { it.isWatchRow() }
            .flatMap { it.items() }
            .filter { it.item.type != BaseItemKind.TV_CHANNEL }
    val watchHero =
        watchItems.firstOrNull { it.item.playbackPosition > kotlin.time.Duration.ZERO && !it.item.played }
            ?: watchItems.firstOrNull { !it.item.played }
            ?: watchItems.firstOrNull()

    // Recently added films and series. Each library contributes at most a few items so New mixes
    // Movies and Shows instead of becoming a second Movies shelf.
    val recentMoviesAndShows =
        loaded
            .filter { it.config is HomeRowConfig.RecentlyAdded }
            .flatMap { source ->
                source
                    .items()
                    .filter { it.item.type == BaseItemKind.MOVIE || it.item.type == BaseItemKind.SERIES }
                    .distinctBy { it.item.id }
                    .take(MAX_RECENT_PER_LIBRARY)
            }.distinctBy { it.item.id }

    val hero =
        when {
            watchHero != null -> {
                val started =
                    watchHero.item.playbackPosition > kotlin.time.Duration.ZERO ||
                        (watchHero.item.data.userData?.playedPercentage ?: 0.0) > 0.0
                ExpressiveHero(
                    watchHero,
                    if (started) ExpressiveHeroKind.CONTINUE else ExpressiveHeroKind.UP_NEXT,
                )
            }

            recentMoviesAndShows.isNotEmpty() -> {
                ExpressiveHero(recentMoviesAndShows.first(), ExpressiveHeroKind.NEW)
            }

            else -> {
                val libraryLead =
                    loaded
                        .filterNot { it.isWatchRow() || it.config is HomeRowConfig.TvPrograms || it.config is HomeRowConfig.TvChannels }
                        .asSequence()
                        .flatMap { it.items().asSequence() }
                        .firstOrNull { it.item.isLeadPlayable() }
                libraryLead?.let { ExpressiveHero(it, ExpressiveHeroKind.LIBRARY) }
            }
        }

    val heroItem = hero?.feedItem
    val heroSeries = heroItem?.item?.seriesKey()

    val keepGoing =
        watchItems
            .filterNot { it.item.id == heroItem?.item?.id }
            .filterNot { heroSeries != null && it.item.seriesKey() == heroSeries }
            .distinctBy { it.item.seriesKey() }
            .take(MAX_KEEP_GOING)
    val keepSeries = keepGoing.map { it.item.seriesKey() }.toSet()

    val airing =
        loaded
            .filter { it.config is HomeRowConfig.TvPrograms }
            .flatMap { it.items() }
            .filter { it.item.data.channelId != null && it.item.type.isProgramType() && it.item.isAiringAt(now) }
            .distinctBy { it.item.id }
    val sports = airing.filter { it.item.data.isSports == true }
    val liveItems = (sports.ifEmpty { airing }).take(MAX_LIVE)

    val newItems =
        recentMoviesAndShows
            .filterNot { it.item.id == heroItem?.item?.id }
            .filterNot { heroSeries != null && it.item.seriesKey() == heroSeries }
            .filterNot { it.item.seriesKey() in keepSeries }
            .distinctBy { it.item.id }
            .take(MAX_NEW)

    val shelves = buildList {
        if (keepGoing.isNotEmpty()) {
            add(ExpressiveHomeShelf.Curated(ExpressiveShelfKind.KEEP_GOING, keepGoing))
        }
        if (liveItems.isNotEmpty()) {
            add(
                ExpressiveHomeShelf.Curated(
                    if (sports.isNotEmpty()) ExpressiveShelfKind.LIVE_SPORT else ExpressiveShelfKind.LIVE_TV,
                    liveItems,
                ),
            )
        }
        if (newItems.isNotEmpty()) {
            add(ExpressiveHomeShelf.Curated(ExpressiveShelfKind.NEW, newItems))
        }
    }

    // Anything already on screen above may not appear again in a library shelf.
    val seenIds = mutableSetOf<UUID>()
    val seenSeries = mutableSetOf<UUID>()
    fun remember(feedItem: HomeFeedItem) {
        seenIds.add(feedItem.item.id)
        seenSeries.add(feedItem.item.seriesKey())
    }
    listOfNotNull(heroItem).forEach(::remember)
    keepGoing.forEach(::remember)
    newItems.forEach(::remember)

    val libraryShelves =
        loaded.mapNotNull { source ->
            val config = source.config
            if (source.isWatchRow() || config is HomeRowConfig.TvPrograms || config is HomeRowConfig.TvChannels) {
                return@mapNotNull null
            }
            val remaining =
                source.items().filterNot { feedItem ->
                    feedItem.item.id in seenIds || feedItem.item.seriesKey() in seenSeries
                }
            if (remaining.isEmpty()) return@mapNotNull null
            remaining.forEach(::remember)
            ExpressiveHomeShelf.Library(source.index, source.row, remaining)
        }

    return ExpressiveHomeModel(
        hero = hero,
        shelves = shelves + libraryShelves,
        pending = pending,
    )
}

private fun BaseItem.seriesKey(): UUID = data.seriesId ?: id

private fun BaseItemKind.isProgramType(): Boolean = this == BaseItemKind.PROGRAM || this == BaseItemKind.TV_PROGRAM

private fun BaseItem.isLeadPlayable(): Boolean = playable && type != BaseItemKind.TV_CHANNEL

private fun BaseItem.isAiringAt(now: LocalDateTime): Boolean {
    val start = data.startDate ?: return true
    val end = data.endDate ?: return true
    return !now.isBefore(start) && now.isBefore(end)
}
