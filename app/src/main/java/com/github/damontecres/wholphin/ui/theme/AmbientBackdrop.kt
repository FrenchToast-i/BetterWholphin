package com.github.damontecres.wholphin.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.preferences.AppThemeColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val TAU = 6.2831855f

/** About 30 fps: the scene drifts slowly, so half the redraws look the same on a television. */
private const val AMBIENT_FRAME_NANOS = 33_000_000L

/**
 * The kind of moving scene a theme gets.
 *
 * Every theme has its own palette and its own shape language: a blue theme of calm waves and a
 * blue theme of electric cobalt should not be the same picture with two colour filters. The scene
 * is kept as an enum so tests can prove every theme maps to a distinct, complete design.
 */
internal enum class AmbientScene {
    NEBULA,
    TIDES,
    AURORA,
    SUNSET,
    ELECTRIC,
    PRISM,
    RUBY,
    BRONZE,
    FESTIVE,
}

/**
 * Colours and motion for one theme's ambient background.
 *
 * The ambient background is the default field whenever no artwork is focused (first run, People,
 * empty pages, a cleared backdrop). Clear Liquid Glass magnifies and bends this field, so it is
 * built from saturated ribbons, glass orbs and fine specks rather than a single large glow: the
 * lens needs edges and colour changes to bend, and a flat wash has nothing to refract.
 */
internal data class AmbientStyle(
    val scene: AmbientScene,
    val base: Color,
    val deep: Color,
    val glowA: Color,
    val glowB: Color,
    val glowC: Color,
    val ribbonA: Color,
    val ribbonB: Color,
    val ribbonC: Color,
    val accent: Color,
    val highlight: Color,
    val durationMillis: Int,
)

/**
 * The per-theme ambient scene definitions.
 *
 * The base colours follow each theme's dark scheme, so the ambient field belongs to the chosen
 * theme instead of fighting it. Brighter accents are deliberately kept below full brightness;
 * white interface copy still has to read over clear glass.
 */
internal fun ambientStyle(theme: AppThemeColors): AmbientStyle =
    when (theme) {
        AppThemeColors.PURPLE ->
            AmbientStyle(
                scene = AmbientScene.NEBULA,
                base = Color(0xFF120A24),
                deep = Color(0xFF080313),
                glowA = Color(0xFF7C3AED),
                glowB = Color(0xFFD946EF),
                glowC = Color(0xFF4338CA),
                ribbonA = Color(0xFFA855F7),
                ribbonB = Color(0xFFF472B6),
                ribbonC = Color(0xFF818CF8),
                accent = Color(0xFFFCD34D),
                highlight = Color(0xFFF5EDFF),
                durationMillis = 56_000,
            )

        AppThemeColors.BLUE ->
            AmbientStyle(
                scene = AmbientScene.TIDES,
                base = Color(0xFF071625),
                deep = Color(0xFF030A14),
                glowA = Color(0xFF0EA5E9),
                glowB = Color(0xFF2563EB),
                glowC = Color(0xFF06B6D4),
                ribbonA = Color(0xFF38BDF8),
                ribbonB = Color(0xFF60A5FA),
                ribbonC = Color(0xFF67E8F9),
                accent = Color(0xFFBAE6FD),
                highlight = Color(0xFFF0F9FF),
                durationMillis = 64_000,
            )

        AppThemeColors.GREEN ->
            AmbientStyle(
                scene = AmbientScene.AURORA,
                base = Color(0xFF07180F),
                deep = Color(0xFF020C07),
                glowA = Color(0xFF059669),
                glowB = Color(0xFF84CC16),
                glowC = Color(0xFF0D9488),
                ribbonA = Color(0xFF34D399),
                ribbonB = Color(0xFFA3E635),
                ribbonC = Color(0xFF2DD4BF),
                accent = Color(0xFFFDE68A),
                highlight = Color(0xFFECFDF5),
                durationMillis = 62_000,
            )

        AppThemeColors.ORANGE ->
            AmbientStyle(
                scene = AmbientScene.SUNSET,
                base = Color(0xFF240B06),
                deep = Color(0xFF0F0401),
                glowA = Color(0xFFFF7A2F),
                glowB = Color(0xFFFFB703),
                glowC = Color(0xFFFF4D5E),
                ribbonA = Color(0xFFFF8A3D),
                ribbonB = Color(0xFFFFC857),
                ribbonC = Color(0xFFFF6B6B),
                accent = Color(0xFFFFE29A),
                highlight = Color(0xFFFFF2D6),
                durationMillis = 58_000,
            )

        AppThemeColors.BOLD_BLUE ->
            AmbientStyle(
                scene = AmbientScene.ELECTRIC,
                base = Color(0xFF050B22),
                deep = Color(0xFF020413),
                glowA = Color(0xFF2563EB),
                glowB = Color(0xFF06B6D4),
                glowC = Color(0xFF4F46E5),
                ribbonA = Color(0xFF60A5FA),
                ribbonB = Color(0xFF22D3EE),
                ribbonC = Color(0xFF818CF8),
                accent = Color(0xFFE0F2FE),
                highlight = Color(0xFFFFFFFF),
                durationMillis = 42_000,
            )

        AppThemeColors.OLED_BLACK ->
            AmbientStyle(
                scene = AmbientScene.PRISM,
                base = Color(0xFF000000),
                deep = Color(0xFF000000),
                glowA = Color(0xFF334155),
                glowB = Color(0xFF1E3A5F),
                glowC = Color(0xFF3F3F46),
                ribbonA = Color(0xFF94A3B8),
                ribbonB = Color(0xFFE2E8F0),
                ribbonC = Color(0xFFA1A1AA),
                accent = Color(0xFFBAE6FD),
                highlight = Color(0xFFFFFFFF),
                durationMillis = 70_000,
            )

        AppThemeColors.RED ->
            AmbientStyle(
                scene = AmbientScene.RUBY,
                base = Color(0xFF1D070B),
                deep = Color(0xFF0B0204),
                glowA = Color(0xFFDC2626),
                glowB = Color(0xFFF43F5E),
                glowC = Color(0xFF9F1239),
                ribbonA = Color(0xFFFB7185),
                ribbonB = Color(0xFFF87171),
                ribbonC = Color(0xFFFDA4AF),
                accent = Color(0xFFFCD34D),
                highlight = Color(0xFFFFF1F2),
                durationMillis = 54_000,
            )

        AppThemeColors.BROWN ->
            AmbientStyle(
                scene = AmbientScene.BRONZE,
                base = Color(0xFF1B120B),
                deep = Color(0xFF0B0603),
                glowA = Color(0xFFB45309),
                glowB = Color(0xFFD97706),
                glowC = Color(0xFF78350F),
                ribbonA = Color(0xFFF59E0B),
                ribbonB = Color(0xFFD6B48A),
                ribbonC = Color(0xFFB07D4F),
                accent = Color(0xFFFDE68A),
                highlight = Color(0xFFFFF7E8),
                durationMillis = 68_000,
            )

        AppThemeColors.CHRISTMAS ->
            AmbientStyle(
                scene = AmbientScene.FESTIVE,
                base = Color(0xFF081912),
                deep = Color(0xFF030C08),
                glowA = Color(0xFF059669),
                glowB = Color(0xFFB91C1C),
                glowC = Color(0xFFD4A017),
                ribbonA = Color(0xFF34D399),
                ribbonB = Color(0xFFF6C453),
                ribbonC = Color(0xFFEF4444),
                accent = Color(0xFFFEF3C7),
                highlight = Color(0xFFFFF8E7),
                durationMillis = 58_000,
            )

        AppThemeColors.UNRECOGNIZED -> ambientStyle(AppThemeColors.PURPLE)
    }

private data class Speck(
    val x: Float,
    val y: Float,
    val radius: Float,
    val phase: Float,
    val twinkleSpeed: Int,
    val drift: Float,
    val alpha: Float,
    val tint: Int,
)

private data class GlassOrb(
    val x: Float,
    val y: Float,
    val radius: Float,
    val phase: Float,
    val orbitSpeed: Int,
    val alpha: Float,
    val tint: Int,
)

private class AmbientPaths {
    val bands = List(4) { Path() }
    val cores = List(4) { Path() }
    val shapes = List(8) { Path() }
}

private fun createSpecks(style: AmbientStyle): List<Speck> {
    val random = Random(style.scene.ordinal * 7919 + 131)
    val count =
        when (style.scene) {
            AmbientScene.FESTIVE -> 72
            AmbientScene.PRISM -> 42
            AmbientScene.ELECTRIC -> 52
            else -> 54
        }
    return List(count) {
        val big = random.nextFloat() < 0.17f
        Speck(
            x = 0.04f + random.nextFloat() * 0.92f,
            y = 0.05f + random.nextFloat() * 0.90f,
            radius =
                if (big) {
                    0.0048f + random.nextFloat() * 0.0038f
                } else {
                    0.0017f + random.nextFloat() * 0.0025f
                },
            phase = random.nextFloat() * TAU,
            twinkleSpeed = 1 + random.nextInt(3),
            drift = 0.45f + random.nextFloat() * 0.85f,
            alpha = if (big) 0.42f + random.nextFloat() * 0.34f else 0.20f + random.nextFloat() * 0.38f,
            tint = random.nextInt(3),
        )
    }
}

private fun createOrbs(style: AmbientStyle): List<GlassOrb> {
    val random = Random(style.scene.ordinal * 3571 + 77)
    val count =
        when (style.scene) {
            AmbientScene.RUBY -> 12
            AmbientScene.BRONZE -> 10
            AmbientScene.TIDES, AmbientScene.AURORA, AmbientScene.NEBULA -> 9
            AmbientScene.FESTIVE, AmbientScene.ELECTRIC -> 8
            AmbientScene.SUNSET, AmbientScene.PRISM -> 7
        }
    return List(count) {
        val radius =
            if (style.scene == AmbientScene.PRISM) {
                0.024f + random.nextFloat() * 0.040f
            } else {
                0.022f + random.nextFloat() * 0.058f
            }
        GlassOrb(
            x = 0.08f + random.nextFloat() * 0.84f,
            y = 0.08f + random.nextFloat() * 0.82f,
            radius = radius,
            phase = random.nextFloat() * TAU,
            orbitSpeed = 1 + random.nextInt(2),
            alpha = 0.55f + random.nextFloat() * 0.45f,
            tint = random.nextInt(4),
        )
    }
}

/**
 * The default Wholphin background when there is no artwork to show.
 *
 * It is a single [Canvas] drawn as one continuous, slowly looping field. Every theme selects a
 * different scene through [ambientStyle]: flowing ribbons, drifting glass orbs, a moving light
 * sweep, fine specks and a vignette. The shapes are deliberately sharp and colourful in places
 * because clear glass lenses magnify and displace them; blurring them into a flat gradient would
 * leave the material with nothing to bend.
 *
 * Only the draw phase reads the animation clock, so a frame redraws the canvas without
 * recomposing the page around it. The clock ticks at about 30 fps: the motion loops over tens of
 * seconds, so 30 fps looks as smooth as 60 while halving how often the canvas and the glass
 * sampling it are redrawn on a television. Reduced motion keeps the same composition on a still
 * frame.
 */
@Composable
fun WholphinAmbientBackground(
    modifier: Modifier = Modifier,
    theme: AppThemeColors = LocalTheme.current,
) {
    val style = remember(theme) { ambientStyle(theme) }
    val specks = remember(style.scene) { createSpecks(style) }
    val orbs = remember(style.scene) { createOrbs(style) }
    val paths = remember { AmbientPaths() }
    val reduced = LocalReduceMotion.current
    val clock = LocalBackdropClock.current
    // Only glass provides a shared clock. Gate on the look as well as the local so a non-null
    // clock left in the chain by an outer host can never freeze the classic/Expressive scene.
    val externallyClocked = LocalLiquidGlass.current && clock != null && !reduced
    val phase = rememberAmbientPhase(style, reduced, externallyClocked)

    Canvas(modifier.fillMaxSize()) {
        // Read the clock here, in the draw lambda, so only the canvas redraws each frame. When
        // glass is on, the shell's shared clock drives the scene so the ambient and the wash
        // invalidate the captured backdrop layer on the same tick instead of forcing every glass
        // pane to re-render at vsync. That clock also pauses for reduced motion, players and
        // remote-input bursts, and elapsed time resumes the scene exactly where it stopped.
        val t =
            if (externallyClocked) {
                // Read accumulated clock time, not the absolute frame timestamp: a paused backdrop
                // (reduced motion, a player, or a burst of remote input) then holds its exact
                // pose and resumes from it instead of jumping forward by the pause length. The
                // +0.17 start matches the still frame so the first tick does not snap.
                val periodNanos = style.durationMillis * 1_000_000L
                val elapsed = clock!!.elapsedNanos
                if (elapsed > 0L) {
                    val start = (elapsed % periodNanos).toFloat() / periodNanos.toFloat() + 0.17f
                    if (start >= 1f) start - 1f else start
                } else {
                    0.17f
                }
            } else {
                phase.value
            }
        drawAmbient(style, t, specks, orbs, paths)
    }
}

/**
 * One loop position from 0 to 1 per [AmbientStyle.durationMillis], updated at about 30 fps.
 *
 * `withFrameNanos` only changes [State.value] when [AMBIENT_FRAME_NANOS] has passed, so a 60 Hz
 * display skips every second frame and the ambient is captured half as often. Reduced motion
 * returns the same still position with no loop at all. When [externallyClocked] is true (glass
 * mode), the shared [BackdropFrameClock] drives the scene instead and this effect does not run.
 */
@Composable
private fun rememberAmbientPhase(
    style: AmbientStyle,
    reduced: Boolean,
    externallyClocked: Boolean,
): State<Float> =
    produceState(
        initialValue = 0.17f,
        key1 = style.durationMillis,
        key2 = reduced,
        key3 = externallyClocked,
    ) {
        if (reduced || externallyClocked) {
            if (reduced) value = 0.17f
            return@produceState
        }
        val periodNanos = style.durationMillis * 1_000_000L
        var lastUpdate = -AMBIENT_FRAME_NANOS
        while (true) {
            withFrameNanos { now ->
                if (now - lastUpdate >= AMBIENT_FRAME_NANOS) {
                    lastUpdate = now
                    value = (now % periodNanos).toFloat() / periodNanos.toFloat()
                }
            }
        }
    }

private fun DrawScope.drawAmbient(
    style: AmbientStyle,
    t: Float,
    specks: List<Speck>,
    orbs: List<GlassOrb>,
    paths: AmbientPaths,
) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return
    val u = min(w, h)
    val a = t * TAU

    drawBase(style)
    when (style.scene) {
        AmbientScene.NEBULA -> drawNebula(style, a, w, h, u, specks, orbs, paths)
        AmbientScene.TIDES -> drawTides(style, a, t, w, h, u, specks, orbs, paths)
        AmbientScene.AURORA -> drawAurora(style, a, w, h, u, specks, orbs, paths)
        AmbientScene.SUNSET -> drawSunset(style, a, t, w, h, u, specks, orbs, paths)
        AmbientScene.ELECTRIC -> drawElectric(style, a, t, w, h, u, specks, orbs, paths)
        AmbientScene.PRISM -> drawPrism(style, a, w, h, u, specks, orbs, paths)
        AmbientScene.RUBY -> drawRuby(style, a, t, w, h, u, specks, orbs, paths)
        AmbientScene.BRONZE -> drawBronze(style, a, w, h, u, specks, orbs, paths)
        AmbientScene.FESTIVE -> drawFestive(style, a, t, w, h, u, specks, orbs, paths)
    }
    drawLightSweep(style, t, w, h)
    drawVignette(w, h)
}

private fun DrawScope.drawBase(style: AmbientStyle) {
    // One opaque pass. The moving glow pools supply the colour variation that a second
    // full-screen blend pass would otherwise add at the cost of a whole layer of overdraw.
    drawRect(
        brush =
            Brush.verticalGradient(
                0f to style.deep,
                0.50f to style.base,
                1f to style.deep,
            ),
    )
}

private fun DrawScope.drawNebula(
    style: AmbientStyle,
    a: Float,
    w: Float,
    h: Float,
    u: Float,
    specks: List<Speck>,
    orbs: List<GlassOrb>,
    paths: AmbientPaths,
) {
    drawGlow(
        center = Offset(w * (0.24f + 0.08f * sin(a + 0.3f)), h * (0.31f + 0.09f * cos(a + 0.7f))),
        radius = w * (0.56f + 0.03f * sin(a)),
        color = style.glowA,
        alpha = 0.52f,
    )
    drawGlow(
        center = Offset(w * (0.79f + 0.07f * cos(a + 1.2f)), h * (0.72f + 0.08f * sin(a + 0.4f))),
        radius = w * 0.52f,
        color = style.glowB,
        alpha = 0.42f,
    )
    drawGlow(
        center = Offset(w * (0.66f + 0.09f * sin(a + 2.1f)), h * (0.20f + 0.07f * cos(a + 0.9f))),
        radius = w * 0.38f,
        color = style.glowC,
        alpha = 0.34f,
    )
    drawGlow(
        center = Offset(w * (0.42f + 0.06f * cos(a + 2.7f)), h * (0.86f + 0.04f * sin(a + 1.6f))),
        radius = w * 0.30f,
        color = style.ribbonB,
        alpha = 0.20f,
    )

    drawRibbon(
        band = paths.bands[0],
        core = paths.cores[0],
        w = w,
        h = h,
        baseY = 0.38f,
        amplitude = 0.105f,
        thickness = 0.21f,
        frequency = 1.15f,
        phase = a + 0.2f,
        tilt = -17f,
        colors =
            listOf(
                style.ribbonA.copy(alpha = 0.45f),
                style.glowB.copy(alpha = 0.33f),
                style.ribbonC.copy(alpha = 0.26f),
            ),
        edge = style.highlight,
        edgeAlpha = 0.40f,
    )
    drawRibbon(
        band = paths.bands[1],
        core = paths.cores[1],
        w = w,
        h = h,
        baseY = 0.68f,
        amplitude = 0.12f,
        thickness = 0.18f,
        frequency = 0.95f,
        phase = -a + 1.9f,
        tilt = 14f,
        colors =
            listOf(
                style.ribbonC.copy(alpha = 0.36f),
                style.ribbonA.copy(alpha = 0.34f),
                style.ribbonB.copy(alpha = 0.23f),
            ),
        edge = style.ribbonB,
        edgeAlpha = 0.36f,
    )
    drawRibbon(
        band = paths.bands[2],
        core = paths.cores[2],
        w = w,
        h = h,
        baseY = 0.52f,
        amplitude = 0.075f,
        thickness = 0.055f,
        frequency = 1.8f,
        phase = a * 2f + 0.6f,
        tilt = -29f,
        colors =
            listOf(
                style.ribbonB.copy(alpha = 0.25f),
                style.highlight.copy(alpha = 0.13f),
                style.ribbonA.copy(alpha = 0.27f),
            ),
        edge = style.highlight,
        edgeAlpha = 0.45f,
    )

    // Faceted crystal shards give the purple scene its own angular signature under the lens.
    val shardX = floatArrayOf(0.16f, 0.79f, 0.63f, 0.28f, 0.88f)
    val shardY = floatArrayOf(0.24f, 0.32f, 0.73f, 0.80f, 0.61f)
    val shardR = floatArrayOf(0.090f, 0.115f, 0.082f, 0.060f, 0.055f)
    val shardTint =
        listOf(
            listOf(style.ribbonA, style.ribbonB, style.highlight),
            listOf(style.ribbonC, style.ribbonA, style.ribbonB),
            listOf(style.ribbonB, style.ribbonA, style.ribbonC),
            listOf(style.ribbonA, style.ribbonC, style.highlight),
            listOf(style.ribbonC, style.ribbonB, style.highlight),
        )
    for (i in shardX.indices) {
        drawShard(
            path = paths.shapes[i],
            cx = w * (shardX[i] + 0.012f * sin(a + i * 1.3f)),
            cy = h * (shardY[i] + 0.018f * cos(a + i * 0.9f)),
            rx = u * shardR[i],
            ry = u * shardR[i] * 1.55f,
            rotation = i * 31f + 14f * sin(a + i * 0.8f),
            colors = shardTint[i],
            edge = style.highlight,
            fillAlpha = 0.62f,
            edgeAlpha = 0.44f,
        )
    }

    drawGlassOrbs(orbs, a, w, h, u, listOf(style.ribbonA, style.ribbonB, style.ribbonC, style.highlight), style.highlight)
    drawDust(specks, a, w, h, u, listOf(style.highlight, style.accent, style.ribbonA))
}

private fun DrawScope.drawTides(
    style: AmbientStyle,
    a: Float,
    t: Float,
    w: Float,
    h: Float,
    u: Float,
    specks: List<Speck>,
    orbs: List<GlassOrb>,
    paths: AmbientPaths,
) {
    drawGlow(
        center = Offset(w * (0.76f + 0.08f * cos(a + 0.5f)), h * (0.24f + 0.07f * sin(a + 0.1f))),
        radius = w * 0.58f,
        color = style.glowC,
        alpha = 0.42f,
    )
    drawGlow(
        center = Offset(w * (0.24f + 0.09f * sin(a + 1.6f)), h * (0.78f + 0.06f * cos(a + 0.2f))),
        radius = w * 0.55f,
        color = style.glowB,
        alpha = 0.46f,
    )
    drawGlow(
        center = Offset(w * (0.55f + 0.08f * sin(a + 0.9f)), h * (0.52f + 0.06f * cos(a * 2f + 0.4f))),
        radius = w * 0.40f,
        color = style.glowA,
        alpha = 0.28f,
    )

    drawRibbon(
        band = paths.bands[0],
        core = paths.cores[0],
        w = w,
        h = h,
        baseY = 0.32f,
        amplitude = 0.065f,
        thickness = 0.22f,
        frequency = 1.5f,
        phase = a + 0.3f,
        tilt = -3f,
        colors =
            listOf(
                style.ribbonA.copy(alpha = 0.34f),
                style.ribbonB.copy(alpha = 0.29f),
                style.glowB.copy(alpha = 0.20f),
            ),
        edge = style.highlight,
        edgeAlpha = 0.36f,
    )
    drawRibbon(
        band = paths.bands[1],
        core = paths.cores[1],
        w = w,
        h = h,
        baseY = 0.54f,
        amplitude = 0.085f,
        thickness = 0.24f,
        frequency = 1.15f,
        phase = -a + 1.7f,
        tilt = 2.5f,
        colors =
            listOf(
                style.ribbonC.copy(alpha = 0.28f),
                style.ribbonA.copy(alpha = 0.32f),
                style.glowC.copy(alpha = 0.19f),
            ),
        edge = style.accent,
        edgeAlpha = 0.38f,
    )
    drawRibbon(
        band = paths.bands[2],
        core = paths.cores[2],
        w = w,
        h = h,
        baseY = 0.74f,
        amplitude = 0.055f,
        thickness = 0.17f,
        frequency = 1.9f,
        phase = a + 2.4f,
        tilt = -1.5f,
        colors =
            listOf(
                style.glowB.copy(alpha = 0.32f),
                style.ribbonC.copy(alpha = 0.26f),
                style.ribbonA.copy(alpha = 0.18f),
            ),
        edge = style.highlight,
        edgeAlpha = 0.34f,
    )
    drawRibbon(
        band = paths.bands[3],
        core = paths.cores[3],
        w = w,
        h = h,
        baseY = 0.63f,
        amplitude = 0.040f,
        thickness = 0.032f,
        frequency = 2.4f,
        phase = -a * 2f + 0.8f,
        tilt = 0f,
        colors =
            listOf(
                style.highlight.copy(alpha = 0.34f),
                style.accent.copy(alpha = 0.26f),
                style.highlight.copy(alpha = 0.12f),
            ),
        edge = style.highlight,
        edgeAlpha = 0.52f,
    )

    // Expanding ripple rings read as water caught behind the glass.
    drawRipple(
        center = Offset(w * 0.24f, h * 0.66f),
        baseRadius = u * 0.46f,
        progress = t + 0.05f,
        color = style.ribbonA,
        highlight = style.highlight,
        alpha = 0.72f,
    )
    drawRipple(
        center = Offset(w * 0.78f, h * 0.28f),
        baseRadius = u * 0.38f,
        progress = t + 0.42f,
        color = style.ribbonC,
        highlight = style.highlight,
        alpha = 0.58f,
    )
    drawRipple(
        center = Offset(w * 0.62f, h * 0.84f),
        baseRadius = u * 0.34f,
        progress = t + 0.74f,
        color = style.ribbonB,
        highlight = style.accent,
        alpha = 0.48f,
    )

    drawGlassOrbs(orbs, a, w, h, u, listOf(style.ribbonA, style.ribbonC, style.highlight, style.ribbonB), style.highlight)
    drawDust(specks, a, w, h, u, listOf(style.highlight, style.ribbonC, style.accent))
}

private fun DrawScope.drawAurora(
    style: AmbientStyle,
    a: Float,
    w: Float,
    h: Float,
    u: Float,
    specks: List<Speck>,
    orbs: List<GlassOrb>,
    paths: AmbientPaths,
) {
    drawGlow(
        center = Offset(w * (0.22f + 0.08f * sin(a + 0.2f)), h * (0.25f + 0.06f * cos(a + 0.4f))),
        radius = w * 0.58f,
        color = style.glowA,
        alpha = 0.46f,
    )
    drawGlow(
        center = Offset(w * (0.72f + 0.08f * cos(a + 1.1f)), h * (0.18f + 0.06f * sin(a + 0.5f))),
        radius = w * 0.46f,
        color = style.glowB,
        alpha = 0.30f,
    )
    drawGlow(
        center = Offset(w * (0.50f + 0.10f * sin(a + 2.0f)), h * (0.80f + 0.05f * cos(a + 0.3f))),
        radius = w * 0.55f,
        color = style.glowC,
        alpha = 0.34f,
    )

    drawCurtain(
        band = paths.bands[0],
        core = paths.cores[0],
        w = w,
        h = h,
        xBase = 0.14f,
        width = 0.24f,
        phase = a + 0.2f,
        sway = 0.060f,
        tilt = -4f,
        colors =
            listOf(
                style.ribbonA.copy(alpha = 0.34f),
                style.ribbonA.copy(alpha = 0.26f),
                style.ribbonC.copy(alpha = 0.10f),
            ),
        edge = style.highlight,
        edgeAlpha = 0.32f,
    )
    drawCurtain(
        band = paths.bands[1],
        core = paths.cores[1],
        w = w,
        h = h,
        xBase = 0.38f,
        width = 0.29f,
        phase = -a + 1.5f,
        sway = 0.070f,
        tilt = 3f,
        colors =
            listOf(
                style.ribbonB.copy(alpha = 0.27f),
                style.ribbonA.copy(alpha = 0.32f),
                style.ribbonC.copy(alpha = 0.11f),
            ),
        edge = style.highlight,
        edgeAlpha = 0.30f,
    )
    drawCurtain(
        band = paths.bands[2],
        core = paths.cores[2],
        w = w,
        h = h,
        xBase = 0.63f,
        width = 0.22f,
        phase = a + 2.2f,
        sway = 0.055f,
        tilt = -2f,
        colors =
            listOf(
                style.ribbonC.copy(alpha = 0.27f),
                style.ribbonA.copy(alpha = 0.31f),
                style.ribbonB.copy(alpha = 0.10f),
            ),
        edge = style.highlight,
        edgeAlpha = 0.30f,
    )
    drawCurtain(
        band = paths.bands[3],
        core = paths.cores[3],
        w = w,
        h = h,
        xBase = 0.85f,
        width = 0.18f,
        phase = -a + 0.7f,
        sway = 0.050f,
        tilt = 6f,
        colors =
            listOf(
                style.ribbonA.copy(alpha = 0.31f),
                style.ribbonB.copy(alpha = 0.20f),
                style.ribbonC.copy(alpha = 0.09f),
            ),
        edge = style.highlight,
        edgeAlpha = 0.28f,
    )

    drawRibbon(
        band = paths.bands[1],
        core = paths.cores[1],
        w = w,
        h = h,
        baseY = 0.62f,
        amplitude = 0.055f,
        thickness = 0.035f,
        frequency = 1.4f,
        phase = a * 2f + 0.4f,
        tilt = -7f,
        colors =
            listOf(
                style.accent.copy(alpha = 0.23f),
                style.highlight.copy(alpha = 0.14f),
                style.ribbonB.copy(alpha = 0.24f),
            ),
        edge = style.highlight,
        edgeAlpha = 0.46f,
    )

    drawGlassOrbs(orbs, a, w, h, u, listOf(style.ribbonA, style.ribbonB, style.accent, style.ribbonC), style.highlight)
    drawDust(specks, a, w, h, u, listOf(style.accent, style.highlight, style.ribbonA))
}

private fun DrawScope.drawSunset(
    style: AmbientStyle,
    a: Float,
    t: Float,
    w: Float,
    h: Float,
    u: Float,
    specks: List<Speck>,
    orbs: List<GlassOrb>,
    paths: AmbientPaths,
) {
    // A low, breathing sun anchor with layered warm pools around it.
    val sunX = w * 0.27f
    val sunY = h * (0.67f + 0.012f * sin(a + 0.5f))
    drawGlow(
        center = Offset(sunX, sunY),
        radius = w * (0.47f + 0.025f * sin(a)),
        color = style.glowB,
        alpha = 0.56f,
    )
    drawGlow(
        center = Offset(sunX, sunY),
        radius = w * (0.25f + 0.02f * sin(a + 0.8f)),
        color = style.ribbonB,
        alpha = 0.42f,
    )
    drawGlow(
        center = Offset(sunX, sunY),
        radius = w * 0.105f,
        color = style.accent,
        alpha = 0.55f,
    )
    // A crisp disc and two halo arcs give the sun an edge the glass lens can actually bend.
    drawCircle(
        color = style.highlight.copy(alpha = 0.26f),
        radius = w * (0.060f + 0.004f * sin(a + 0.4f)),
        center = Offset(sunX, sunY),
        style = Stroke(width = 1.8.dp.toPx()),
        blendMode = BlendMode.Screen,
    )
    for (k in 0 until 2) {
        val ring = u * (0.18f + k * 0.095f + 0.010f * sin(a + k * 1.2f))
        drawArc(
            color = style.accent.copy(alpha = 0.22f - k * 0.06f),
            startAngle = 190f + k * 38f + 14f * sin(a + k * 0.7f),
            sweepAngle = 155f - k * 22f,
            useCenter = false,
            topLeft = Offset(sunX - ring, sunY - ring),
            size = Size(ring * 2f, ring * 2f),
            style = Stroke(width = (1.7f - k * 0.3f).dp.toPx(), cap = StrokeCap.Round),
            blendMode = BlendMode.Screen,
        )
    }
    drawGlow(
        center = Offset(w * (0.76f + 0.07f * cos(a + 0.2f)), h * (0.24f + 0.05f * sin(a + 0.4f))),
        radius = w * 0.50f,
        color = style.glowA,
        alpha = 0.40f,
    )
    drawGlow(
        center = Offset(w * (0.18f + 0.06f * sin(a + 1.5f)), h * (0.88f + 0.03f * cos(a + 0.3f))),
        radius = w * 0.44f,
        color = style.glowC,
        alpha = 0.28f,
    )

    // Long thin cloud bands catch the light.
    drawRibbon(
        band = paths.bands[0],
        core = paths.cores[0],
        w = w,
        h = h,
        baseY = 0.30f,
        amplitude = 0.035f,
        thickness = 0.085f,
        frequency = 0.90f,
        phase = a + 0.3f,
        tilt = -1.5f,
        colors =
            listOf(
                style.ribbonC.copy(alpha = 0.28f),
                style.ribbonB.copy(alpha = 0.34f),
                style.ribbonA.copy(alpha = 0.22f),
            ),
        edge = style.accent,
        edgeAlpha = 0.38f,
    )
    drawRibbon(
        band = paths.bands[1],
        core = paths.cores[1],
        w = w,
        h = h,
        baseY = 0.42f,
        amplitude = 0.045f,
        thickness = 0.070f,
        frequency = 1.25f,
        phase = -a + 1.4f,
        tilt = 2f,
        colors =
            listOf(
                style.ribbonA.copy(alpha = 0.35f),
                style.ribbonC.copy(alpha = 0.25f),
                style.accent.copy(alpha = 0.17f),
            ),
        edge = style.accent,
        edgeAlpha = 0.42f,
    )
    drawRibbon(
        band = paths.bands[2],
        core = paths.cores[2],
        w = w,
        h = h,
        baseY = 0.56f,
        amplitude = 0.050f,
        thickness = 0.120f,
        frequency = 0.80f,
        phase = a + 2.1f,
        tilt = -2.5f,
        colors =
            listOf(
                style.glowC.copy(alpha = 0.30f),
                style.ribbonA.copy(alpha = 0.32f),
                style.ribbonC.copy(alpha = 0.22f),
            ),
        edge = style.highlight,
        edgeAlpha = 0.36f,
    )
    drawRibbon(
        band = paths.bands[3],
        core = paths.cores[3],
        w = w,
        h = h,
        baseY = 0.69f,
        amplitude = 0.038f,
        thickness = 0.032f,
        frequency = 1.8f,
        phase = -a * 2f + 0.5f,
        tilt = 3f,
        colors =
            listOf(
                style.accent.copy(alpha = 0.30f),
                style.ribbonB.copy(alpha = 0.28f),
                style.ribbonC.copy(alpha = 0.20f),
            ),
        edge = style.highlight,
        edgeAlpha = 0.42f,
    )

    // Dark rolling dunes give the scene depth and a clear horizon for the glass to bend.
    drawDune(
        path = paths.shapes[0],
        core = paths.cores[3],
        w = w,
        h = h,
        baseY = 0.80f,
        amplitude = 0.045f,
        frequency = 1.1f,
        phase = a + 0.4f,
        fillColor = style.deep.copy(alpha = 0.72f),
        bottomColor = Color.Black.copy(alpha = 0.94f),
        edgeColor = style.ribbonA,
        edgeAlpha = 0.48f,
    )
    drawDune(
        path = paths.shapes[1],
        core = paths.cores[3],
        w = w,
        h = h,
        baseY = 0.89f,
        amplitude = 0.035f,
        frequency = 1.5f,
        phase = -a + 1.3f,
        fillColor = style.deep.copy(alpha = 0.86f),
        bottomColor = Color.Black.copy(alpha = 0.98f),
        edgeColor = style.ribbonB,
        edgeAlpha = 0.40f,
    )

    drawGlassOrbs(orbs, a, w, h, u, listOf(style.accent, style.ribbonA, style.glowB, style.highlight), style.highlight)
    drawDust(specks, a, w, h, u, listOf(style.accent, style.ribbonB, style.highlight), t = t, rise = true)
}

private fun DrawScope.drawElectric(
    style: AmbientStyle,
    a: Float,
    t: Float,
    w: Float,
    h: Float,
    u: Float,
    specks: List<Speck>,
    orbs: List<GlassOrb>,
    paths: AmbientPaths,
) {
    drawGlow(
        center = Offset(w * (0.26f + 0.08f * sin(a + 0.2f)), h * (0.30f + 0.08f * cos(a + 0.5f))),
        radius = w * 0.56f,
        color = style.glowA,
        alpha = 0.48f,
    )
    drawGlow(
        center = Offset(w * (0.78f + 0.07f * cos(a + 0.7f)), h * (0.70f + 0.08f * sin(a + 0.4f))),
        radius = w * 0.52f,
        color = style.glowB,
        alpha = 0.40f,
    )
    drawGlow(
        center = Offset(w * (0.58f + 0.08f * sin(a + 2.0f)), h * (0.20f + 0.06f * cos(a + 1.0f))),
        radius = w * 0.42f,
        color = style.glowC,
        alpha = 0.36f,
    )

    drawElectricGrid(style, t, w, h)

    drawBeam(
        w = w,
        h = h,
        baseY = 0.34f + 0.030f * sin(a + 0.3f),
        thickness = 0.155f,
        tilt = -32f,
        colors =
            listOf(
                style.ribbonB.copy(alpha = 0.34f),
                style.glowA.copy(alpha = 0.30f),
                style.highlight.copy(alpha = 0.15f),
            ),
        edge = style.highlight,
        edgeAlpha = 0.46f,
    )
    drawBeam(
        w = w,
        h = h,
        baseY = 0.60f + 0.038f * sin(a + 1.8f),
        thickness = 0.215f,
        tilt = -24f,
        colors =
            listOf(
                style.glowC.copy(alpha = 0.33f),
                style.ribbonB.copy(alpha = 0.26f),
                style.glowA.copy(alpha = 0.23f),
            ),
        edge = style.accent,
        edgeAlpha = 0.38f,
    )
    drawBeam(
        w = w,
        h = h,
        baseY = 0.78f + 0.028f * sin(a + 3.0f),
        thickness = 0.085f,
        tilt = -38f,
        colors =
            listOf(
                style.ribbonA.copy(alpha = 0.36f),
                style.ribbonB.copy(alpha = 0.22f),
                style.highlight.copy(alpha = 0.13f),
            ),
        edge = style.highlight,
        edgeAlpha = 0.42f,
    )

    // Angular shards and pulse rings: this is the loud, geometric blue theme.
    val shardX = floatArrayOf(0.17f, 0.82f, 0.68f, 0.36f)
    val shardY = floatArrayOf(0.33f, 0.34f, 0.72f, 0.82f)
    val shardR = floatArrayOf(0.080f, 0.115f, 0.070f, 0.052f)
    for (i in shardX.indices) {
        drawShard(
            path = paths.shapes[i],
            cx = w * (shardX[i] + 0.014f * sin(a + i * 1.1f)),
            cy = h * (shardY[i] + 0.016f * cos(a + i * 0.7f)),
            rx = u * shardR[i],
            ry = u * shardR[i] * 1.5f,
            rotation = i * 27f + 18f * sin(a + i * 0.9f),
            colors = listOf(style.glowB, style.glowA, style.highlight),
            edge = style.highlight,
            fillAlpha = 0.70f,
            edgeAlpha = 0.46f,
        )
    }

    drawRipple(
        center = Offset(w * 0.78f, h * 0.34f),
        baseRadius = u * 0.38f,
        progress = t + 0.10f,
        color = style.ribbonB,
        highlight = style.highlight,
        alpha = 0.60f,
    )
    drawRipple(
        center = Offset(w * 0.24f, h * 0.72f),
        baseRadius = u * 0.34f,
        progress = t + 0.58f,
        color = style.ribbonC,
        highlight = style.accent,
        alpha = 0.50f,
    )

    drawGlassOrbs(orbs, a, w, h, u, listOf(style.ribbonA, style.ribbonB, style.highlight, style.ribbonC), style.highlight)
    drawDust(specks, a, w, h, u, listOf(style.highlight, style.accent, style.ribbonB))
}

private fun DrawScope.drawPrism(
    style: AmbientStyle,
    a: Float,
    w: Float,
    h: Float,
    u: Float,
    specks: List<Speck>,
    orbs: List<GlassOrb>,
    paths: AmbientPaths,
) {
    // OLED stays truly black at the edges; only a small cool graphite field lifts the middle.
    drawGlow(
        center = Offset(w * (0.40f + 0.07f * sin(a + 0.4f)), h * (0.44f + 0.06f * cos(a + 0.3f))),
        radius = w * 0.44f,
        color = style.glowA,
        alpha = 0.32f,
    )
    drawGlow(
        center = Offset(w * (0.72f + 0.08f * cos(a + 1.2f)), h * (0.26f + 0.06f * sin(a + 0.1f))),
        radius = w * 0.38f,
        color = style.glowB,
        alpha = 0.28f,
    )
    drawGlow(
        center = Offset(w * (0.66f + 0.07f * sin(a + 2.0f)), h * (0.74f + 0.06f * cos(a + 0.5f))),
        radius = w * 0.40f,
        color = style.glowC,
        alpha = 0.22f,
    )

    drawRibbon(
        band = paths.bands[0],
        core = paths.cores[0],
        w = w,
        h = h,
        baseY = 0.48f,
        amplitude = 0.090f,
        thickness = 0.045f,
        frequency = 1.20f,
        phase = a + 0.2f,
        tilt = -19f,
        colors =
            listOf(
                style.ribbonA.copy(alpha = 0.28f),
                style.ribbonB.copy(alpha = 0.32f),
                style.ribbonA.copy(alpha = 0.16f),
            ),
        edge = style.highlight,
        edgeAlpha = 0.56f,
    )
    drawRibbon(
        band = paths.bands[1],
        core = paths.cores[1],
        w = w,
        h = h,
        baseY = 0.58f,
        amplitude = 0.070f,
        thickness = 0.034f,
        frequency = 0.95f,
        phase = -a + 1.6f,
        tilt = 12f,
        colors =
            listOf(
                style.ribbonC.copy(alpha = 0.24f),
                style.ribbonA.copy(alpha = 0.25f),
                style.highlight.copy(alpha = 0.15f),
            ),
        edge = style.highlight,
        edgeAlpha = 0.46f,
    )
    drawRibbon(
        band = paths.bands[2],
        core = paths.cores[2],
        w = w,
        h = h,
        baseY = 0.36f,
        amplitude = 0.060f,
        thickness = 0.028f,
        frequency = 1.60f,
        phase = a * 2f + 0.9f,
        tilt = -7f,
        colors =
            listOf(
                style.ribbonB.copy(alpha = 0.28f),
                style.highlight.copy(alpha = 0.16f),
                style.ribbonC.copy(alpha = 0.20f),
            ),
        edge = style.highlight,
        edgeAlpha = 0.52f,
    )

    // Lens-flare arcs, like light caught around the rim of a black optical prism.
    val flareX = w * 0.76f
    val flareY = h * 0.28f
    for (k in 0 until 5) {
        val radius = u * (0.115f + k * 0.072f)
        val start = 24f * sin(a + k * 0.7f) + k * 37f
        drawArc(
            color = style.highlight.copy(alpha = (0.22f - k * 0.024f).coerceAtLeast(0.06f)),
            startAngle = start,
            sweepAngle = 68f + k * 22f,
            useCenter = false,
            topLeft = Offset(flareX - radius, flareY - radius),
            size = Size(radius * 2f, radius * 2f),
            style = Stroke(width = max(1f, (1.6f - k * 0.16f).dp.toPx())),
            blendMode = BlendMode.Screen,
        )
    }
    drawArc(
        color = style.accent.copy(alpha = 0.20f),
        startAngle = 40f * sin(a + 0.6f) - 90f,
        sweepAngle = 135f,
        useCenter = false,
        topLeft = Offset(flareX - u * 0.34f, flareY - u * 0.34f),
        size = Size(u * 0.68f, u * 0.68f),
        style = Stroke(width = 1.3.dp.toPx()),
        blendMode = BlendMode.Screen,
    )

    drawPrism(
        path = paths.shapes[0],
        cx = w * 0.74f,
        cy = h * (0.36f + 0.015f * sin(a + 0.2f)),
        radius = u * 0.205f,
        rotation = 16f + 6f * sin(a + 0.3f),
        style = style,
    )
    drawPrism(
        path = paths.shapes[1],
        cx = w * 0.26f,
        cy = h * (0.70f + 0.014f * cos(a + 0.8f)),
        radius = u * 0.135f,
        rotation = -22f + 8f * sin(a + 1.5f),
        style = style,
    )

    drawGlassOrbs(orbs, a, w, h, u, listOf(style.ribbonC, style.highlight, style.ribbonA, style.accent), style.highlight)
    drawDust(specks, a, w, h, u, listOf(style.highlight, style.accent, style.ribbonB))
}

private fun DrawScope.drawRuby(
    style: AmbientStyle,
    a: Float,
    t: Float,
    w: Float,
    h: Float,
    u: Float,
    specks: List<Speck>,
    orbs: List<GlassOrb>,
    paths: AmbientPaths,
) {
    drawGlow(
        center = Offset(w * (0.74f + 0.07f * cos(a + 0.2f)), h * (0.30f + 0.07f * sin(a + 0.2f))),
        radius = w * 0.54f,
        color = style.glowA,
        alpha = 0.46f,
    )
    drawGlow(
        center = Offset(w * (0.22f + 0.08f * sin(a + 1.3f)), h * (0.64f + 0.07f * cos(a + 0.3f))),
        radius = w * 0.50f,
        color = style.glowB,
        alpha = 0.36f,
    )
    drawGlow(
        center = Offset(w * (0.52f + 0.07f * sin(a + 2.2f)), h * (0.16f + 0.05f * cos(a + 0.4f))),
        radius = w * 0.38f,
        color = style.glowC,
        alpha = 0.36f,
    )

    drawRibbon(
        band = paths.bands[0],
        core = paths.cores[0],
        w = w,
        h = h,
        baseY = 0.50f,
        amplitude = 0.110f,
        thickness = 0.23f,
        frequency = 1.10f,
        phase = a + 0.3f,
        tilt = -20f,
        colors =
            listOf(
                style.ribbonA.copy(alpha = 0.42f),
                style.ribbonB.copy(alpha = 0.31f),
                style.ribbonC.copy(alpha = 0.18f),
            ),
        edge = style.highlight,
        edgeAlpha = 0.40f,
    )
    drawRibbon(
        band = paths.bands[1],
        core = paths.cores[1],
        w = w,
        h = h,
        baseY = 0.38f,
        amplitude = 0.090f,
        thickness = 0.15f,
        frequency = 1.35f,
        phase = -a + 1.7f,
        tilt = 17f,
        colors =
            listOf(
                style.ribbonC.copy(alpha = 0.26f),
                style.ribbonA.copy(alpha = 0.34f),
                style.ribbonB.copy(alpha = 0.20f),
            ),
        edge = style.highlight,
        edgeAlpha = 0.36f,
    )
    drawRibbon(
        band = paths.bands[2],
        core = paths.cores[2],
        w = w,
        h = h,
        baseY = 0.68f,
        amplitude = 0.075f,
        thickness = 0.050f,
        frequency = 1.80f,
        phase = a * 2f + 0.9f,
        tilt = -10f,
        colors =
            listOf(
                style.accent.copy(alpha = 0.24f),
                style.ribbonA.copy(alpha = 0.24f),
                style.accent.copy(alpha = 0.15f),
            ),
        edge = style.accent,
        edgeAlpha = 0.54f,
    )
    drawRibbon(
        band = paths.bands[3],
        core = paths.cores[3],
        w = w,
        h = h,
        baseY = 0.58f,
        amplitude = 0.085f,
        thickness = 0.11f,
        frequency = 0.85f,
        phase = -a * 2f + 0.4f,
        tilt = -34f,
        colors =
            listOf(
                style.glowC.copy(alpha = 0.26f),
                style.ribbonB.copy(alpha = 0.24f),
                style.ribbonC.copy(alpha = 0.15f),
            ),
        edge = style.highlight,
        edgeAlpha = 0.32f,
    )

    drawGlassOrbs(orbs, a, w, h, u, listOf(style.ribbonA, style.ribbonB, style.accent, style.highlight), style.highlight)
    drawDust(specks, a, w, h, u, listOf(style.accent, style.ribbonC, style.highlight), t = t, rise = true)
}

private fun DrawScope.drawBronze(
    style: AmbientStyle,
    a: Float,
    w: Float,
    h: Float,
    u: Float,
    specks: List<Speck>,
    orbs: List<GlassOrb>,
    paths: AmbientPaths,
) {
    drawGlow(
        center = Offset(w * (0.28f + 0.07f * sin(a + 0.2f)), h * (0.30f + 0.07f * cos(a + 0.4f))),
        radius = w * 0.52f,
        color = style.glowA,
        alpha = 0.42f,
    )
    drawGlow(
        center = Offset(w * (0.76f + 0.07f * cos(a + 1.1f)), h * (0.68f + 0.07f * sin(a + 0.2f))),
        radius = w * 0.52f,
        color = style.glowB,
        alpha = 0.38f,
    )
    drawGlow(
        center = Offset(w * (0.55f + 0.06f * sin(a + 2.0f)), h * (0.45f + 0.05f * cos(a + 1.0f))),
        radius = w * 0.38f,
        color = style.glowC,
        alpha = 0.28f,
    )

    drawRibbon(
        band = paths.bands[0],
        core = paths.cores[0],
        w = w,
        h = h,
        baseY = 0.60f,
        amplitude = 0.090f,
        thickness = 0.14f,
        frequency = 0.95f,
        phase = -a + 1.2f,
        tilt = -8f,
        colors =
            listOf(
                style.ribbonC.copy(alpha = 0.30f),
                style.ribbonA.copy(alpha = 0.26f),
                style.ribbonB.copy(alpha = 0.16f),
            ),
        edge = style.accent,
        edgeAlpha = 0.32f,
    )
    drawRibbon(
        band = paths.bands[1],
        core = paths.cores[1],
        w = w,
        h = h,
        baseY = 0.78f,
        amplitude = 0.060f,
        thickness = 0.060f,
        frequency = 1.50f,
        phase = a * 2f + 0.6f,
        tilt = 10f,
        colors =
            listOf(
                style.accent.copy(alpha = 0.22f),
                style.ribbonB.copy(alpha = 0.24f),
                style.ribbonA.copy(alpha = 0.16f),
            ),
        edge = style.accent,
        edgeAlpha = 0.42f,
    )

    // Nested topographic contours: warm liquid amber lines rather than flat fog.
    val centerX = w * (0.67f + 0.020f * sin(a + 0.4f))
    val centerY = h * (0.38f + 0.015f * cos(a + 0.7f))
    for (k in 0 until 6) {
        val rx = u * (0.115f + k * 0.072f)
        val ry = rx * 0.66f
        val contourPhase = (if (k % 2 == 0) a else -a) + k * 0.55f
        drawContour(
            path = paths.shapes[k],
            center = Offset(centerX, centerY),
            rx = rx,
            ry = ry,
            wobble = 0.085f,
            lobes = 4,
            phase = contourPhase,
            strokeColor = if (k % 2 == 0) style.ribbonA else style.ribbonB,
            strokeAlpha = (0.52f - k * 0.055f).coerceAtLeast(0.14f),
            strokeWidth = max(1f, (1.9f - k * 0.17f).dp.toPx()),
            fillColor = if (k == 0) style.ribbonA.copy(alpha = 0.10f) else null,
        )
    }

    drawGlassOrbs(orbs, a, w, h, u, listOf(style.accent, style.ribbonB, style.ribbonA, style.highlight), style.highlight)
    drawDust(specks, a, w, h, u, listOf(style.accent, style.highlight, style.ribbonB))
}

private fun DrawScope.drawFestive(
    style: AmbientStyle,
    a: Float,
    t: Float,
    w: Float,
    h: Float,
    u: Float,
    specks: List<Speck>,
    orbs: List<GlassOrb>,
    paths: AmbientPaths,
) {
    drawGlow(
        center = Offset(w * (0.22f + 0.07f * sin(a + 0.2f)), h * (0.30f + 0.06f * cos(a + 0.2f))),
        radius = w * 0.54f,
        color = style.glowA,
        alpha = 0.44f,
    )
    drawGlow(
        center = Offset(w * (0.78f + 0.07f * cos(a + 1.1f)), h * (0.70f + 0.06f * sin(a + 0.3f))),
        radius = w * 0.46f,
        color = style.glowB,
        alpha = 0.34f,
    )
    drawGlow(
        center = Offset(w * (0.64f + 0.08f * sin(a + 2.0f)), h * (0.20f + 0.05f * cos(a + 1.0f))),
        radius = w * 0.40f,
        color = style.glowC,
        alpha = 0.32f,
    )

    drawCurtain(
        band = paths.bands[0],
        core = paths.cores[0],
        w = w,
        h = h,
        xBase = 0.18f,
        width = 0.20f,
        phase = a + 0.2f,
        sway = 0.075f,
        tilt = -3f,
        colors =
            listOf(
                style.ribbonA.copy(alpha = 0.28f),
                style.ribbonA.copy(alpha = 0.22f),
                style.glowA.copy(alpha = 0.09f),
            ),
        edge = style.highlight,
        edgeAlpha = 0.24f,
    )
    drawCurtain(
        band = paths.bands[1],
        core = paths.cores[1],
        w = w,
        h = h,
        xBase = 0.48f,
        width = 0.24f,
        phase = -a + 1.4f,
        sway = 0.085f,
        tilt = 2f,
        colors =
            listOf(
                style.ribbonA.copy(alpha = 0.24f),
                style.glowA.copy(alpha = 0.22f),
                style.ribbonA.copy(alpha = 0.09f),
            ),
        edge = style.accent,
        edgeAlpha = 0.22f,
    )
    drawCurtain(
        band = paths.bands[2],
        core = paths.cores[2],
        w = w,
        h = h,
        xBase = 0.80f,
        width = 0.18f,
        phase = a + 2.5f,
        sway = 0.070f,
        tilt = -1f,
        colors =
            listOf(
                style.ribbonA.copy(alpha = 0.26f),
                style.ribbonA.copy(alpha = 0.19f),
                style.glowA.copy(alpha = 0.08f),
            ),
        edge = style.highlight,
        edgeAlpha = 0.22f,
    )

    // Brass and holly threads tie the evergreen curtains to the Christmas palette.
    drawRibbon(
        band = paths.bands[3],
        core = paths.cores[3],
        w = w,
        h = h,
        baseY = 0.36f,
        amplitude = 0.070f,
        thickness = 0.045f,
        frequency = 1.25f,
        phase = a * 2f + 0.5f,
        tilt = -10f,
        colors =
            listOf(
                style.ribbonB.copy(alpha = 0.32f),
                style.accent.copy(alpha = 0.20f),
                style.ribbonB.copy(alpha = 0.16f),
            ),
        edge = style.accent,
        edgeAlpha = 0.46f,
    )
    drawRibbon(
        band = paths.bands[0],
        core = paths.cores[0],
        w = w,
        h = h,
        baseY = 0.68f,
        amplitude = 0.080f,
        thickness = 0.040f,
        frequency = 1.10f,
        phase = -a * 2f + 1.1f,
        tilt = 8f,
        colors =
            listOf(
                style.ribbonC.copy(alpha = 0.28f),
                style.ribbonB.copy(alpha = 0.20f),
                style.ribbonC.copy(alpha = 0.14f),
            ),
        edge = style.accent,
        edgeAlpha = 0.36f,
    )

    drawGlassOrbs(
        orbs,
        a,
        w,
        h,
        u,
        listOf(style.accent, style.ribbonB, style.ribbonC, style.ribbonA),
        style.highlight,
    )

    // A handful of larger baubles hanging on brass threads: the one motif that says Christmas
    // from across the room, and a strong curved shape for the glass lens to distort.
    val ornamentX = floatArrayOf(0.16f, 0.41f, 0.66f, 0.87f)
    val ornamentY = floatArrayOf(0.29f, 0.44f, 0.24f, 0.54f)
    val ornamentR = floatArrayOf(0.052f, 0.066f, 0.044f, 0.058f)
    val ornamentTint =
        listOf(
            style.accent,
            style.ribbonC,
            style.ribbonA,
            style.ribbonB,
        )
    for (i in ornamentX.indices) {
        val topX = w * ornamentX[i]
        val sway = 0.012f * w * sin(a + i * 1.15f)
        val cx = topX + sway
        val cy = h * (ornamentY[i] + 0.008f * sin(a + i * 0.9f))
        val r = u * ornamentR[i]
        drawGlow(Offset(cx, cy), radius = r * 4.2f, color = ornamentTint[i], alpha = 0.20f)
        drawLine(
            color = style.ribbonB.copy(alpha = 0.40f),
            start = Offset(topX, 0f),
            end = Offset(cx, cy - r * 1.10f),
            strokeWidth = 1.4.dp.toPx(),
            blendMode = BlendMode.Screen,
        )
        drawLine(
            color = style.accent.copy(alpha = 0.85f),
            start = Offset(cx - r * 0.26f, cy - r * 1.10f),
            end = Offset(cx + r * 0.26f, cy - r * 1.10f),
            strokeWidth = max(2f, r * 0.22f),
            cap = StrokeCap.Round,
            blendMode = BlendMode.Screen,
        )
        drawLine(
            color = style.accent.copy(alpha = 0.70f),
            start = Offset(cx, cy - r * 1.24f),
            end = Offset(cx, cy - r * 1.02f),
            strokeWidth = max(1.5f, r * 0.12f),
            cap = StrokeCap.Round,
            blendMode = BlendMode.Screen,
        )
        drawGlassOrb(
            cx = cx,
            cy = cy,
            r = r,
            color = ornamentTint[i],
            alpha = 1f,
            highlight = style.highlight,
        )
    }

    drawDust(specks, a, w, h, u, listOf(style.highlight, style.accent, style.ribbonA), t = t, fall = true)
}

private fun DrawScope.drawGlow(
    center: Offset,
    radius: Float,
    color: Color,
    alpha: Float,
) {
    if (radius <= 0f || alpha <= 0f) return
    drawCircle(
        brush =
            Brush.radialGradient(
                0f to color.copy(alpha = alpha),
                0.44f to color.copy(alpha = alpha * 0.42f),
                0.78f to color.copy(alpha = alpha * 0.10f),
                1f to Color.Transparent,
                center = center,
                radius = radius,
            ),
        radius = radius,
        center = center,
        blendMode = BlendMode.Screen,
    )
}

private fun DrawScope.drawRibbon(
    band: Path,
    core: Path,
    w: Float,
    h: Float,
    baseY: Float,
    amplitude: Float,
    thickness: Float,
    frequency: Float,
    phase: Float,
    tilt: Float,
    colors: List<Color>,
    edge: Color,
    edgeAlpha: Float,
) {
    val xStart = -0.35f * w
    val xEnd = 1.35f * w
    val steps = 34
    band.rewind()
    core.rewind()
    for (i in 0..steps) {
        val f = i / steps.toFloat()
        val x = xStart + (xEnd - xStart) * f
        val xn = x / w
        val yc = ribbonCenter(xn, h, baseY, amplitude, frequency, phase)
        val half = ribbonHalf(xn, h, thickness, frequency, phase)
        if (i == 0) {
            band.moveTo(x, yc - half)
            core.moveTo(x, yc)
        } else {
            band.lineTo(x, yc - half)
            core.lineTo(x, yc)
        }
    }
    for (i in steps downTo 0) {
        val f = i / steps.toFloat()
        val x = xStart + (xEnd - xStart) * f
        val xn = x / w
        val yc = ribbonCenter(xn, h, baseY, amplitude, frequency, phase)
        val half = ribbonHalf(xn, h, thickness, frequency, phase)
        band.lineTo(x, yc + half)
    }
    band.close()

    val fillColors =
        arrayOf(
            0f to Color.Transparent,
            0.10f to colors[0].copy(alpha = colors[0].alpha * 0.55f),
            0.32f to colors[1],
            0.52f to colors[2],
            0.72f to colors[1].copy(alpha = colors[1].alpha * 0.7f),
            0.90f to colors[0].copy(alpha = colors[0].alpha * 0.3f),
            1f to Color.Transparent,
        )
    val coreColors =
        arrayOf(
            0f to Color.Transparent,
            0.20f to edge.copy(alpha = edgeAlpha * 0.30f),
            0.50f to edge.copy(alpha = edgeAlpha),
            0.80f to edge.copy(alpha = edgeAlpha * 0.30f),
            1f to Color.Transparent,
        )

    withTransform({ rotate(tilt, Offset(w * 0.5f, h * baseY)) }) {
        drawPath(
            path = band,
            brush = Brush.horizontalGradient(*fillColors, startX = xStart, endX = xEnd),
            blendMode = BlendMode.Screen,
        )
        drawPath(
            path = band,
            color = edge.copy(alpha = edgeAlpha * 0.75f),
            style = Stroke(width = 1.2.dp.toPx()),
            blendMode = BlendMode.Screen,
        )
        drawPath(
            path = core,
            brush = Brush.horizontalGradient(*coreColors, startX = xStart, endX = xEnd),
            style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round),
            blendMode = BlendMode.Plus,
        )
    }
}

private fun ribbonCenter(
    xn: Float,
    h: Float,
    baseY: Float,
    amplitude: Float,
    frequency: Float,
    phase: Float,
): Float =
    h * baseY +
        sin(xn * frequency * TAU + phase) * h * amplitude +
        sin(xn * frequency * TAU * 2.15f + phase * 2f + 0.8f) * h * amplitude * 0.22f

private fun ribbonHalf(
    xn: Float,
    h: Float,
    thickness: Float,
    frequency: Float,
    phase: Float,
): Float =
    h * thickness * 0.5f *
        (0.55f + 0.45f * sin(xn * frequency * TAU * 0.61f - phase + 1.3f))

private fun DrawScope.drawCurtain(
    band: Path,
    core: Path,
    w: Float,
    h: Float,
    xBase: Float,
    width: Float,
    phase: Float,
    sway: Float,
    tilt: Float,
    colors: List<Color>,
    edge: Color,
    edgeAlpha: Float,
) {
    val yStart = -0.15f * h
    val yEnd = 1.15f * h
    val steps = 32
    val halfW = w * width * 0.5f
    fun centerX(yn: Float): Float =
        w * xBase +
            sin(yn * TAU * 1.25f + phase) * w * sway +
            sin(yn * TAU * 2.30f + phase * 2f + 0.6f) * w * sway * 0.32f

    fun halfWidth(yn: Float): Float =
        halfW * (0.48f + 0.52f * (0.5f + 0.5f * sin(yn * TAU * 0.90f - phase + 1.1f)))

    band.rewind()
    core.rewind()
    for (i in 0..steps) {
        val f = i / steps.toFloat()
        val yn = f // normalized to 0..1, y coordinate scaled below
        val y = yStart + (yEnd - yStart) * f
        val cx = centerX(yn)
        val half = halfWidth(yn)
        if (i == 0) {
            band.moveTo(cx - half, y)
            core.moveTo(cx, y)
        } else {
            band.lineTo(cx - half, y)
            core.lineTo(cx, y)
        }
    }
    for (i in steps downTo 0) {
        val f = i / steps.toFloat()
        val y = yStart + (yEnd - yStart) * f
        val cx = centerX(f)
        val half = halfWidth(f)
        band.lineTo(cx + half, y)
    }
    band.close()

    val fillColors =
        arrayOf(
            0f to Color.Transparent,
            0.08f to colors[0],
            0.42f to colors[1],
            0.78f to colors[2],
            1f to Color.Transparent,
        )
    val coreColors =
        arrayOf(
            0f to Color.Transparent,
            0.10f to edge.copy(alpha = edgeAlpha * 0.35f),
            0.34f to edge.copy(alpha = edgeAlpha),
            0.72f to edge.copy(alpha = edgeAlpha * 0.25f),
            1f to Color.Transparent,
        )

    val softColors =
        arrayOf(
            0f to Color.Transparent,
            0.10f to colors[0].copy(alpha = colors[0].alpha * 0.42f),
            0.40f to colors[1].copy(alpha = colors[1].alpha * 0.42f),
            0.76f to colors[2].copy(alpha = colors[2].alpha * 0.42f),
            1f to Color.Transparent,
        )

    withTransform({ rotate(tilt, Offset(w * xBase, h * 0.5f)) }) {
        // A broad soft pass behind the crisp band feathers the curtain so it reads as light in
        // the air, not a flat paper strip, while keeping the thin highlight the lens bends.
        drawPath(
            path = core,
            brush = Brush.verticalGradient(*softColors, startY = yStart, endY = yEnd),
            style = Stroke(width = halfW * 2.35f, cap = StrokeCap.Round),
            blendMode = BlendMode.Screen,
        )
        drawPath(
            path = band,
            brush = Brush.verticalGradient(*fillColors, startY = yStart, endY = yEnd),
            blendMode = BlendMode.Screen,
        )
        drawPath(
            path = band,
            color = edge.copy(alpha = edgeAlpha * 0.38f),
            style = Stroke(width = 1.0.dp.toPx()),
            blendMode = BlendMode.Screen,
        )
        drawPath(
            path = core,
            brush = Brush.verticalGradient(*coreColors, startY = yStart, endY = yEnd),
            style = Stroke(width = 1.3.dp.toPx(), cap = StrokeCap.Round),
            blendMode = BlendMode.Plus,
        )
    }
}

private fun DrawScope.drawBeam(
    w: Float,
    h: Float,
    baseY: Float,
    thickness: Float,
    tilt: Float,
    colors: List<Color>,
    edge: Color,
    edgeAlpha: Float,
) {
    val xStart = -0.35f * w
    val xEnd = 1.35f * w
    val top = h * baseY - h * thickness * 0.5f
    val height = h * thickness
    val fillColors =
        arrayOf(
            0f to Color.Transparent,
            0.16f to colors[0].copy(alpha = colors[0].alpha * 0.65f),
            0.48f to colors[1],
            0.70f to colors[2],
            0.88f to colors[0].copy(alpha = colors[0].alpha * 0.35f),
            1f to Color.Transparent,
        )
    val edgeColors =
        arrayOf(
            0f to Color.Transparent,
            0.30f to edge.copy(alpha = edgeAlpha * 0.35f),
            0.52f to edge.copy(alpha = edgeAlpha),
            0.80f to edge.copy(alpha = edgeAlpha * 0.3f),
            1f to Color.Transparent,
        )
    withTransform({ rotate(tilt, Offset(w * 0.5f, h * baseY)) }) {
        drawRect(
            brush = Brush.horizontalGradient(*fillColors, startX = xStart, endX = xEnd),
            topLeft = Offset(xStart, top),
            size = Size(xEnd - xStart, height),
            blendMode = BlendMode.Screen,
        )
        val edgeWidth = max(1f, 1.3.dp.toPx())
        drawRect(
            brush = Brush.horizontalGradient(*edgeColors, startX = xStart, endX = xEnd),
            topLeft = Offset(xStart, top),
            size = Size(xEnd - xStart, edgeWidth),
            blendMode = BlendMode.Screen,
        )
        drawRect(
            brush = Brush.horizontalGradient(*edgeColors, startX = xStart, endX = xEnd),
            topLeft = Offset(xStart, top + height - edgeWidth),
            size = Size(xEnd - xStart, edgeWidth),
            blendMode = BlendMode.Screen,
        )
    }
}

private fun DrawScope.drawElectricGrid(
    style: AmbientStyle,
    t: Float,
    w: Float,
    h: Float,
) {
    val spacing = w * 0.145f
    val shift = t * spacing
    withTransform({ rotate(-26f, Offset(w * 0.5f, h * 0.5f)) }) {
        var x = -w * 0.8f + shift
        while (x < w * 1.8f) {
            drawLine(
                color = style.ribbonB.copy(alpha = 0.11f),
                start = Offset(x, -h * 0.5f),
                end = Offset(x, h * 1.5f),
                strokeWidth = 1.0.dp.toPx(),
                blendMode = BlendMode.Screen,
            )
            x += spacing
        }
    }
    withTransform({ rotate(26f, Offset(w * 0.5f, h * 0.5f)) }) {
        var x = -w * 0.8f + (spacing - shift)
        while (x < w * 1.8f) {
            drawLine(
                color = style.ribbonC.copy(alpha = 0.065f),
                start = Offset(x, -h * 0.5f),
                end = Offset(x, h * 1.5f),
                strokeWidth = 1.0.dp.toPx(),
                blendMode = BlendMode.Screen,
            )
            x += spacing
        }
    }
}

private fun DrawScope.drawShard(
    path: Path,
    cx: Float,
    cy: Float,
    rx: Float,
    ry: Float,
    rotation: Float,
    colors: List<Color>,
    edge: Color,
    fillAlpha: Float,
    edgeAlpha: Float,
) {
    withTransform({ rotate(rotation, Offset(cx, cy)) }) {
        path.rewind()
        path.moveTo(cx, cy - ry)
        path.lineTo(cx + rx, cy - ry * 0.10f)
        path.lineTo(cx, cy + ry)
        path.lineTo(cx - rx, cy + ry * 0.15f)
        path.close()
        drawPath(
            path = path,
            brush =
                Brush.linearGradient(
                    0f to colors[0].copy(alpha = (colors[0].alpha * fillAlpha).coerceIn(0f, 1f)),
                    0.48f to colors[1].copy(alpha = (colors[1].alpha * fillAlpha).coerceIn(0f, 1f)),
                    1f to colors[2].copy(alpha = (colors[2].alpha * fillAlpha * 0.6f).coerceIn(0f, 1f)),
                    start = Offset(cx - rx, cy - ry),
                    end = Offset(cx + rx, cy + ry),
                ),
            blendMode = BlendMode.Screen,
        )
        drawLine(
            color = edge,
            start = Offset(cx, cy - ry),
            end = Offset(cx + rx * 0.12f, cy + ry),
            alpha = 0.18f,
            strokeWidth = 1.0.dp.toPx(),
            blendMode = BlendMode.Screen,
        )
        drawPath(
            path = path,
            color = edge.copy(alpha = edgeAlpha),
            style = Stroke(width = 1.4.dp.toPx()),
            blendMode = BlendMode.Screen,
        )
    }
}

private fun DrawScope.drawPrism(
    path: Path,
    cx: Float,
    cy: Float,
    radius: Float,
    rotation: Float,
    style: AmbientStyle,
) {
    withTransform({ rotate(rotation, Offset(cx, cy)) }) {
        path.rewind()
        path.moveTo(cx, cy - radius)
        path.lineTo(cx + radius * 0.95f, cy + radius * 0.72f)
        path.lineTo(cx - radius * 0.95f, cy + radius * 0.72f)
        path.close()
        drawPath(
            path = path,
            brush =
                Brush.linearGradient(
                    0f to style.highlight.copy(alpha = 0.09f),
                    0.42f to Color(0xFF67E8F9).copy(alpha = 0.12f),
                    0.76f to Color(0xFFF0ABFC).copy(alpha = 0.08f),
                    1f to Color.Transparent,
                    start = Offset(cx - radius, cy - radius),
                    end = Offset(cx + radius, cy + radius),
                ),
            blendMode = BlendMode.Screen,
        )
        val offsetPx = 2.4.dp.toPx()
        withTransform({ translate(left = -offsetPx, top = 0f) }) {
            drawPath(
                path = path,
                color = Color(0xFF67E8F9).copy(alpha = 0.20f),
                style = Stroke(width = 1.6.dp.toPx()),
                blendMode = BlendMode.Screen,
            )
        }
        withTransform({ translate(left = offsetPx, top = 0f) }) {
            drawPath(
                path = path,
                color = Color(0xFFF0ABFC).copy(alpha = 0.18f),
                style = Stroke(width = 1.6.dp.toPx()),
                blendMode = BlendMode.Screen,
            )
        }
        drawPath(
            path = path,
            color = style.highlight.copy(alpha = 0.40f),
            style = Stroke(width = 1.4.dp.toPx()),
            blendMode = BlendMode.Screen,
        )
        drawLine(
            color = style.highlight,
            start = Offset(cx, cy - radius),
            end = Offset(cx + radius * 0.10f, cy + radius * 0.72f),
            alpha = 0.15f,
            strokeWidth = 1.0.dp.toPx(),
            blendMode = BlendMode.Screen,
        )
    }
}

private fun DrawScope.drawContour(
    path: Path,
    center: Offset,
    rx: Float,
    ry: Float,
    wobble: Float,
    lobes: Int,
    phase: Float,
    strokeColor: Color,
    strokeAlpha: Float,
    strokeWidth: Float,
    fillColor: Color?,
) {
    val steps = 64
    path.rewind()
    for (i in 0..steps) {
        val theta = i / steps.toFloat() * TAU
        val mod =
            1f +
                wobble * sin(lobes * theta + phase) +
                wobble * 0.35f * sin((lobes * 2) * theta - phase + 0.7f)
        val x = center.x + cos(theta) * rx * mod
        val y = center.y + sin(theta) * ry * mod
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    if (fillColor != null) {
        drawPath(path = path, color = fillColor, blendMode = BlendMode.Screen)
    }
    drawPath(
        path = path,
        brush =
            Brush.linearGradient(
                0f to strokeColor.copy(alpha = strokeAlpha * 0.35f),
                0.5f to strokeColor.copy(alpha = strokeAlpha),
                1f to strokeColor.copy(alpha = strokeAlpha * 0.35f),
                start = Offset(center.x - rx, center.y - ry),
                end = Offset(center.x + rx, center.y + ry),
            ),
        style = Stroke(width = max(1f, strokeWidth)),
        blendMode = BlendMode.Screen,
    )
}

private fun DrawScope.drawDune(
    path: Path,
    core: Path,
    w: Float,
    h: Float,
    baseY: Float,
    amplitude: Float,
    frequency: Float,
    phase: Float,
    fillColor: Color,
    bottomColor: Color,
    edgeColor: Color,
    edgeAlpha: Float,
) {
    val steps = 38
    val xStart = -0.05f * w
    val xEnd = 1.05f * w
    path.rewind()
    core.rewind()
    for (i in 0..steps) {
        val f = i / steps.toFloat()
        val x = xStart + (xEnd - xStart) * f
        val xn = x / w
        val y =
            h * baseY +
                sin(xn * frequency * TAU + phase) * h * amplitude +
                sin(xn * frequency * TAU * 0.53f - phase + 1.2f) * h * amplitude * 0.40f
        if (i == 0) {
            path.moveTo(x, y)
            core.moveTo(x, y)
        } else {
            path.lineTo(x, y)
            core.lineTo(x, y)
        }
    }
    path.lineTo(xEnd, h * 1.15f)
    path.lineTo(xStart, h * 1.15f)
    path.close()
    drawPath(
        path = path,
        brush =
            Brush.verticalGradient(
                0f to fillColor,
                0.55f to fillColor.copy(alpha = (fillColor.alpha * 0.85f).coerceIn(0f, 1f)),
                1f to bottomColor,
                startY = h * baseY - h * amplitude,
                endY = h * 1.05f,
            ),
    )
    val edgeColors =
        arrayOf(
            0f to Color.Transparent,
            0.22f to edgeColor.copy(alpha = edgeAlpha * 0.45f),
            0.50f to edgeColor.copy(alpha = edgeAlpha),
            0.78f to edgeColor.copy(alpha = edgeAlpha * 0.40f),
            1f to Color.Transparent,
        )
    drawPath(
        path = core,
        brush = Brush.horizontalGradient(*edgeColors, startX = 0f, endX = w),
        style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round),
        blendMode = BlendMode.Screen,
    )
}

private fun DrawScope.drawRipple(
    center: Offset,
    baseRadius: Float,
    progress: Float,
    color: Color,
    highlight: Color,
    alpha: Float,
) {
    val p = progress - floor(progress)
    val fade = (4f * p * (1f - p) * alpha).coerceIn(0f, 1f)
    val r = baseRadius * (0.18f + 0.82f * p)
    drawCircle(
        color = color.copy(alpha = 0.40f * fade),
        radius = r,
        center = center,
        style = Stroke(width = max(1f, (1.7f - 0.5f * p).dp.toPx())),
        blendMode = BlendMode.Screen,
    )
    if (r > 5.dp.toPx()) {
        drawCircle(
            color = highlight.copy(alpha = 0.20f * fade),
            radius = r - 4.dp.toPx(),
            center = center,
            style = Stroke(width = 1.1.dp.toPx()),
            blendMode = BlendMode.Screen,
        )
    }
}

private fun DrawScope.drawGlassOrbs(
    orbs: List<GlassOrb>,
    a: Float,
    w: Float,
    h: Float,
    u: Float,
    tints: List<Color>,
    highlight: Color,
) {
    for (orb in orbs) {
        val x = w * (orb.x + 0.024f * sin(a * orb.orbitSpeed + orb.phase))
        val y = h * (orb.y + 0.032f * cos(a * orb.orbitSpeed + orb.phase * 1.3f))
        val r = u * orb.radius * (1f + 0.09f * sin(a * orb.orbitSpeed + orb.phase * 0.8f))
        drawGlassOrb(
            cx = x,
            cy = y,
            r = r,
            color = tints[orb.tint % tints.size],
            alpha = orb.alpha,
            highlight = highlight,
        )
    }
}

private fun DrawScope.drawGlassOrb(
    cx: Float,
    cy: Float,
    r: Float,
    color: Color,
    alpha: Float,
    highlight: Color,
) {
    if (r <= 0f) return
    drawCircle(
        brush =
            Brush.radialGradient(
                0f to color.copy(alpha = 0.24f * alpha),
                0.70f to color.copy(alpha = 0.08f * alpha),
                1f to color.copy(alpha = 0.20f * alpha),
                center = Offset(cx - r * 0.25f, cy - r * 0.28f),
                radius = r * 1.35f,
            ),
        radius = r,
        center = Offset(cx, cy),
        blendMode = BlendMode.Screen,
    )
    drawCircle(
        color = color.copy(alpha = 0.30f * alpha),
        radius = r,
        center = Offset(cx, cy),
        style = Stroke(width = max(1f, r * 0.045f)),
        blendMode = BlendMode.Screen,
    )
    drawArc(
        color = highlight.copy(alpha = 0.70f * alpha),
        startAngle = 202f,
        sweepAngle = 62f,
        useCenter = false,
        topLeft = Offset(cx - r * 0.80f, cy - r * 0.80f),
        size = Size(r * 1.60f, r * 1.60f),
        style = Stroke(width = max(1.2f, r * 0.07f), cap = StrokeCap.Round),
        blendMode = BlendMode.Screen,
    )
    drawArc(
        color = color.copy(alpha = 0.48f * alpha),
        startAngle = 24f,
        sweepAngle = 56f,
        useCenter = false,
        topLeft = Offset(cx - r * 0.72f, cy - r * 0.72f),
        size = Size(r * 1.44f, r * 1.44f),
        style = Stroke(width = max(1f, r * 0.05f), cap = StrokeCap.Round),
        blendMode = BlendMode.Screen,
    )
    drawCircle(
        color = highlight.copy(alpha = 0.78f * alpha),
        radius = max(1f, r * 0.07f),
        center = Offset(cx - r * 0.44f, cy - r * 0.48f),
        blendMode = BlendMode.Screen,
    )
}

private fun DrawScope.drawDust(
    specks: List<Speck>,
    a: Float,
    w: Float,
    h: Float,
    u: Float,
    tints: List<Color>,
    t: Float = 0f,
    fall: Boolean = false,
    rise: Boolean = false,
) {
    for (speck in specks) {
        val tint = tints[speck.tint % tints.size]
        val x = w * (speck.x + 0.022f * speck.drift * sin(a + speck.phase))
        val twinkle = 0.30f + 0.70f * (0.5f + 0.5f * sin(a * speck.twinkleSpeed + speck.phase * 2f))
        val yNorm: Float
        val fade: Float
        if (fall || rise) {
            val raw = if (fall) speck.y + t * speck.twinkleSpeed else speck.y - t * speck.twinkleSpeed
            yNorm = raw - floor(raw)
            fade = sin(PI.toFloat() * yNorm).coerceIn(0f, 1f)
        } else {
            yNorm = speck.y + 0.020f * speck.drift * cos(a + speck.phase + 1.1f)
            fade = 1f
        }
        val alpha = (speck.alpha * twinkle * fade).coerceIn(0f, 1f)
        if (alpha <= 0.01f) continue
        drawCircle(
            color = tint.copy(alpha = alpha),
            radius = max(1f, u * speck.radius),
            center = Offset(x, h * yNorm),
            blendMode = BlendMode.Screen,
        )
    }
}

private fun DrawScope.drawLightSweep(
    style: AmbientStyle,
    t: Float,
    w: Float,
    h: Float,
) {
    val band = w * 0.24f
    val sweepT = (t + 0.12f) - floor(t + 0.12f)
    val x = -band + sweepT * (w + band * 2f)
    val sweepColors =
        arrayOf(
            0f to Color.Transparent,
            0.45f to style.highlight.copy(alpha = 0.055f),
            0.55f to style.accent.copy(alpha = 0.030f),
            1f to Color.Transparent,
        )
    withTransform({ rotate(-21f, Offset(w * 0.5f, h * 0.5f)) }) {
        drawRect(
            brush = Brush.horizontalGradient(*sweepColors, startX = x, endX = x + band),
            topLeft = Offset(x, -h * 0.5f),
            size = Size(band, h * 2f),
            blendMode = BlendMode.Screen,
        )
    }
}

private fun DrawScope.drawVignette(
    w: Float,
    h: Float,
) {
    // One radial pass to the corners: darkens the corners and side edges while the base gradient
    // already holds the top and bottom deep. Three stacked full-screen passes cost two extra
    // layers of overdraw on every frame for a difference the eye cannot pick out.
    drawRect(
        brush =
            Brush.radialGradient(
                0f to Color.Transparent,
                0.52f to Color.Transparent,
                0.80f to Color.Black.copy(alpha = 0.18f),
                1f to Color.Black.copy(alpha = 0.42f),
                center = Offset(w * 0.5f, h * 0.5f),
                radius = 0.5f * sqrt(w * w + h * h),
            ),
    )
}
