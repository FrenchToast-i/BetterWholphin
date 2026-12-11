package com.github.damontecres.wholphin.services.pbs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A PBS video must never be sent to the personal stream server.
 *
 * The player used to ask that server for a base address before it opened any stream, and a PBS
 * video answered with the request title's message instead of a picture. These pin the rule that
 * makes the player open the address it was given.
 */
class PbsPlaybackTest {
    @Test
    fun `a pbs video claims no stream server base`() {
        assertEquals(null, PbsPlayback.streamBaseFor("8f9c6a3e", "http://192.168.1.88:8080"))
    }

    @Test
    fun `a requested title keeps the stream server base`() {
        assertEquals("http://192.168.1.88:8080", PbsPlayback.streamBaseFor(null, "http://192.168.1.88:8080"))
    }

    @Test
    fun `a pbs video has no second source to try`() {
        assertFalse(PbsPlayback.mayAdvanceSource("8f9c6a3e", hasAnotherSource = true))
        assertTrue(PbsPlayback.mayAdvanceSource(null, hasAnotherSource = true))
        assertFalse(PbsPlayback.mayAdvanceSource(null, hasAnotherSource = false))
    }
}
