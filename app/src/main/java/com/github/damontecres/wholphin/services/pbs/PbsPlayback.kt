package com.github.damontecres.wholphin.services.pbs

/**
 * What the player does with a PBS KIDS video's address.
 *
 * A PBS stream is not a requested title from the personal stream server, so the player must not
 * ask its stream server for the stream. The Kids page claims the stream's own origin before it
 * opens the player, and the player only opens the address it was given.
 */
object PbsPlayback {
    /**
     * The base address the player holds for this stream, or null when it should not claim one.
     *
     * A PBS video already has its origin claimed by [com.github.damontecres.wholphin.services.PlaybackNetworkGateway.beginPbs],
     * so the player adds no claim of its own: it opens the address as it is.
     */
    fun streamBaseFor(
        pbsVideoId: String?,
        streamServerBase: String?,
    ): String? = if (pbsVideoId != null) null else streamServerBase

    /** Whether a stream that failed may try the next source it was given. */
    fun mayAdvanceSource(
        pbsVideoId: String?,
        hasAnotherSource: Boolean,
    ): Boolean = pbsVideoId == null && hasAnotherSource
}
