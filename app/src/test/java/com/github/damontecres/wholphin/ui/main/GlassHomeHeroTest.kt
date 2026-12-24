package com.github.damontecres.wholphin.ui.main

import org.junit.Assert.assertEquals
import org.junit.Test

class GlassHomeHeroTest {
    @Test
    fun slideIndexMapsVirtualPagesOntoTheDeck() {
        assertEquals(0, glassHeroSlideIndex(0, 3))
        assertEquals(1, glassHeroSlideIndex(1, 3))
        assertEquals(2, glassHeroSlideIndex(2, 3))
        assertEquals(0, glassHeroSlideIndex(3, 3))
        assertEquals(1, glassHeroSlideIndex(1_000_003, 3))
    }

    @Test
    fun slideIndexWrapsNegativePages() {
        assertEquals(2, glassHeroSlideIndex(-1, 3))
        assertEquals(0, glassHeroSlideIndex(-3, 3))
        assertEquals(1, glassHeroSlideIndex(-5, 3))
    }

    @Test
    fun slideIndexHandlesAnEmptyDeck() {
        assertEquals(0, glassHeroSlideIndex(7, 0))
    }

    @Test
    fun pagerOnlySettlesWhenItRestsOffABoundary() {
        assertEquals(false, heroPagerNeedsSettle(scrolling = true, offsetFraction = 0.4f))
        assertEquals(false, heroPagerNeedsSettle(scrolling = false, offsetFraction = 0f))
        assertEquals(false, heroPagerNeedsSettle(scrolling = false, offsetFraction = 0.0005f))
        assertEquals(true, heroPagerNeedsSettle(scrolling = false, offsetFraction = -0.3f))
        assertEquals(true, heroPagerNeedsSettle(scrolling = false, offsetFraction = 0.6f))
    }
}
