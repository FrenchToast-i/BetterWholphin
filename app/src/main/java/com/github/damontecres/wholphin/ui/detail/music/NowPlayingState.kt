package com.github.damontecres.wholphin.ui.detail.music

import androidx.compose.runtime.Stable
import com.github.damontecres.wholphin.data.model.AudioItem
import com.github.damontecres.wholphin.services.BackdropResult
import com.github.damontecres.wholphin.services.MusicServiceState
import com.github.damontecres.wholphin.services.StarNowPlaying

@Stable
internal data class NowPlayingState(
    val musicServiceState: MusicServiceState,
    val currentMediaItem: AudioItem? = null,
    val lyrics: LyricSheet? = null,
    val lyricOutcome: LyricOutcome = LyricOutcome.NoLyrics,
    val currentLyricIndex: Int? = null,
    val visualizerPermissions: Boolean = false,
    val backdropResult: BackdropResult = BackdropResult.NONE,
    val radioNowPlaying: StarNowPlaying? = null,
    val radioPositionMs: Long? = null,
    val radioReachable: Boolean? = null,
) {
    val hasLyrics: Boolean get() = lyrics != null && lyrics.lyrics.isNotEmpty()

    /**
     * Whether the file's lyrics carry timings.
     *
     * An untimed sheet is a poem, not a karaoke track: it draws whole and the current line is never
     * lit, because lighting line one from the first second of the song would be a lie.
     */
    val hasTimedLyrics: Boolean get() = LyricScroller.hasTiming(lyrics)

    /** Whether the lyric carries word cues (a TTML source), not only line times. */
    val hasWordLyrics: Boolean get() = WordHighlight.hasCues(lyrics?.lyrics.orEmpty())
}
