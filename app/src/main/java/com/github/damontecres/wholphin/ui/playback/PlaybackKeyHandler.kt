package com.github.damontecres.wholphin.ui.playback

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.media3.common.Player
import androidx.media3.common.util.Util
import com.github.damontecres.wholphin.preferences.DpadSeekMode
import com.github.damontecres.wholphin.ui.seekBack
import com.github.damontecres.wholphin.ui.seekForward
import kotlin.time.Duration

/**
 * Handles [KeyEvent]s during playback on [PlaybackPage]
 */
class PlaybackKeyHandler(
    private val player: Player,
    private val controlsEnabled: Boolean,
    private val skipWithLeftRight: Boolean,
    private val seekBack: Duration,
    private val seekForward: Duration,
    private val getDurationMs: () -> Long,
    private val controllerViewState: ControllerViewState,
    private val updateSkipIndicator: (Long) -> Unit,
    private val clearSkipIndicator: () -> Unit,
    private val skipBackOnResume: Duration?,
    private val oneClickPause: Boolean,
    private val onInteraction: () -> Unit,
    private val onStop: () -> Unit,
    private val onPlaybackDialogTypeClick: (PlaybackDialogType) -> Unit,
    private val isDpadSeekVisible: () -> Boolean = { false },
    private val onDpadSeek: (Long) -> Unit = { },
    private val dpadSeekMode: DpadSeekMode,
    private val onSeekToNext: () -> Unit,
    private val onPSeekToPrevious: () -> Unit,
    /**
     * Open the game switcher. Returns false when there is nothing to switch between, which leaves
     * Up meaning exactly what it always did: show the controls.
     */
    private val onShowGames: () -> Boolean = { false },
    /**
     * Step one game forward (+1) or back (-1) for a tuner's channel keys. Returns false when the
     * channel is not carrying a set of games.
     */
    private val onChannelStep: (Int) -> Boolean = { false },
    /**
     * Whether the Next key should start the next episode from here. A file with a next episode
     * always; a live channel never, because next there is another game, not an episode.
     */
    private val nextEpisodeAvailable: () -> Boolean = { false },
) {
    private var leftHandledByRepeat = false
    private var rightHandledByRepeat = false

    fun onKeyEvent(it: KeyEvent): Boolean {
        if (it.type == KeyEventType.KeyUp) onInteraction.invoke()

        if (handleChannelStep(it)) {
            return true
        }

        // The Next key skips the next-up countdown and starts the episode now. It is read before
        // `controlsEnabled`, which is false exactly while the next-up card is on screen: that is
        // the one moment the key is worth pressing.
        if (
            it.type == KeyEventType.KeyUp &&
            nextEpisodeAvailable() &&
            NextUpKey.isNextEpisode(it.key, isLive = false)
        ) {
            onSeekToNext.invoke()
            return true
        }

        if (!controlsEnabled) {
            return false
        } else if (handleHoldSkip(it)) {
            return true
        } else if (it.type != KeyEventType.KeyUp) {
            return false
        }

        var result = true
        if (isDirectionalDpad(it) || isEnterKey(it) || isControllerMedia(it)) {
            if (!controllerViewState.controlsVisible) {
                // Up on a sports channel is the game switcher. A viewer flipping through games
                // presses it far more often than they open the transport, and one press is the
                // whole point of the feature.
                if (it.key == Key.DirectionUp && onShowGames.invoke()) {
                    return true
                }
                if (skipWithLeftRight && isSkipBack(it)) {
                    seekBy(-seekBack)
                } else if (skipWithLeftRight && isSkipForward(it)) {
                    seekBy(seekForward)
                } else if (it.key == Key.DirectionDown) {
                    // With no controls on screen the seek bar is not there to be pressed, so Down
                    // was the one direction that hid the controls instead of showing them. It is
                    // the press a viewer makes to *find* the transport, so it reveals them, and a
                    // press after that acts on the seek bar. Left/Right keep the quick skip.
                    controllerViewState.showControls()
                } else if (isEnterKey(it) && isDpadSeekVisible()) {
                    // If d-pad seek bar is visible, hide it
                    clearSkipIndicator.invoke()
                } else if (oneClickPause && isEnterKey(it)) {
                    val wasPlaying = player.isPlaying
                    Util.handlePlayPauseButtonAction(player)
                    if (!wasPlaying) {
                        skipBackOnResume?.let {
                            player.seekBack(it)
                        }
                    }
                } else {
                    controllerViewState.showControls()
                }
            } else {
                // When controller is visible, its buttons will handle pulsing
            }
        } else if (isMedia(it)) {
            when (it.key) {
                Key.MediaPlay, Key.MediaPause, Key.MediaPlayPause -> {
                    // no-op, MediaSession will handle
                }

                Key.MediaFastForward, Key.MediaSkipForward -> {
                    player.seekForward(seekForward)
                    updateSkipIndicator(seekForward.inWholeMilliseconds)
                }

                Key.MediaRewind, Key.MediaSkipBackward -> {
                    player.seekBack(seekBack)
                    updateSkipIndicator(-seekBack.inWholeMilliseconds)
                }

                Key.MediaNext -> {
                    onSeekToNext.invoke()
                }

                Key.MediaPrevious -> {
                    onPSeekToPrevious.invoke()
                }

                Key.Captions -> {
                    onPlaybackDialogTypeClick.invoke(PlaybackDialogType.CAPTIONS)
                }

                Key.MediaAudioTrack -> {
                    onPlaybackDialogTypeClick.invoke(PlaybackDialogType.AUDIO)
                }

                Key.MediaStop -> {
                    onStop.invoke()
                }

                else -> {
                    result = false
                }
            }
        } else if (isEnterKey(it) && !controllerViewState.controlsVisible) {
            controllerViewState.showControls()
        } else {
            // Back is owned by the BackHandler in PlaybackOverlay. Handling it here on the key-up
            // as well hid the transport right after that handler had brought it back from a
            // chapter or queue row.
            controllerViewState.pulseControls()
            result = false
        }
        return result
    }

    /**
     * A tuner's channel up/down keys are next/previous game while a game is on.
     *
     * Only the release steps: a held key repeats key-down, and stepping on each of those would
     * skip four games before the thumb came up. Key-down is left alone, so a channel key on a
     * title with no games behind it does nothing at all.
     */
    private fun handleChannelStep(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyUp) return false
        val step =
            when (event.key) {
                Key.ChannelDown -> 1
                Key.ChannelUp -> -1
                else -> return false
            }
        return onChannelStep.invoke(step)
    }

    private fun handleHoldSkip(event: KeyEvent): Boolean {
        if (
            controllerViewState.controlsVisible ||
            !skipWithLeftRight ||
            (!isSkipBack(event) && !isSkipForward(event))
        ) {
            return false
        }

        val isBack = isSkipBack(event)
        return when (event.type) {
            KeyEventType.KeyDown -> {
                val repeatCount = event.nativeKeyEvent.repeatCount
                if (repeatCount > 0) {
                    if (repeatCount < HOLD_TO_SEEK_REPEAT_START_COUNT) {
                        setHandledByRepeat(isBack = isBack, handled = false)
                        return true
                    }
                    val multiplier =
                        calculateSeekAccelerationMultiplier(
                            repeatCount = repeatCount - HOLD_TO_SEEK_REPEAT_START_COUNT,
                            durationMs = normalizedDurationMs(),
                        )
                    setHandledByRepeat(isBack = isBack, handled = true)
                    seekWithMultiplier(isBack = isBack, multiplier = multiplier)
                } else {
                    setHandledByRepeat(isBack = isBack, handled = false)
                }
                true
            }

            KeyEventType.KeyUp -> {
                if (!handledByRepeat(isBack = isBack)) {
                    seekWithMultiplier(isBack = isBack, multiplier = 1)
                }
                setHandledByRepeat(isBack = isBack, handled = false)
                true
            }

            else -> {
                false
            }
        }
    }

    private fun seekWithMultiplier(
        isBack: Boolean,
        multiplier: Int,
    ) {
        if (isBack) {
            val skipDuration = seekBack * multiplier
            seekBy(-skipDuration)
        } else {
            val skipDuration = seekForward * multiplier
            seekBy(skipDuration)
        }
    }

    private fun seekBy(duration: Duration) {
        val durationMs = duration.inWholeMilliseconds
        if (dpadSeekMode == DpadSeekMode.SEEKBAR_TRICKPLAY) {
            onDpadSeek.invoke(durationMs)
        } else {
            if (duration < Duration.ZERO) {
                player.seekBack(-duration)
            } else {
                player.seekForward(duration)
            }
            updateSkipIndicator(durationMs)
        }
    }

    private fun setHandledByRepeat(
        isBack: Boolean,
        handled: Boolean,
    ) {
        if (isBack) {
            leftHandledByRepeat = handled
        } else {
            rightHandledByRepeat = handled
        }
    }

    private fun handledByRepeat(isBack: Boolean): Boolean =
        if (isBack) {
            leftHandledByRepeat
        } else {
            rightHandledByRepeat
        }

    private fun normalizedDurationMs(): Long = getDurationMs().coerceAtLeast(0L)
}
