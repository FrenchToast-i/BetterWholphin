package com.github.damontecres.wholphin.services.tvprovider

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class WatchNextPolicyTest {
    @Test
    fun `last played becomes epoch milliseconds`() {
        val time = LocalDateTime.of(2026, 12, 23, 19, 30, 0)
        val millis = watchNextEngagementMillis(time, nowMillis = 123L)
        assertEquals(time.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), millis)
    }

    @Test
    fun `missing last played falls back to now`() {
        assertEquals(123L, watchNextEngagementMillis(null, nowMillis = 123L))
    }

    @Test
    fun `dismissed ids are kept while still potential and forgotten afterwards`() {
        val dismissed =
            mergeDismissedIds(
                previouslyDismissed = setOf("movie-a", "old-show"),
                userRemovedIds = listOf("episode-b"),
                potentialIds = listOf("movie-a", "episode-b", "movie-c"),
            )
        assertEquals(setOf("movie-a", "episode-b"), dismissed)
    }

    @Test
    fun `only new non dismissed ids are added`() {
        val additions =
            selectWatchNextAdditions(
                potentialIds = listOf("a", "b", "c", "d"),
                currentIds = listOf("a"),
                dismissedIds = setOf("c"),
            )
        assertEquals(listOf("b", "d"), additions)
    }
}
