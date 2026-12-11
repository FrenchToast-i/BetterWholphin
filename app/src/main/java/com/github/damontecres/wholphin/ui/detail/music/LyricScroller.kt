package com.github.damontecres.wholphin.ui.detail.music

import org.jellyfin.sdk.model.api.LyricDto
import org.jellyfin.sdk.model.api.LyricLine

/**
 * Where the lyrics are, as arithmetic rather than as a list.
 *
 * A lyric sheet on a television is read from the sofa: the line being sung is the only one the eye
 * should land on, and everything around it is context that fades with distance. That is a
 * question about the *scroll position*, not about a playlist of items, so the sheet is drawn as
 * a column that moves rather than a `LazyColumn`: no focused card can be sliced by a lazy
 * viewport, and no focus is taken from the remote when a viewer only wants to read.
 *
 * The timing rules live here, pure and tested, because "which line is current" is the one thing
 * that must not be off by one when a song starts with an instrumental intro: [indexAt] returns
 * null until the first timed line, so the sheet centres the first line and does not light it too
 * early.
 */
internal object LyricScroller {
    /** Timer lines before the first timed line belong to the intro; none of them is current yet. */
    fun indexAt(
        lines: List<LyricLine>,
        positionMs: Long?,
    ): Int? {
        if (positionMs == null || lines.isEmpty()) return null
        var index: Int? = null
        lines.forEachIndexed { i, line ->
            val start = line.start?.ticksToMs() ?: return@forEachIndexed
            if (positionMs >= start) index = i
        }
        return index
    }

    /**
     * Whether a line is a breath between verses rather than words.
     *
     * A Jellyfin lyric sheet uses blank lines between verses. They are real lines (they count
     * against timing) but drawing nothing for them leaves a gap that reads as a dropped line, so
     * they are drawn as a small mark instead.
     */
    fun isBreak(line: LyricLine): Boolean = line.text.isBlank()

    /** Whether the file's lyrics carry timings at all. */
    fun hasTiming(lyrics: LyricDto?): Boolean = lyrics?.lyrics?.any { it.start != null } == true
}

/** Jellyfin ticks are 100ns; a millisecond is ten thousand of them. */
internal fun Long.ticksToMs(): Long = this / 10_000L
