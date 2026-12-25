package com.github.damontecres.wholphin.mobile.ui

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.github.damontecres.wholphin.mobile.MobileContainer
import com.github.damontecres.wholphin.mobile.PhonePlayback
import com.github.damontecres.wholphin.mobile.core.RemoteController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    container: MobileContainer,
    itemId: String,
    startPositionMs: Long,
    title: String,
    onExit: () -> Unit,
    onPlayOnTv: (Long) -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val player = remember { ExoPlayer.Builder(context).build() }
    val exoPlayer = player
    var playback by remember { mutableStateOf<PhonePlayback?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var currentPosition by remember { mutableLongStateOf(startPositionMs) }
    var duration by remember { mutableLongStateOf(0L) }
    var error by remember { mutableStateOf<String?>(null) }
    var showControls by remember { mutableStateOf(true) }
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val latestPlayback by rememberUpdatedState(playback)
    val hasTv by remember { mutableStateOf(container.state.value.hasTv) }

    DisposableEffect(player) {
        val listener =
            object : Player.Listener {
                override fun onIsPlayingChanged(playing: Boolean) {
                    isPlaying = playing
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED) {
                        onExit()
                    }
                }

                override fun onPlayerError(playbackException: PlaybackException) {
                    error = "Playback failed: ${playbackException.errorCodeName}"
                }
            }
        player.addListener(listener)
        onDispose {
            val position = runCatching { player.currentPosition }.getOrDefault(0L)
            val pb = latestPlayback
            player.removeListener(listener)
            runCatching { player.release() }
            container.reportStoppedInBackground(pb, position)
        }
    }

    LaunchedEffect(itemId, startPositionMs) {
        try {
            val pb = container.preparePhonePlayback(UUID.fromString(itemId), startPositionMs)
            playback = pb
            player.setMediaItem(MediaItem.fromUri(pb.url))
            player.prepare()
            if (pb.startPositionMs > 0L) {
                player.seekTo(pb.startPositionMs)
            }
            player.playWhenReady = true
            container.reportPlaybackStart(pb, paused = false)
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: Exception) {
            error = "Could not start playback: ${ex.javaClass.simpleName}"
        }
    }

    LaunchedEffect(Unit) {
        var tick = 0
        while (isActive) {
            delay(500L)
            if (!dragging) {
                currentPosition = runCatching { player.currentPosition }.getOrDefault(0L).coerceAtLeast(0L)
            }
            val d = runCatching { player.duration }.getOrDefault(0L)
            if (d > 0L) duration = d
            tick++
            if (tick % 10 == 0) {
                playback?.let { pb ->
                    container.reportPlaybackProgress(pb, currentPosition, paused = !player.isPlaying)
                }
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    this.player = exoPlayer
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                }
            },
            update = { view -> view.player = player },
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { showControls = !showControls },
        )
        if (showControls) {
            Column(Modifier.fillMaxSize().systemBarsPadding().padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlassPillButton(text = "Back", onClick = onExit)
                    Spacer(Modifier.padding(horizontal = 4.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                    )
                }
                if (error != null) {
                    MessageLine(error!!, isError = true)
                }
                Spacer(Modifier.weight(1f))
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .glassSurface(shape = MobileGlassTokens.panelShape, tint = Color.Black.copy(alpha = 0.34f), elevation = 14.dp)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    val sliderPosition = if (dragging) dragValue else currentPosition.toFloat()
                    Slider(
                        value = sliderPosition.coerceIn(0f, duration.coerceAtLeast(1L).toFloat()),
                        onValueChange = {
                            dragging = true
                            dragValue = it
                        },
                        onValueChangeFinished = {
                            dragging = false
                            val target = dragValue.toLong().coerceAtLeast(0L)
                            player.seekTo(target)
                            currentPosition = target
                        },
                        valueRange = 0f..duration.coerceAtLeast(1L).toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color.White,
                            inactiveTrackColor = Color.White.copy(alpha = 0.28f),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            RemoteController.formatTime(sliderPosition.toLong()),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.8f),
                        )
                        Text(
                            RemoteController.formatTime(duration),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.8f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlassPillButton(
                            text = "«10s",
                            onClick = {
                                val target = (player.currentPosition - 10_000L).coerceAtLeast(0L)
                                player.seekTo(target)
                            },
                        )
                        GlassPillButton(
                            text = if (isPlaying) "Pause" else "Play",
                            onClick = {
                                if (player.isPlaying) player.pause() else player.play()
                            },
                            prominent = true,
                        )
                        GlassPillButton(
                            text = "10s»",
                            onClick = {
                                val target = (player.currentPosition + 10_000L).coerceAtLeast(0L)
                                player.seekTo(target)
                            },
                        )
                        if (hasTv) {
                            GlassPillButton(
                                text = "Play on TV",
                                onClick = {
                                    val pos = runCatching { player.currentPosition }.getOrDefault(0L).coerceAtLeast(0L)
                                    player.pause()
                                    onPlayOnTv(pos)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Suppress("unused")
private fun unusedScope() {
    // Placeholder kept out of the composable body.
}
