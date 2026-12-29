package com.github.damontecres.wholphin.ui.components

import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import android.view.KeyEvent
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import com.github.damontecres.wholphin.preferences.AppThemeColors
import com.github.damontecres.wholphin.ui.handleDPadKeyEvents
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.LocalTheme
import com.github.damontecres.wholphin.ui.theme.expressiveSpatialSpec

/**
 * A TV capable control for choosing a value
 */
@Composable
fun SliderBar(
    value: Long,
    min: Long,
    max: Long,
    onChange: (Long) -> Unit,
    enableWrapAround: Boolean,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    interval: Int = 1,
    colors: SliderColors = SliderColors.default(),
) {
    val isFocused by interactionSource.collectIsFocusedAsState()
    val expressive = LocalMaterialExpressive.current
    val glass = LocalLiquidGlass.current
    val animatedIndicatorHeight by animateDpAsState(
        targetValue = 6.dp.times((if (isFocused) 2f else 1f)),
        animationSpec = if (expressive) expressiveSpatialSpec() else spring(),
        label = "sliderHeight",
    )
    // Focus knob grows on the same spring; read in onDraw so it never recomposes the slider.
    val knobFocus by animateFloatAsState(
        // Glass and classic keep their original flat knob; the growing focus halo is Expressive.
        targetValue = if (isFocused && expressive) 1f else 0f,
        animationSpec = expressiveSpatialSpec(),
        label = "sliderKnobFocus",
    )
    val knobColor = if (expressive) MaterialTheme.colorScheme.primary else Color.White
    var currentValue by remember(value) { mutableLongStateOf(value) }
    val percent = if (max > min) (currentValue - min).toFloat() / (max - min) else 0f

    val handleSeekEventModifier =
        Modifier.handleDPadKeyEvents(
            triggerOnAction = KeyEvent.ACTION_DOWN,
            onCenter = {
                onChange(currentValue)
            },
            onLeft = {
                if (enableWrapAround && currentValue <= min) {
                    currentValue = max
                } else {
                    currentValue = (currentValue - interval).coerceAtLeast(min)
                }
                onChange(currentValue)
            },
            onRight = {
                if (enableWrapAround && currentValue >= max) {
                    currentValue = min
                } else {
                    currentValue = (currentValue + interval).coerceAtMost(max)
                }
                onChange(currentValue)
            },
        )

    val phoneSlider = com.github.damontecres.wholphin.ui.components.isPhoneLayout()
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(if (glass) 0.dp else 16.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .then(if (phoneSlider) Modifier.height(if (glass) 48.dp else 44.dp) else Modifier)
                    .then(
                        if (phoneSlider) {
                            Modifier.pointerInput(min, max, interval, enableWrapAround) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    fun emit(x: Float) {
                                        val fraction = (x / w).coerceIn(0f, 1f)
                                        val raw = min + fraction * (max - min)
                                        val step = interval.coerceAtLeast(1)
                                        val snapped =
                                            (min + Math.round((raw - min) / step) * step)
                                                .coerceIn(min, max)
                                        currentValue = snapped
                                        onChange(snapped)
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
            // iOS-style Liquid Glass slider: capsule track, lit fill and a glass bead thumb.
            // One Canvas draw, no blur or shader, so weak phones stay cheap.
            LiquidSlider(
                progress = percent,
                focused = isFocused,
                activeColor = if (isFocused) colors.activeFocused else colors.activeUnfocused,
                trackColor = if (isFocused) colors.inactiveFocused else colors.inactiveUnfocused,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .then(handleSeekEventModifier)
                        .focusable(interactionSource = interactionSource),
            )
        } else {
        Canvas(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(animatedIndicatorHeight)
                    .padding(horizontal = 4.dp)
                    .then(handleSeekEventModifier)
                    .focusable(interactionSource = interactionSource),
            onDraw = {
                val yOffset = size.height.div(2)
                drawLine(
                    color = if (isFocused) colors.inactiveFocused else colors.inactiveUnfocused,
                    start = Offset(x = 0f, y = yOffset),
                    end = Offset(x = size.width, y = yOffset),
                    strokeWidth = size.height,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = if (isFocused) colors.activeFocused else colors.activeUnfocused,
                    start = Offset(x = 0f, y = yOffset),
                    end =
                        Offset(
//                        x = size.width.times(if (isSelected) seekProgress else progress),
                            x = size.width.times(percent),
                            y = yOffset,
                        ),
                    strokeWidth = size.height,
                    cap = StrokeCap.Round,
                )
                val knobCenter = Offset(x = size.width.times(percent), y = yOffset)
                val knobRadius = size.height + 2 + 1.5f * knobFocus
                if (knobFocus > 0f) {
                    drawCircle(
                        color = colors.activeFocused.copy(alpha = 0.24f * knobFocus),
                        radius = knobRadius + 6f * knobFocus,
                        center = knobCenter,
                    )
                }
                drawCircle(
                    color = knobColor,
                    radius = knobRadius,
                    center = knobCenter,
                )
            },
        )
        }
        }
    }
}

data class SliderColors(
    val activeFocused: Color,
    val activeUnfocused: Color,
    val inactiveFocused: Color,
    val inactiveUnfocused: Color,
) {
    companion object {
        @Composable
        fun default() =
            SliderColors(
                activeFocused = sliderActiveColor(true),
                activeUnfocused = sliderActiveColor(false),
                inactiveFocused = sliderInactiveColor(true),
                inactiveUnfocused = sliderInactiveColor(false),
            )
    }
}

/**
 * Determines the active color for the slider. This is the "filled" left side of the slider
 */
@Composable
fun sliderActiveColor(focused: Boolean): Color {
    // Glass is monochrome: the filled track is the same white the seek bar and progress rules use.
    if (LocalLiquidGlass.current) return Color.White
    val theme = LocalTheme.current
    return when (theme) {
        AppThemeColors.UNRECOGNIZED,
        AppThemeColors.PURPLE,
        AppThemeColors.BLUE,
        AppThemeColors.GREEN,
        AppThemeColors.ORANGE,
        AppThemeColors.RED,
        AppThemeColors.BROWN,
        AppThemeColors.CHRISTMAS,
        -> {
            MaterialTheme.colorScheme.border
        }

        AppThemeColors.BOLD_BLUE -> {
            if (focused) {
                MaterialTheme.colorScheme.border
            } else {
                MaterialTheme.colorScheme.border
            }
        }

        AppThemeColors.OLED_BLACK -> {
            if (focused) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.border
            }
        }
    }
}

/**
 * Determines the inactive color for the slider. This is background of "unfilled" right side of the slider.
 */
@Composable
fun sliderInactiveColor(focused: Boolean): Color {
    // An unfilled glass track is a quiet white rule, not a lavender container from the old theme.
    if (LocalLiquidGlass.current) {
        return Color.White.copy(alpha = if (focused) 0.30f else 0.22f)
    }
    val theme = LocalTheme.current
    return when (theme) {
        AppThemeColors.UNRECOGNIZED,
        AppThemeColors.PURPLE,
        -> {
            MaterialTheme.colorScheme.border
                .copy(alpha = .25f)
                .compositeOver(MaterialTheme.colorScheme.surfaceVariant)
                .copy(alpha = .66f)
        }

        AppThemeColors.BLUE,
        AppThemeColors.GREEN,
        AppThemeColors.ORANGE,
        AppThemeColors.BOLD_BLUE,
        AppThemeColors.RED,
        AppThemeColors.BROWN,
        AppThemeColors.CHRISTMAS,
        -> {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = .66f)
        }

        AppThemeColors.OLED_BLACK -> {
            if (focused) {
                MaterialTheme.colorScheme.tertiaryContainer
            } else {
                MaterialTheme.colorScheme.primaryContainer
            }
        }
    }
}
