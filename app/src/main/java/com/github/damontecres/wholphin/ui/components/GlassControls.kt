package com.github.damontecres.wholphin.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.theme.GlassSprings
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalReduceMotion
import com.github.damontecres.wholphin.ui.theme.glassInteractive

/**
 * Shared measurements for the Liquid Glass controls added after the iOS Liquid Glass language:
 * sliders, progress bars and segmented pickers.
 *
 * Everything here is painted with one Canvas pass (no per-frame layer, blur or shader), so the
 * onn boxes on Android 14 pay almost nothing to draw a slider or a progress rule.
 */
object GlassSliderDefaults {
    /** Height reserved for a slider, tall enough for the focused glass thumb and its halo. */
    val height: Dp = 48.dp

    /** Track thickness at rest and while focused. */
    val trackHeight: Dp = 10.dp
    val trackHeightFocused: Dp = 14.dp

    /** Glass thumb diameter at rest and while focused. */
    val thumbSize: Dp = 26.dp
    val thumbSizeFocused: Dp = 34.dp

    /** Gap between the thumb's outer edge and the track ends, so the thumb is never clipped. */
    val endPadding: Dp = 4.dp

    /** Soft shadow under the glass thumb, painted as a cheap offset disc, never blurred. */
    val thumbShadow: Color = Color.Black.copy(alpha = 0.34f)

    /** Resting glass track and rim. */
    val trackFill: Color = Color.Black.copy(alpha = 0.32f)
    val trackRim: Color = Color.White.copy(alpha = 0.28f)
}

/**
 * The Liquid Glass slider: a capsule track with a faint rim, a lit filled side, and a glass bead
 * thumb that lifts and grows on focus. Used by settings sliders, the slideshow filters and the
 * playback seek bar.
 *
 * The whole control is one Canvas draw: the thumb's glass look is a radial gradient plus a
 * hairline rim and a single offset shadow disc. No blur, no shader, no extra composable layers.
 */
@Composable
fun LiquidSlider(
    progress: Float,
    modifier: Modifier = Modifier,
    activeColor: Color = Color.White,
    trackColor: Color = GlassSliderDefaults.trackFill,
    bufferedProgress: Float? = null,
    markers: List<Float> = emptyList(),
    focused: Boolean = false,
    showThumb: Boolean = true,
    height: Dp = GlassSliderDefaults.height,
    animateProgress: Boolean = true,
) {
    val reduceMotion = LocalReduceMotion.current
    val target = progress.coerceIn(0f, 1f)
    val animatedProgress by
        animateFloatAsState(
            targetValue = target,
            animationSpec = if (reduceMotion || !animateProgress) snap() else GlassSprings.Settle,
            label = "liquidSliderProgress",
        )
    val focusProgress by
        animateFloatAsState(
            targetValue = if (focused) 1f else 0f,
            animationSpec = if (reduceMotion) snap() else GlassSprings.Settle,
            label = "liquidSliderFocus",
        )
    val shownProgress = if (animateProgress) animatedProgress else target

    Canvas(modifier = modifier.fillMaxWidth().height(height)) {
        val f = focusProgress.coerceIn(0f, 1f)
        val trackH = (GlassSliderDefaults.trackHeight.toPx() +
            (GlassSliderDefaults.trackHeightFocused.toPx() - GlassSliderDefaults.trackHeight.toPx()) * f)
            .coerceAtMost(size.height * 0.5f)
        val thumbD = (GlassSliderDefaults.thumbSize.toPx() +
            (GlassSliderDefaults.thumbSizeFocused.toPx() - GlassSliderDefaults.thumbSize.toPx()) * f)
            .coerceAtMost(size.height - 2f)
        val thumbR = thumbD / 2f
        val cy = size.height / 2f
        val haloPad = if (showThumb) 6.dp.toPx() else 0f
        val inset = if (showThumb) thumbR + haloPad else 0f
        val trackLeft = inset.coerceAtMost(size.width / 2f)
        val trackRight = (size.width - inset).coerceAtLeast(trackLeft)
        val trackWidth = trackRight - trackLeft
        if (trackWidth <= 0f) return@Canvas

        val trackTop = cy - trackH / 2f
        val corner = CornerRadius(trackH / 2f, trackH / 2f)

        // Capsule track: smoked glass with a hairline rim.
        drawRoundRect(
            color = trackColor,
            topLeft = Offset(trackLeft, trackTop),
            size = Size(trackWidth, trackH),
            cornerRadius = corner,
        )
        drawRoundRect(
            color = GlassSliderDefaults.trackRim,
            topLeft = Offset(trackLeft, trackTop),
            size = Size(trackWidth, trackH),
            cornerRadius = corner,
            style = Stroke(width = 1.dp.toPx()),
        )

        // Buffered amount behind the active fill (seek bar only).
        bufferedProgress?.coerceIn(0f, 1f)?.let { buffered ->
            if (buffered > 0f) {
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.30f),
                    topLeft = Offset(trackLeft, trackTop),
                    size = Size(trackWidth * buffered, trackH),
                    cornerRadius = corner,
                )
            }
        }

        // Lit fill.
        val fillWidth = trackWidth * shownProgress
        if (fillWidth > 0f) {
            drawRoundRect(
                brush =
                    Brush.verticalGradient(
                        colors = listOf(activeColor, activeColor.copy(alpha = 0.86f)),
                        startY = trackTop,
                        endY = trackTop + trackH,
                    ),
                topLeft = Offset(trackLeft, trackTop),
                size = Size(fillWidth.coerceAtLeast(trackH * 0.5f).coerceAtMost(trackWidth), trackH),
                cornerRadius = corner,
            )
            // A single thin highlight along the top of the fill; no sweeping gloss.
            if (trackH > 2f) {
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.30f),
                    topLeft = Offset(trackLeft + trackH * 0.25f, trackTop + trackH * 0.18f),
                    size =
                        Size(
                            (fillWidth - trackH * 0.5f).coerceAtLeast(0f),
                            (trackH * 0.22f).coerceAtLeast(1f),
                        ),
                    cornerRadius = CornerRadius(trackH * 0.11f, trackH * 0.11f),
                )
            }
        }

        // Chapter ticks (seek bar only): a dark hairline under a light one so the mark reads on
        // both the lit fill and the smoked track.
        if (markers.isNotEmpty() && trackWidth > 0f) {
            val tickInset = trackH * 0.2f
            val tickTop = trackTop + tickInset
            val tickBottom = trackTop + trackH - tickInset
            markers.forEach { marker ->
                val x = trackLeft + trackWidth * marker.coerceIn(0f, 1f)
                if (x > trackLeft + tickInset && x < trackRight - tickInset) {
                    drawLine(
                        color = Color.Black.copy(alpha = 0.42f),
                        start = Offset(x, tickTop),
                        end = Offset(x, tickBottom),
                        strokeWidth = (3.dp.toPx()).coerceAtMost(trackH * 0.6f),
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = Color.White.copy(alpha = 0.9f),
                        start = Offset(x, tickTop),
                        end = Offset(x, tickBottom),
                        strokeWidth = (1.5.dp.toPx()).coerceAtMost(trackH * 0.35f),
                        cap = StrokeCap.Round,
                    )
                }
            }
        }

        if (showThumb) {
            val cx = trackLeft + trackWidth * shownProgress
            val center = Offset(cx, cy)
            // Focus halo: one plain translucent disc, no blur.
            if (f > 0.01f) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.16f * f),
                    radius = thumbR + 5.dp.toPx() * f,
                    center = center,
                )
            }
            // Drop shadow as a cheap offset disc.
            drawCircle(
                color = GlassSliderDefaults.thumbShadow,
                radius = thumbR,
                center = center + Offset(0f, 2.dp.toPx()),
            )
            // Glass bead: a light radial gradient with the bright spot toward the top-left.
            drawCircle(
                brush =
                    Brush.radialGradient(
                        colors =
                            listOf(
                                Color.White,
                                Color.White.copy(alpha = 0.94f),
                                Color.White.copy(alpha = 0.82f),
                            ),
                        center = center + Offset(-thumbR * 0.32f, -thumbR * 0.36f),
                        radius = thumbR * 2.1f,
                    ),
                radius = thumbR,
                center = center,
            )
            // Hairline rim and a faint inner edge give the bead thickness.
            drawCircle(
                color = Color.White.copy(alpha = 0.92f),
                radius = thumbR,
                center = center,
                style = Stroke(width = 1.dp.toPx()),
            )
            drawCircle(
                color = Color.Black.copy(alpha = 0.10f),
                radius = (thumbR - 1.5.dp.toPx()).coerceAtLeast(0f),
                center = center,
                style = Stroke(width = 0.75.dp.toPx()),
            )
        }
    }
}

/**
 * A Liquid Glass progress rule: a capsule track with a faint rim, a lit fill and an optional
 * small glass bead at the leading edge. Used on cards and home heroes in glass mode. One Canvas
 * pass; use [height] around 6-8dp on cards and 12dp with [showThumb] on a hero rule.
 */
@Composable
fun GlassProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 8.dp,
    activeColor: Color = Color.White,
    trackColor: Color = GlassSliderDefaults.trackFill,
    showThumb: Boolean = false,
) {
    val value = progress.coerceIn(0f, 1f)
    Canvas(modifier = modifier.fillMaxWidth().height(height)) {
        val cy = size.height / 2f
        val trackH = (if (showThumb) size.height * 0.5f else size.height).coerceAtMost(size.width)
        if (trackH <= 0f) return@Canvas
        val corner = CornerRadius(trackH / 2f, trackH / 2f)
        drawRoundRect(
            color = trackColor,
            topLeft = Offset(0f, cy - trackH / 2f),
            size = Size(size.width, trackH),
            cornerRadius = corner,
        )
        drawRoundRect(
            color = GlassSliderDefaults.trackRim,
            topLeft = Offset(0f, cy - trackH / 2f),
            size = Size(size.width, trackH),
            cornerRadius = corner,
            style = Stroke(width = 1.dp.toPx().coerceAtMost(trackH / 3f)),
        )
        val fillWidth = (size.width * value).coerceAtLeast(if (value > 0f) trackH else 0f)
        if (fillWidth > 0f) {
            drawRoundRect(
                brush =
                    Brush.verticalGradient(
                        listOf(activeColor, activeColor.copy(alpha = 0.86f)),
                        startY = cy - trackH / 2f,
                        endY = cy + trackH / 2f,
                    ),
                topLeft = Offset(0f, cy - trackH / 2f),
                size = Size(fillWidth.coerceAtMost(size.width), trackH),
                cornerRadius = corner,
            )
        }
        if (showThumb && value > 0f) {
            val r = (size.height / 2f - 1.dp.toPx()).coerceAtLeast(3.dp.toPx())
            val cx = (size.width * value).coerceIn(r, (size.width - r).coerceAtLeast(r))
            drawCircle(
                color = GlassSliderDefaults.thumbShadow,
                radius = r,
                center = Offset(cx, cy + 1.dp.toPx()),
            )
            drawCircle(
                brush =
                    Brush.radialGradient(
                        listOf(Color.White, Color.White.copy(alpha = 0.84f)),
                        center = Offset(cx - r * 0.3f, cy - r * 0.35f),
                        radius = r * 2.1f,
                    ),
                radius = r,
                center = Offset(cx, cy),
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.9f),
                radius = r,
                center = Offset(cx, cy),
                style = Stroke(width = 1.dp.toPx()),
            )
        }
    }
}

/**
 * An iOS-style glass segmented control: one capsule of the bar material with a lit white pill
 * for the selected option. Each segment is focusable for the D-pad. The selected pill stays white
 * with dark ink; focus on another segment grows it and adds a bright rim, so focus never looks
 * like a second selection.
 *
 * Meant for short, fixed option sets (two to four labels). Long lists should stay a TabRow.
 */
@Composable
fun <T> GlassSegmentedControl(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    label: @Composable (T) -> String,
    enabled: (T) -> Boolean = { true },
    segmentHeight: Dp = GlassTokens.pillHeight - 8.dp,
    horizontalPadding: Dp = 6.dp,
) {
    if (!LocalLiquidGlass.current) {
        // Classic and Expressive fall back to a simple row of clickable labels; callers that
        // need their native controls should not use this helper outside glass.
        Row(
            modifier = modifier.padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEach { option ->
                val isSelected = option == selected
                Text(
                    text = label(option),
                    style = GlassType.chip,
                    color =
                        if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = enabled(option)) { onSelect(option) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
        return
    }

    Row(
        modifier =
            modifier
                .height(segmentHeight + 8.dp)
                .clip(GlassTokens.barShape)
                .background(Color.Black.copy(alpha = 0.22f))
                .border(1.dp, GlassSliderDefaults.trackRim, GlassTokens.barShape)
                .padding(horizontal = horizontalPadding, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            val segmentEnabled = enabled(option)
            val interactionSource = remember { MutableInteractionSource() }
            val focused by interactionSource.collectIsFocusedAsState()
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .then(
                            if (segmentEnabled) {
                                Modifier.glassInteractive(
                                    interactionSource = interactionSource,
                                    shape = GlassTokens.barItemShape,
                                    focusScale = 1.04f,
                                    pressScale = 0.96f,
                                )
                            } else {
                                Modifier
                            },
                        )                        .clip(GlassTokens.barItemShape)
                        .background(if (isSelected) Color.White else Color.Transparent)
                        .then(
                            if (focused && segmentEnabled && !isSelected) {
                                Modifier.border(
                                    BorderStroke(2.dp, Color.White),
                                    GlassTokens.barItemShape,
                                )
                            } else {
                                Modifier
                            },
                        ).clickable(
                            enabled = segmentEnabled,
                            interactionSource = interactionSource,
                            indication = null,
                        ) { onSelect(option) }
                        .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label(option),
                    style = if (isSelected || focused) GlassType.tabSelected else GlassType.tab,
                    color =
                        when {
                            !segmentEnabled -> Color.White.copy(alpha = 0.38f)
                            isSelected -> Color.Black
                            else -> Color.White
                        },
                    maxLines = 1,
                )
            }
        }
    }
}
