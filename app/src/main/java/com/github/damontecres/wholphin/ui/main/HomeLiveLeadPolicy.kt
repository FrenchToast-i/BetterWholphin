package com.github.damontecres.wholphin.ui.main

import java.time.Duration
import java.time.LocalDateTime

/**
 * Which live programme should lead the home page.
 *
 * The live rail is fed from the tuner in channel order. A 48-hour placeholder on the first channel
 * therefore used to become the hero, with the actual programme pushed into the rail. Prefer a live
 * programme that fits a normal broadcast window, but only as a ranking: a 24-hour news channel is
 * still live TV and stays in the rail. When nothing is bounded, keep the first item rather than
 * inventing a lead.
 */
object HomeLiveLeadPolicy {
    private val MAX_LEAD_DURATION = Duration.ofHours(12)

    fun <T> pick(
        items: List<T>,
        start: (T) -> LocalDateTime?,
        end: (T) -> LocalDateTime?,
    ): T? {
        if (items.isEmpty()) return null
        val bounded =
            items.filter { item ->
                val itemStart = start(item)
                val itemEnd = end(item)
                itemStart != null &&
                    itemEnd != null &&
                    itemEnd.isAfter(itemStart) &&
                    Duration.between(itemStart, itemEnd) <= MAX_LEAD_DURATION
            }
        return bounded.firstOrNull() ?: items.first()
    }
}
