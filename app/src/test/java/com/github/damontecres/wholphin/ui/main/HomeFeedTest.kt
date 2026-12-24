package com.github.damontecres.wholphin.ui.main

import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.HomeRowConfig
import com.github.damontecres.wholphin.ui.data.RowColumn
import com.github.damontecres.wholphin.ui.util.StringStringProvider
import com.github.damontecres.wholphin.util.HomeRowLoadingState
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.UserItemDataDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.util.UUID

/**
 * The home renovation moved the page's decisions out of the composable and into [buildHomeFeed].
 * These tests pin the decisions a viewer notices immediately: a real live game leads, the live
 * rail never invents a channel, a series appears once in Keep Going, and the page falls back
 * cleanly when there is no live TV or resume state.
 */
class HomeFeedTest {
    private val now = LocalDateTime.of(2026, 11, 16, 19, 0)

    private fun id(value: Int): UUID = UUID(0, value.toLong())

    private fun userData(
        value: Int,
        favorite: Boolean = false,
        progress: Double? = null,
    ): UserItemDataDto =
        UserItemDataDto(
            playbackPositionTicks = 0L,
            playCount = 0,
            isFavorite = favorite,
            lastPlayedDate = null,
            played = false,
            key = "",
            itemId = id(value),
            playedPercentage = progress,
        )

    private fun movie(
        value: Int,
        name: String = "Movie $value",
        hasBackdrop: Boolean = false,
        favorite: Boolean = false,
        progress: Double? = null,
        imageUrlOverride: String? = null,
    ): BaseItem =
        BaseItem(
            BaseItemDto(
                id = id(value),
                type = BaseItemKind.MOVIE,
                name = name,
                backdropImageTags = if (hasBackdrop) listOf("backdrop") else emptyList(),
                userData = userData(value, favorite, progress),
            ),
            imageUrlOverride = imageUrlOverride,
        )

    private fun series(
        value: Int,
        name: String = "Show $value",
        hasBackdrop: Boolean = false,
        favorite: Boolean = false,
    ): BaseItem =
        BaseItem(
            BaseItemDto(
                id = id(value),
                type = BaseItemKind.SERIES,
                name = name,
                backdropImageTags = if (hasBackdrop) listOf("backdrop") else emptyList(),
                userData = userData(value, favorite),
            ),
        )

    private fun episode(
        value: Int,
        series: Int,
        name: String = "Episode $value",
        hasBackdrop: Boolean = false,
        progress: Double? = null,
    ): BaseItem =
        BaseItem(
            BaseItemDto(
                id = id(value),
                type = BaseItemKind.EPISODE,
                name = name,
                seriesId = id(series),
                seriesName = "Show $series",
                parentBackdropImageTags = if (hasBackdrop) listOf("backdrop") else emptyList(),
                userData = userData(value, progress = progress),
            ),
        )

    private fun program(
        value: Int,
        channelId: UUID? = id(9_000 + value),
        start: LocalDateTime? = now.minusMinutes(20),
        end: LocalDateTime? = now.plusMinutes(40),
        hasArt: Boolean = true,
    ): BaseItem =
        BaseItem(
            BaseItemDto(
                id = id(value),
                type = BaseItemKind.PROGRAM,
                name = "Program $value",
                channelId = channelId,
                startDate = start,
                endDate = end,
                imageTags = mapOf(ImageType.PRIMARY to "primary"),
                backdropImageTags = if (hasArt) listOf("backdrop") else emptyList(),
            ),
        )

    private fun success(
        config: HomeRowConfig,
        items: List<BaseItem?>,
    ): HomeRowLoadingState.Success =
        HomeRowLoadingState.Success(
            title = StringStringProvider("row"),
            items = items,
            viewOptions = config.viewOptions,
            rowType = config,
        )

    private fun feed(
        rows: List<HomeRowLoadingState>,
        configs: List<HomeRowConfig>,
    ): HomeFeed = buildHomeFeed(rows, configs, now)

    @Test
    fun `live programme leads and only airing programmes with channels are kept`() {
        val live = program(1)
        val comingUp = program(2, start = now.plusMinutes(10), end = now.plusMinutes(70))
        val withoutChannel = program(3, channelId = null)
        val televisionChannel = BaseItem(BaseItemDto(id = id(4), type = BaseItemKind.TV_CHANNEL, name = "Channel"))
        val continueWatching = episode(5, series = 50)
        val newlyAdded = movie(6)
        val library = movie(7)

        val configs =
            listOf(
                HomeRowConfig.TvPrograms(),
                HomeRowConfig.ContinueWatchingCombined(),
                HomeRowConfig.RecentlyAdded(id(100)),
                HomeRowConfig.ByParent(id(101)),
            )
        val result =
            feed(
                listOf(
                    success(configs[0], listOf(live, comingUp, withoutChannel, televisionChannel)),
                    success(configs[1], listOf(continueWatching)),
                    success(configs[2], listOf(newlyAdded)),
                    success(configs[3], listOf(library)),
                ),
                configs,
            )

        assertEquals(HomeLeadKind.LIVE, result.leadKind)
        assertEquals(live.id, result.lead?.item?.id)
        assertEquals(listOf(live.id), result.live.map { it.item.id })
        assertEquals(listOf(continueWatching.id), result.keepGoing.map { it.item.id })
        assertEquals(listOf(newlyAdded.id), result.newItems.map { it.item.id })
        assertEquals(listOf(3), result.library.map { it.index })
    }

    @Test
    fun `a live programme with only a square primary image stays in the rail and does not lead`() {
        val live = program(1, hasArt = false)
        val resume = episode(2, series = 50)
        val liveConfig = HomeRowConfig.TvPrograms()
        val watchConfig = HomeRowConfig.ContinueWatchingCombined()

        val result =
            feed(
                listOf(success(liveConfig, listOf(live)), success(watchConfig, listOf(resume))),
                listOf(liveConfig, watchConfig),
            )

        assertEquals(HomeLeadKind.CONTINUE, result.leadKind)
        assertEquals(resume.id, result.lead?.item?.id)
        assertEquals(listOf(live.id), result.live.map { it.item.id })
    }

    @Test
    fun `a guide entry without dates is still a real live programme`() {
        val guideEntry = program(1, start = null, end = null)
        val config = HomeRowConfig.TvPrograms()

        val result = feed(listOf(success(config, listOf(guideEntry))), listOf(config))

        assertEquals(listOf(guideEntry.id), result.live.map { it.item.id })
    }

    @Test
    fun `lead falls back from live to resume to new to the first playable library item`() {
        val resume = episode(1, series = 10)
        val newMovie = movie(2)
        val libraryChannel = BaseItem(BaseItemDto(id = id(3), type = BaseItemKind.TV_CHANNEL, name = "Channel"))
        val libraryMovie = movie(4)

        val resumeConfig = HomeRowConfig.ContinueWatchingCombined()
        val newConfig = HomeRowConfig.RecentlyAdded(id(100))
        val libraryConfig = HomeRowConfig.ByParent(id(101))

        val resumeResult =
            feed(
                listOf(success(resumeConfig, listOf(resume)), success(newConfig, listOf(newMovie))),
                listOf(resumeConfig, newConfig),
            )
        assertEquals(HomeLeadKind.CONTINUE, resumeResult.leadKind)
        assertEquals(resume.id, resumeResult.lead?.item?.id)

        val newResult =
            feed(
                listOf(
                    success(resumeConfig, emptyList()),
                    success(newConfig, listOf(newMovie)),
                    success(libraryConfig, listOf(libraryChannel, libraryMovie)),
                ),
                listOf(resumeConfig, newConfig, libraryConfig),
            )
        assertEquals(HomeLeadKind.NEW, newResult.leadKind)
        assertEquals(newMovie.id, newResult.lead?.item?.id)

        val libraryResult =
            feed(
                listOf(success(libraryConfig, listOf(libraryChannel, libraryMovie))),
                listOf(libraryConfig),
            )
        assertEquals(HomeLeadKind.START, libraryResult.leadKind)
        assertEquals(libraryMovie.id, libraryResult.lead?.item?.id)
    }

    @Test
    fun `keep going contains one card per series and never repeats the lead`() {
        val first = episode(1, series = 10)
        val sameSeries = episode(2, series = 10)
        val second = episode(3, series = 20)
        val film = movie(4)
        val config = HomeRowConfig.ContinueWatchingCombined()

        val result = feed(listOf(success(config, listOf(first, sameSeries, second, film))), listOf(config))

        assertEquals(first.id, result.lead?.item?.id)
        assertEquals(listOf(id(20), film.id), result.keepGoing.map { it.item.data.seriesId ?: it.item.id })
        assertEquals(
            result.keepGoing.size,
            result.keepGoing.map { it.item.data.seriesId ?: it.item.id }.distinct().size,
        )
    }

    @Test
    fun `new aggregates every recently added row and removes duplicate ids`() {
        val first = movie(1, "First")
        val duplicate = movie(1, "First again")
        val second = movie(2, "Second")
        val firstConfig = HomeRowConfig.RecentlyAdded(id(100))
        val secondConfig = HomeRowConfig.RecentlyAdded(id(101))

        val result =
            feed(
                listOf(
                    success(firstConfig, listOf(first, second)),
                    success(secondConfig, listOf(duplicate)),
                ),
                listOf(firstConfig, secondConfig),
            )

        assertEquals(first.id, result.lead?.item?.id)
        assertEquals(listOf(second.id), result.newItems.map { it.item.id })
        assertTrue(result.library.isEmpty())
    }

    @Test
    fun `new does not repeat a series already in keep going`() {
        val lead = episode(1, series = 10)
        val keep = episode(2, series = 20)
        val newEpisode = episode(3, series = 20)
        val newMovie = movie(4)
        val watchConfig = HomeRowConfig.ContinueWatchingCombined()
        val newConfig = HomeRowConfig.RecentlyAdded(id(100))

        val result =
            feed(
                listOf(
                    success(watchConfig, listOf(lead, keep)),
                    success(newConfig, listOf(newEpisode, newMovie)),
                ),
                listOf(watchConfig, newConfig),
            )

        assertEquals(listOf(keep.id), result.keepGoing.map { it.item.id })
        assertEquals(listOf(newMovie.id), result.newItems.map { it.item.id })
    }

    @Test
    fun `only non-empty configured library rows survive below the editorial sections`() {
        val watch = HomeRowConfig.ContinueWatchingCombined()
        val new = HomeRowConfig.RecentlyAdded(id(100))
        val live = HomeRowConfig.TvPrograms()
        val library = HomeRowConfig.ByParent(id(101))

        val result =
            feed(
                listOf(
                    success(watch, listOf(episode(1, series = 10))),
                    HomeRowLoadingState.Loading(StringStringProvider("new")),
                    success(live, emptyList()),
                    success(library, listOf(movie(2))),
                ),
                listOf(watch, new, live, library),
            )

        assertEquals(listOf(3), result.library.map { it.index })
    }

    @Test
    fun `rows still loading or failed do not invent content`() {
        val result =
            feed(
                listOf(
                    HomeRowLoadingState.Pending(StringStringProvider("one")),
                    HomeRowLoadingState.Loading(StringStringProvider("two")),
                    HomeRowLoadingState.Error(StringStringProvider("three"), message = "offline"),
                ),
                listOf(
                    HomeRowConfig.ContinueWatchingCombined(),
                    HomeRowConfig.RecentlyAdded(id(100)),
                    HomeRowConfig.ByParent(id(101)),
                ),
            )

        assertNull(result.lead)
        assertTrue(result.live.isEmpty())
        assertTrue(result.keepGoing.isEmpty())
        assertTrue(result.newItems.isEmpty())
        assertTrue(result.library.isEmpty())
        assertTrue(result.isEmpty)
    }

    @Test
    fun `editorial rails are capped so the page does not become a second library`() {
        val liveConfig = HomeRowConfig.TvPrograms()
        val watchConfig = HomeRowConfig.ContinueWatchingCombined()
        val newConfig = HomeRowConfig.RecentlyAdded(id(100))
        val live = (1..8).map { program(it, hasArt = false) }
        val watch = (20..31).map { episode(it, series = 1_000 + it) }
        val new = (40..49).map { movie(it) }

        val result =
            feed(
                listOf(
                    success(liveConfig, live),
                    success(watchConfig, watch),
                    success(newConfig, new),
                ),
                listOf(liveConfig, watchConfig, newConfig),
            )

        assertEquals(6, result.live.size)
        assertEquals(10, result.keepGoing.size)
        assertEquals(8, result.newItems.size)
    }

    @Test
    fun `an episode is not duplicated when the same series arrives twice`() {
        val first = episode(1, series = 10)
        val second = episode(2, series = 10)
        val config = HomeRowConfig.NextUp()

        val result = feed(listOf(success(config, listOf(first, second))), listOf(config))

        assertEquals(first.id, result.lead?.item?.id)
        assertTrue(result.keepGoing.isEmpty())
    }

    @Test
    fun `carousel puts waiting shows first then lead keep going live and new`() {
        val liveConfig = HomeRowConfig.TvPrograms()
        val watchConfig = HomeRowConfig.ContinueWatchingCombined()
        val newConfig = HomeRowConfig.RecentlyAdded(id(100))
        val libraryConfig = HomeRowConfig.ByParent(id(101))
        val live = program(1)
        val resume = episode(2, series = 50, hasBackdrop = true, progress = 25.0)
        val keep = movie(3, hasBackdrop = true, progress = 40.0)
        val new = movie(4, hasBackdrop = true)
        val library = movie(5, hasBackdrop = true)
        val waiting = episode(20, series = 60, hasBackdrop = true)
        val result =
            feed(
                listOf(
                    success(liveConfig, listOf(live)),
                    success(watchConfig, listOf(resume, keep)),
                    success(newConfig, listOf(new)),
                    success(libraryConfig, listOf(library)),
                ),
                listOf(liveConfig, watchConfig, newConfig, libraryConfig),
            )
        val waitingShow =
            WaitingForYouPlanner.WaitingShow(
                seriesId = id(60),
                title = "Show 60",
                episode = null,
                item = waiting,
                position = RowColumn(0, 0),
            )

        val slides = buildCarouselSlides(result, listOf(waitingShow))

        // Live programmes are not library titles and never enter the hero; the rest interleave
        // by source so the deck mixes waiting, resume, new, library and keep-going titles.
        assertEquals(
            listOf(waiting.id, resume.id, new.id, library.id, keep.id),
            slides.map { it.item.id },
        )
        assertEquals(
            listOf(
                HomeLeadKind.START,
                HomeLeadKind.CONTINUE,
                HomeLeadKind.NEW,
                HomeLeadKind.START,
                HomeLeadKind.CONTINUE,
            ),
            slides.map { it.kind },
        )
        assertTrue(slides.first().waitingForYou)
        assertTrue(slides.drop(1).none { it.waitingForYou })
        assertTrue(slides.none { it.item.id == live.id })
    }

    @Test
    fun `carousel keeps one slide per series and caps at six titles`() {
        val newConfig = HomeRowConfig.RecentlyAdded(id(100))
        val waitingEpisode = episode(10, series = 77, hasBackdrop = true)
        val duplicateEpisode = episode(11, series = 77, hasBackdrop = true)
        val movies = (20..26).map { movie(it, hasBackdrop = true) }
        val result =
            feed(
                listOf(success(newConfig, listOf(duplicateEpisode) + movies)),
                listOf(newConfig),
            )
        val waitingShow =
            WaitingForYouPlanner.WaitingShow(
                seriesId = id(77),
                title = "Show 77",
                episode = null,
                item = waitingEpisode,
                position = RowColumn(0, 0),
            )

        val slides = buildCarouselSlides(result, listOf(waitingShow))

        assertEquals(MAX_CAROUSEL_SLIDES, slides.size)
        assertEquals(waitingEpisode.id, slides.first().item.id)
        assertTrue(slides.none { it.item.id == duplicateEpisode.id })
        val keys = slides.map { it.item.data.seriesId ?: it.item.id }
        assertEquals(keys.size, keys.distinct().size)
    }

    @Test
    fun `hero pulls only library videos with a real landscape backdrop`() {
        val live = program(1)
        val movieNoBackdrop = movie(2)
        val movieWithBackdrop = movie(3, hasBackdrop = true)
        val seriesWithBackdrop = series(4, hasBackdrop = true)
        val episodeNoParentBackdrop = episode(5, series = 40)
        val episodeWithParentBackdrop = episode(6, series = 41, hasBackdrop = true)
        val genreWithOverride =
            BaseItem(
                BaseItemDto(
                    id = id(7),
                    type = BaseItemKind.GENRE,
                    name = "Action",
                    backdropImageTags = listOf("backdrop"),
                ),
            )
        val overrideOnly = movie(8, imageUrlOverride = "http://example.invalid/override.jpg")
        val configurations =
            listOf(
                HomeRowConfig.TvPrograms(),
                HomeRowConfig.RecentlyAdded(id(100)),
                HomeRowConfig.ByParent(id(101)),
                HomeRowConfig.Favorite(BaseItemKind.SERIES),
            )
        val result =
            feed(
                listOf(
                    success(configurations[0], listOf(live)),
                    success(
                        configurations[1],
                        listOf(
                            movieNoBackdrop,
                            movieWithBackdrop,
                            seriesWithBackdrop,
                            episodeNoParentBackdrop,
                            episodeWithParentBackdrop,
                            overrideOnly,
                        ),
                    ),
                    success(configurations[2], listOf(genreWithOverride)),
                    success(configurations[3], emptyList()),
                ),
                configurations,
            )

        val slides = buildCarouselSlides(result, emptyList())

        assertEquals(
            listOf(movieWithBackdrop.id, seriesWithBackdrop.id, episodeWithParentBackdrop.id),
            slides.map { it.item.id },
        )
        assertTrue(slides.all { it.item.isHeroSlideEligible() })
        assertFalse(slides.any { it.item.id == live.id })
        assertFalse(slides.any { it.item.id == movieNoBackdrop.id })
        assertFalse(slides.any { it.item.id == episodeNoParentBackdrop.id })
        assertFalse(slides.any { it.item.id == overrideOnly.id })
        assertFalse(slides.any { it.item.type == BaseItemKind.GENRE })
    }

    @Test
    fun `hero dedupes by series and by item across sources`() {
        val resume = episode(1, series = 10, hasBackdrop = true, progress = 30.0)
        val sameSeriesNew = episode(2, series = 10, hasBackdrop = true)
        val duplicateMovie = movie(3, hasBackdrop = true)
        val favouriteMovie = movie(4, hasBackdrop = true, favorite = true)
        val watchConfig = HomeRowConfig.ContinueWatchingCombined()
        val newConfig = HomeRowConfig.RecentlyAdded(id(100))
        val favouriteConfig = HomeRowConfig.Favorite(BaseItemKind.MOVIE)
        val libraryConfig = HomeRowConfig.ByParent(id(101))
        val result =
            feed(
                listOf(
                    success(watchConfig, listOf(resume)),
                    success(newConfig, listOf(sameSeriesNew, duplicateMovie, favouriteMovie)),
                    success(favouriteConfig, listOf(favouriteMovie)),
                    success(libraryConfig, listOf(duplicateMovie)),
                ),
                listOf(watchConfig, newConfig, favouriteConfig, libraryConfig),
            )

        val slides = buildCarouselSlides(result, emptyList())

        assertEquals(listOf(resume.id, favouriteMovie.id, duplicateMovie.id), slides.map { it.item.id })
        assertEquals(1, slides.count { it.item.data.seriesId == id(10) })
        assertEquals(1, slides.count { it.item.id == duplicateMovie.id })
        assertEquals(1, slides.count { it.item.id == favouriteMovie.id })
    }

    @Test
    fun `hero mixes in-progress favourites recently added and library titles`() {
        val resume = episode(1, series = 10, hasBackdrop = true, progress = 50.0)
        val favourite = movie(2, hasBackdrop = true, favorite = true)
        val newlyAdded = movie(3, hasBackdrop = true)
        val library = movie(4, hasBackdrop = true)
        val watchConfig = HomeRowConfig.ContinueWatchingCombined()
        val newConfig = HomeRowConfig.RecentlyAdded(id(100))
        val favouriteConfig = HomeRowConfig.Favorite(BaseItemKind.MOVIE)
        val libraryConfig = HomeRowConfig.ByParent(id(101))
        val result =
            feed(
                listOf(
                    success(watchConfig, listOf(resume)),
                    success(newConfig, listOf(newlyAdded)),
                    success(favouriteConfig, listOf(favourite)),
                    success(libraryConfig, listOf(library)),
                ),
                listOf(watchConfig, newConfig, favouriteConfig, libraryConfig),
            )

        val slides = buildCarouselSlides(result, emptyList())

        assertEquals(
            listOf(resume.id, favourite.id, newlyAdded.id, library.id),
            slides.map { it.item.id },
        )
        assertEquals(HomeLeadKind.CONTINUE, slides.first { it.item.id == resume.id }.kind)
        assertEquals(HomeLeadKind.NEW, slides.first { it.item.id == newlyAdded.id }.kind)
    }
}
