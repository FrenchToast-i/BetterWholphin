package com.github.damontecres.wholphin.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.mobile.MobileContainer
import com.github.damontecres.wholphin.mobile.MobileState
import com.github.damontecres.wholphin.mobile.core.RemoteButton
import com.github.damontecres.wholphin.mobile.core.RemoteController
import com.github.damontecres.wholphin.mobile.core.TvDevice
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.ImageType
import java.util.UUID

@Composable
fun RemoteScreen(
    container: MobileContainer,
    state: MobileState,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val device = state.selectedTv
    LaunchedEffect(Unit) { container.refreshSessionsOnce() }

    Column(Modifier.fillMaxSize().systemBarsPadding().padding(top = 8.dp)) {
        GlassTopRow(
            title = "Remote",
            subtitle = device?.displayName ?: "No TV connected",
            onBack = onBack,
            actions = {
                GlassPillButton(
                    text = "Refresh",
                    onClick = { scope.launch { container.refreshSessionsOnce() } },
                )
            },
        )
        if (device == null) {
            MessageLine("No Wholphin TV found on this network. Open the TV app on the same Wi-Fi, then refresh.")
            return@Column
        }
        if (state.tvDevices.size > 1) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.tvDevices.forEach { tv ->
                    GlassPillButton(
                        text = tv.displayName,
                        onClick = { container.selectTv(tv.id) },
                        prominent = tv.id == device.id,
                    )
                }
            }
        }
        RemoteBody(container = container, device = device, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun RemoteBody(
    container: MobileContainer,
    device: TvDevice,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var nowPlaying by remember { mutableStateOf<BaseItemDto?>(null) }
    LaunchedEffect(device.nowPlayingItemId) {
        val id = device.nowPlayingItemId
        nowPlaying =
            if (id != null) {
                runCatching { container.fetchItem(UUID.fromString(id)) }.getOrNull()
            } else {
                null
            }
    }
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val duration = device.durationMs ?: 0L
    val sliderValue = if (dragging) dragValue else device.positionMs.toFloat()
    val playing = RemoteController.isPlaying(device)
    val playPause = RemoteController.playPauseAction(device)

    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .glassSurface(scrim = 1f, elevation = 14.dp)
                    .padding(16.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                val poster = container.imageUrl(nowPlaying, ImageType.PRIMARY, 300)
                if (poster != null) {
                    AsyncImage(
                        model = poster,
                        contentDescription = nowPlaying?.name,
                        contentScale = ContentScale.Crop,
                        modifier =
                            Modifier
                                .size(width = 74.dp, height = 110.dp)
                                .clip(RoundedCornerShape(10.dp)),
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "ON TV",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.62f),
                    )
                    Text(
                        text =
                            nowPlaying?.name
                                ?: device.nowPlayingTitle
                                ?: "Nothing playing",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (device.hasNowPlaying) {
                        Text(
                            text =
                                buildString {
                                    append(if (playing) "Playing" else "Paused")
                                    val item = nowPlaying
                                    if (item != null) {
                                        val ep = item.indexNumber
                                        val season = item.parentIndexNumber
                                        if (item.seriesName != null) append(" · ${item.seriesName}")
                                        if (season != null || ep != null) {
                                            append(" · ")
                                            if (season != null) append("S$season")
                                            if (ep != null) append("E$ep")
                                        }
                                    }
                                },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            if (device.hasNowPlaying) {
                Slider(
                    value = sliderValue.coerceIn(0f, duration.coerceAtLeast(1L).toFloat()),
                    onValueChange = {
                        dragging = true
                        dragValue = it
                    },
                    onValueChangeFinished = {
                        dragging = false
                        scope.launch { container.seekTv(dragValue.toLong()) }
                    },
                    valueRange = 0f..duration.coerceAtLeast(1L).toFloat(),
                    enabled = device.canSeek && duration > 0L,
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
                        RemoteController.formatTime(sliderValue.toLong()),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.8f),
                    )
                    Text(
                        RemoteController.formatTime(duration),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.8f),
                    )
                }
            } else {
                Text(
                    text = "Pick something from your library, then press Play with TV selected.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.72f),
                )
            }
        }

        if (device.hasNowPlaying) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .glassSurface(shape = MobileGlassTokens.panelShape, tint = Color.Black.copy(alpha = 0.18f), elevation = 12.dp)
                        .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassPillButton(
                        text = "«10s",
                        onClick = { scope.launch { container.sendRemote(RemoteButton.SEEK_BACKWARD) } },
                        modifier = Modifier.weight(1f),
                    )
                    GlassPillButton(
                        text = if (playing) "Pause" else "Play",
                        onClick = { scope.launch { container.sendRemote(playPause) } },
                        prominent = true,
                        modifier = Modifier.weight(1.2f),
                    )
                    GlassPillButton(
                        text = "10s»",
                        onClick = { scope.launch { container.sendRemote(RemoteButton.SEEK_FORWARD) } },
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GlassPillButton(
                        text = "Previous",
                        onClick = { scope.launch { container.sendRemote(RemoteButton.SKIP_PREVIOUS) } },
                        modifier = Modifier.weight(1f),
                    )
                    GlassPillButton(
                        text = "Next",
                        onClick = { scope.launch { container.sendRemote(RemoteButton.SKIP_NEXT) } },
                        modifier = Modifier.weight(1f),
                    )
                    GlassPillButton(
                        text = "Stop",
                        onClick = { scope.launch { container.stopTv() } },
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GlassPillButton(
                        text = "Vol -",
                        onClick = { scope.launch { container.sendRemote(RemoteButton.VOLUME_DOWN) } },
                        modifier = Modifier.weight(1f),
                    )
                    GlassPillButton(
                        text = if (device.muted) "Unmute" else "Mute",
                        onClick = {
                            scope.launch {
                                container.sendRemote(
                                    if (device.muted) RemoteButton.UNMUTE else RemoteButton.MUTE,
                                )
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                    GlassPillButton(
                        text = "Vol +",
                        onClick = { scope.launch { container.sendRemote(RemoteButton.VOLUME_UP) } },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        Spacer(Modifier.weight(1f))
        MessageLine("Use Home, Search or Library to choose something else for the TV.")
    }
}
