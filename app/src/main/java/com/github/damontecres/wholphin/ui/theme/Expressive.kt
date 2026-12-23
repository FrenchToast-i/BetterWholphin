package com.github.damontecres.wholphin.ui.theme

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import com.github.damontecres.wholphin.R
import kotlinx.coroutines.delay

/**
 * The Material 3 Expressive motion scheme in force for the current theme.
 *
 * AndroidX's Material3 theme carries this too, but most of this app's controls are TV Material
 * components, which have no motion-scheme parameter of their own. Providing the same scheme as a
 * local lets cards, buttons, tabs and the player use the official expressive springs without
 * wrapping [androidx.compose.material3.MaterialTheme] around every TV surface.
 */
val LocalMotionScheme = compositionLocalOf<MotionScheme> { MotionScheme.standard() }

/**
 * True when the Material 3 Expressive toggle is on.
 *
 * The app had its own classic Material look before the expressive redesign. Every expressive
 * change reads this flag so the setting can turn the whole look on and off, the same way
 * [LocalLiquidGlass] does for glass. Glass is its own design system and always wins: the
 * provider sets this to false while glass is on.
 */
val LocalMaterialExpressive = compositionLocalOf { false }

/**
 * True when the device asks for reduced motion (Settings > Accessibility > Remove animations).
 *
 * Compose already scales finite animations down to zero through `MotionDurationScale`, so this is
 * for the loops that never end on their own: a live pulse or a shimmer should hold a still frame
 * rather than keep redrawing when the viewer has asked for calm.
 */
val LocalReduceMotion = compositionLocalOf { false }

@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    fun current(): Boolean =
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)

    var reduced by remember { mutableStateOf(current()) }
    DisposableEffect(context) {
        val observer =
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    reduced = current()
                }
            }
        runCatching {
            context.contentResolver.registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
                false,
                observer,
            )
        }
        onDispose {
            runCatching { context.contentResolver.unregisterContentObserver(observer) }
        }
    }
    return reduced
}

/**
 * The springs the controls ask for.
 *
 * Spatial specs move, resize and reshape (and may overshoot); effects specs change colour and
 * alpha and never overshoot. Fast is for press feedback, the default is for focus and state, slow
 * is for full-screen moments.
 */
@Composable
fun <T> expressiveSpatialSpec(fast: Boolean = false): FiniteAnimationSpec<T> =
    if (fast) {
        LocalMotionScheme.current.fastSpatialSpec()
    } else {
        LocalMotionScheme.current.defaultSpatialSpec()
    }

@Composable
fun <T> expressiveSlowSpatialSpec(): FiniteAnimationSpec<T> =
    LocalMotionScheme.current.slowSpatialSpec()

@Composable
fun <T> expressiveEffectsSpec(fast: Boolean = false): FiniteAnimationSpec<T> =
    if (fast) {
        LocalMotionScheme.current.fastEffectsSpec()
    } else {
        LocalMotionScheme.current.defaultEffectsSpec()
    }

/**
 * Measurements shared by the Material 3 Expressive controls.
 *
 * A 1080p television is viewed from three metres, so these are a little larger than the phone
 * tokens: the shapes stay recognisably Material 3 Expressive while holding up from a sofa.
 */
object ExpressiveTokens {
    /** Hero panels, dialogs and large content sheets. */
    val panelRadius: Dp = 28.dp
    val panelShape = RoundedCornerShape(panelRadius)

    /** Posters, episode cards and channel tiles. */
    val cardRadius: Dp = 20.dp
    val cardShape = RoundedCornerShape(cardRadius)

    /** Compact cards, controls and segmented middle rows. */
    val largeRadius: Dp = 16.dp
    val largeShape = RoundedCornerShape(largeRadius)

    /** Guide cells, chips and compact controls. */
    val mediumRadius: Dp = 12.dp

    /** Segmented middle rows and compact controls. */
    val smallRadius: Dp = 8.dp

    /** Pills: buttons, chips, tabs and navigation indicators. */
    val pillShape = RoundedCornerShape(percent = 50)

    /** Focus lifts a card toward the viewer; press presses it back down. */
    const val cardFocusScale: Float = 1.06f
    const val buttonFocusScale: Float = 1.08f
    const val pressScale: Float = 0.96f

    /** Dialog panels spring in from slightly smaller rather than popping into place. */
    const val dialogEnterScale: Float = 0.92f

    /** Row focus scale for settings rows and list items. */
    const val rowFocusScale: Float = 1.02f
}

// Roboto Flex is the variable typeface Material 3 Expressive was drawn with. Two families map
// its width axis: the expanded cut for display and headline roles (the emphasised, poster-like
// voice) and the normal cut for everything that has to stay compact.
@OptIn(ExperimentalTextApi::class)
private fun flexFamily(width: Float): FontFamily =
    FontFamily(
        Font(
            resId = R.font.roboto_flex,
            weight = FontWeight.Normal,
            variationSettings =
                FontVariation.Settings(
                    FontVariation.weight(400),
                    FontVariation.width(width),
                ),
        ),
        Font(
            resId = R.font.roboto_flex,
            weight = FontWeight.Medium,
            variationSettings =
                FontVariation.Settings(
                    FontVariation.weight(500),
                    FontVariation.width(width),
                ),
        ),
        Font(
            resId = R.font.roboto_flex,
            weight = FontWeight.SemiBold,
            variationSettings =
                FontVariation.Settings(
                    FontVariation.weight(600),
                    FontVariation.width(width),
                ),
        ),
        Font(
            resId = R.font.roboto_flex,
            weight = FontWeight.Bold,
            variationSettings =
                FontVariation.Settings(
                    FontVariation.weight(700),
                    FontVariation.width(width),
                ),
        ),
        Font(
            resId = R.font.roboto_flex,
            weight = FontWeight.ExtraBold,
            variationSettings =
                FontVariation.Settings(
                    FontVariation.weight(800),
                    FontVariation.width(width),
                ),
        ),
    )

/** Roboto Flex at normal width, for body, label and title roles. */
val RobotoFlexFamily: FontFamily = flexFamily(100f)

/** Roboto Flex widened, the emphasised display voice of Material 3 Expressive. */
val RobotoFlexExpandedFamily: FontFamily = flexFamily(112f)

private fun expressiveStyle(
    family: FontFamily,
    size: Int,
    lineHeight: Int,
    weight: FontWeight,
    tracking: Float = 0f,
): TextStyle =
    TextStyle(
        fontFamily = family,
        fontSize = size.sp,
        lineHeight = lineHeight.sp,
        fontWeight = weight,
        letterSpacing = tracking.sp,
    )

/** Text styles sized for the 960x540dp television baseline in the Expressive brief. */
object ExpressiveType {
    val kicker = expressiveStyle(RobotoFlexFamily, 12, 16, FontWeight.Bold, tracking = 1.2f)
    val stageTitle = expressiveStyle(RobotoFlexExpandedFamily, 36, 42, FontWeight.SemiBold, tracking = -0.4f)
    val stageMeta = expressiveStyle(RobotoFlexFamily, 14, 20, FontWeight.Medium)
    val stageBody = expressiveStyle(RobotoFlexFamily, 14, 20, FontWeight.Normal)
    val pageTitle = expressiveStyle(RobotoFlexExpandedFamily, 28, 34, FontWeight.SemiBold)
    val shelfTitle = expressiveStyle(RobotoFlexExpandedFamily, 24, 30, FontWeight.SemiBold)
    val cardTitle = expressiveStyle(RobotoFlexFamily, 16, 22, FontWeight.SemiBold)
    val cardMeta = expressiveStyle(RobotoFlexFamily, 12, 16, FontWeight.Medium)
    val button = expressiveStyle(RobotoFlexFamily, 14, 20, FontWeight.Bold)
    val badge = expressiveStyle(RobotoFlexFamily, 12, 16, FontWeight.Bold)
    val sectionLabel = expressiveStyle(RobotoFlexFamily, 12, 16, FontWeight.Bold, tracking = 1.0f)
    val title = expressiveStyle(RobotoFlexFamily, 18, 24, FontWeight.SemiBold)
    val body = expressiveStyle(RobotoFlexFamily, 14, 20, FontWeight.Normal)
    val meta = expressiveStyle(RobotoFlexFamily, 13, 18, FontWeight.Medium)
    val tab = expressiveStyle(RobotoFlexFamily, 14, 20, FontWeight.SemiBold)
    val navItem = expressiveStyle(RobotoFlexFamily, 14, 20, FontWeight.SemiBold)
    val clock = expressiveStyle(RobotoFlexFamily, 15, 20, FontWeight.SemiBold).copy(fontFeatureSettings = "tnum")
}

/** Tabular figures for clocks, timers, scores and durations. */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

private fun m3ExpressiveTypography(): androidx.compose.material3.Typography =
    androidx.compose.material3.Typography(
        displayLarge = expressiveStyle(RobotoFlexExpandedFamily, 44, 52, FontWeight.SemiBold),
        displayMedium = expressiveStyle(RobotoFlexExpandedFamily, 36, 42, FontWeight.SemiBold),
        displaySmall = expressiveStyle(RobotoFlexExpandedFamily, 32, 38, FontWeight.SemiBold),
        headlineLarge = expressiveStyle(RobotoFlexExpandedFamily, 28, 34, FontWeight.SemiBold),
        headlineMedium = expressiveStyle(RobotoFlexExpandedFamily, 24, 30, FontWeight.SemiBold),
        headlineSmall = expressiveStyle(RobotoFlexExpandedFamily, 22, 28, FontWeight.SemiBold),
        titleLarge = expressiveStyle(RobotoFlexFamily, 20, 26, FontWeight.SemiBold),
        titleMedium = expressiveStyle(RobotoFlexFamily, 18, 24, FontWeight.SemiBold),
        titleSmall = expressiveStyle(RobotoFlexFamily, 16, 22, FontWeight.SemiBold),
        bodyLarge = expressiveStyle(RobotoFlexFamily, 16, 24, FontWeight.Normal),
        bodyMedium = expressiveStyle(RobotoFlexFamily, 14, 20, FontWeight.Normal),
        bodySmall = expressiveStyle(RobotoFlexFamily, 13, 18, FontWeight.Normal),
        labelLarge = expressiveStyle(RobotoFlexFamily, 14, 20, FontWeight.SemiBold),
        labelMedium = expressiveStyle(RobotoFlexFamily, 12, 16, FontWeight.SemiBold),
        labelSmall = expressiveStyle(RobotoFlexFamily, 11, 14, FontWeight.SemiBold),
    )

private fun tvExpressiveTypography(): androidx.tv.material3.Typography =
    androidx.tv.material3.Typography(
        displayLarge = expressiveStyle(RobotoFlexExpandedFamily, 44, 52, FontWeight.SemiBold),
        displayMedium = expressiveStyle(RobotoFlexExpandedFamily, 36, 42, FontWeight.SemiBold),
        displaySmall = expressiveStyle(RobotoFlexExpandedFamily, 32, 38, FontWeight.SemiBold),
        headlineLarge = expressiveStyle(RobotoFlexExpandedFamily, 28, 34, FontWeight.SemiBold),
        headlineMedium = expressiveStyle(RobotoFlexExpandedFamily, 24, 30, FontWeight.SemiBold),
        headlineSmall = expressiveStyle(RobotoFlexExpandedFamily, 22, 28, FontWeight.SemiBold),
        titleLarge = expressiveStyle(RobotoFlexFamily, 20, 26, FontWeight.SemiBold),
        titleMedium = expressiveStyle(RobotoFlexFamily, 18, 24, FontWeight.SemiBold),
        titleSmall = expressiveStyle(RobotoFlexFamily, 16, 22, FontWeight.SemiBold),
        bodyLarge = expressiveStyle(RobotoFlexFamily, 16, 24, FontWeight.Normal),
        bodyMedium = expressiveStyle(RobotoFlexFamily, 14, 20, FontWeight.Normal),
        bodySmall = expressiveStyle(RobotoFlexFamily, 13, 18, FontWeight.Normal),
        labelLarge = expressiveStyle(RobotoFlexFamily, 14, 20, FontWeight.SemiBold),
        labelMedium = expressiveStyle(RobotoFlexFamily, 12, 16, FontWeight.SemiBold),
        labelSmall = expressiveStyle(RobotoFlexFamily, 11, 14, FontWeight.SemiBold),
    )

/** Material 3 Expressive type for Compose Material components (dialogs, sheets, loading). */
val ExpressiveMaterialTypography: androidx.compose.material3.Typography =
    m3ExpressiveTypography()

/** Material 3 Expressive type for TV Material components, the app's main design system. */
val ExpressiveTvTypography: androidx.tv.material3.Typography =
    tvExpressiveTypography()

/** The rounder Material 3 Expressive corner scale. */
val ExpressiveTvShapes: androidx.tv.material3.Shapes =
    androidx.tv.material3.Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(16.dp),
        large = RoundedCornerShape(20.dp),
        extraLarge = RoundedCornerShape(28.dp),
    )

val ExpressiveMaterialShapes: androidx.compose.material3.Shapes =
    androidx.compose.material3.Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(16.dp),
        large = RoundedCornerShape(20.dp),
        extraLarge = RoundedCornerShape(28.dp),
    )

/**
 * Spring-driven focus/press scale for a TV surface.
 *
 * TV Material's built-in scale animates with a 300/500 ms tween. Material 3 Expressive motion is
 * spring physics, so surfaces that want the real feel disable the built-in scale and apply this
 * modifier to the same interaction source instead. The scale is read in the graphics layer, so
 * animating it never re-measures the card or the row around it.
 */
@Composable
fun Modifier.expressiveScale(
    interactionSource: InteractionSource,
    enabled: Boolean = true,
    focusedScale: Float = ExpressiveTokens.cardFocusScale,
    pressedScale: Float = ExpressiveTokens.pressScale,
    raiseOnFocus: Boolean = true,
    minVisibleScale: Float = 0.5f,
): Modifier {
    val motion = LocalMotionScheme.current
    val reduced = LocalReduceMotion.current
    val focused by interactionSource.collectIsFocusedAsState()
    val pressed by interactionSource.collectIsPressedAsState()
    val target =
        when {
            !enabled || reduced -> 1f
            pressed -> pressedScale
            focused -> focusedScale
            else -> 1f
        }
    val scale by
        animateFloatAsState(
            targetValue = target,
            animationSpec =
                if (reduced) {
                    snap()
                } else if (pressed) {
                    motion.fastSpatialSpec()
                } else {
                    motion.defaultSpatialSpec()
                },
            label = "expressiveScale",
        )
    return this
        .then(if (raiseOnFocus) Modifier.zIndex(if (focused) 1f else 0f) else Modifier)
        .graphicsLayer {
            val s = scale.coerceAtLeast(minVisibleScale)
            scaleX = s
            scaleY = s
        }
}

/**
 * List mutations for rows: new rows fade in and moved rows settle.
 *
 * Expressive uses the effects spring for fades and the spatial spring for placement. Liquid Glass
 * uses the shared glass motion (`glassAnimateItem`: short fade plus the slightly under-damped
 * slide spring). Classic uses the platform item animation. Reduced motion leaves every row at
 * rest.
 */
@Composable
fun Modifier.expressiveAnimateItem(scope: LazyItemScope): Modifier {
    if (LocalReduceMotion.current) return this
    // Keep the caller's modifiers: returning only the item animation dropped every width,
    // weight and focus requester chained before this call.
    val itemModifier =
        when {
            LocalMaterialExpressive.current ->
                with(scope) {
                    animateItem(
                        fadeInSpec = expressiveEffectsSpec(),
                        placementSpec = expressiveSpatialSpec(),
                        fadeOutSpec = expressiveEffectsSpec(),
                    )
                }
            LocalLiquidGlass.current -> with(scope) { glassAnimateItem() }
            else -> with(scope) { animateItem() }
        }
    return this.then(itemModifier)
}

/** Grid cells: the same placement motion as [expressiveAnimateItem] for rows. */
@Composable
fun Modifier.expressiveAnimateItem(scope: LazyGridItemScope): Modifier {
    if (LocalReduceMotion.current) return this
    // Keep the caller's modifiers: returning only the item animation dropped every width,
    // weight and focus requester chained before this call.
    val itemModifier =
        when {
            LocalMaterialExpressive.current ->
                with(scope) {
                    animateItem(
                        fadeInSpec = expressiveEffectsSpec(),
                        placementSpec = expressiveSpatialSpec(),
                        fadeOutSpec = expressiveEffectsSpec(),
                    )
                }
            LocalLiquidGlass.current -> with(scope) { glassAnimateItem() }
            else -> with(scope) { animateItem() }
        }
    return this.then(itemModifier)
}

/**
 * Spring entrance for overlays, dialogs and freshly loaded blocks.
 *
 * The content starts slightly smaller and transparent, then springs to rest with the expressive
 * spatial spring. The animated values are read in the graphics layer, so the entrance never
 * triggers layout passes while it runs.
 */
@Composable
fun Modifier.expressiveEnter(
    fromScale: Float = ExpressiveTokens.dialogEnterScale,
    delayMillis: Int = 0,
    fromAlpha: Float = 0f,
): Modifier {
    val reduced = LocalReduceMotion.current
    val motion = LocalMotionScheme.current
    val progress = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!reduced) {
            if (delayMillis > 0) delay(delayMillis.toLong())
            progress.animateTo(
                targetValue = 1f,
                animationSpec = motion.defaultSpatialSpec(),
            )
        }
    }
    return graphicsLayer {
        val p = progress.value
        alpha = (fromAlpha + (1f - fromAlpha) * p).coerceIn(0f, 1f)
        val s = fromScale + (1f - fromScale) * p
        scaleX = s
        scaleY = s
    }
}

/**
 * A Material shape drawn through [Morph], for state that is worth a shape change.
 *
 * Reads [progress] in the draw phase only, so a continuously morphing badge does not recompose.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MorphingMaterialShape(
    from: RoundedPolygon,
    to: RoundedPolygon,
    progress: () -> Float,
    modifier: Modifier = Modifier,
    color: Color = Color.White,
) {
    val morph = remember(from, to) { Morph(from, to) }
    val path = remember { Path() }
    Canvas(modifier) {
        val p = progress().coerceIn(0f, 1f)
        path.rewind()
        morph.toPath(progress = p, path = path)
        val radius = size.minDimension / 2f
        withTransform({
            translate(size.width / 2f, size.height / 2f)
            scale(radius, radius, pivot = androidx.compose.ui.geometry.Offset.Zero)
        }) {
            drawPath(path = path, color = color)
        }
    }
}

/**
 * The live mark: a warm red dot with a breathing halo.
 *
 * Used wherever something is on air right now. The halo is the only continuous animation in the
 * app's chrome; reduced-motion settings keep the dot and stop the pulse.
 */
@Composable
fun LivePulseDot(
    modifier: Modifier = Modifier,
    color: Color = Color(0xFFE5484D),
) {
    val reduced = LocalReduceMotion.current
    val glass = LocalLiquidGlass.current
    val clock = LocalBackdropClock.current
    Box(modifier = modifier.size(12.dp)) {
        when {
            reduced -> {
                // No infinite transition is created when the viewer asked for reduced motion.
                Canvas(Modifier.matchParentSize()) {
                    val radius = size.minDimension / 2f
                    drawCircle(color = color, radius = radius * 0.55f)
                }
            }

            glass && clock != null -> {
                // Liquid Glass: the pulse rides the shared backdrop clock in the draw phase. An
                // infinite transition here runs at display rate, and on Home this dot lives inside
                // the page layer the top bar samples, so it re-recorded that layer and re-rendered
                // every glass capsule at 60 fps even when nothing else moved. Sharing the clock
                // keeps it on the same slow tick as the wash and lets it freeze with the backdrop
                // while the viewer is pressing keys.
                Canvas(Modifier.matchParentSize()) {
                    drawLivePulseDot(color, glassLoopProgress(clock.elapsedNanos, 1600))
                }
            }

            else -> {
                val transition = rememberInfiniteTransition(label = "livePulse")
                val pulse by
                    transition.animateFloat(
                        initialValue = 0f,
                        targetValue = 1f,
                        animationSpec =
                            infiniteRepeatable(
                                animation =
                                    tween(
                                        durationMillis = 1600,
                                        easing = LinearEasing,
                                    ),
                                repeatMode = RepeatMode.Restart,
                            ),
                        label = "pulse",
                    )
                Canvas(Modifier.matchParentSize()) {
                    drawLivePulseDot(color, pulse)
                }
            }
        }
    }
}

private fun DrawScope.drawLivePulseDot(
    color: Color,
    progress: Float,
) {
    val radius = size.minDimension / 2f
    drawCircle(
        color = color.copy(alpha = 0.42f * (1f - progress)),
        radius = radius * (0.55f + 0.45f * progress),
    )
    drawCircle(color = color, radius = radius * 0.55f)
}

/**
 * A row of small dots that expresses a live/on-air state without an endless animation on the text.
 * Every caller that needs the mark can use this instead of drawing its own red circle.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LiveMaterialShape(
    modifier: Modifier = Modifier,
    color: Color = Color(0xFFE5484D),
) {
    val reduced = LocalReduceMotion.current
    if (reduced) {
        // No infinite transition is created when the viewer asked for reduced motion.
        MorphingMaterialShape(
            from = MaterialShapes.Circle,
            to = MaterialShapes.Sunny,
            progress = { 0f },
            modifier = modifier.size(10.dp),
            color = color,
        )
    } else {
        val transition = rememberInfiniteTransition(label = "liveShape")
        val morph by
            transition.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec =
                    infiniteRepeatable(
                        animation =
                            tween(
                                durationMillis = 2400,
                                easing = FastOutSlowInEasing,
                            ),
                        repeatMode = RepeatMode.Reverse,
                    ),
                label = "morph",
            )
        MorphingMaterialShape(
            from = MaterialShapes.Circle,
            to = MaterialShapes.Sunny,
            progress = { morph },
            modifier = modifier.size(10.dp),
            color = color,
        )
    }
}
