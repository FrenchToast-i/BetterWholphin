package com.github.damontecres.wholphin.mobile.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteControllerTest {
    private fun device(
        paused: Boolean = false,
        positionMs: Long = 30_000L,
        durationMs: Long? = 600_000L,
        hasItem: Boolean = true,
    ) = TvDevice(
        id = "tv-1",
        deviceName = "TV",
        nowPlayingItemId = if (hasItem) "item-1" else null,
        nowPlayingTitle = if (hasItem) "Film" else null,
        positionMs = positionMs,
        durationMs = durationMs,
        paused = paused,
    )

    @Test
    fun togglePausesWhenPlayingAndUnpausesWhenPaused() {
        val playing = RemoteController.commandFor(RemoteButton.TOGGLE_PLAY_PAUSE, device(paused = false))
        val paused = RemoteController.commandFor(RemoteButton.TOGGLE_PLAY_PAUSE, device(paused = true))
        assertEquals(RemoteCommand.Playstate(PlaystateAction.PAUSE), playing)
        assertEquals(RemoteCommand.Playstate(PlaystateAction.UNPAUSE), paused)
    }

    @Test
    fun playAndPauseMapDirectly() {
        assertEquals(
            RemoteCommand.Playstate(PlaystateAction.PAUSE),
            RemoteController.commandFor(RemoteButton.PAUSE, device(paused = false)),
        )
        assertEquals(
            RemoteCommand.Playstate(PlaystateAction.UNPAUSE),
            RemoteController.commandFor(RemoteButton.PLAY, device(paused = true)),
        )
    }

    @Test
    fun seekForwardAndBackClampToBounds() {
        val forward =
            RemoteController.commandFor(RemoteButton.SEEK_FORWARD, device(positionMs = 595_000L, durationMs = 600_000L))
        val backward =
            RemoteController.commandFor(RemoteButton.SEEK_BACKWARD, device(positionMs = 3_000L, durationMs = 600_000L))
        assertEquals(RemoteCommand.Playstate(PlaystateAction.SEEK, 600_000L), forward)
        assertEquals(RemoteCommand.Playstate(PlaystateAction.SEEK, 0L), backward)
    }

    @Test
    fun seekWithoutKnownDurationDoesNotClampToEnd() {
        val forward =
            RemoteController.commandFor(
                RemoteButton.SEEK_FORWARD,
                device(positionMs = 595_000L, durationMs = null),
            )
        assertEquals(RemoteCommand.Playstate(PlaystateAction.SEEK, 605_000L), forward)
    }

    @Test
    fun skipAndStopMapToPlaystateCommands() {
        assertEquals(
            RemoteCommand.Playstate(PlaystateAction.NEXT_TRACK),
            RemoteController.commandFor(RemoteButton.SKIP_NEXT, device()),
        )
        assertEquals(
            RemoteCommand.Playstate(PlaystateAction.PREVIOUS_TRACK),
            RemoteController.commandFor(RemoteButton.SKIP_PREVIOUS, device()),
        )
        assertEquals(
            RemoteCommand.Playstate(PlaystateAction.STOP),
            RemoteController.commandFor(RemoteButton.STOP, device()),
        )
    }

    @Test
    fun volumeButtonsMapToGeneralCommands() {
        assertEquals(
            RemoteCommand.General(GeneralAction.VOLUME_UP),
            RemoteController.commandFor(RemoteButton.VOLUME_UP, device()),
        )
        assertEquals(
            RemoteCommand.General(GeneralAction.VOLUME_DOWN),
            RemoteController.commandFor(RemoteButton.VOLUME_DOWN, device()),
        )
        assertEquals(
            RemoteCommand.General(GeneralAction.MUTE),
            RemoteController.commandFor(RemoteButton.MUTE, device()),
        )
        assertEquals(
            RemoteCommand.General(GeneralAction.UNMUTE),
            RemoteController.commandFor(RemoteButton.UNMUTE, device()),
        )
    }

    @Test
    fun castCommandPlaysNowAtPosition() {
        val cast = RemoteController.castCommand("item-9", startPositionMs = 42_000L)
        assertEquals("item-9", cast.itemId)
        assertEquals(42_000L, cast.startPositionMs)
        assertTrue(cast.playNow)
        assertEquals(RemoteController.castCommand("item-9", 0L), RemoteController.castCommand("item-9"))
    }

    @Test
    fun playPauseActionFollowsState() {
        assertEquals(RemoteButton.PAUSE, RemoteController.playPauseAction(device(paused = false)))
        assertEquals(RemoteButton.PLAY, RemoteController.playPauseAction(device(paused = true)))
        assertEquals(RemoteButton.PLAY, RemoteController.playPauseAction(device(hasItem = false)))
    }

    @Test
    fun absoluteSeekClamps() {
        assertEquals(100_000L, RemoteController.absoluteSeekTarget(100_000L, 600_000L))
        assertEquals(600_000L, RemoteController.absoluteSeekTarget(700_000L, 600_000L))
        assertEquals(0L, RemoteController.absoluteSeekTarget(-5L, 600_000L))
        assertEquals(100_000L, RemoteController.absoluteSeekTarget(100_000L, null))
    }

    @Test
    fun formatsTimes() {
        assertEquals("0:00", RemoteController.formatTime(null))
        assertEquals("1:05", RemoteController.formatTime(65_000L))
        assertEquals("1:01:01", RemoteController.formatTime(3_661_000L))
    }

    @Test
    fun everyButtonMapsToACommand() {
        // All buttons are mapped today; this guards against a silently dropped enum later.
        RemoteButton.values().forEach { button ->
            assertTrue(button.name, RemoteController.commandFor(button, device()) != null)
        }
    }
}
