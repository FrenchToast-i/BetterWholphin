package com.github.damontecres.wholphin.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the taste model behind the For You row: recent viewing decides the genre weights, keys are
 * case-insensitive, and an empty history leaves every genre equal (an empty map).
 */
class TasteProfileServiceTest {
    @Test
    fun mostRecentGenreOutweighsOlderOnes() {
        // Newest first: the two newest titles are comedies, the oldest is a drama.
        val affinity =
            genreAffinity(
                listOf(
                    listOf("Comedy"),
                    listOf("Comedy"),
                    listOf("Drama"),
                ),
            )
        assertEquals(1.0, affinity.getValue("comedy"), 0.0001)
        assertTrue(affinity.getValue("drama") < affinity.getValue("comedy"))
    }

    @Test
    fun genreMatchingIsCaseInsensitive() {
        val affinity = genreAffinity(listOf(listOf("Science Fiction")))
        assertEquals(1.0, affinity.getValue("science fiction"), 0.0001)
        val mixed = genreAffinity(listOf(listOf("Science Fiction"), listOf("science fiction")))
        assertEquals(1, mixed.size)
        assertEquals(1.0, mixed.getValue("science fiction"), 0.0001)
    }

    @Test
    fun emptyHistoryLeavesEveryCandidateEqual() {
        assertTrue(genreAffinity(emptyList()).isEmpty())
        assertTrue(genreAffinity(listOf(emptyList())).isEmpty())
    }
}
