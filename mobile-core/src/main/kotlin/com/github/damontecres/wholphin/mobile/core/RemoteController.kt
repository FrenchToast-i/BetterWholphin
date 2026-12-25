package com.github.damontecres.wholphin.mobile.core

/** Turns remote-button presses into Jellyfin session commands, and keeps remote state honest. */
object RemoteController {
    const val DEFAULT_SEEK_STEP_MS = 10_000L

    fun isPlaying(device: TvDevice): Boolean = device.hasNowPlaying && !device.paused

    /** The single button that mirrors the current transport state. */
    fun playPauseAction(device: TvDevice): RemoteButton =
        if (isPlaying(device)) RemoteButton.PAUSE else RemoteButton.PLAY

    fun commandFor(
        button: RemoteButton,
        device: TvDevice,
        stepMs: Long = DEFAULT_SEEK_STEP_MS,
    ): RemoteCommand? =
        when (button) {
            RemoteButton.PLAY,
            RemoteButton.TOGGLE_PLAY_PAUSE,
            -> RemoteCommand.Playstate(
                if (isPlaying(device)) PlaystateAction.PAUSE else PlaystateAction.UNPAUSE,
            )

            RemoteButton.PAUSE -> RemoteCommand.Playstate(PlaystateAction.PAUSE)
            RemoteButton.STOP -> RemoteCommand.Playstate(PlaystateAction.STOP)
            RemoteButton.SKIP_NEXT -> RemoteCommand.Playstate(PlaystateAction.NEXT_TRACK)
            RemoteButton.SKIP_PREVIOUS -> RemoteCommand.Playstate(PlaystateAction.PREVIOUS_TRACK)

            RemoteButton.SEEK_FORWARD ->
                RemoteCommand.Playstate(
                    PlaystateAction.SEEK,
                    seekTarget(device.positionMs, device.durationMs, stepMs),
                )

            RemoteButton.SEEK_BACKWARD ->
                RemoteCommand.Playstate(
                    PlaystateAction.SEEK,
                    seekTarget(device.positionMs, device.durationMs, -stepMs),
                )

            RemoteButton.VOLUME_UP -> RemoteCommand.General(GeneralAction.VOLUME_UP)
            RemoteButton.VOLUME_DOWN -> RemoteCommand.General(GeneralAction.VOLUME_DOWN)
            RemoteButton.MUTE -> RemoteCommand.General(GeneralAction.MUTE)
            RemoteButton.UNMUTE -> RemoteCommand.General(GeneralAction.UNMUTE)
        }

    /** Clamp a relative seek inside the title, or zero when there is no known end. */
    fun seekTarget(
        positionMs: Long,
        durationMs: Long?,
        deltaMs: Long,
    ): Long {
        val raw = (positionMs + deltaMs).coerceAtLeast(0L)
        return if (durationMs != null && durationMs > 0L) raw.coerceAtMost(durationMs) else raw
    }

    /** Clamp an absolute seek from the remote's seek bar. */
    fun absoluteSeekTarget(
        positionMs: Long,
        durationMs: Long?,
    ): Long {
        val raw = positionMs.coerceAtLeast(0L)
        return if (durationMs != null && durationMs > 0L) raw.coerceAtMost(durationMs) else raw
    }

    fun castCommand(
        itemId: String,
        startPositionMs: Long = 0L,
    ): RemoteCommand.Cast =
        RemoteCommand.Cast(
            itemId = itemId,
            startPositionMs = startPositionMs.coerceAtLeast(0L),
            playNow = true,
        )

    /** Seconds from the start, as a compact clock for the remote screen. */
    fun formatTime(ms: Long?): String {
        val totalSeconds = ((ms ?: 0L).coerceAtLeast(0L)) / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%d:%02d".format(minutes, seconds)
        }
    }

    fun isMuted(device: TvDevice): Boolean = device.muted
}
