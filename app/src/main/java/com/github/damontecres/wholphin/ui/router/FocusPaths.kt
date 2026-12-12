package com.github.damontecres.wholphin.ui.detail.music

/**
 * The one unit rule for lyric timing.
 *
 * The player reports milliseconds; Jellyfin's lyric answer reports ticks (10,000,000 per second).
 * This is the single place the two are converted, so the page, the sheet and the tests cannot
 * disagree about them: a millisecond compared with a tick is off by a factor of 10,000, which
 * reads as a lyric that never advances. It is named `LyricsParse` because
 * `ui/router/route.kt` on this machine is a different file; do not add a second one.
 */
internal object LyricsParse {
    /** Jellyfin ticks are 100ns; a millisecond is ten thousand of them. */
    fun ticksToMs(ticks: Long): Long = ticks / 10_000L

    /** The song's clock in the lyric's own unit. */
    fun msToTicks(ms: Long): Long = ms * 10_000L
}
