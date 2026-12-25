package com.github.damontecres.wholphin.ui.playback

import androidx.media3.common.C
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks

/**
 * A text track that the player found in a live provider stream itself.
 *
 * Jellyfin's Live TV channel probe only reports the video and audio streams of an M3U tuner
 * source; it does not see a WebVTT rendition inside the provider's HLS master playlist (the
 * Jellysports captions). ExoPlayer does see it, so the player exposes those text tracks in the
 * captions menu under [INDEX_BASE] indices that cannot collide with a Jellyfin stream index.
 */
data class LiveCaptionTrack(
    val index: Int,
    val groupIndex: Int,
    val language: String?,
    val label: String?,
) {
    val displayTitle: String
        get() =
            label?.takeIf { it.isNotBlank() }
                ?: language?.takeIf { it.isNotBlank() }
                ?: "CC"
}

object LiveCaptionTracks {
    /** First synthetic subtitle index for a text track discovered in the player's stream. */
    const val INDEX_BASE = 10_000

    fun isLiveCaptionIndex(index: Int?): Boolean = index != null && index >= INDEX_BASE

    /** Text track groups currently offered by the player, in player order. */
    fun fromTracks(tracks: Tracks): List<LiveCaptionTrack> {
        val result = mutableListOf<LiveCaptionTrack>()
        var next = INDEX_BASE
        tracks.groups.forEachIndexed { groupIndex, group ->
            if (group.type == C.TRACK_TYPE_TEXT && group.isSupported && group.length > 0) {
                val format = group.getTrackFormat(0)
                result.add(
                    LiveCaptionTrack(
                        index = next++,
                        groupIndex = groupIndex,
                        language = format.language,
                        label = format.label,
                    ),
                )
            }
        }
        return result
    }

    fun toSimpleStreams(tracks: List<LiveCaptionTrack>): List<SimpleMediaStream> =
        tracks.map {
            SimpleMediaStream(index = it.index, streamTitle = null, displayTitle = it.displayTitle)
        }

    private fun normalize(language: String?): String? =
        language?.trim()?.lowercase()?.takeIf { it.isNotEmpty() && it != "und" }

    private fun matches(track: LiveCaptionTrack, language: String?): Boolean {
        val wanted = normalize(language) ?: return false
        val actual = normalize(track.language)
        if (actual != null && (actual == wanted || actual.startsWith(wanted) || wanted.startsWith(actual))) {
            return true
        }
        val label = track.label?.lowercase().orEmpty()
        return when (wanted) {
            "en", "eng", "english" -> label.contains("english")
            else -> label.contains(wanted)
        }
    }

    /**
     * The caption track to turn on when the provider stream arrives with captions and the viewer
     * has not picked one: the preferred subtitle language, then English, then the first track.
     */
    fun pickDefault(
        tracks: List<LiveCaptionTrack>,
        preferredLanguage: String?,
    ): LiveCaptionTrack? {
        if (tracks.isEmpty()) return null
        return tracks.firstOrNull { matches(it, preferredLanguage) }
            ?: tracks.firstOrNull { matches(it, "en") }
            ?: tracks.first()
    }

    /** Track selection parameters with [track] selected, or text tracks disabled when null. */
    fun applySelection(
        parameters: TrackSelectionParameters,
        tracks: Tracks,
        track: LiveCaptionTrack?,
    ): TrackSelectionParameters {
        val builder =
            parameters
                .buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
        if (track == null) {
            return builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
        }
        val group = tracks.groups.getOrNull(track.groupIndex) ?: return parameters
        return builder
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, 0))
            .build()
    }
}
