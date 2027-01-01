package com.github.damontecres.wholphin.ui.detail.discover

import com.github.damontecres.wholphin.api.seerr.model.Season
import com.github.damontecres.wholphin.data.model.RequestStatus
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DiscoverEpisodesTest {
    private fun season(
        number: Int,
        episodes: Int,
    ) = Season(seasonNumber = number, episodeCount = episodes)

    @Test
    fun defaultSeasonSkipsEmptyAndSpecials() {
        val seasons =
            listOf(
                season(0, 3),
                season(1, 10),
                season(2, 10),
            )
        assertEquals(1, defaultSeasonNumber(seasons))
    }

    @Test
    fun defaultSeasonPrefersInFlightSeason() {
        val seasons =
            listOf(
                season(0, 3),
                season(1, 10),
                season(2, 0),
                season(3, 8),
            )
        assertEquals(3, defaultSeasonNumber(seasons, preferred = 3))
    }

    @Test
    fun defaultSeasonIgnoresPreferredEmptySeason() {
        val seasons =
            listOf(
                season(1, 10),
                season(2, 0),
            )
        assertEquals(1, defaultSeasonNumber(seasons, preferred = 2))
    }

    @Test
    fun defaultSeasonFallsBackToSpecialsWhenOnlySeason() {
        val seasons = listOf(season(0, 2))
        assertEquals(0, defaultSeasonNumber(seasons))
    }

    @Test
    fun defaultSeasonIsNullWithoutEpisodes() {
        assertNull(defaultSeasonNumber(emptyList()))
        assertNull(defaultSeasonNumber(listOf(season(0, 0), season(1, 0))))
    }

    @Test
    fun episodeInLibraryIsAvailable() {
        assertEquals(
            DiscoverEpisodeStatus.AVAILABLE,
            discoverEpisodeStatus(
                inLibrary = true,
                requestStatus = RequestStatus.PENDING,
                availability = SeerrAvailability.PENDING,
            ),
        )
    }

    @Test
    fun pendingRequestShowsRequested() {
        assertEquals(
            DiscoverEpisodeStatus.REQUESTED,
            discoverEpisodeStatus(
                inLibrary = false,
                requestStatus = RequestStatus.PENDING,
                availability = SeerrAvailability.UNKNOWN,
            ),
        )
    }

    @Test
    fun approvedRequestShowsProcessing() {
        assertEquals(
            DiscoverEpisodeStatus.PROCESSING,
            discoverEpisodeStatus(
                inLibrary = false,
                requestStatus = RequestStatus.APPROVED,
                availability = SeerrAvailability.PROCESSING,
            ),
        )
    }

    @Test
    fun availableSeasonShowsAvailable() {
        assertEquals(
            DiscoverEpisodeStatus.AVAILABLE,
            discoverEpisodeStatus(
                inLibrary = false,
                requestStatus = RequestStatus.COMPLETED,
                availability = SeerrAvailability.AVAILABLE,
            ),
        )
    }

    @Test
    fun unresistedEpisodeIsRequestable() {
        assertEquals(
            DiscoverEpisodeStatus.REQUESTABLE,
            discoverEpisodeStatus(
                inLibrary = false,
                requestStatus = RequestStatus.UNKNOWN,
                availability = SeerrAvailability.UNKNOWN,
            ),
        )
    }

    @Test
    fun tapPlaysLibraryEpisodeBeforeRequesting() {
        assertEquals(
            DiscoverEpisodeTapAction.PLAY,
            discoverEpisodeTapAction(inLibrary = true, canRequest = true, streamConfigured = true),
        )
    }

    @Test
    fun tapOnMissingEpisodeRequestsFirst() {
        assertEquals(
            DiscoverEpisodeTapAction.REQUEST,
            discoverEpisodeTapAction(inLibrary = false, canRequest = true, streamConfigured = true),
        )
    }

    @Test
    fun tapFallsBackToStreamWithoutRequestPermission() {
        assertEquals(
            DiscoverEpisodeTapAction.STREAM,
            discoverEpisodeTapAction(inLibrary = false, canRequest = false, streamConfigured = true),
        )
        assertEquals(
            DiscoverEpisodeTapAction.NONE,
            discoverEpisodeTapAction(inLibrary = false, canRequest = false, streamConfigured = false),
        )
    }
}
