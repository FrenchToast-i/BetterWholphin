package com.github.damontecres.wholphin.ui.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.sin
import kotlin.random.Random

/**
 * Snow over a page.
 *
 * Every flake is a circle in a single `Canvas`, so the whole snowfall is one composable and one
 * animation however heavy the page underneath is. This is the decoration that makes the Christmas
 * theme felt rather than merely tinted, and it costs a page one node.
 *
 * The flakes fall at different speeds and sway on their own phase so the field never reads as a
 * grid; one loop of the slowest takes [frame]. Nothing here is interactive, and the field is faded
 * by [alpha] so text on top of it stays readable.
 */
@Composable
fun Snowfall(
    modifier: Modifier = Modifier,
    count: Int = DefaultFlakes,
    color: Color = Color.White.copy(alpha = 0.72f),
    alpha: Float = 1f,
    frame: Int = 14_000,
    seed: Int = 2024,
) {
    val flakes = rememberFlakes(count, seed)
    val transition = rememberInfiniteTransition(label = "snow")
    val progress by
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(durationMillis = frame, easing = LinearEasing),
                ),
            label = "snowfall",
        )
    Canvas(modifier = modifier) {
        drawSnow(flakes, progress, color.copy(alpha = color.alpha * alpha))
    }
}

/** One flake: where it starts across the width, how fast, how big, and how far it sways. */
internal data class Flake(
    val x: Float,
    val drift: Float,
    val speed: Float,
    val radius: Float,
    val phase: Float,
)

/** The pure part, tested: a flake's screen position for a 0..1 [progress]. */
internal fun Flake.position(
    progress: Float,
    height: Float,
    width: Float,
): Offset {
    // A speed of 1 falls the full height once per loop; faster flakes pass more often.
    val fall = (progress * speed) % 1f
    val y = fall * (height + radius * 2f) - radius
    val sway = sin((fall * 2f * Math.PI + phase).toFloat()) * drift
    return Offset((x * width + sway).coerceIn(0f, width), y)
}

internal fun DrawScope.drawSnow(
    flakes: List<Flake>,
    progress: Float,
    color: Color,
) {
    flakes.forEach { flake ->
        val offset = flake.position(progress, size.height, size.width)
        drawCircle(
            color = color,
            radius = flake.radius * size.minDimension / 1080f * 2f,
            center = offset,
        )
    }
}

@Composable
private fun rememberFlakes(
    count: Int,
    seed: Int,
): List<Flake> =
    remember(count, seed) {
        val random = Random(seed)
        List(count) {
            Flake(
                x = random.nextFloat(),
                drift = 6f + random.nextFloat() * 22f,
                speed = 0.6f + random.nextFloat() * 0.9f,
                radius = 1.2f + random.nextFloat() * 2.6f,
                phase = random.nextFloat() * 2f * Math.PI.toFloat(),
            )
        }
    }

/** Enough to read as weather on a 4K screen without becoming confetti. */
internal const val DefaultFlakes = 90

