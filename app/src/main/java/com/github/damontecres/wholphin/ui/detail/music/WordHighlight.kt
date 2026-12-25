/**
 * The lyric sheet: the model the page reads, and the karaoke fill that moves along a word-timed
 * line.
 *
 * The ArchiveTune Lyrics plugin turns TTML into Jellyfin's own lyric answer, so a word-timed lyric
 * needs no second route and no plugin knowledge. `org.jellyfin.sdk` 1.7.1's `LyricLine` has only
 * `Text` and `Start` and skips keys it does not know, so the answer is read here into
 * [LyricSheetLine], which keeps `Cues`: a character range in the line and its start and end.
 *
 * One unit rule: every cue time in this file is Jellyfin ticks (10,000,000 per second), and the
 * position handed to [WordHighlight] is in ticks too. The page's milliseconds are moved to ticks by
 * `LyricClock` once.
 */
package com.github.damontecres.wholphin.ui.detail.music

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * The karaoke fill: which words of the current line are being sung right now.
 *
 * Everything before the word being sung is lit, the word being sung is lit to the part of its time
 * that has passed, and everything after it waits in the line's normal ink. Before the first cue the
 * line is unlit; after the last one it is fully lit until the next line takes the middle of the
 * sheet.
 *
 * A line with no cues (LRC and KuGou answers are line-timed only) returns null, which tells the
 * sheet to draw the line whole in its "current" style.
 */
internal object WordHighlight {
    /**
     * Where the fill ends, as a fraction of the line's text, or null when the line has no cues.
     *
     * [positionTicks] is the song's own clock in the cues' own unit, already corrected by the
     * lyric offset. A millisecond compared with a tick is off by 10,000, which reads as a lyric
     * that never advances.
     */
    fun progress(
        cues: List<WordCue>?,
        textLength: Int,
        positionTicks: Long?,
    ): Float? {
        val fill = fill(cues, textLength, positionTicks) ?: return null
        return if (fill.currentStart != null && fill.currentEnd != null) {
            // The line fill steps a whole character at a time, as it always has.
            val within =
                (fill.currentStart + (fill.currentEnd - fill.currentStart) * fill.currentFraction)
                    .toInt()
                    .coerceIn(fill.currentStart, fill.currentEnd)
            within.toFloat() / textLength
        } else {
            fill.sungEnd.toFloat() / textLength
        }
    }

    /**
     * The three inks of a word-timed line at [positionTicks]: how much is already sung, and the
     * word (or syllable) being sung now. [sungEnd] is the character where the current word starts
     * (all text before it is sung). [currentStart]/[currentEnd] are the active cue's character
     * range and [currentFraction] is how far through its own duration it is, 0..1.
     *
     * Returns null when the line has no cues or no position.
     */
    fun fill(
        cues: List<WordCue>?,
        textLength: Int,
        positionTicks: Long?,
    ): WordFill? {
        if (cues.isNullOrEmpty() || textLength <= 0 || positionTicks == null) return null
        val sorted = cues.filter { it.start != null || it.end != null }
        if (sorted.isEmpty()) return null
        val position = positionTicks
        val firstStart = sorted.first().start
        // Before the first word the line waits, unlit: a line that lights up at its start time
        // but is not yet sung reads as a broken clock.
        if (firstStart != null && position < firstStart) return WordFill(0, null, null, 0f)
        var sungCharacters = 0
        for (cue in sorted) {
            val start = cue.start ?: continue
            val end = cue.end ?: start
            val from = cue.position?.coerceIn(0, textLength) ?: 0
            val to = cue.endPosition?.coerceIn(from, textLength) ?: from
            if (to <= from) continue
            // A cue is finished only past its end, and a cue whose end is its start (a syllable
            // with no length of its own) is finished at once.
            when {
                position >= start -> {
                    if (position >= end) {
                        sungCharacters = maxOf(sungCharacters, to)
                    } else {
                        val span = (end - start).coerceAtLeast(1)
                        val part = ((position - start).toFloat() / span).coerceIn(0f, 1f)
                        return WordFill(sungCharacters, from, to, part)
                    }
                }
                else -> {
                    // A gap between the previous word and the next one: nothing is active now.
                    return WordFill(sungCharacters, null, null, 0f)
                }
            }
        }
        // Past the last cue, or a cue with no start, the line is as far as it has got. A line
        // that has begun is never left half-lit by arithmetic: if every cue was passed, the whole
        // line is sung.
        val lastEnd = sorted.mapNotNull { it.end }.maxOrNull()
        return if (lastEnd != null && position >= lastEnd) {
            WordFill(textLength, null, null, 1f)
        } else {
            WordFill(sungCharacters, null, null, 0f)
        }
    }

    /** Whether any line of the sheet carries word cues; false means a line-by-line lyric. */
    fun hasCues(lines: List<LyricSheetLine>): Boolean = lines.any { line -> !line.cues.isNullOrEmpty() }

    /**
     * Each line's unsung share, 0..1: what fraction of the text waits for its word.
     *
     * The sheet draws the lit part and the waiting part of every visible line, so this is computed
     * once for all lines rather than inside the draw. A line with no cues, or one that is not
     * current, is 0 (nothing waits): it is drawn in its own style.
     */
    fun waitingShares(
        lines: List<LyricSheetLine>,
        current: Int?,
        positionTicks: Long?,
    ): List<Float> =
        lines.mapIndexed { index, line ->
            if (current != index) {
                0f
            } else {
                1f - (progress(line.cues, line.text.length, positionTicks) ?: 1f)
            }
        }
}

/** The current fill of a word-timed line, in line characters. */
internal data class WordFill(
    val sungEnd: Int,
    val currentStart: Int?,
    val currentEnd: Int?,
    val currentFraction: Float,
)

/**
 * One line of a lyric answer, as this app reads it.
 *
 * The server sends `Text`, `Start` and — from a word-timed source — `Cues`. Keeping our own model
 * means the sheet is built from exactly the fields it uses, and a server that sends more (a future
 * `End`, a translation track) is not a crash.
 */
@Serializable
internal data class LyricSheetLine(
    @SerialName("Text") val text: String = "",
    /** Start in Jellyfin ticks (10,000,000 per second). */
    @SerialName("Start") val start: Long? = null,
    @SerialName("Cues") val cues: List<WordCue>? = null,
) {
    /** The line's start in milliseconds, or null when it is not timed. */
    val startMs: Long? get() = start?.let { LyricsParse.ticksToMs(it) }
}

/** A word (or a syllable) inside a line: a character range and the time it is sung, in ticks. */
@Serializable
internal data class WordCue(
    @SerialName("Position") val position: Int? = null,
    @SerialName("EndPosition") val endPosition: Int? = null,
    @SerialName("Start") val start: Long? = null,
    @SerialName("End") val end: Long? = null,
)

/** The parts of a lyric answer the sheet reads. */
@Serializable
internal data class LyricSheet(
    @SerialName("Lyrics") val lyrics: List<LyricSheetLine> = emptyList(),
    @SerialName("Metadata") val metadata: LyricSheetMetadata? = null,
) {
    /** The file's offset in milliseconds: a positive offset moves the sheet later. */
    val offsetMs: Long
        get() = metadata?.offset?.let { LyricsParse.ticksToMs(it) } ?: 0L
}

/** The tags a lyric file carries; only the offset is used. */
@Serializable
internal data class LyricSheetMetadata(
    @SerialName("Offset") val offset: Long? = null,
    @SerialName("IsSynced") val isSynced: Boolean? = null,
    @SerialName("Author") val author: String? = null,
    @SerialName("Creator") val creator: String? = null,
)
