package com.github.damontecres.wholphin.ui.main

import androidx.compose.foundation.gestures.BringIntoViewSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Home's shelf scroll spec and the compact-hero settle guard.
 */
class HomeScrollSpecTest {
    private val fallback =
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(
                offset: Float,
                size: Float,
                containerSize: Float,
            ): Float = offset - 10f
        }

    @Test
    fun `while the hero is expanded the platform minimal scroll is used`() {
        val spec = HomeBringIntoViewSpec(shelfTopPx = 340f, fallback = fallback)
        assertEquals(90f, spec.calculateScrollDistance(offset = 100f, size = 50f, containerSize = 1000f))
    }

    @Test
    fun `in the shelves the focused shelf aligns below the top bar`() {
        val spec = HomeBringIntoViewSpec(shelfTopPx = 340f, fallback = fallback)
        spec.alignShelvesToTop = true
        assertEquals(-140f, spec.calculateScrollDistance(offset = 200f, size = 50f, containerSize = 1000f))
    }

    @Test
    fun `a leading compact hero is reset when partially scrolled`() {
        assertTrue(shouldResetCompactHeroScroll(firstVisibleItemIndex = 0, firstVisibleItemScrollOffset = 1, compactHeroPx = 544))
        assertTrue(shouldResetCompactHeroScroll(firstVisibleItemIndex = 0, firstVisibleItemScrollOffset = 300, compactHeroPx = 544))
        assertFalse(shouldResetCompactHeroScroll(firstVisibleItemIndex = 0, firstVisibleItemScrollOffset = 0, compactHeroPx = 544))
        assertFalse(shouldResetCompactHeroScroll(firstVisibleItemIndex = 0, firstVisibleItemScrollOffset = 544, compactHeroPx = 544))
    }

    @Test
    fun `once the hero has scrolled off it is not pulled back`() {
        assertFalse(shouldResetCompactHeroScroll(firstVisibleItemIndex = 1, firstVisibleItemScrollOffset = 0, compactHeroPx = 544))
        assertFalse(shouldResetCompactHeroScroll(firstVisibleItemIndex = 2, firstVisibleItemScrollOffset = 100, compactHeroPx = 544))
    }
}
