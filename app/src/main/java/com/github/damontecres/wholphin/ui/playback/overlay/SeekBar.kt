package com.github.damontecres.wholphin.ui.playback.overlay

/*
 * Modified from https://github.com/android/tv-samples
 *
 * Copyright 2023 Google LLC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import com.github.damontecres.wholphin.ui.playback.ControllerViewState
import com.github.damontecres.wholphin.ui.playback.calculateSeekAccelerationMultiplier
import com.github.damontecres.wholphin.ui.playback.isDpadLeft
import com.github.damontecres.wholphin.ui.playback.isDpadRight
import com.github.damontecres.wholphin.ui.components.LiquidSlider
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.expressiveSpatialSpec
import kotlinx.coroutines.FlowPreview
import timber.log.Timber
import kotlin.time.Duration

/**
 * This is a seek bar which seeks by a percentage of the duration instead of a fixed amount of time
 *
 * For example, if [intervals] is 10, then each seek will be 10% of total media duration
 */
@Composable
fun SteppedSeekBarImpl(
    progress: Float,
    durationMs: Long,
    bufferedProgress: Float,
    onSeek: (Long) -> Unit,
    controllerViewState: ControllerViewState,
    modifier: Modifier = Modifier,
    intervals: Int = 10,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    enabled: Boolean = true,
) {
    val isFocused by interactionSource.collectIsFocusedAsState()
    var hasSeeked by remember { mutableStateOf(false) }
    var seekProgress by remember { mutableFloatStateOf(progress) }
    val progressToUse = if (isFocused && hasSeeked) seekProgress else progress
    LaunchedEffect(isFocused) {
        if (!isFocused) hasSeeked = false
    }

    val offset = 1f / intervals

    val seek = { percent: Float ->
        onSeek((percent * durationMs).toLong())
    }

    SeekBarDisplay(
        enabled = enabled,
        progress = progressToUse,
        bufferedProgress = bufferedProgress,
        durationMs = durationMs,
        onLeft = { multiplier ->
            controllerViewState.pulseControls()
            seekProgress = (progressToUse - offset * multiplier).coerceAtLeast(0f)
            hasSeeked = true
            seek(seekProgress)
        },
        onRight = { multiplier ->
            controllerViewState.pulseControls()
            seekProgress = (progressToUse + offset * multiplier).coerceAtMost(1f)
            hasSeeked = true
            seek(seekProgress)
        },
        interactionSource = interactionSource,
        modifier = modifier,
    )
}

/**
 * A read-only seek bar for showing progress without taking focus or handling D-Pad input.
 *
 * This is used by overlays where seeking is handled elsewhere and the bar is only a visual indicator.
 */
@Composable
fun StaticSeekBarImpl(
    progress: Float,
    durationMs: Long,
    bufferedProgress: Float,
    modifier: Modifier = Modifier,
) {
    SeekBarDisplay(
        enabled = false,
        progress = progress,
        bufferedProgress = bufferedProgress,
        durationMs = durationMs,
        onLeft = {},
        onRight = {},
        interactionSource = remember { MutableInteractionSource() },
        modifier = modifier,
    )
}

/**
 * A seek (or scrubber) bar which seeks forward or back a fixed amount of time per move
 */
@OptIn(FlowPreview::class)
@Composable
fun IntervalSeekBarImpl(
    progress: Float,
    durationMs: Long,
    bufferedProgress: Float,
    onSeek: (Long) -> Unit,
    controllerViewState: ControllerViewState,
    seekBack: Duration,
    seekForward: Duration,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    enabled: Boolean = true,
) {
    val isFocused by interactionSource.collectIsFocusedAsState()
    var hasSeeked by remember { mutableStateOf(false) }
    var seekPositionMs by remember { mutableLongStateOf((progress * durationMs).toLong()) }
//    val progressToUse by remember { derivedStateOf { if (isFocused && hasSeeked) seekPositionMs else (progress * durationMs).toLong() } }
    val progressToUse =
        if (isFocused && hasSeeked) seekPositionMs else (progress * durationMs).toLong()

    LaunchedEffect(isFocused) {
        if (!isFocused) hasSeeked = false
    }

    SeekBarDisplay(
        enabled = enabled,
        progress = (progressToUse.toDouble() / durationMs).toFloat(),
        bufferedProgress = bufferedProgress,
        durationMs = durationMs,
        onLeft = { multiplier ->
            controllerViewState.pulseControls()
            seekPositionMs =
                (progressToUse - seekBack.inWholeMilliseconds * multiplier).coerceAtLeast(0L)
            hasSeeked = true
            onSeek(seekPositionMs)
        },
        onRight = { multiplier ->
            controllerViewState.pulseControls()
            seekPositionMs =
                (progressToUse + seekForward.inWholeMilliseconds * multiplier)
                    .coerceAtMost(durationMs)
            hasSeeked = true
            onSeek(seekPositionMs)
        },
        onSeekFraction = { fraction ->
            controllerViewState.pulseControls()
            seekPositionMs = (fraction * durationMs).toLong().coerceIn(0L, durationMs)
            hasSeeked = true
            onSeek(seekPositionMs)
        },
        interactionSource = interactionSource,
        modifier = modifier,
    )
}

/**
 * Actually renders the seek bar. It has callbacks for when the user moves to the left or right
 *
 * @see IntervalSeekBarImpl
 * @see SteppedSeekBarImpl
 */
@Composable
private fun SeekBarDisplay(
    progress: Float,
    bufferedProgress: Float,
    durationMs: Long,
    onLeft: (Int) -> Unit,
    onRight: (Int) -> Unit,
    interactionSource: MutableInteractionSource,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onSeekFraction: ((Float) -> Unit)? = null,
) {
    val color = MaterialTheme.colorScheme.border
    val onSurface = MaterialTheme.colorScheme.onSurface

    val isFocused by interactionSource.collectIsFocusedAsState()
    var leftHandledByRepeat by remember { mutableStateOf(false) }
    var rightHandledByRepeat by remember { mutableStateOf(false) }
    val glass = LocalLiquidGlass.current
    val expressive = LocalMaterialExpressive.current
    val animatedIndicatorHeight by animateDpAsState(
        targetValue = 6.dp.times((if (isFocused) 2f else 1f)),
        animationSpec = if (expressive) expressiveSpatialSpec() else spring(),
        label = "seekBarHeight",
    )
    // The knob's focus halo grows on the expressive spatial spring. Read only inside onDraw, so
    // the spring drives the draw phase instead of recomposing the bar every frame.
    val knobFocus by animateFloatAsState(
        // Glass and classic keep their original flat knob; the growing focus halo is Expressive.
        targetValue = if (isFocused && expressive) 1f else 0f,
        animationSpec = expressiveSpatialSpec(),
        label = "seekKnobFocus",
    )

    val phoneSeek = com.github.damontecres.wholphin.ui.components.isPhoneLayout()
    val seekKeyModifier =
        Modifier.onPreviewKeyEvent { event ->
            if (!isDpadLeft(event) && !isDpadRight(event)) {
                Timber.v("Ignoring %s", event)
                return@onPreviewKeyEvent false
            }
            if (isDpadLeft(event)) {
                when (event.type) {
                    KeyEventType.KeyDown -> {
                        val repeatCount = event.nativeKeyEvent.repeatCount
                        if (repeatCount > 0) {
                            leftHandledByRepeat = true
                            onLeft.invoke(
                                calculateSeekAccelerationMultiplier(
                                    repeatCount = repeatCount,
                                    durationMs = durationMs,
                                ),
                            )
                        } else {
                            leftHandledByRepeat = false
                        }
                    }

                    KeyEventType.KeyUp -> {
                        if (!leftHandledByRepeat) {
                            onLeft.invoke(1)
                        }
                        leftHandledByRepeat = false
                    }

                    else -> {
                        return@onPreviewKeyEvent false
                    }
                }
                return@onPreviewKeyEvent true
            } else {
                when (event.type) {
                    KeyEventType.KeyDown -> {
                        val repeatCount = event.nativeKeyEvent.repeatCount
                        if (repeatCount > 0) {
                            rightHandledByRepeat = true
                            onRight.invoke(
                                calculateSeekAccelerationMultiplier(
                                    repeatCount = repeatCount,
                                    durationMs = durationMs,
                                ),
                            )
                        } else {
                            rightHandledByRepeat = false
                        }
                    }

                    KeyEventType.KeyUp -> {
                        if (!rightHandledByRepeat) {
                            onRight.invoke(1)
                        }
                        rightHandledByRepeat = false
                    }

                    else -> {
                        return@onPreviewKeyEvent false
                    }
                }
                return@onPreviewKeyEvent true
            }
        }.focusable(enabled = enabled, interactionSource = interactionSource)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(if (phoneSeek) 4.dp else if (glass) 0.dp else 16.dp)) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .then(if (phoneSeek) Modifier.height(48.dp) else Modifier)
                    .then(
                        if (phoneSeek && enabled && onSeekFraction != null) {
                            Modifier.pointerInput(onSeekFraction) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    fun emit(x: Float) {
                                        onSeekFraction.invoke((x / w).coerceIn(0f, 1f))
                                    }
                                    emit(down.position.x)
                                    down.consume()
                                    drag(down.id) { change ->
                                        emit(change.position.x)
                                        change.consume()
                                    }
                                }
                            }
                        } else {
                            Modifier
                        },
                    ),
            contentAlignment = Alignment.Center,
        ) {
            if (glass) {
                // iOS-style Liquid Glass seek bar: capsule track, buffered ghost, lit fill and a
                // glass bead thumb. Same single-canvas draw as the settings sliders.
                LiquidSlider(
                    progress = progress.coerceIn(0f, 1f),
                    bufferedProgress = bufferedProgress.coerceIn(0f, 1f),
                    focused = isFocused,
                    activeColor = Color.White,
                    trackColor = Color.White.copy(alpha = if (isFocused) 0.30f else 0.22f),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .then(seekKeyModifier),
                )
            } else {
                Canvas(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(animatedIndicatorHeight)
                            .padding(horizontal = 4.dp)
                            .then(seekKeyModifier),
                    onDraw = {
                val yOffset = size.height.div(2)
                drawLine(
                    color = onSurface.copy(alpha = 0.25f),
                    start = Offset(x = 0f, y = yOffset),
                    end = Offset(x = size.width, y = yOffset),
                    strokeWidth = size.height,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = onSurface.copy(alpha = .65f),
                    start = Offset(x = 0f, y = yOffset),
                    end =
                        Offset(
                            x = size.width.times(bufferedProgress),
                            y = yOffset,
                        ),
                    strokeWidth = size.height,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = color,
                    start = Offset(x = 0f, y = yOffset),
                    end =
                        Offset(
                            x = size.width.times(progress),
                            y = yOffset,
                        ),
                    strokeWidth = size.height,
                    cap = StrokeCap.Round,
                )
                val knobCenter =
                    Offset(
                        x = size.width.times(progress),
                        y = yOffset,
                    )
                val knobRadius = size.height + 2 + 1.5f * knobFocus
                if (knobFocus > 0f) {
                    drawCircle(
                        color = color.copy(alpha = 0.24f * knobFocus),
                        radius = knobRadius + 6f * knobFocus,
                        center = knobCenter,
                    )
                }
                drawCircle(
                    color = Color.White,
                    radius = knobRadius,
                    center = knobCenter,
                )
                    },
                )
            }
        }
    }
}
