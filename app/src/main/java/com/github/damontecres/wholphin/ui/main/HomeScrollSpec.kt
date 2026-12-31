package com.github.damontecres.wholphin.ui.main

import androidx.compose.foundation.gestures.BringIntoViewSpec

/**
 * Keeps Home's shelf focus scrolls below the floating glass bar.
 *
 * While the hero holds focus the list stays anchored at its top: the expanded carousel is the
 * whole page, and the platform's pivot spec would otherwise scroll the focused Play button down
 * to 30% of the viewport as soon as it takes focus. The previous page compensated by scrolling
 * back to item 0 after every return, which fought the expansion animation.
 *
 * Once the hero is collapsed and the viewer is in the shelves, a focus move aligns the focused
 * card at [shelfTopPx], which leaves the row's heading under the top bar's reserved space
 * instead of behind the glass top bar. The leading shelf sits directly below the compact hero, so
 * its natural resting place is list offset 0. Aligning its card to [shelfTopPx] would scroll the
 * compact hero part-way under the top bar, which the settle guard then had to pull back — a
 * second, visible movement. When the requested scroll would land inside the compact hero's own
 * scroll range (between 0 and [compactHeroPx]), the spec returns the distance to offset 0
 * instead. The leading shelf is therefore reached in one continuous scroll whether the viewer
 * arrives from the hero or from the shelf below it, and no focus move can strand the compact
 * hero half-scrolled.
 *
 * Mutable on purpose: the LazyColumn captures the spec once at composition, and the toggle has
 * to take effect for the same frame's focus request that moves out of the hero.
 */
internal class HomeBringIntoViewSpec(
    private val shelfTopPx: Float,
    private val compactHeroPx: Float,
    private val leadingShelfStartPx: Float,
    private val currentScrollPx: () -> Int,
    private val fallback: BringIntoViewSpec,
) : BringIntoViewSpec {
    var alignShelvesToTop: Boolean = false

    /**
     * Current list scroll offset in pixels, or a negative value when it cannot be derived from
     * the visible items. The offset is only needed to recognise the compact-hero zone, which
     * only touches item 0 (the hero) and item 1 (the leading shelf).
     */
    private fun currentScroll(): Int {
        val scroll = currentScrollPx()
        return if (scroll >= 0) scroll else -1
    }

    override fun calculateScrollDistance(
        offset: Float,
        size: Float,
        containerSize: Float,
    ): Float {
        val current = currentScroll()
        if (!alignShelvesToTop) {
            // Hero focus: stay at the top of the page, where the full carousel lives.
            return when {
                current == 0 -> 0f
                current > 0 -> -current.toFloat()
                else -> fallback.calculateScrollDistance(offset, size, containerSize)
            }
        }
        val distance = offset - shelfTopPx
        if (current >= 0) {
            val desired = current + distance
            if (desired < compactHeroPx) {
                // Land on the compact hero's rest position rather than part-way through it.
                return if (current == 0) 0f else -current.toFloat()
            }
        }
        return distance
    }
}

/**
 * Whether the collapsed hero is the leading LazyColumn item but scrolled part-way under the top
 * bar. The caller scrolls back to item 0 so the compact row and its title sit fully below the
 * bar; when the list has moved past item 0 the hero scrolls off the top as normal.
 */
internal fun shouldResetCompactHeroScroll(
    firstVisibleItemIndex: Int,
    firstVisibleItemScrollOffset: Int,
    compactHeroPx: Int,
): Boolean =
    firstVisibleItemIndex == 0 &&
        firstVisibleItemScrollOffset in 1 until compactHeroPx
