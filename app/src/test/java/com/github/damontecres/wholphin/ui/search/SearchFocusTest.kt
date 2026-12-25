package com.github.damontecres.wholphin.ui.search

import com.github.damontecres.wholphin.data.model.DiscoverItem
import io.mockk.mockk
import org.jellyfin.sdk.model.api.BaseItemKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Where Search puts focus: Down from the field, and the handoff after an explicit search.
 * These are pure decisions over the results the page is drawing.
 */
class SearchFocusTest {
    private val movie = BaseItemKind.MOVIE
    private val series = BaseItemKind.SERIES
    private val nonEmpty = SearchResult.Success(listOf(null))
    private val empty = SearchResult.Success(emptyList())
    private val seerrNonEmpty = SearchResult.SuccessSeerr(listOf(mockk<DiscoverItem>()))

    @Test
    fun `Down from an empty field reaches the newest recent search before trending`() {
        assertEquals(
            SearchDownTarget.RecentSearch,
            searchDownTarget(
                query = "",
                isLibraryTab = true,
                combinedMode = false,
                includedSearchableTypes = listOf(movie),
                results = emptyMap(),
                combinedResult = SearchResult.NoQuery,
                seerrResult = SearchResult.NoQuery,
                discoverVisible = false,
                hasRecentSearches = true,
                livingRoom = false,
            ),
        )
        assertEquals(
            SearchDownTarget.Trending,
            searchDownTarget(
                query = "",
                isLibraryTab = true,
                combinedMode = false,
                includedSearchableTypes = listOf(movie),
                results = emptyMap(),
                combinedResult = SearchResult.NoQuery,
                seerrResult = SearchResult.NoQuery,
                discoverVisible = false,
                hasRecentSearches = false,
                livingRoom = false,
            ),
        )
        assertNull(
            searchDownTarget(
                query = "",
                isLibraryTab = true,
                combinedMode = false,
                includedSearchableTypes = listOf(movie),
                results = emptyMap(),
                combinedResult = SearchResult.NoQuery,
                seerrResult = SearchResult.NoQuery,
                discoverVisible = false,
                hasRecentSearches = false,
                livingRoom = true,
            ),
        )
    }

    @Test
    fun `Down from a non-empty field reaches the first per-type row with results`() {
        val target =
            searchDownTarget(
                query = "alien",
                isLibraryTab = true,
                combinedMode = false,
                includedSearchableTypes = listOf(movie, series),
                results = mapOf(movie to empty, series to nonEmpty),
                combinedResult = SearchResult.NoQuery,
                seerrResult = SearchResult.NoQuery,
                discoverVisible = false,
                hasRecentSearches = true,
                livingRoom = false,
            )
        assertEquals(SearchDownTarget.ResultRow(RESULTS_START + 1), target)
    }

    @Test
    fun `Down from a non-empty field reaches the combined grid row`() {
        val target =
            searchDownTarget(
                query = "alien",
                isLibraryTab = true,
                combinedMode = true,
                includedSearchableTypes = listOf(movie, series),
                results = emptyMap(),
                combinedResult = nonEmpty,
                seerrResult = SearchResult.NoQuery,
                discoverVisible = true,
                hasRecentSearches = true,
                livingRoom = false,
            )
        assertEquals(SearchDownTarget.ResultRow(COMBINED_ROW), target)
    }

    @Test
    fun `Down from a combined search with no library hits reaches the TMDB shelf`() {
        val target =
            searchDownTarget(
                query = "alien",
                isLibraryTab = true,
                combinedMode = true,
                includedSearchableTypes = listOf(movie),
                results = emptyMap(),
                combinedResult = empty,
                seerrResult = SearchResult.NoQuery,
                discoverVisible = false,
                hasRecentSearches = false,
                livingRoom = false,
            )
        assertEquals(SearchDownTarget.TmdbShelf, target)
    }

    @Test
    fun `Down from the Discover tab reaches its grid`() {
        val target =
            searchDownTarget(
                query = "alien",
                isLibraryTab = false,
                combinedMode = true,
                includedSearchableTypes = listOf(movie),
                results = emptyMap(),
                combinedResult = SearchResult.NoQuery,
                seerrResult = nonEmptyForDiscover(),
                discoverVisible = true,
                hasRecentSearches = false,
                livingRoom = false,
            )
        assertEquals(SearchDownTarget.ResultRow(SEERR_ROW), target)
    }

    @Test
    fun `An explicit search waits for still-searching types before landing`() {
        val landing =
            searchFocusLanding(
                isLibraryTab = true,
                combinedMode = false,
                includedSearchableTypes = listOf(movie, series),
                results = mapOf(movie to SearchResult.Searching, series to empty),
                combinedResult = SearchResult.NoQuery,
                seerrResult = SearchResult.NoQuery,
                discoverVisible = false,
            )
        assertEquals(SearchFocusLanding.Waiting, landing)
    }

    @Test
    fun `An explicit search lands on the first non-empty type row, not an empty one`() {
        val landing =
            searchFocusLanding(
                isLibraryTab = true,
                combinedMode = false,
                includedSearchableTypes = listOf(movie, series),
                results = mapOf(movie to empty, series to nonEmpty),
                combinedResult = SearchResult.NoQuery,
                seerrResult = SearchResult.NoQuery,
                discoverVisible = false,
            )
        assertEquals(SearchFocusLanding.ResultRow(RESULTS_START + 1), landing)
    }

    @Test
    fun `An explicit search with no library hits lands on the TMDB shelf`() {
        val landing =
            searchFocusLanding(
                isLibraryTab = true,
                combinedMode = false,
                includedSearchableTypes = listOf(movie, series),
                results = mapOf(movie to empty, series to empty),
                combinedResult = SearchResult.NoQuery,
                seerrResult = SearchResult.NoQuery,
                discoverVisible = false,
            )
        assertEquals(SearchFocusLanding.TmdbShelf, landing)
    }

    @Test
    fun `A combined search lands on the grid row`() {
        assertEquals(
            SearchFocusLanding.ResultRow(COMBINED_ROW),
            searchFocusLanding(
                isLibraryTab = true,
                combinedMode = true,
                includedSearchableTypes = listOf(movie),
                results = emptyMap(),
                combinedResult = nonEmpty,
                seerrResult = SearchResult.NoQuery,
                discoverVisible = false,
            ),
        )
    }

    @Test
    fun `The Discover tab lands on its own grid row`() {
        assertEquals(
            SearchFocusLanding.ResultRow(SEERR_ROW),
            searchFocusLanding(
                isLibraryTab = false,
                combinedMode = true,
                includedSearchableTypes = listOf(movie),
                results = emptyMap(),
                combinedResult = SearchResult.NoQuery,
                seerrResult = nonEmptyForDiscover(),
                discoverVisible = true,
            ),
        )
    }

    @Test
    fun `Only results that draw a row get a LazyColumn item`() {
        assertEquals(true, nonEmpty.drawsRow())
        assertEquals(true, seerrNonEmpty.drawsRow())
        assertEquals(false, empty.drawsRow())
        assertEquals(false, SearchResult.SuccessSeerr(emptyList()).drawsRow())
        assertEquals(false, SearchResult.NoQuery.drawsRow())
        assertEquals(false, null.drawsRow())
        assertEquals(true, SearchResult.Searching.drawsRow())
        assertEquals(true, SearchResult.Error(RuntimeException("boom")).drawsRow())
    }

    @Test
    fun `A per-type result row maps back to its included type index`() {
        assertEquals(0, searchTypeIndexForRow(RESULTS_START))
        assertEquals(1, searchTypeIndexForRow(RESULTS_START + 1))
        assertEquals(2, searchTypeIndexForRow(RESULTS_START + 2))
    }

    private fun nonEmptyForDiscover() = SearchResult.SuccessSeerr(listOf<DiscoverItem>(mockk()))
}
