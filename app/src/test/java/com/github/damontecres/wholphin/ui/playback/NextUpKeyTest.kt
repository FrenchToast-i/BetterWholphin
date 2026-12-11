package com.github.damontecres.wholphin.ui.playback

import androidx.compose.ui.input.key.Key
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The "Next" key: a file's next episode, never a live channel's.
 */
class NextUpKeyTest {
    @Test
    fun `media next on a file starts the next episode`() {
        assertTrue(NextUpKey.isNextEpisode(Key.MediaNext, isLive = false))
    }

    @Test
    fun `media next on a live channel is left to the game switcher`() {
        assertFalse(NextUpKey.isNextEpisode(Key.MediaNext, isLive = true))
    }

    @Test
    fun `another key is not next`() {
        assertFalse(NextUpKey.isNextEpisode(Key.MediaPlayPause, isLive = false))
        assertFalse(NextUpKey.isNextEpisode(Key.DirectionRight, isLive = false))
        assertFalse(NextUpKey.isNextEpisode(Key.ChannelUp, isLive = false))
    }
}
