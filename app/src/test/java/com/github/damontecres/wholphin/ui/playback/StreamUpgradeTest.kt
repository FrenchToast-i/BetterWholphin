package com.github.damontecres.wholphin.ui.playback

import com.github.damontecres.wholphin.data.model.SeerrAvailability
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * When a stream may hand over to the library's copy.
 *
 * The rule exists so the switch cannot land on an empty item: Seerr has to say the file has
 * landed and the Jellyfin item has to have a source to serve. Where the hand-over happens is not
 * the title's start but wherever the viewer is, so the library's file opens at the same stride.
 */
class StreamUpgradeTest {
    @Test
    fun `the copy crosses over once it has a file`() {
        assertTrue(
            StreamUpgrade.shouldUpgrade(
                availability = SeerrAvailability.AVAILABLE,
                libraryItemId = "id",
                playable = true,
            ),
        )
    }

    @Test
    fun `the copy must be here before anything switches`() {
        assertFalse(
            StreamUpgrade.shouldUpgrade(
                availability = SeerrAvailability.PROCESSING,
                libraryItemId = "id",
                playable = true,
            ),
        )
        assertFalse(
            StreamUpgrade.shouldUpgrade(
                availability = SeerrAvailability.AVAILABLE,
                libraryItemId = null,
                playable = true,
            ),
        )
    }

    @Test
    fun `a library item with no source yet is not a copy`() {
        assertFalse(
            StreamUpgrade.shouldUpgrade(
                availability = SeerrAvailability.AVAILABLE,
                libraryItemId = "id",
                playable = false,
            ),
        )
    }

    @Test
    fun `the hand-over starts where the stream was, a fraction earlier`() {
        val twentyMinutes = 20L * 60L * 1_000L
        assertTrue(StreamUpgrade.handoverPositionMs(twentyMinutes) in (twentyMinutes - 1_000L)..twentyMinutes)
        assertEquals(twentyMinutes - StreamUpgrade.HANDOVER_LEAD_MS, StreamUpgrade.handoverPositionMs(twentyMinutes))
    }

    @Test
    fun `a hand-over from the very beginning starts at zero`() {
        assertEquals(0L, StreamUpgrade.handoverPositionMs(0L))
        assertEquals(0L, StreamUpgrade.handoverPositionMs(100L))
    }

    @Test
    fun `a placeholder id is stable and distinct per episode`() {
        val movie = stableStreamId(550, null, null)
        assertEquals(movie, stableStreamId(550, null, null))
        assertNotEquals(movie, stableStreamId(550, 1, 1))
        assertNotEquals(stableStreamId(550, 1, 1), stableStreamId(550, 1, 2))
        assertNotEquals(stableStreamId(550, 1, 1), stableStreamId(551, 1, 1))
    }
}
