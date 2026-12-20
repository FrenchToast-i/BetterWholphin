package com.github.damontecres.wholphin.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Motion for Liquid Glass mode, ported from open-source liquid glass libraries.
 *
 * The spring constants follow Kyant0/AndroidLiquidGlass
 * (https://github.com/Kyant0/AndroidLiquidGlass, Apache-2.0): `DampedDragAnimation`,
 * `InteractiveHighlight` and the `LiquidBottomTabs` wobble. The focus-driven rest of the
 * behaviour is the same idea adapted for a D-pad instead of a finger: TV has no touch position,
 * so focus and press move the glass through its springs. The painted white highlight masks are
 * deliberately gone: light on the glass comes from the material's own specular rim only.
 *
 * The selection pill itself is ArchiveTune's `LiquidGlassDragAnimation` (ui/theme/
 * LiquidGlassDragAnimation.kt, GPL-3.0), copied 1:1. The wandering backdrop drift follows
 * ArchiveTune's `BlurWanderDrift` (ui/player/BlurWanderDrift.kt, GPL-3.0).
 *
 * The original DampedDragAnimation uses:
 *  - value spring: 1f damping, 1000f stiffness
 *  - velocity spring: 0.5f damping, 300f stiffness
 *  - press spring: 1f damping, 1000f stiffness
 *  - scaleX spring: 0.6f damping, 250f stiffness
 *  - scaleY spring: 0.7f damping, 250f stiffness
 * These are copied here so every glass control moves with one set of physics.
 */
object GlassSprings {
    /** Press progress spring. */
    val Press: SpringSpec<Float> =
        spring(dampingRatio = 1f, stiffness = 1000f, visibilityThreshold = 0.001f)

    /** Horizontal scale: softer so the drop stretches as it arrives. */
    val ScaleX: SpringSpec<Float> =
        spring(dampingRatio = 0.6f, stiffness = 250f, visibilityThreshold = 0.001f)

    /** Vertical scale: a little tighter than X so it snaps back into place. */
    val ScaleY: SpringSpec<Float> =
        spring(dampingRatio = 0.7f, stiffness = 250f, visibilityThreshold = 0.001f)

    /** Panel entrance: settles with a small overshoot. */
    val Enter: SpringSpec<Float> =
        spring(dampingRatio = 0.82f, stiffness = 380f, visibilityThreshold = 0.001f)

    /**
     * List placement: a row that arrives later or shifts position glides on a slightly
     * under-damped spring, so newly loaded shelves settle with a small bounce instead of popping.
     * The same fade-plus-spring item pattern used by Material 3's `animateItem` and
     * skydoves/compose-animations (Apache-2.0).
     */
    val Slide: SpringSpec<IntOffset> =
        spring(dampingRatio = 0.8f, stiffness = 320f, visibilityThreshold = IntOffset(1, 1))

    /** Page glide: the horizontal travel of a new page as it arrives (NavDisplay slide-in). */
    val Glide: SpringSpec<IntOffset> =
        spring(dampingRatio = 0.86f, stiffness = 320f, visibilityThreshold = IntOffset(1, 1))

    /** Page and tab settle: the slight scale-up as new content lands in its pane. */
    val Settle: SpringSpec<Float> =
        spring(dampingRatio = 0.86f, stiffness = 320f, visibilityThreshold = 0.001f)
}

/** Tween lengths (ms) for the glass fades that sit beside the springs above. */
internal object GlassTiming {
    const val SceneFadeIn: Int = 240
    const val SceneFadeInDelay: Int = 40
    const val SceneFadeOut: Int = 140
    const val TabFadeIn: Int = 220
    const val TabFadeOut: Int = 140
    const val ItemFadeIn: Int = 260
    const val ItemFadeOut: Int = 160
}

/**
 * List item motion for glass mode: rows the page loads after its first frame fade in and slide
 * into place on [GlassSprings.Slide], and a row that moves settles on the same spring. Rows are
 * independent requests on Home, so they arrive one by one; without this each shelf popped into
 * the list between two frames. Reduced motion leaves every item at rest.
 */
@Composable
fun LazyItemScope.glassAnimateItem(): Modifier =
    if (!LocalLiquidGlass.current || LocalReduceMotion.current) {
        Modifier
    } else {
        Modifier.animateItem(
            fadeInSpec = tween(durationMillis = GlassTiming.ItemFadeIn),
            placementSpec = GlassSprings.Slide,
            fadeOutSpec = tween(durationMillis = GlassTiming.ItemFadeOut),
        )
    }

/**
 * Spring focus/press feedback for one interactive piece of glass.
 *
 * Focus eases the surface to its focus scale and a press eases to the press scale while painting
 * a soft dark inner shade under the content. The old white radial glint, full-face wash and press
 * flash were hand-painted masks clipped to the shape and read as an artificial shine over the
 * control's face; light on the glass now comes only from the material's specular rim, and focus
 * is shown by scale plus the surface's own focus fill. Everything is read in the draw/layer
 * phase, so the animation never re-measures the control. Reduced motion disables all of it.
 */
@Composable
fun Modifier.glassInteractive(
    interactionSource: InteractionSource,
    shape: Shape,
    enabled: Boolean = LocalLiquidGlass.current,
    focusScale: Float = 1.05f,
    pressScale: Float = 0.95f,
    raiseOnFocus: Boolean = true,
): Modifier {
    if (!enabled) return this
    val reduced = LocalReduceMotion.current
    val focused by interactionSource.collectIsFocusedAsState()
    val pressed by interactionSource.collectIsPressedAsState()

    val animScaleX = remember { Animatable(1f) }
    val animScaleY = remember { Animatable(1f) }
    val animPress = remember { Animatable(0f) }

    LaunchedEffect(focused, pressed, reduced) {
        if (reduced) {
            launch { animScaleX.snapTo(1f) }
            launch { animScaleY.snapTo(1f) }
            launch { animPress.snapTo(0f) }
            return@LaunchedEffect
        }

        val target = when {
            pressed -> pressScale
            focused -> focusScale
            else -> 1f
        }
        launch { animPress.animateTo(if (pressed) 1f else 0f, GlassSprings.Press) }
        launch { animScaleX.animateTo(target, GlassSprings.ScaleX) }
        launch { animScaleY.animateTo(target, GlassSprings.ScaleY) }
    }

    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val clip = remember { Path() }

    return this
        .then(if (raiseOnFocus) Modifier.zIndex(if (focused) 1f else 0f) else Modifier)
        .graphicsLayer {
            scaleX = animScaleX.value
            scaleY = animScaleY.value
        }.drawWithContent {
            val p = animPress.value
            if (p > 0.001f) {
                // ArchiveTune's selection pill takes an inner shade on press so the glass reads
                // as lifted. The shade sits under the content so labels keep full contrast.
                clip.reset()
                clip.addOutline(shape.createOutline(size, layoutDirection, density))
                clipPath(clip) {
                    drawRect(
                        brush =
                            Brush.radialGradient(
                                0f to Color.Transparent,
                                0.62f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.22f * p),
                                center = Offset(size.width / 2f, size.height / 2f),
                                radius = size.maxDimension * 0.72f,
                            ),
                    )
                }
            }
            drawContent()
        }
}

/**
 * Spring entrance for glass panels and dialogs: a small scale-up with a tasteful settle.
 *
 * The panel pops in from 96.5% and full transparency, then springs to rest. With reduced motion
 * it is drawn at rest immediately.
 */
@Composable
fun Modifier.glassEnter(
    enabled: Boolean = LocalLiquidGlass.current,
    fromScale: Float = 0.965f,
    fromAlpha: Float = 0f,
): Modifier {
    if (!enabled) return this
    val reduced = LocalReduceMotion.current
    val progress = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!reduced) {
            progress.animateTo(1f, GlassSprings.Enter)
        }
    }
    return graphicsLayer {
        val p = progress.value
        alpha = (fromAlpha + (1f - fromAlpha) * p).coerceIn(0f, 1f)
        val scale = fromScale + (1f - fromScale) * p
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Slow organic wander for the colour pools and specular bands behind the glass.
 *
 * Port of ArchiveTune's `BlurWanderDrift` (ui/player/BlurWanderDrift.kt, GPL-3.0) to normalised
 * coordinates: the light picks a random target on the unit disc, glides to it with a raised
 * cosine (zero velocity at both ends, so a direction change never snaps), then picks the next
 * one. The rotation channel turns the slow specular band so the highlights never repeat in a
 * short loop. Reduced motion stops the loop and leaves the field at rest.
 */
internal class GlassWanderDrift {
    private val xState = mutableFloatStateOf(0f)
    private val yState = mutableFloatStateOf(0f)
    private val rotationState = mutableFloatStateOf(0f)

    val x: Float get() = xState.floatValue
    val y: Float get() = yState.floatValue
    val rotation: Float get() = rotationState.floatValue

    private var fromX = 0f
    private var fromY = 0f
    private var toX = 0f
    private var toY = 0f
    private var fromRotation = 0f
    private var toRotation = 0f
    private var legDurationMs = 9000f
    private var legElapsedMs = 0f

    init {
        startNextLeg()
    }

    fun advance(deltaMs: Float) {
        if (deltaMs <= 0f) return
        legElapsedMs += deltaMs
        while (legElapsedMs >= legDurationMs) {
            legElapsedMs -= legDurationMs
            startNextLeg()
        }
        val t = legElapsedMs / legDurationMs
        val eased = 0.5f - 0.5f * cos(PI.toFloat() * t)
        xState.floatValue = fromX + (toX - fromX) * eased
        yState.floatValue = fromY + (toY - fromY) * eased
        rotationState.floatValue = fromRotation + (toRotation - fromRotation) * eased
    }

    private fun startNextLeg() {
        fromX = toX
        fromY = toY
        fromRotation = toRotation
        // Uniform-area sampling on the unit disc spreads the targets evenly by area.
        val radius = sqrt(Random.nextFloat()) * 0.85f
        val angle = Random.nextFloat() * (2f * PI.toFloat())
        toX = cos(angle) * radius
        toY = sin(angle) * radius
        val span = 16f + Random.nextFloat() * 34f
        toRotation = fromRotation + (if (Random.nextBoolean()) 1f else -1f) * span
        val distance = hypot(toX - fromX, toY - fromY)
        legDurationMs = (6000f + distance * 16000f).coerceIn(7000f, 22000f)
    }
}

@Composable
internal fun rememberGlassWanderDrift(active: Boolean): GlassWanderDrift {
    val drift = remember { GlassWanderDrift() }
    LaunchedEffect(active, drift) {
        if (!active) return@LaunchedEffect
        var lastFrameNanos = 0L
        while (isActive) {
            withFrameNanos { frameTimeNanos ->
                if (lastFrameNanos != 0L) {
                    drift.advance((frameTimeNanos - lastFrameNanos) / 1_000_000f)
                }
                lastFrameNanos = frameTimeNanos
            }
        }
    }
    return drift
}
