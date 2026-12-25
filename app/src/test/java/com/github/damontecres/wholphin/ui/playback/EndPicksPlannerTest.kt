package com.github.damontecres.wholphin.ui.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

/**
 * Pins the end-of-video rules: at most three picks, finished/dropped titles excluded, no random
 * picks, Streamystats and Jellyfin Similar outrank genre affinity, and every reason line is true
 * of the signal that chose the card.
 */
class EndPicksPlannerTest {
    private fun id(n: Int) = UUID(0, n.toLong())

    private val finished =
        EndPickTitle(
            id = id(1),
            name = "Severance",
            genres = listOf("Science Fiction", "Drama"),
            people = listOf("Ben Stiller"),
            studios = listOf("Red Hour"),
        )

    private val history =
        listOf(
            EndPickHistoryItem(
                id = id(2),
                name = "Silo",
                genres = listOf("Science Fiction", "Drama"),
                people = listOf("Rebecca Ferguson"),
                studios = listOf("Legendary"),
                favorite = true,
                playCount = 3,
            ),
        )

    private fun candidate(
        n: Int,
        name: String = "Title $n",
        genres: List<String> = listOf("Science Fiction"),
        people: List<String> = emptyList(),
        studios: List<String> = emptyList(),
        similarPosition: Int? = null,
        streamystatsSimilarity: Double? = null,
        streamystatsBasedOn: List<String> = emptyList(),
        streamystatsReason: String? = null,
        rating: Double? = null,
        played: Boolean = false,
        hasProgress: Boolean = false,
        playCount: Int = 0,
    ) = EndPickCandidate(
        id = id(n),
        name = name,
        genres = genres,
        people = people,
        studios = studios,
        similarPosition = similarPosition,
        streamystatsSimilarity = streamystatsSimilarity,
        streamystatsBasedOn = streamystatsBasedOn,
        streamystatsReason = streamystatsReason,
        communityRating = rating,
        played = played,
        hasProgress = hasProgress,
        playCount = playCount,
    )

    @Test
    fun finishedAndAbandonedTitlesAreExcluded() {
        val picks =
            EndPicksPlanner.plan(
                finished = finished,
                candidates =
                    listOf(
                        candidate(10, "Watched", played = true, similarPosition = 0),
                        candidate(11, "WatchedTwice", playCount = 2, similarPosition = 1),
                        candidate(12, "Dropped", hasProgress = true, similarPosition = 2),
                        candidate(13, "InHistory"),
                        candidate(1, "FinishedItself", similarPosition = 3),
                        candidate(14, "Eligible", similarPosition = 4),
                    ),
                history = history + EndPickHistoryItem(id(13), "InHistory"),
            )
        assertEquals(listOf("Eligible"), picks.map { it.candidate.name })
    }

    @Test
    fun seriesOfTheFinishedEpisodeIsExcluded() {
        val picks =
            EndPicksPlanner.plan(
                finished = finished,
                finishedSeriesId = id(99),
                candidates =
                    listOf(
                        candidate(99, "FinishedSeries", similarPosition = 0),
                        candidate(20, "Other", similarPosition = 1),
                    ),
                history = history,
            )
        assertEquals(listOf("Other"), picks.map { it.candidate.name })
    }

    @Test
    fun titleWithNoLearnedSignalIsNotRecommendedEvenIfHighlyRated() {
        val picks =
            EndPicksPlanner.plan(
                finished = finished,
                candidates =
                    listOf(
                        candidate(
                            30,
                            "Unrelated",
                            genres = listOf("Horror"),
                            people = listOf("Nobody"),
                            studios = listOf("Unknown"),
                            rating = 9.9,
                        ),
                    ),
                history = history,
            )
        assertTrue(picks.isEmpty())
    }

    @Test
    fun streamystatsBasedOnBeatsSimilarAndNamesTheWatchedTitle() {
        val picks =
            EndPicksPlanner.plan(
                finished = finished,
                candidates =
                    listOf(
                        candidate(40, "JellyfinSimilar", similarPosition = 0),
                        candidate(
                            41,
                            "StreamystatsPick",
                            streamystatsSimilarity = 0.82,
                            streamystatsBasedOn = listOf("Silo"),
                        ),
                    ),
                history = history,
            )
        assertEquals("StreamystatsPick", picks.first().candidate.name)
        assertEquals("Because you watched Silo", picks.first().reason)
        assertEquals("Because you watched Severance", picks[1].reason)
    }

    @Test
    fun similarTitleIsLabelledBecauseYouWatchedTheFinishedTitle() {
        val picks =
            EndPicksPlanner.plan(
                finished = finished,
                candidates = listOf(candidate(50, "Neighbour", similarPosition = 0)),
                history = history,
            )
        assertEquals("Because you watched Severance", picks.single().reason)
    }

    @Test
    fun genreMatchNamesTheWatchedTitleItSharesWith() {
        val picks =
            EndPicksPlanner.plan(
                finished = finished.copy(genres = emptyList(), people = emptyList(), studios = emptyList()),
                candidates =
                    listOf(
                        candidate(60, "SpaceDrama", genres = listOf("Science Fiction")),
                    ),
                history = history,
            )
        assertEquals("Same genre as Silo", picks.single().reason)
    }

    @Test
    fun sharedPersonAndStudioProduceTruthfulReasons() {
        val picks =
            EndPicksPlanner.plan(
                finished = finished,
                candidates =
                    listOf(
                        candidate(70, "SamePerson", genres = emptyList(), people = listOf("Ben Stiller")),
                        candidate(71, "SameStudio", genres = emptyList(), studios = listOf("Red Hour")),
                    ),
                history = history,
            )
        val reasons = picks.associate { it.candidate.name to it.reason }
        assertEquals("Shares cast with Severance", reasons["SamePerson"])
        assertEquals("Same studio as Severance", reasons["SameStudio"])
    }

    @Test
    fun atMostThreePicksAreReturnedInScoreOrder() {
        val picks =
            EndPicksPlanner.plan(
                finished = finished,
                candidates =
                    (100..106).map { n ->
                        candidate(n, "Title $n", similarPosition = n - 100)
                    },
                history = history,
            )
        assertEquals(3, picks.size)
        assertTrue(picks[0].score >= picks[1].score)
        assertTrue(picks[1].score >= picks[2].score)
        assertFalse(picks.any { it.candidate.name == "Title 106" })
    }

    @Test
    fun duplicateCandidatesKeepTheBestSimilarPosition() {
        val picks =
            EndPicksPlanner.plan(
                finished = finished,
                candidates =
                    listOf(
                        candidate(80, "Once", similarPosition = 9),
                        candidate(80, "Once", similarPosition = 0),
                    ),
                history = history,
            )
        assertEquals(1, picks.size)
        assertEquals(0, picks.single().candidate.similarPosition)
    }
}
