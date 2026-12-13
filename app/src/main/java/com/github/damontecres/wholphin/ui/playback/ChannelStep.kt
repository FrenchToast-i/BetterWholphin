package com.github.damontecres.wholphin.ui.playback

import java.util.UUID

/**
 * One tuner channel, in the guide's order.
 *
 * The player already has the channel on the screen; this is only what a channel-up/down press
 * needs to name the next one before the stream request starts.
 */
data class LiveChannel(
    val id: UUID,
    val number: String?,
    val name: String,
    /** What is on now, when the tuner told us. Used by the player's channel guide. */
    val now: String? = null,
)

/**
 * Which channel a channel-up/down press tunes.
 *
 * Channel surfing wraps: a viewer pressing up on the last channel expects the first one, not a
 * dead key. An unknown current channel starts at the first (forward) or last (backward) row,
 * which is the only answer left when the tuner list no longer contains the playing channel.
 */
object ChannelStep {
    fun neighbour(
        channels: List<LiveChannel>,
        currentId: UUID?,
        forward: Boolean,
    ): LiveChannel? {
        if (channels.size < 2) return null
        val index = channels.indexOfFirst { it.id == currentId }
        val next =
            when {
                index < 0 -> if (forward) 0 else channels.lastIndex
                forward -> (index + 1) % channels.size
                else -> (index - 1 + channels.size) % channels.size
            }
        return channels.getOrNull(next)?.takeIf { it.id != currentId }
    }
}
