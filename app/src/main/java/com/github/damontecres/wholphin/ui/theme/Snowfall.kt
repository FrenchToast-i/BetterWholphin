package com.github.damontecres.wholphin.ui.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/**
 * Snow over a page.
 *
 * Every flake is a circle in a single `Canvas`, so the whole snowfall is one composable and one
 * animation however heavy the page underneath is. Four sizes in four layers (far, mid, near and a
 * handful of big foreground flakes) give the field depth, each layer drifting and falling at its
 * own pace, one loop of the slowest taking [frame]. The flakes sway on their own phase so the field
 * never reads as a grid, and near flakes carry a per-flake sparkle phase so they light one at a
 * time instead of the whole field pulsing together.
 *
 * Nothing here is interactive. [alpha] fades the field so text on top of it stays readable, and
 * [front] (the big foreground layer) fades harder than the rest because it passes over copy.
 */
@Composable
fun Snowfall(
    modifier: Modifier = Modifier,
    count: Int = DefaultFlakes,
    color: Color = Color.White,
    alpha: Float = 1f,
    frame: Int = 18_000,
    seed: Int = 2024,
    /** Turn the halo off for a band that sits under bright copy. */
    glow: Boolean = true,
    /** The big foreground flakes, on top of everything. Their layer is always drawn; this fades it. */
    front: Float = 1f,
) {
    val flakes = rememberFlakes(count, seed)
    // Liquid Glass: snow is painted inside the page layer the top bar samples, so a private
    // display-rate animation would keep every glass capsule re-rendering at 60 fps on Home and
    // Now Playing. Riding the shared backdrop clock keeps it on the clock's slow tick and freezes
    // it with the rest of the moving backdrop while the viewer is navigating. Reduced motion draws
    // one still field. Classic and Expressive keep their own loop unchanged.
    val glassClock = if (LocalLiquidGlass.current) LocalBackdropClock.current else null
    if (glassClock != null) {
        val reduced = LocalReduceMotion.current
        Canvas(modifier = modifier) {
            val elapsed = glassClock.elapsedNanos
            val progress = if (reduced) 0.17f else glassLoopProgress(elapsed, frame)
            val twinkle = if (reduced) 0.5f else glassReverseLoopProgress(elapsed, 4_000)
            drawSnow(flakes, progress, color.copy(alpha = alpha), glow = glow, twinkle = twinkle, front = front)
        }
        return
    }
    // No windows or lights on the front panel: one loop, one field, and the greeting intact.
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
    val twinkle by
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(durationMillis = 4_000, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
            label = "snow_twinkle",
        )
    Canvas(modifier = modifier) {
        drawSnow(flakes, progress, color.copy(alpha = alpha), glow = glow, twinkle = twinkle, front = front)
    }
}

/**
 * The warm halo a window makes on a dark December frame.
 *
 * Two brushes, not a picture: a broad oval of candle-gold, and a cooler moonlight wash along the
 * bottom that grounds the cards sitting on it. It is the light the snow falls through, so the
 * flakes read as falling into the room rather than onto a poster.
 */
@Composable
fun WindowLight(
    modifier: Modifier = Modifier,
    warm: Color = Color(0xFFE9C46A),
    cool: Color = Color(0xFF9AD6B2),
    strength: Float = 1f,
) {
    Canvas(modifier = modifier) {
        // Off to the right, the way a window is placed in a room rather than centred on a poster.
        val glowCenter = Offset(size.width * 0.72f, size.height * 0.42f)
        drawCircle(
            brush =
                Brush.radialGradient(
                    colors = listOf(warm.copy(alpha = 0.26f * strength), Color.Transparent),
                    center = glowCenter,
                    radius = size.maxDimension * 0.55f,
                ),
            radius = size.maxDimension * 0.55f,
            center = glowCenter,
        )
        drawRect(
            brush =
                Brush.verticalGradient(
                    colors = listOf(Color.Transparent, cool.copy(alpha = 0.10f * strength)),
                ),
            size = size,
        )
    }
}

/** One flake: where it starts across the width, how fast, how big, and how far it sways. */
internal data class Flake(
    val x: Float,
    val drift: Float,
    val speed: Float,
    val radius: Float,
    val phase: Float,
    /** 0 far, 1 mid, 2 near, 3 the big foreground flakes. Others are dimmer and smaller. */
    val layer: Int = 1,
    /** Where this flake is in its own sparkle cycle, 0..1, so they do not blink in unison. */
    val sparkle: Float = 0f,
)

/** How many depth layers the field has, far to front. */
internal const val FlakeLayers = 4

/**
 * The pure part, tested: a flake's screen position for a 0..1 [progress].
 *
 * The sway is eased towards the edges too: a flake is pushed back inside the width rather than
 * being clamped onto the edge, which used to pile a column of flakes on the frame.
 */
internal fun Flake.position(
    progress: Float,
    height: Float,
    width: Float,
): Offset {
    // A speed of 1 falls the full height once per loop; faster flakes pass more often.
    val fall = (progress * speed) % 1f
    val y = fall * (height + radius * 2f) - radius
    val sway = sin((fall * 2f * PI + phase).toFloat()) * drift
    val raw = x * width + sway
    val x =
        if (raw in 0f..width) {
            raw
        } else {
            // Bounce back inside: at the left edge, a little out; at the right, a little in.
            abs(raw) % (width + 1f)
        }
    return Offset(x.coerceIn(0f, width), y)
}

/**
 * How strong a flake is drawn.
 *
 * Far flakes are the speckle in the background and must stay faint; near flakes carry the loop.
 * The twinkle lifts only the near layers, and each flake has its own [Flake.sparkle] phase on top
 * of it, so a still picture shimmers instead of pulsing as a whole. The foreground layer never
 * beats a flake near full strength: it falls over the copy.
 */
internal fun Flake.intensity(twinkle: Float): Float {
    val layerAlpha =
        when (layer) {
            0 -> 0.30f
            2 -> 0.95f
            3 -> 0.80f
            else -> 0.66f
        }
    val own = 0.5f + 0.5f * sin((sparkle * 2f * PI).toFloat())
    val shimmer =
        when (layer) {
            3 -> 0.75f + 0.25f * (twinkle * own)
            2 -> 1f + 0.18f * twinkle + 0.10f * own
            else -> 1f
        }
    return layerAlpha * shimmer
}

/**
 * How much of a flake's strength survives at the top edge of the canvas.
 *
 * The front layer crosses headings as it falls, so it is drawn thinner over the first [edgeBand]
 * of the height: a big flake that sits over a title is ignored, not hidden.
 */
internal fun frontEdgeFade(
    y: Float,
    height: Float,
    edgeBand: Float,
): Float {
    if (edgeBand <= 0f || height <= 0f) return 1f
    return (y / edgeBand).coerceIn(0f, 1f)
}

internal fun DrawScope.drawSnow(
    flakes: List<Flake>,
    progress: Float,
    color: Color,
    glow: Boolean = true,
    twinkle: Float = 0f,
    front: Float = 1f,
) {
    val scale = size.minDimension / 1080f * 2f
    val edgeBand = size.height * 0.12f
    flakes.forEach { flake ->
        val offset = flake.position(progress, size.height, size.width)
        val radius = flake.radius * scale
        val layerAlpha = if (flake.layer == 3) front else 1f
        val edgeAlpha = if (flake.layer == 3) frontEdgeFade(offset.y, size.height, edgeBand) else 1f
        val flakeColor =
            color.copy(alpha = (color.alpha * flake.intensity(twinkle) * layerAlpha * edgeAlpha).coerceIn(0f, 1f))
        if (glow && flake.layer >= 2) {
            // A near flake catches the light for a moment on its way past.
            drawCircle(
                brush =
                    Brush.radialGradient(
                        colors = listOf(flakeColor.copy(alpha = flakeColor.alpha * 0.35f), Color.Transparent),
                        center = offset,
                        radius = radius * 3.2f,
                    ),
                radius = radius * 3.2f,
                center = offset,
            )
        }
        drawCircle(color = flakeColor, radius = radius, center = offset)
    }
}

/**
 * The season's front panel: the lights, the window light, the snow over it, and the greeting.
 *
 * The one place in the app that is dressed for the season rather than tinted by it. [subtitle] is
 * the quiet second line (what is on the shelf below, or how many sleeps). The lights hang from the
 * top edge inside the panel, so the panel needs a rounded clip from the caller as before.
 */
@Composable
fun ChristmasScene(
    greeting: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    count: Int = 64,
) {
    val glass = LocalLiquidGlass.current
    val expressive = LocalMaterialExpressive.current
    Box(
        modifier =
            modifier
                .background(
                    Brush.linearGradient(
                        colors =
                            listOf(
                                Color(0xFF0B1712),
                                Color(0xFF143126),
                            ),
                    ),
                ),
    ) {
        WindowLight(modifier = Modifier.fillMaxSize())
        Snowfall(
            modifier = Modifier.fillMaxSize(),
            count = count,
            alpha = if (glass) 0.85f else 0.72f,
            front = 0.6f,
        )
        ChristmasLights(
            modifier =
                Modifier
                    .fillMaxSize(),
            bulbCount = 16,
            height = 34.dp,
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier =
                Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 12.dp, top = 18.dp),
        ) {
            Text(
                text = greeting,
                style = if (expressive && !glass) MaterialTheme.typography.displaySmall else GlassType.hero,
                color = MaterialTheme.colorScheme.secondary,
                maxLines = 2,
            )
            Text(
                text = subtitle,
                style = if (expressive && !glass) MaterialTheme.typography.bodyMedium else GlassType.meta,
                color =
                    if (expressive && !glass) {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f)
                    } else {
                        Color.White.copy(alpha = 0.72f)
                    },
                maxLines = 1,
            )
        }
    }
}

/** The field's height for sampling positions in a test. */
internal fun flakeHeight(density: Float): Dp = (density * 100).dp

@Composable
private fun rememberFlakes(
    count: Int,
    seed: Int,
): List<Flake> =
    remember(count, seed) {
        val random = Random(seed)
        List(count) {
            // One in eight is the big foreground, one in seven near, three in seven mid, the rest
            // far: four depths, so the field has air between its layers instead of two sizes.
            val layer =
                when (random.nextInt(14)) {
                    0 -> 3
                    1, 2 -> 2
                    3, 4, 5, 6 -> 1
                    else -> 0
                }
            val (base, spread) =
                when (layer) {
                    3 -> 3.0f to 3.6f
                    2 -> 2.1f to 3.2f
                    1 -> 1.1f to 2.0f
                    else -> 0.6f to 1.1f
                }
            Flake(
                x = random.nextFloat(),
                drift = 4f + random.nextFloat() * 26f + layer * 6f,
                speed = (0.45f + random.nextFloat() * 0.75f) * (1f + layer * 0.35f),
                radius = base + random.nextFloat() * spread,
                phase = random.nextFloat() * 2f * PI.toFloat(),
                layer = layer,
                sparkle = random.nextFloat(),
            )
        }
    }

/** Enough to read as weather on a 4K screen without becoming confetti. */
internal const val DefaultFlakes = 120
