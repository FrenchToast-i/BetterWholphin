package com.github.damontecres.wholphin.ui.main

import androidx.compose.foundation.gestures.BringIntoViewSpec

/**
 * Keeps Home's shelf focus scrolls below the floating glass bar.
 *
 * When the hero is expanded, focusing its Play button must not trigger a scroll, so the spec
 * delegates to the platform default. Once the hero is collapsed and the viewer is in the
 * shelves, a focus move aligns the focused card at [shelfTopPx], which leaves the row's heading
 * under the top bar's reserved space instead of behind the glass top bar.
 *
 * Mutable on purpose: the LazyColumn captures the spec once at composition, and the toggle has
 * to take effect for the same frame's focus request that moves out of the hero.
 */
internal class HomeBringIntoViewSpec(
    private val shelfTopPx: Float,
    private val fallback: BringIntoViewSpec,
) : BringIntoViewSpec {
    var alignShelvesToTop: Boolean = false

    override fun calculateScrollDistance(
        offset: Float,
        size: Float,
        containerSize: Float,
    ): Float =
        if (alignShelvesToTop) {
            offset - shelfTopPx
        } else {
            fallback.calculateScrollDistance(offset, size, containerSize)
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
