package com.github.damontecres.wholphin.mobile.core

/** Where playback should start when the viewer presses Play. */
enum class PlayerMode {
    PHONE,
    TV,
}

/**
 * A plain snapshot of a Jellyfin session.
 *
 * Kept independent of the SDK so the discovery and remote-control rules can be tested on the JVM
 * and reused by a future iOS client.
 */
data class SessionSnapshot(
    val id: String? = null,
    val deviceId: String? = null,
    val deviceName: String? = null,
    val client: String? = null,
    val deviceType: String? = null,
    val applicationVersion: String? = null,
    val userName: String? = null,
    val supportsMediaControl: Boolean = false,
    val supportsRemoteControl: Boolean = false,
    val active: Boolean = true,
    val lastActivityEpochMs: Long? = null,
    val nowPlayingItemId: String? = null,
    val nowPlayingTitle: String? = null,
    val nowPlayingType: String? = null,
    val nowPlayingDurationMs: Long? = null,
    val paused: Boolean = false,
    val positionMs: Long? = null,
    val volumeLevel: Int? = null,
    val muted: Boolean = false,
    val canSeek: Boolean = true,
)

/** A discovered, controllable TV session. */
data class TvDevice(
    val id: String,
    val deviceId: String? = null,
    val deviceName: String,
    val client: String? = null,
    val userName: String? = null,
    val nowPlayingItemId: String? = null,
    val nowPlayingTitle: String? = null,
    val nowPlayingType: String? = null,
    val nowPlayingDurationMs: Long? = null,
    val positionMs: Long = 0L,
    val durationMs: Long? = null,
    val paused: Boolean = false,
    val volumeLevel: Int? = null,
    val muted: Boolean = false,
    val canSeek: Boolean = true,
    val lastActivityEpochMs: Long? = null,
) {
    val hasNowPlaying: Boolean get() = nowPlayingItemId != null
    val displayName: String get() = deviceName.ifBlank { client ?: "TV" }
}

/** Buttons the phone remote can send to the TV. */
enum class RemoteButton {
    PLAY,
    PAUSE,
    TOGGLE_PLAY_PAUSE,
    SEEK_FORWARD,
    SEEK_BACKWARD,
    SKIP_NEXT,
    SKIP_PREVIOUS,
    STOP,
    VOLUME_UP,
    VOLUME_DOWN,
    MUTE,
    UNMUTE,
}

/** Jellyfin playstate commands the remote can produce. Names match the SDK enum values. */
enum class PlaystateAction {
    STOP,
    PAUSE,
    UNPAUSE,
    NEXT_TRACK,
    PREVIOUS_TRACK,
    SEEK,
    REWIND,
    FAST_FORWARD,
}

/** Jellyfin general commands the remote can produce. Names match the SDK enum values. */
enum class GeneralAction {
    VOLUME_UP,
    VOLUME_DOWN,
    MUTE,
    UNMUTE,
}

/** What the phone should ask the server to do on the TV session. */
sealed interface RemoteCommand {
    data class Playstate(
        val action: PlaystateAction,
        val seekPositionMs: Long? = null,
    ) : RemoteCommand

    data class General(
        val action: GeneralAction,
    ) : RemoteCommand

    data class Cast(
        val itemId: String,
        val startPositionMs: Long = 0L,
        val playNow: Boolean = true,
    ) : RemoteCommand
}
