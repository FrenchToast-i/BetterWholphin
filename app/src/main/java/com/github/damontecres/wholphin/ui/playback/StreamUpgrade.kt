package com.github.damontecres.wholphin.ui.playback

import com.github.damontecres.wholphin.data.model.SeerrAvailability

/**
 * When a stream from the personal server should hand over to the library's own copy.
 *
 * The hand-over happens wherever the viewer is: the library's file is opened at the stream's own
 * timestamp, so the picture carries on from the same second rather than from the title's start.
 * What must be true is that the library actually has a file — a requested title has a Jellyfin item
 * long before it has anything to play — and that Seerr agrees the copy has landed.
 */
object StreamUpgrade {
    /**
     * Whether the session may switch to the Jellyfin copy now.
     *
     * @param availability Seerr's latest word, as read while the page is open.
     * @param libraryItemId The Jellyfin item whose file is here, or null if it is not.
     * @param playable Whether that item has a source the server can actually serve.
     */
    fun shouldUpgrade(
        availability: SeerrAvailability?,
        libraryItemId: Any?,
        playable: Boolean,
    ): Boolean = libraryItemId != null && playable && availability == SeerrAvailability.AVAILABLE

    /**
     * Where the library's copy should start, given where the stream is.
     *
     * A few hundred milliseconds are given back so the first frame of the library's file covers
     * the same instant the viewer was looking at; the seek lands on the nearest keyframe, so the
     * lead is a little slack rather than another jump forward.
     */
    fun handoverPositionMs(streamPositionMs: Long): Long =
        (streamPositionMs - HANDOVER_LEAD_MS).coerceAtLeast(0L)

    /** Enough to cover a seek's keyframe, not enough to replay a line of dialogue. */
    internal const val HANDOVER_LEAD_MS = 400L
}
