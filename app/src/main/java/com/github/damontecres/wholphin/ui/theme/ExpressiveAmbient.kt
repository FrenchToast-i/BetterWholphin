package com.github.damontecres.wholphin.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toPath
import androidx.compose.material3.MaterialTheme as M3MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The Expressive look's ambient canvas: a deep tonal surface with palette glows that slowly
 * drift, large low-opacity Material shapes that turn and float, and a soft vignette. It gives
 * every Expressive page depth without blur passes or per-card effects. Reduced-motion holds one
 * still frame.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveAmbientBackground(
    modifier: Modifier = Modifier,
    animated: Boolean = true,
) {
    val scheme = M3MaterialTheme.colorScheme
    val reduced = LocalReduceMotion.current
    val cookie = MaterialShapes.Cookie12Sided.toPath()
    val clover = MaterialShapes.Clover4Leaf.toPath()
    val sunny = MaterialShapes.Sunny.toPath()
    val cookieBounds = remember(cookie) { cookie.getBounds() }
    val cloverBounds = remember(clover) { clover.getBounds() }
    val sunnyBounds = remember(sunny) { sunny.getBounds() }
    // Home draws its own focus-reactive ambient layer, so the shell keeps this canvas still
    // there instead of running two full-screen animations at once.
    val transition =
        if (reduced || !animated) {
            null
        } else {
            rememberInfiniteTransition(label = "expressiveAmbient")
        }
    val phase =
        transition?.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(durationMillis = 30000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
            label = "expressiveAmbientPhase",
        )

    Canvas(modifier.fillMaxSize()) {
        drawRect(scheme.surface)
        val t = phase?.value ?: 0f
        val a = t * (2f * PI.toFloat())
        val w = size.width
        val h = size.height

        // Palette light from the top-right and a warmer violet from the lower-left.
        drawRect(
            brush =
                Brush.radialGradient(
                    colors = listOf(scheme.primaryContainer.copy(alpha = 0.44f), Color.Transparent),
                    center = Offset(w * (0.95f + 0.035f * sin(a)), h * (0.03f + 0.05f * cos(a))),
                    radius = w * (0.78f + 0.05f * sin(a * 0.7f)),
                ),
        )
        drawRect(
            brush =
                Brush.radialGradient(
                    colors = listOf(scheme.tertiary.copy(alpha = 0.22f), Color.Transparent),
                    center = Offset(w * (0.04f + 0.04f * cos(a + 1.0f)), h * (0.98f + 0.04f * sin(a + 1.5f))),
                    radius = w * (0.90f + 0.05f * cos(a * 0.6f)),
                ),
        )
        drawRect(
            brush =
                Brush.radialGradient(
                    colors = listOf(scheme.secondary.copy(alpha = 0.12f), Color.Transparent),
                    center = Offset(w * (0.48f + 0.06f * sin(a + 3.1f)), h * (0.45f + 0.08f * cos(a + 2.4f))),
                    radius = w * 0.55f,
                ),
        )

        drawFittedShape(
            path = cookie,
            bounds = cookieBounds,
            color = scheme.primary.copy(alpha = 0.085f),
            center = Offset(w * 0.93f + 20.dp.toPx() * sin(a), h * 0.80f + 14.dp.toPx() * cos(a)),
            radius = 190.dp.toPx(),
            rotation = -12f + 24f * t,
        )
        drawFittedShape(
            path = clover,
            bounds = cloverBounds,
            color = scheme.tertiary.copy(alpha = 0.075f),
            center = Offset(w * 0.07f - 16.dp.toPx() * sin(a + 1.1f), h * 0.10f + 12.dp.toPx() * cos(a + 1.1f)),
            radius = 130.dp.toPx(),
            rotation = 18f - 30f * t,
        )
        drawFittedShape(
            path = sunny,
            bounds = sunnyBounds,
            color = scheme.secondary.copy(alpha = 0.065f),
            center = Offset(w * 0.74f + 18.dp.toPx() * cos(a), h * 0.42f + 10.dp.toPx() * sin(a)),
            radius = 64.dp.toPx(),
            rotation = 8f + 40f * t,
        )

        // Gentle vignette for depth at the screen edges.
        drawRect(
            brush =
                Brush.radialGradient(
                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.34f)),
                    center = Offset(w / 2f, h / 2f),
                    radius = maxOf(w, h) * 0.78f,
                ),
        )
    }
}

/**
 * Fits a Material shape path to [radius] (half-width at its widest side), centred on [center]
 * and rotated by [rotation] degrees. Shared by the shell ambient, Home ambient and shape glyphs.
 */
internal fun DrawScope.drawFittedShape(
    path: Path,
    bounds: Rect,
    color: Color,
    center: Offset,
    radius: Float,
    rotation: Float = 0f,
) {
    val maxSide = maxOf(bounds.width, bounds.height)
    if (maxSide <= 0f) return
    // Material shape paths use their own coordinate range, so fit the path's bounds to the
    // requested size and centre it on [center] before rotating.
    val scale = (radius * 2f) / maxSide
    withTransform({
        translate(center.x, center.y)
        rotate(rotation, pivot = Offset.Zero)
        scale(scale, scale, pivot = Offset.Zero)
        translate(-bounds.center.x, -bounds.center.y)
    }) {
        drawPath(path = path, color = color)
    }
}
