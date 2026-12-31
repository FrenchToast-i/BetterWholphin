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

    private fun spec(
        currentScrollPx: Int,
        shelfTopPx: Float = 340f,
        compactHeroPx: Float = 272f,
        leadingShelfStartPx: Float = 290f,
    ): HomeBringIntoViewSpec =
        HomeBringIntoViewSpec(
            shelfTopPx = shelfTopPx,
            compactHeroPx = compactHeroPx,
            leadingShelfStartPx = leadingShelfStartPx,
            currentScrollPx = { currentScrollPx },
            fallback = fallback,
        )

    @Test
    fun `while the hero holds focus the list stays anchored at the top`() {
        val spec = spec(currentScrollPx = 0)
        // Play in the expanded hero used to be pivoted to 30% of the viewport by the platform
        // spec, scrolling the carousel off the top after it had just expanded.
        assertEquals(0f, spec.calculateScrollDistance(offset = 842f, size = 92f, containerSize = 1080f))
    }

    @Test
    fun `returning focus to the hero scrolls back to the top`() {
        val spec = spec(currentScrollPx = 300)
        assertEquals(-300f, spec.calculateScrollDistance(offset = 200f, size = 50f, containerSize = 1000f))
    }

    @Test
    fun `in the shelves the focused shelf aligns below the top bar`() {
        val spec = spec(currentScrollPx = 600)
        spec.alignShelvesToTop = true
        assertEquals(-140f, spec.calculateScrollDistance(offset = 200f, size = 50f, containerSize = 1000f))
    }

    @Test
    fun `the leading shelf at rest does not scroll down into the compact hero`() {
        // List at offset 0, first shelf card at its natural position below the compact hero.
        val spec = spec(currentScrollPx = 0)
        spec.alignShelvesToTop = true
        assertEquals(0f, spec.calculateScrollDistance(offset = 344f, size = 158f, containerSize = 1080f))
    }

    @Test
    fun `returning from the second shelf to the leading shelf lands at offset zero in one scroll`() {
        // Scrolled so the leading shelf is the first visible item: 290 + 114 = 404.
        val spec = spec(currentScrollPx = 404)
        spec.alignShelvesToTop = true
        assertEquals(-404f, spec.calculateScrollDistance(offset = -60f, size = 158f, containerSize = 1080f))
    }

    @Test
    fun `an item above the viewport while the list is at the top stays at the top`() {
        val spec = spec(currentScrollPx = 0)
        spec.alignShelvesToTop = true
        assertEquals(0f, spec.calculateScrollDistance(offset = -50f, size = 158f, containerSize = 1080f))
    }

    @Test
    fun `an unknown scroll position keeps the standard shelf alignment`() {
        val spec = spec(currentScrollPx = -1)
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
