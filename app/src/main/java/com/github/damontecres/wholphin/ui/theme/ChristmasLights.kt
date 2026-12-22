package com.github.damontecres.wholphin.ui.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * A string of warm bulbs hung across a box.
 *
 * One `Canvas` and one animation: the string is a sagging wire with [bulbCount] bulbs, each with
 * its own colour and its own place in the twinkle, so the line breathes instead of flashing. The
 * wire is a single path, every bulb is a socket, a halo and two ovals, and the twinkle is one sine
 * of the loop position plus each bulb's phase.
 *
 * Where the bulbs sit is pure arithmetic ([bulbLayout]) so it can be tested without a composition.
 * The lights hang from the top of their box, so give them a height of about two to three bulb
 * sizes, and let the caller's layout clip the ends.
 */
@Composable
fun ChristmasLights(
    modifier: Modifier = Modifier,
    bulbCount: Int = 18,
    height: Dp = 40.dp,
    seed: Int = 2024,
    /** The wire and socket: a dark green, not black, so it reads as a string rather than a line. */
    wire: Color = Color(0xFF1F3B2C),
    /** What the bulbs are made of. */
    palette: List<Color> = WarmBulbs,
    /** How far the string sags, as a fraction of the box height. */
    sag: Float = DefaultSag,
) {
    // When the shell provides a shared backdrop clock (Glass, and every look while the app-wide
    // Christmas dressing is on), the bulbs sample it inside the draw lambda instead of opening a
    // display-rate transition (see Snowfall). A standalone preview keeps the local loop below.
    val reduced = LocalReduceMotion.current
    val clock = LocalBackdropClock.current
    if (clock != null) {
        Canvas(modifier = modifier.height(height)) {
            val bulbs = bulbLayout(size.width, bulbCount, sag, size.height, palette, seed)
            val time = if (reduced) 0f else glassLoopProgress(clock.elapsedNanos, 4_000)
            drawLights(size.width, size.height, bulbs, wire, sag, time)
        }
        return
    }
    if (reduced) {
        Canvas(modifier = modifier.height(height)) {
            val bulbs = bulbLayout(size.width, bulbCount, sag, size.height, palette, seed)
            drawLights(size.width, size.height, bulbs, wire, sag, 0f)
        }
        return
    }
    val transition = rememberInfiniteTransition(label = "christmas_lights")
    val time by
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(durationMillis = 4_000, easing = LinearEasing),
                ),
            label = "lights",
        )
    Canvas(modifier = modifier.height(height)) {
        // Laid out against the canvas' own size, so the bulbs stay the same size whatever the
        // string's width: the wire stretches, the glass does not.
        val bulbs = bulbLayout(size.width, bulbCount, sag, size.height, palette, seed)
        drawLights(size.width, size.height, bulbs, wire, sag, time)
    }
}

/** The bulbs' colours: warm white, amber, a red and a holly green, in that order of weight. */
internal val WarmBulbs: List<Color> =
    listOf(
        Color(0xFFFFF1C9),
        Color(0xFFE9C46A),
        Color(0xFFD95D4B),
        Color(0xFF7FB069),
    )

/** One bulb: where it hangs, how big it is, what colour it is, and where in its twinkle it is. */
internal data class Bulb(
    val x: Float,
    val y: Float,
    val radius: Float,
    val color: Color,
    val phase: Float,
)

/**
 * The pure part, tested: where every bulb hangs.
 *
 * The wire sags like a slack string: a cosine fall-off from the two ends to the middle, so the
 * lowest point is in the centre, [sagHeight] below the top as a fraction of [height]. A bulb hangs
 * just under its knot on the wire. Colours alternate through [palette], and each bulb's twinkle
 * phase comes from the seeded [random] so the same seed always draws the same string.
 */
internal fun bulbLayout(
    width: Float,
    count: Int,
    sagHeight: Float,
    height: Float,
    palette: List<Color> = WarmBulbs,
    seed: Int = 2024,
): List<Bulb> {
    if (width <= 0f || count <= 0 || height <= 0f) return emptyList()
    val random = Random(seed)
    val step = width / count
    val radius = (step * 0.22f).coerceIn(height * 0.08f, height * 0.20f)
    return List(count) { index ->
        val x = step * (index + 0.5f)
        Bulb(
            x = x,
            // Hung under its knot, but always inside the box: a bulb that falls past the bottom of
            // a short panel is a cut-off bulb.
            y = (wireY(x, width, height, sagHeight) + radius).coerceAtMost(height - radius * 0.6f),
            radius = radius * (0.85f + random.nextFloat() * 0.30f),
            color = palette.getOrElse(index % palette.size) { WarmBulbs.first() },
            phase = random.nextFloat(),
        )
    }
}

/**
 * Where the wire hangs at [x]: a slack string, lowest in the middle.
 *
 * `1 - cos` is 0 at both ends and 2 in the middle, so the drop is half of [sagHeight] of the height
 * at the centre. [x] is clamped into the box first: outside the ends there is no string.
 */
internal fun wireY(
    x: Float,
    width: Float,
    height: Float,
    sagHeight: Float,
): Float {
    if (width <= 0f || height <= 0f) return 0f
    val t = (x.coerceIn(0f, width) / width)
    // Float literals throughout: a mixed Float/Double expression here once folded the whole drop
    // to `height * (sag + 0.06)` and the string sagged only halfway across.
    // `1 - cos` is 0 at both ends and 2 in the middle; half of it is a clean 0..1 sag.
    val drop = (1f - cos((t * PI).toFloat())) * 0.5f
    return height * (0.06f + sagHeight * drop)
}

/**
 * How bright a bulb is at [time] (0..1 around the loop).
 *
 * The twinkle is slow: each bulb goes from a soft glow to its full light over a few seconds,
 * offset by its [phase]. The floor is 0.45 so no bulb is ever fully dark; a string with dark bulbs
 * reads as broken.
 */
internal fun bulbGlow(
    phase: Float,
    time: Float,
): Float {
    val wave = 0.5f + 0.5f * sin(((time + phase) * 2f * PI).toFloat())
    return 0.45f + 0.55f * wave
}

/**
 * Draw the string: the wire, then every bulb's socket, halo and glass.
 *
 * The halo is a radial brush three bulbs wide and is the only per-bulb brush; the socket and the
 * glass are plain circles. At 18 bulbs that is 18 small brushes per frame, well inside what a
 * television can draw beside the snow.
 */
internal fun DrawScope.drawLights(
    width: Float,
    height: Float,
    bulbs: List<Bulb>,
    wire: Color,
    sag: Float = DefaultSag,
    time: Float = 0f,
) {
    if (bulbs.isEmpty() || width <= 0f) return
    val path =
        Path().apply {
            moveTo(0f, wireY(0f, width, height, sag))
            var x = 0f
            val segments = 64
            while (x < width) {
                val next = (x + width / segments).coerceAtMost(width)
                lineTo(next, wireY(next, width, height, sag))
                x = next
            }
        }
    drawPath(
        path = path,
        color = wire.copy(alpha = 0.85f),
        style = Stroke(width = (height * 0.035f).coerceAtLeast(1f), cap = StrokeCap.Round),
    )
    bulbs.forEach { bulb ->
        val glow = bulbGlow(bulb.phase, time)
        // The socket: a small dark knot where the bulb meets the wire.
        drawCircle(
            color = wire.copy(alpha = 0.9f),
            radius = bulb.radius * 0.35f,
            center = Offset(bulb.x, bulb.y - bulb.radius * 0.9f),
        )
        drawCircle(
            brush =
                Brush.radialGradient(
                    colors = listOf(bulb.color.copy(alpha = 0.30f * glow), Color.Transparent),
                    center = Offset(bulb.x, bulb.y + bulb.radius * 0.4f),
                    radius = bulb.radius * 3.2f,
                ),
            radius = bulb.radius * 3.2f,
            center = Offset(bulb.x, bulb.y + bulb.radius * 0.4f),
        )
        // The glass: a teardrop shape, the way a string bulb actually hangs.
        drawOval(
            color = bulb.color.copy(alpha = 0.55f + 0.40f * glow),
            topLeft = Offset(bulb.x - bulb.radius, bulb.y - bulb.radius * 0.6f),
            size = Size(bulb.radius * 2f, bulb.radius * 1.8f),
        )
        // The filament, at the bottom of the glass, where the light is strongest.
        drawOval(
            color = Color.White.copy(alpha = 0.25f + 0.55f * glow),
            topLeft = Offset(bulb.x - bulb.radius * 0.42f, bulb.y + bulb.radius * 0.15f),
            size = Size(bulb.radius * 0.84f, bulb.radius * 0.7f),
        )
    }
}

/** How far the string sags, as a fraction of its box height. */
internal const val DefaultSag = 0.55f
