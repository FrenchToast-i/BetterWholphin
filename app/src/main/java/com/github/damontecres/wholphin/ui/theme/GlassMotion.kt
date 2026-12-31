package com.github.damontecres.wholphin.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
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

    /**
     * Hero collapse/expand: the full-screen Home hero shrinking into its compact row on the
     * shelves. Critically damped, so the hero comes to rest at the row height without overshoot
     * and never paints past its own edge.
     */
    val HeroCollapse: SpringSpec<Float> =
        spring(dampingRatio = 1f, stiffness = 380f, visibilityThreshold = 0.001f)

    /**
     * Hero slide: the carousel page glide. Critically damped so the pager never overshoots past
     * the settled page and never reveals a strip of the next slide at the card's right edge.
     */
    val HeroSlide: SpringSpec<Float> =
        spring(dampingRatio = 1f, stiffness = 320f, visibilityThreshold = 0.001f)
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
fun LazyItemScope.glassAnimateItem(placement: Boolean = true): Modifier =
    if (!LocalLiquidGlass.current || LocalReduceMotion.current) {
        Modifier
    } else {
        Modifier.animateItem(
            fadeInSpec = tween(durationMillis = GlassTiming.ItemFadeIn),
            // Placement is skipped while the Home hero animates its height: every frame moves the
            // shelves by a new distance, and chasing each one with a placement spring made the
            // first shelf lag behind the shrinking carousel and settle after it.
            placementSpec = if (placement) GlassSprings.Slide else null,
            fadeOutSpec = tween(durationMillis = GlassTiming.ItemFadeOut),
        )
    }

/** The same item motion for grid cells (library grids, Kids videos, search results). */
@Composable
fun LazyGridItemScope.glassAnimateItem(): Modifier =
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
 * Cadence of the moving field behind glass, in nanoseconds (20 fps).
 *
 * Every change to the backdrop layer forces each glass pane to re-run its blur, lens and
 * highlight, so the ambient scene and the focused-artwork wash share one clock instead of asking
 * the display for a new frame every vsync. The motion is slow light, not action: at 20 fps it
 * still glides, and the glass pipeline does 3x less work than at display rate. The ambient scene
 * alone keeps its 25 fps clock when glass is off.
 */
const val BackdropFrameIntervalNanos: Long = 50_000_000L

/**
 * How many dialog windows are open above the app shell.
 *
 * A dialog lives in its own window and draws its own tinted fallback (no sampled backdrop), so
 * re-recording the page layer and re-running glass optics behind its scrim is wasted work. The
 * shell's clock checks this counter and holds the moving backdrop still until the last dialog
 * closes.
 */
object BackdropOverlayGate {
    var openOverlays by mutableIntStateOf(0)
        private set

    internal fun onOpened() {
        openOverlays++
    }

    internal fun onClosed() {
        openOverlays = (openOverlays - 1).coerceAtLeast(0)
    }
}

/** Marks the surrounding dialog window as an open overlay for as long as it is composed. */
@Composable
fun Modifier.backdropOverlayGuard(): Modifier {
    DisposableEffect(Unit) {
        BackdropOverlayGate.onOpened()
        onDispose { BackdropOverlayGate.onClosed() }
    }
    return this
}

/**
 * How long the backdrop stays still after the last remote-key press.
 *
 * Focus springs and list glides settle in a few hundred milliseconds; 900 ms covers them with
 * margin. While the gate is hot the shared [BackdropFrameClock] is stopped, so the moving wash
 * and every glass pane it re-renders never compete with the frame the viewer is waiting for.
 */
const val BackdropInteractionHoldMillis: Long = 900L

/**
 * One shared, paced frame timestamp for the composables that paint behind glass.
 *
 * [elapsedNanos] is time accumulated while the clock has been active, saturating pauses. The
 * ambient scene, [GlassBackdropWash], the live dot, snowfall, string lights and the glass
 * marquee all sample it inside their draw lambdas, so they advance on the same tick and
 * invalidate the captured backdrop layer once per tick rather than once per composable. A
 * paused clock (reduced motion, a player, a slideshow, an input burst) holds its value, so
 * every consumer resumes from the pose where it stopped.
 */
@Stable
class BackdropFrameClock {
    var elapsedNanos by mutableLongStateOf(0L)
        internal set
}

/**
 * The glass backdrop clock, when one is provided by the shell. `null` means the composable keeps
 * its own cadence (the classic and Expressive paths, or a standalone preview).
 */
val LocalBackdropClock = compositionLocalOf<BackdropFrameClock?> { null }

/**
 * Tracks recent remote input so the moving backdrop can step aside while the viewer navigates.
 *
 * The live wallpaper is slow light. Pausing it during a burst of key presses does not change how
 * it reads, but it stops every tick from re-recording the backdrop layer and re-running the glass
 * blur and lens while focus is moving, scrolling or a dialog is being stepped through. After
 * [BackdropInteractionHoldMillis] without input it wakes on its own at the next clock tick.
 */
@Stable
class BackdropInteractionGate internal constructor() {
    private val inputs = Channel<Unit>(Channel.CONFLATED)

    /** True from a key press until the viewer has been quiet for the hold window. */
    var recentlyActive by mutableStateOf(false)
        private set

    /** Called on the preview pass for every remote key press; never consumes the event. */
    fun onInput() {
        if (!recentlyActive) recentlyActive = true
        inputs.trySend(Unit)
    }

    internal suspend fun keepAwake(holdMillis: Long) {
        inputs.receiveAsFlow().collectLatest {
            delay(holdMillis)
            recentlyActive = false
        }
    }
}

/** Remembers the input gate that pauses the moving backdrop during navigation. */
@Composable
fun rememberBackdropInteractionGate(
    holdMillis: Long = BackdropInteractionHoldMillis,
): BackdropInteractionGate {
    val gate = remember { BackdropInteractionGate() }
    LaunchedEffect(gate, holdMillis) { gate.keepAwake(holdMillis) }
    return gate
}

/**
 * Feeds every unhandled key press on this subtree to [gate] without consuming it.
 *
 * Attach it to the root of a screen so keys aimed at any focused child pass through the preview
 * pass first. Key-up events do not count; holding a direction key repeats key-down events and
 * keeps the gate hot for as long as the repeat lasts.
 */
fun Modifier.backdropInputGate(gate: BackdropInteractionGate): Modifier =
    onPreviewKeyEvent { event ->
        if (event.type == KeyEventType.KeyDown) gate.onInput()
        false
    }

/**
 * Ticks a [BackdropFrameClock] at most once per [intervalNanos] while [active].
 *
 * Stopping is deliberate: reduced motion, a full-screen player, the main app shell behind the
 * setup screens, and a burst of remote input all pass `active = false`, and the clock then holds
 * its last value with no frame callback registered at all. Elapsed time accumulates only while
 * the clock is active, so the wash and the ambient scene resume from the pose where they paused
 * instead of jumping ahead by the length of the pause.
 */
@Composable
fun rememberBackdropFrameClock(
    active: Boolean,
    intervalNanos: Long = BackdropFrameIntervalNanos,
): BackdropFrameClock {
    val clock = remember { BackdropFrameClock() }
    LaunchedEffect(active, clock, intervalNanos) {
        if (!active) return@LaunchedEffect
        runBackdropClock(clock, intervalNanos)
    }
    return clock
}

/**
 * Variant for callers whose active condition reads Compose state (the input gate, the focused
 * destination). The lambda is sampled in a snapshot flow inside the clock's coroutine, so a key
 * press that starts or ends an input burst pauses and resumes the clock without recomposing the
 * shell around it.
 */
@Composable
fun rememberBackdropFrameClock(
    active: () -> Boolean,
    intervalNanos: Long = BackdropFrameIntervalNanos,
): BackdropFrameClock {
    val clock = remember { BackdropFrameClock() }
    val currentActive by rememberUpdatedState(active)
    LaunchedEffect(clock, intervalNanos) {
        snapshotFlow { currentActive() }
            .distinctUntilChanged()
            .collectLatest { isActiveNow ->
                if (!isActiveNow) return@collectLatest
                runBackdropClock(clock, intervalNanos)
            }
    }
    return clock
}

/**
 * Runs the paced tick loop until the calling coroutine is cancelled. Continue from the elapsed
 * time already accumulated so resuming after a pause (a player, a slideshow, an inactive shell,
 * an input burst) does not jump the wash back to zero.
 */
private suspend fun runBackdropClock(
    clock: BackdropFrameClock,
    intervalNanos: Long,
): Nothing {
    val accumulated = clock.elapsedNanos
    var origin = 0L
    var lastUpdate = 0L
    while (true) {
        withFrameNanos { now ->
            if (origin == 0L) origin = now
            if (lastUpdate == 0L || now - lastUpdate >= intervalNanos) {
                lastUpdate = now
                clock.elapsedNanos = accumulated + (now - origin).coerceAtLeast(0L)
            }
        }
    }
}

/**
 * Loop phase in [0, 1) for a linear animation of [periodMillis] sampled from accumulated clock
 * time. Used by the glass live dot, snow and string lights so they share the backdrop clock's
 * cadence and pauses instead of opening their own vsync animation.
 */
internal fun glassLoopProgress(elapsedNanos: Long, periodMillis: Int): Float {
    if (periodMillis <= 0) return 0f
    val periodNanos = periodMillis * 1_000_000L
    return (elapsedNanos.coerceAtLeast(0L) % periodNanos).toFloat() / periodNanos.toFloat()
}

/**
 * There-and-back loop phase in [0, 1] (0 → 1, then 1 → 0 over the next period), matching a
 * linearly reversed repeat. Used by the snow sparkle and the string-light twinkle.
 */
internal fun glassReverseLoopProgress(elapsedNanos: Long, periodMillis: Int): Float {
    if (periodMillis <= 0) return 0f
    val periodNanos = periodMillis * 1_000_000L
    val t = (elapsedNanos.coerceAtLeast(0L) % (periodNanos * 2L)).toFloat() / periodNanos.toFloat()
    return if (t <= 1f) t else 2f - t
}

/** One pose of the wandering colour pools: position in the unit disc. */
internal data class GlassDriftSample(
    val x: Float,
    val y: Float,
) {
    companion object {
        val Zero = GlassDriftSample(0f, 0f)
    }
}

/**
 * Slow organic wander for the colour pools behind the glass.
 *
 * Port of ArchiveTune's `BlurWanderDrift` (ui/player/BlurWanderDrift.kt, GPL-3.0) to normalised
 * coordinates: the light picks a random target on the unit disc, glides to it with a raised
 * cosine (zero velocity at both ends, so a direction change never snaps), then picks the next
 * one. Reduced motion leaves the field at rest.
 *
 * The pose is sampled from elapsed time instead of being advanced by a private vsync loop. That
 * lets the wash read it straight from the shared [BackdropFrameClock] inside its draw lambda: no
 * state writes, no extra invalidations, and the same pose for the same time (which
 * `GlassMotionTest` relies on). Legs are generated lazily and old ones are pruned, so a session
 * of any length stays deterministic, precise, and bounded in memory.
 */
internal class GlassWanderDrift(seed: Long = DRIFT_SEED) {
    private class Leg(
        val startMs: Double,
        val endMs: Double,
        val fromX: Float,
        val fromY: Float,
        val toX: Float,
        val toY: Float,
    )

    private val random = Random(seed)
    private val legs = ArrayList<Leg>()
    private var nextStartMs = 0.0
    private var fromX = 0f
    private var fromY = 0f

    init {
        appendLeg()
    }

    /**
     * Returns the pose at [elapsedMs] since the drift started. Call with monotonic time; repeated
     * calls are O(1) amortised, and history is pruned so a session left running for days cannot
     * grow the leg list without bound. Double time keeps millisecond precision at any session
     * length.
     */
    fun sample(elapsedMs: Double): GlassDriftSample {
        if (elapsedMs <= 0.0) return GlassDriftSample.Zero
        while (legs.last().endMs <= elapsedMs) appendLeg()
        var low = 0
        var high = legs.lastIndex
        while (low < high) {
            val mid = (low + high) ushr 1
            if (legs[mid].endMs <= elapsedMs) {
                low = mid + 1
            } else {
                high = mid
            }
        }
        val leg = legs[low]
        // Keep only the current leg and a little history. The current leg still references its
        // own start pose, so dropping older legs does not change the sampled pose.
        if (low > 4) {
            legs.subList(0, low - 2).clear()
        }
        val t = ((elapsedMs - leg.startMs) / (leg.endMs - leg.startMs)).coerceIn(0.0, 1.0)
        val eased = (0.5 - 0.5 * cos(PI * t)).toFloat()
        return GlassDriftSample(
            x = leg.fromX + (leg.toX - leg.fromX) * eased,
            y = leg.fromY + (leg.toY - leg.fromY) * eased,
        )
    }

    private fun appendLeg() {
        // Uniform-area sampling on the unit disc spreads the targets evenly by area.
        val radius = sqrt(random.nextDouble()) * 0.85
        val angle = random.nextDouble() * (2.0 * PI)
        val toX = (cos(angle) * radius).toFloat()
        val toY = (sin(angle) * radius).toFloat()
        val distance = hypot((toX - fromX).toDouble(), (toY - fromY).toDouble())
        val duration = (6000.0 + distance * 16000.0).coerceIn(7000.0, 22000.0)
        legs.add(
            Leg(
                startMs = nextStartMs,
                endMs = nextStartMs + duration,
                fromX = fromX,
                fromY = fromY,
                toX = toX,
                toY = toY,
            ),
        )
        nextStartMs += duration
        fromX = toX
        fromY = toY
    }

    private companion object {
        const val DRIFT_SEED: Long = 0x57484F4C5048494EL
    }
}

/**
 * Marquee timing used by focused labels in Liquid Glass.
 *
 * Matches the stock Compose marquee the rest of the app uses (and what glass used before this
 * was paced): three passes, a 250ms lead-in, a 1.2s pause between passes, 40dp/s, and a gap of a
 * third of the container between the end and the next start. Classic and Expressive still run
 * the stock display-rate marquee; glass samples these timings from the shared backdrop clock
 * inside its draw lambda so a focused card's scrolling title never re-records the page layer at
 * display rate for the ~15-20 seconds the scroll lasts.
 */
internal object GlassMarqueeDefaults {
    const val Iterations: Int = 3
    const val InitialDelayMillis: Int = 250
    const val RepeatDelayMillis: Int = 1_200
    const val VelocityDpPerSecond: Float = 40f
    const val SpacingFraction: Float = 1f / 3f
}

private fun glassMarqueeScrollMillis(
    contentWidthPx: Int,
    containerWidthPx: Int,
    density: Float,
    velocityDpPerSecond: Float,
    spacingFraction: Float,
): Double {
    if (density <= 0f || velocityDpPerSecond <= 0f) return 0.0
    val spacingPx = glassMarqueeSpacingPx(containerWidthPx, spacingFraction)
    val distance = (contentWidthPx + spacingPx).toDouble()
    val velocityPxPerMillis = velocityDpPerSecond * density / 1000.0
    return ceil(distance / velocityPxPerMillis)
}

/** Gap between two copies of a scrolling label, in pixels, for the stock marquee spacing fraction. */
internal fun glassMarqueeSpacingPx(
    containerWidthPx: Int,
    spacingFraction: Float = GlassMarqueeDefaults.SpacingFraction,
): Int = (containerWidthPx * spacingFraction).roundToInt()

/**
 * Horizontal positions, in container pixels, of the two copies of the label the glass marquee
 * draws. [primaryX] is the copy at rest at offset zero (left-aligned in LTR, right-aligned in
 * RTL); [wrappedX] is the next copy, one content width plus the spacing further along the scroll
 * direction. Drawing both is what keeps the label on screen through the spacing tail and the
 * pause between passes, like the stock marquee's wrapped second copy.
 */
internal data class GlassMarqueeCopies(val primaryX: Float, val wrappedX: Float)

internal fun glassMarqueeCopyX(
    offsetPx: Float,
    contentWidthPx: Int,
    containerWidthPx: Int,
    spacingPx: Int,
    rtl: Boolean,
): GlassMarqueeCopies {
    val separation = (contentWidthPx + spacingPx).toFloat()
    return if (rtl) {
        val primary = (containerWidthPx - contentWidthPx) + offsetPx
        GlassMarqueeCopies(primaryX = primary, wrappedX = primary - separation)
    } else {
        val primary = -offsetPx
        GlassMarqueeCopies(primaryX = primary, wrappedX = primary + separation)
    }
}

/** Total time of the marquee from start to rest, in milliseconds. Zero when nothing scrolls. */
internal fun glassMarqueeTotalMillis(
    contentWidthPx: Int,
    containerWidthPx: Int,
    density: Float,
    iterations: Int = GlassMarqueeDefaults.Iterations,
    initialDelayMillis: Int = GlassMarqueeDefaults.InitialDelayMillis,
    repeatDelayMillis: Int = GlassMarqueeDefaults.RepeatDelayMillis,
    velocityDpPerSecond: Float = GlassMarqueeDefaults.VelocityDpPerSecond,
    spacingFraction: Float = GlassMarqueeDefaults.SpacingFraction,
): Double {
    if (iterations <= 0 || contentWidthPx <= containerWidthPx || containerWidthPx <= 0) return 0.0
    val scrollMillis =
        glassMarqueeScrollMillis(
            contentWidthPx = contentWidthPx,
            containerWidthPx = containerWidthPx,
            density = density,
            velocityDpPerSecond = velocityDpPerSecond,
            spacingFraction = spacingFraction,
        )
    if (scrollMillis <= 0.0) return 0.0
    return initialDelayMillis +
        iterations * scrollMillis +
        (iterations - 1) * repeatDelayMillis
}

/**
 * Horizontal scroll offset in pixels for a marquee that has been running for [elapsedMillis].
 *
 * Returns 0 before the lead-in, while the content fits, and after the last pass has finished
 * (the stock marquee snaps back to the start when its iterations end). During the pause between
 * passes the offset holds at the end of the pass, like the stock repeatable spec.
 */
internal fun glassMarqueeOffsetPx(
    elapsedMillis: Double,
    contentWidthPx: Int,
    containerWidthPx: Int,
    density: Float,
    iterations: Int = GlassMarqueeDefaults.Iterations,
    initialDelayMillis: Int = GlassMarqueeDefaults.InitialDelayMillis,
    repeatDelayMillis: Int = GlassMarqueeDefaults.RepeatDelayMillis,
    velocityDpPerSecond: Float = GlassMarqueeDefaults.VelocityDpPerSecond,
    spacingFraction: Float = GlassMarqueeDefaults.SpacingFraction,
): Float {
    if (iterations <= 0 || contentWidthPx <= containerWidthPx || containerWidthPx <= 0) return 0f
    val scrollMillis =
        glassMarqueeScrollMillis(
            contentWidthPx = contentWidthPx,
            containerWidthPx = containerWidthPx,
            density = density,
            velocityDpPerSecond = velocityDpPerSecond,
            spacingFraction = spacingFraction,
        )
    if (scrollMillis <= 0.0) return 0f
    val active = elapsedMillis - initialDelayMillis
    if (active <= 0.0) return 0f
    val spacingPx = glassMarqueeSpacingPx(containerWidthPx, spacingFraction)
    val distance = (contentWidthPx + spacingPx).toFloat()
    val period = scrollMillis + repeatDelayMillis
    val iteration = floor(active / period).toInt()
    if (iteration >= iterations) return 0f
    val within = active - iteration * period
    if (within >= scrollMillis) return if (iteration == iterations - 1) 0f else distance
    return (distance * (within / scrollMillis)).toFloat().coerceIn(0f, distance)
}

private class GlassMarqueeState {
    var contentWidth: Int = 0
    var containerWidth: Int = 0
    var startNanos: Long = -1L
    var finished: Boolean = false
}

/**
 * Glass replacement for `basicMarquee`.
 *
 * `basicMarquee` runs an `Animatable` at display rate. A focused card's scrolling title sits in
 * the page layer the top bar samples, so in glass every marquee frame re-recorded that layer and
 * re-rendered every glass capsule: one focus move cost ~15-20 seconds of 60fps frames while the
 * title scrolled three times. This modifier measures like the stock marquee (the child is measured
 * with unbounded width so it can overflow, while the container keeps the constrained width), and
 * draws the same three-pass scroll from the shared [BackdropFrameClock] inside the draw lambda,
 * including the wrapped second copy so the label stays visible through the spacing tail and the
 * pause between passes.
 * It therefore advances only on the backdrop clock's ticks, freezes while the clock is paused
 * (reduced motion, input bursts, a player) and stops reading the clock once the scroll is done.
 *
 * Only for focused labels that overflow; pair with [LocalReduceMotion] so reduced motion keeps
 * the label still.
 */
@Composable
internal fun Modifier.glassMarquee(
    clock: BackdropFrameClock,
    iterations: Int = GlassMarqueeDefaults.Iterations,
    initialDelayMillis: Int = GlassMarqueeDefaults.InitialDelayMillis,
    repeatDelayMillis: Int = GlassMarqueeDefaults.RepeatDelayMillis,
    velocity: Dp = 40.dp,
    spacingFraction: Float = GlassMarqueeDefaults.SpacingFraction,
): Modifier {
    val state = remember { GlassMarqueeState() }
    val layoutDirection = LocalLayoutDirection.current
    return this
        .drawWithContent {
            val contentWidth = state.contentWidth
            val containerWidth = state.containerWidth
            // A label that fits (or a disabled marquee) needs no scroll and no clip.
            if (contentWidth <= containerWidth || iterations <= 0) {
                drawContent()
                return@drawWithContent
            }
            // From here the content can overflow the slot, so every path clips to it like the
            // stock marquee: the lead-in, each pass restart, the finished rest state and the
            // scroll itself must never paint past the slot's bounds.
            clipRect(0f, 0f, size.width, size.height) {
                if (state.finished) {
                    this@drawWithContent.drawContent()
                    return@clipRect
                }
                val elapsedNanos = clock.elapsedNanos
                if (state.startNanos < 0L) state.startNanos = elapsedNanos
                val elapsedMillis = (elapsedNanos - state.startNanos) / 1_000_000.0
                val total =
                    glassMarqueeTotalMillis(
                        contentWidthPx = contentWidth,
                        containerWidthPx = containerWidth,
                        density = density,
                        iterations = iterations,
                        initialDelayMillis = initialDelayMillis,
                        repeatDelayMillis = repeatDelayMillis,
                        velocityDpPerSecond = velocity.value,
                        spacingFraction = spacingFraction,
                    )
                if (elapsedMillis >= total) {
                    state.finished = true
                    this@drawWithContent.drawContent()
                    return@clipRect
                }
                val offset =
                    glassMarqueeOffsetPx(
                        elapsedMillis = elapsedMillis,
                        contentWidthPx = contentWidth,
                        containerWidthPx = containerWidth,
                        density = density,
                        iterations = iterations,
                        initialDelayMillis = initialDelayMillis,
                        repeatDelayMillis = repeatDelayMillis,
                        velocityDpPerSecond = velocity.value,
                        spacingFraction = spacingFraction,
                    )
                if (offset <= 0f) {
                    this@drawWithContent.drawContent()
                    return@clipRect
                }
                val spacingPx = glassMarqueeSpacingPx(containerWidth, spacingFraction)
                val copies =
                    glassMarqueeCopyX(
                        offsetPx = offset,
                        contentWidthPx = contentWidth,
                        containerWidthPx = containerWidth,
                        spacingPx = spacingPx,
                        rtl = layoutDirection == LayoutDirection.Rtl,
                    )
                // Draw only the copies that overlap the slot, like the stock marquee.
                if (copies.primaryX < containerWidth && copies.primaryX + contentWidth > 0f) {
                    translate(left = copies.primaryX) { this@drawWithContent.drawContent() }
                }
                if (copies.wrappedX < containerWidth && copies.wrappedX + contentWidth > 0f) {
                    translate(left = copies.wrappedX) { this@drawWithContent.drawContent() }
                }
            }
        }.layout { measurable, constraints ->
            // Same measurement as the stock marquee: let the content be wider than the slot so
            // it can scroll, while keeping the original minimum width so short labels stay
            // centred by their own Text alignment.
            val placeable = measurable.measure(constraints.copy(maxWidth = Constraints.Infinity))
            val containerWidth = constraints.constrainWidth(placeable.width)
            if (state.contentWidth != placeable.width || state.containerWidth != containerWidth) {
                // New text or a new slot width: restart the scroll so a finished state never
                // sticks to a new layout.
                state.contentWidth = placeable.width
                state.containerWidth = containerWidth
                state.startNanos = -1L
                state.finished = false
            }
            layout(containerWidth, placeable.height) {
                placeable.place(0, 0)
            }
        }
}
