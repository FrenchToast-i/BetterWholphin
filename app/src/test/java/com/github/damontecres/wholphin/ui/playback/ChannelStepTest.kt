package com.github.damontecres.wholphin.ui.playback

import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChannelStepTest {
    private fun channel(
        name: String,
        id: UUID = UUID.randomUUID(),
    ) = LiveChannel(id, name, name)

    private val a = channel("A")
    private val b = channel("B")
    private val c = channel("C")
    private val channels = listOf(a, b, c)

    @Test
    fun `forward and backward step through the list`() {
        assertEquals(b, ChannelStep.neighbour(channels, a.id, forward = true))
        assertEquals(a, ChannelStep.neighbour(channels, b.id, forward = false))
    }

    @Test
    fun `the ends wrap`() {
        assertEquals(a, ChannelStep.neighbour(channels, c.id, forward = true))
        assertEquals(c, ChannelStep.neighbour(channels, a.id, forward = false))
    }

    @Test
    fun `an unknown current channel starts at an end`() {
        assertEquals(a, ChannelStep.neighbour(channels, UUID.randomUUID(), forward = true))
        assertEquals(c, ChannelStep.neighbour(channels, UUID.randomUUID(), forward = false))
    }

    @Test
    fun `one or no channels cannot step`() {
        assertNull(ChannelStep.neighbour(emptyList(), a.id, forward = true))
        assertNull(ChannelStep.neighbour(listOf(a), a.id, forward = true))
    }
}
