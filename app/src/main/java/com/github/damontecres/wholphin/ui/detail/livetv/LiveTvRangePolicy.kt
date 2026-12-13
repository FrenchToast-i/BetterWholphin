package com.github.damontecres.wholphin.ui.detail.livetv

/**
 * Whether a focus callback should start another guide fetch.
 *
 * The guide paints the first ten channels before it asks for the whole range. A focus callback can
 * arrive in that gap, see only 0..9 loaded, and queue 0..47 while init is already about to fetch
 * 0..47. The mutex serialises the two requests but does not deduplicate them. This policy treats a
 * range that is already loaded or already in flight as answered.
 */
object LiveTvRangePolicy {
    fun shouldFetch(
        fetched: IntRange,
        inFlight: IntRange?,
        requested: IntRange,
    ): Boolean {
        if (requested.isEmpty()) return false
        if (requested.coveredBy(fetched)) return false
        if (inFlight != null && requested.coveredBy(inFlight)) return false
        return true
    }

    private fun IntRange.coveredBy(other: IntRange): Boolean =
        other.isEmpty().not() && first >= other.first && last <= other.last
}
