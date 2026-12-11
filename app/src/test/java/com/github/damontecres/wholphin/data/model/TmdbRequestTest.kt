package com.github.damontecres.wholphin.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

/**
 * The dialog's whole job is to turn one server answer into one honest action, so every branch is
 * pinned here: a request button on a title that is already downloading, or a disabled one on a
 * title the viewer is allowed to ask for, would both be visible product bugs.
 */
class TmdbRequestTest {
    private fun state(
        availability: SeerrAvailability,
        canRequest: Boolean = true,
        submitting: Boolean = false,
        failed: Boolean = false,
        loading: Boolean = false,
        itemId: UUID? = null,
    ) = TmdbRequestUiState(
        status = TmdbRequestStatus(availability, canRequest, itemId),
        loading = loading,
        submitting = submitting,
        failed = failed,
    )

    @Test
    fun `a title the server does not have asks to be requested`() {
        val state = state(SeerrAvailability.UNKNOWN)
        assertEquals(TmdbRequestPhase.REQUESTABLE, state.phase)
        assertTrue(state.canRequestNow)
        assertFalse(state.canOpenInLibrary)
    }

    @Test
    fun `a title deleted from the server can be requested again`() {
        val state = state(SeerrAvailability.DELETED)
        assertEquals(TmdbRequestPhase.REQUESTABLE, state.phase)
        assertTrue(state.canRequestNow)
    }

    @Test
    fun `a pending request waits rather than offering a second one`() {
        val state = state(SeerrAvailability.PENDING)
        assertEquals(TmdbRequestPhase.REQUESTED, state.phase)
        assertFalse(state.canRequestNow)
    }

    @Test
    fun `a processing request shows what the server is doing`() {
        assertEquals(
            TmdbRequestPhase.PROCESSING,
            state(SeerrAvailability.PROCESSING).phase,
        )
    }

    @Test
    fun `an available title is opened, not requested`() {
        val state = state(SeerrAvailability.AVAILABLE)
        assertEquals(TmdbRequestPhase.AVAILABLE, state.phase)
        assertFalse(state.canRequestNow)
        assertFalse(state.canOpenInLibrary)
    }

    @Test
    fun `an available title with a library id can be opened`() {
        val state = state(SeerrAvailability.AVAILABLE, itemId = UUID.randomUUID())
        assertTrue(state.canOpenInLibrary)
    }

    @Test
    fun `a partially available title says so without claiming it is whole`() {
        val state = state(SeerrAvailability.PARTIALLY_AVAILABLE)
        assertEquals(TmdbRequestPhase.PARTIAL, state.phase)
        assertFalse(state.canRequestNow)
    }

    @Test
    fun `a viewer without request permission is told why`() {
        val state = state(SeerrAvailability.UNKNOWN, canRequest = false)
        assertEquals(TmdbRequestPhase.DISABLED, state.phase)
        assertFalse(state.canRequestNow)
    }

    @Test
    fun `a blocked title is not requestable`() {
        assertEquals(
            TmdbRequestPhase.BLOCKED,
            state(SeerrAvailability.BLOCKLISTED).phase,
        )
    }

    @Test
    fun `no seerr means no request line at all`() {
        assertEquals(TmdbRequestPhase.HIDDEN, TmdbRequestUiState().phase)
        assertFalse(TmdbRequestUiState().canRequestNow)
    }

    @Test
    fun `a request in flight holds the control`() {
        val state = state(SeerrAvailability.UNKNOWN, submitting = true)
        assertEquals(TmdbRequestPhase.SUBMITTING, state.phase)
        assertFalse(state.canRequestNow)
    }

    @Test
    fun `a failed request leaves the button live so it can be tried again`() {
        val state = state(SeerrAvailability.UNKNOWN, failed = true)
        assertEquals(TmdbRequestPhase.FAILED, state.phase)
        assertTrue(state.canRequestNow)
    }

    @Test
    fun `a title in flight offers its stream instead of a dead request pill`() {
        val state =
            TmdbRequestUiState(
                status = TmdbRequestStatus(SeerrAvailability.PROCESSING, canRequest = true, jellyfinItemId = null),
                streamConfigured = true,
            )
        assertTrue(state.canPlayStream)
        assertTrue(state.canStreamNow)
        // Request is what Seerr is already doing; the stream is what the viewer can watch now.
        assertFalse(state.canRequestNow)
    }

    @Test
    fun `a pending request can be watched while it waits for approval`() {
        val state =
            TmdbRequestUiState(
                status = TmdbRequestStatus(SeerrAvailability.PENDING, canRequest = true, jellyfinItemId = null),
                streamConfigured = true,
            )
        assertTrue(state.canPlayStream)
    }

    @Test
    fun `an unrequested title still streams rather than waiting for a request`() {
        val state =
            TmdbRequestUiState(
                status = TmdbRequestStatus(SeerrAvailability.UNKNOWN, canRequest = true, jellyfinItemId = null),
                streamConfigured = true,
            )
        assertTrue(state.canPlayStream)
    }

    @Test
    fun `a title the viewer may not request is not streamed from here`() {
        val state =
            TmdbRequestUiState(
                status = TmdbRequestStatus(SeerrAvailability.UNKNOWN, canRequest = false, jellyfinItemId = null),
                streamConfigured = true,
            )
        assertFalse(state.canPlayStream)
    }

    @Test
    fun `with no stream server the dialog is exactly as it was`() {
        val state =
            TmdbRequestUiState(
                status = TmdbRequestStatus(SeerrAvailability.PROCESSING, canRequest = true, jellyfinItemId = null),
            )
        assertFalse(state.canPlayStream)
    }

    @Test
    fun `a title already in the library opens there instead of streaming`() {
        val state =
            TmdbRequestUiState(
                status = TmdbRequestStatus(SeerrAvailability.AVAILABLE, canRequest = true, jellyfinItemId = UUID.randomUUID()),
                streamConfigured = true,
            )
        assertFalse(state.canPlayStream)
        assertTrue(state.canOpenInLibrary)
    }

    @Test
    fun `a stream that failed cannot be pressed again`() {
        val state =
            TmdbRequestUiState(
                status = TmdbRequestStatus(SeerrAvailability.PROCESSING, canRequest = true, jellyfinItemId = null),
                streamConfigured = true,
                streamFailed = true,
            )
        assertTrue(state.canPlayStream)
        assertFalse(state.canStreamNow)
    }

    @Test
    fun `a failed stream keeps the pill on screen so it can be tried again`() {
        // The pill is drawn from `canPlayStream`, never from `canStreamNow`: the dialog draws it
        // whenever the title can play from the server, and a lookup that came back empty used to
        // make the whole Stream button vanish at the moment the viewer wanted to retry it.
        val failed =
            TmdbRequestUiState(
                status = TmdbRequestStatus(SeerrAvailability.PROCESSING, canRequest = true, jellyfinItemId = null),
                streamConfigured = true,
                streamFailed = true,
            )
        assertTrue(failed.canPlayStream)
        // And it stays after the failure is cleared for a retry.
        assertTrue(failed.copy(streamFailed = false).canStreamNow)
    }

    @Test
    fun `asking for a stream says so`() {
        val state =
            TmdbRequestUiState(
                status = TmdbRequestStatus(SeerrAvailability.PROCESSING, canRequest = true, jellyfinItemId = null),
                streamConfigured = true,
                streaming = true,
            )
        assertEquals(TmdbRequestPhase.STREAMING, state.phase)
        assertFalse(state.canStreamNow)
    }

    @Test
    fun `a failure before the status is known shows the failure and no action`() {
        val state = TmdbRequestUiState(failed = true)
        assertEquals(TmdbRequestPhase.FAILED, state.phase)
        assertFalse(state.canRequestNow)
    }
}
