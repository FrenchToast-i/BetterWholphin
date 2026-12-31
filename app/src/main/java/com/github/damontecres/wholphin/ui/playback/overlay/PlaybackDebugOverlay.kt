package com.github.damontecres.wholphin.ui.playback.overlay

import android.content.Context
import android.hardware.display.DisplayManager
import android.view.Display
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.ProvideTextStyle
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.preferences.PlayerBackend
import com.github.damontecres.wholphin.ui.PreviewTvSpec
import com.github.damontecres.wholphin.ui.components.Button
import com.github.damontecres.wholphin.ui.formatBitrate
import com.github.damontecres.wholphin.ui.formatBytes
import com.github.damontecres.wholphin.ui.letNotEmpty
import com.github.damontecres.wholphin.ui.playback.AnalyticsState
import com.github.damontecres.wholphin.ui.playback.CurrentPlayback
import com.github.damontecres.wholphin.ui.playback.StreamOption
import com.github.damontecres.wholphin.ui.requestFocusWhenReady
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.WholphinTheme
import com.github.damontecres.wholphin.ui.theme.glassPlayerDeck
import com.github.damontecres.wholphin.util.TrackSupport
import com.github.damontecres.wholphin.util.TrackSupportReason
import com.github.damontecres.wholphin.util.TrackType
import com.github.damontecres.wholphin.util.WholphinDispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.model.UUID
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.HardwareAccelerationType
import org.jellyfin.sdk.model.api.MediaProtocol
import org.jellyfin.sdk.model.api.MediaSourceInfo
import org.jellyfin.sdk.model.api.MediaSourceType
import org.jellyfin.sdk.model.api.MediaStreamProtocol
import org.jellyfin.sdk.model.api.PlayMethod
import org.jellyfin.sdk.model.api.TranscodeReason
import org.jellyfin.sdk.model.api.TranscodingInfo
import timber.log.Timber
import java.util.Locale
import kotlin.time.Duration.Companion.seconds

@Composable
fun PlaybackDebugOverlay(
    analyticsState: AnalyticsState,
    currentPlayback: CurrentPlayback?,
    modifier: Modifier = Modifier,
    streamOptions: List<StreamOption> = emptyList(),
    onSelectStream: (Int) -> Unit = {},
) {
    val context = LocalContext.current
    val display =
        remember(context) {
            try {
                val displayManager =
                    context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
                displayManager?.getDisplay(Display.DEFAULT_DISPLAY)
            } catch (ex: Exception) {
                Timber.e(ex)
                null
            }
        }
    val displayMode by produceState<String?>(null) {
        while (isActive) {
            value =
                display?.mode?.let {
                    val rate = String.format(Locale.getDefault(), "%.3f", it.refreshRate)
                    "${it.physicalWidth}x${it.physicalHeight}@${rate}fps, id=${it.modeId}"
                }
            delay(10.seconds)
        }
    }
    val textStyle =
        MaterialTheme.typography.bodySmall.copy(
            fontSize = 12.sp,
            lineHeight = 15.sp,
            color = MaterialTheme.colorScheme.onSurface,
        )

    val memoryUsed by produceState("") {
        withContext(WholphinDispatchers.Default) {
            while (isActive) {
                val runtime = Runtime.getRuntime()
                val total = runtime.totalMemory()
                val free = runtime.freeMemory()
                val used = total - free
                val totalMemory = formatBytes(total)
                val usedMemory = formatBytes(used)
                value = "$usedMemory / $totalMemory"
                delay(2.seconds)
            }
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        // Transcode tables plus the track table and the stream picker can be taller than the
        // space above the deck; scroll instead of clipping the track rows in half.
        modifier = modifier.verticalScroll(rememberScrollState()),
    ) {
        ProvideTextStyle(textStyle) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Two tables per row: four side by side crushed the decoder and display-mode
                // values into wrapped slivers at TV distance.
                Row(
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    SimpleTable(
                        remember(currentPlayback, displayMode) {
                            buildList {
                                add("Backend:" to currentPlayback?.backend?.toString())
                                add("Play method:" to currentPlayback?.playMethod?.serialName)
                                if (currentPlayback?.backend == PlayerBackend.EXO_PLAYER) {
                                    add("Video Decoder:" to currentPlayback.videoDecoder)
                                    add("Audio Decoder:" to (currentPlayback.audioDecoder ?: "Non-ExoPlayer"))
                                }
                                add("Display Mode:" to displayMode)
                            }
                        },
                        modifier = Modifier.weight(1f),
                        keyWidth = 96.dp,
                    )
                    SimpleTable(
                        rows =
                            listOf(
                                "Bitrate:" to analyticsState.bitrate,
                                "Bitrate (est):" to analyticsState.bitrateEstimate,
                                "Dropped frames:" to analyticsState.droppedFrames,
                                "Memory:" to memoryUsed,
                            ),
                        keyWidth = 96.dp,
                        modifier = Modifier.weight(1f),
                    )
                }
                currentPlayback?.transcodeInfo?.let { info ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        SimpleTable(
                            listOf(
                                "Reason:" to info.transcodeReasons.joinToString(", "),
                                "HW Accel:" to info.hardwareAccelerationType?.toString(),
                                "Container:" to info.container,
                                "Bitrate:" to info.bitrate?.let { formatBitrate(it) },
                            ),
                            modifier = Modifier.weight(1f),
                            keyWidth = 76.dp,
                        )
                        SimpleTable(
                            listOf(
                                "Video:" to "${info.videoCodec}, ${info.width}x${info.height}",
                                "Video Direct:" to info.isVideoDirect.toString(),
                                "Audio:" to "${info.audioCodec}, ch=${info.audioChannels}",
                                "Audio Direct:" to info.isAudioDirect.toString(),
                            ),
                            modifier = Modifier.weight(1f),
                            keyWidth = 76.dp,
                        )
                    }
                }
                // The stream picker sits directly under the summary tables so it stays on
                // screen; the track table below it can scroll.
                if (streamOptions.isNotEmpty()) {
                    StreamPickerList(
                        streamOptions = streamOptions,
                        onSelectStream = onSelectStream,
                        textStyle = textStyle,
                    )
                }
                currentPlayback?.tracks?.letNotEmpty {
                    PlaybackTrackInfo(
                        trackSupport = it,
                        textStyle = textStyle,
                    )
                }
            }
        }
    }
}

/**
 * The stream list inside the debug info: the best three sources, alpha first.
 *
 * Focus lands on the list as soon as debug info opens while streaming, so the remote can pick a
 * backup with Up/Down and Select. Selecting a row switches the picture and remembers the choice
 * for next time. It is a smoked pane rather than sampled glass because the video is a platform
 * surface with nothing for the lens to refract.
 */
@Composable
private fun StreamPickerList(
    streamOptions: List<StreamOption>,
    onSelectStream: (Int) -> Unit,
    textStyle: androidx.compose.ui.text.TextStyle,
) {
    val glass = LocalLiquidGlass.current
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocusWhenReady() }
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier =
            Modifier
                .padding(top = 4.dp)
                .widthIn(max = 480.dp)
                .then(
                    if (glass) {
                        Modifier.glassPlayerDeck(shape = GlassTokens.panelShape)
                    } else {
                        Modifier.background(
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                            RoundedCornerShape(8.dp),
                        )
                    },
                ).padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            text = stringResource(R.string.best_stream),
            style = textStyle.copy(fontSize = 13.sp),
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
        streamOptions.forEachIndexed { position, option ->
            Button(
                onClick = { onSelectStream(option.index) },
                glassFilled = glass,
                contentHeight = 44.dp,
                contentPadding = PaddingValues(horizontal = 14.dp),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .then(
                            if (position == 0) Modifier.focusRequester(focusRequester) else Modifier,
                        ),
            ) {
                Text(
                    text = option.codename,
                    style = textStyle,
                    fontWeight = if (option.active) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.width(64.dp),
                )
                Text(
                    text = option.label,
                    style = textStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (option.active) {
                    Text(text = "●", style = textStyle)
                }
            }
        }
    }
}

@Composable
fun SimpleTable(
    rows: List<Pair<String, Any?>>,
    modifier: Modifier = Modifier,
    keyWidth: Dp = 100.dp,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier,
    ) {
        rows.forEach {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = it.first,
                    modifier = Modifier.width(keyWidth),
                )
                Text(
                    text = it.second.toString(),
                    modifier = Modifier,
                )
            }
        }
    }
}

@OptIn(UnstableApi::class)
@PreviewTvSpec
@Composable
fun PlaybackDebugOverlayPreview() {
    val currentPlayback =
        CurrentPlayback(
            item =
                BaseItem(
                    data =
                        BaseItemDto(
                            id = UUID.randomUUID(),
                            type = BaseItemKind.EPISODE,
                        ),
                ),
            backend = PlayerBackend.EXO_PLAYER,
            playMethod = PlayMethod.TRANSCODE,
            playSessionId = "123",
            liveStreamId = "123",
            videoDecoder = "video.decoder.name",
            audioDecoder = null, // "audio.decoder.name",
            mediaSourceInfo =
                MediaSourceInfo(
                    protocol = MediaProtocol.HTTP,
                    type = MediaSourceType.DEFAULT,
                    isRemote = false,
                    readAtNativeFramerate = true,
                    ignoreDts = true,
                    ignoreIndex = true,
                    genPtsInput = false,
                    supportsTranscoding = true,
                    supportsDirectStream = true,
                    supportsDirectPlay = true,
                    isInfiniteStream = false,
                    requiresOpening = false,
                    requiresClosing = false,
                    requiresLooping = false,
                    supportsProbing = true,
                    transcodingSubProtocol = MediaStreamProtocol.HTTP,
                    hasSegments = false,
                ),
            transcodeInfo =
                TranscodingInfo(
                    videoCodec = "h264",
                    audioCodec = "aac",
                    container = "HLS",
                    width = 1080,
                    height = 1920,
                    isVideoDirect = false,
                    isAudioDirect = false,
                    transcodeReasons =
                        listOf(
                            TranscodeReason.VIDEO_PROFILE_NOT_SUPPORTED,
                            TranscodeReason.AUDIO_CHANNELS_NOT_SUPPORTED,
                        ),
                    hardwareAccelerationType = HardwareAccelerationType.NONE,
                ),
            tracks =
                listOf(
                    TrackSupport(
                        id = "0",
                        type = TrackType.VIDEO,
                        supported = TrackSupportReason.EXCEEDS_CAPABILITIES,
                        selected = true,
                        labels = listOf(),
                        codecs = "avc1",
                        format = Format.Builder().build(),
                    ),
                    TrackSupport(
                        id = "0",
                        type = TrackType.AUDIO,
                        supported = TrackSupportReason.HANDLED,
                        selected = true,
                        labels = listOf(),
                        codecs = "ac3",
                        format = Format.Builder().build(),
                    ),
                ) +
                    List(10) {
                        TrackSupport(
                            id = "0",
                            type = TrackType.TEXT,
                            supported = TrackSupportReason.HANDLED,
                            selected = false,
                            labels = listOf(),
                            codecs = "srt",
                            format = Format.Builder().build(),
                        )
                    },
        )
    WholphinTheme {
        PlaybackDebugOverlay(
            analyticsState = AnalyticsState(),
            currentPlayback = currentPlayback,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
