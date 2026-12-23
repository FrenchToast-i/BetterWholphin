package com.github.damontecres.wholphin.services.tvprovider

import java.time.LocalDateTime
import java.time.ZoneId

/**
 * The launcher orders and expires Play Next rows by [WatchNextProgram.LAST_ENGAGEMENT_TIME_UTC_MILLIS],
 * which is milliseconds since the epoch. Jellyfin's last played time is a [LocalDateTime], so it
 * has to be converted to milliseconds; sending epoch seconds put every row in 1970.
 */
internal fun watchNextEngagementMillis(
    lastPlayed: LocalDateTime?,
    nowMillis: Long = System.currentTimeMillis(),
): Long =
    lastPlayed?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli() ?: nowMillis

/**
 * Ids the viewer removed from the launcher row stay hidden while they are still offered by the
 * server. Once the server stops offering an item (it was watched, or left Next Up), the id is
 * forgotten so a later rewatch can appear again.
 */
internal fun mergeDismissedIds(
    previouslyDismissed: Set<String>,
    userRemovedIds: Collection<String>,
    potentialIds: Collection<String>,
): Set<String> {
    val potential = potentialIds.toSet()
    return (previouslyDismissed + userRemovedIds).filterTo(LinkedHashSet()) { it in potential }
}

/**
 * Potential ids that are not already on the launcher row and were not dismissed by the viewer.
 */
internal fun selectWatchNextAdditions(
    potentialIds: List<String>,
    currentIds: Collection<String>,
    dismissedIds: Set<String>,
): List<String> {
    val current = currentIds.toSet()
    return potentialIds.filter { it !in current && it !in dismissedIds }
}
