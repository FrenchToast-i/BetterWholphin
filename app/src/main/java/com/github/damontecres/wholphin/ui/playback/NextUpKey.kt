package com.github.damontecres.wholphin.ui.playback

import androidx.compose.ui.input.key.Key

/**
 * The remote's "Next" key during playback.
 *
 * A viewer who already knows what happens after this episode does not want to wait out the
 * next-up countdown and press again; the countdown exists for the viewer who might have fallen
 * asleep. `Key.MediaNext` is the standard key for that, and it goes straight to the next episode
 * through the same `playNextUp()` every other "next" path uses.
 *
 * A live channel never takes it: next there is another game, not an episode, and the channel
 * keys already step through the games.
 */
object NextUpKey {
    /** Whether [key] should jump to the next episode now. */
    fun isNextEpisode(
        key: Key,
        isLive: Boolean,
    ): Boolean = !isLive && key == Key.MediaNext
}
