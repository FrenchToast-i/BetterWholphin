package com.github.damontecres.wholphin.ui.playback

import java.util.UUID

/**
 * A stable, name-based id for a streamed title that the library has no item for yet.
 *
 * The page's overlay, its media session and its notifications all key off an item id. The same
 * title must get the same id every time it is opened — a random one would make every open look
 * like a different item — and it is used in memory only, never written anywhere.
 *
 * The two halves are assembled from a digest of the title with plain arithmetic rather than a
 * packed literal: only stability and uniqueness matter here, not the UUID version nibble.
 */
internal fun stableStreamId(
    tmdbId: Int,
    season: Int?,
    episode: Int?,
): UUID {
    val name = "wholphin-stream:$tmdbId:${season ?: 0}:${episode ?: 0}"
    val a = name.hashCode().toLong() and 0xFFFFFFFFL
    val b = name.reversed().hashCode().toLong() and 0xFFFFFFFFL
    val high = (a shl 32) or b
    val low = ((b shl 32) or a) xor (tmdbId.toLong() shl 8) xor ((season ?: 0).toLong() shl 4) xor (episode ?: 0).toLong()
    return UUID(high, low)
}
