package com.github.damontecres.wholphin.ui.search

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A finished library search may only be published for the query that is still on screen, so a
 * slow older answer cannot replace the newer query's results (and the state is a plain map, not
 * a Compose snapshot map read from other threads).
 */
class SearchResultGenerationTest {
    @Test
    fun `current generation and query is published`() {
        assertTrue(isCurrentSearch(generation = 2, currentGeneration = 2, query = "alien", currentQuery = "alien"))
    }

    @Test
    fun `stale generation is dropped`() {
        assertFalse(isCurrentSearch(generation = 1, currentGeneration = 2, query = "alien", currentQuery = "alien"))
    }

    @Test
    fun `older query is dropped even in the same generation`() {
        assertFalse(isCurrentSearch(generation = 2, currentGeneration = 2, query = "ali", currentQuery = "alien"))
    }

    @Test
    fun `cleared query rejects an in-flight result`() {
        assertFalse(isCurrentSearch(generation = 2, currentGeneration = 3, query = "alien", currentQuery = null))
    }

    @Test
    fun `search state starts with an empty plain map`() {
        val state = SearchState()
        assertTrue(state.results.isEmpty())
        val updated = state.copy(results = state.results + (org.jellyfin.sdk.model.api.BaseItemKind.MOVIE to SearchResult.NoQuery))
        assertTrue(updated.results.isNotEmpty())
        assertTrue(state.results.isEmpty())
    }
}
