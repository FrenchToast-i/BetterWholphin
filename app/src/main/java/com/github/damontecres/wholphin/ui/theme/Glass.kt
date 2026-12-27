package com.github.damontecres.wholphin.ui.theme

import android.os.Build
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme as M3MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Shapes
import com.kashif_e.backdrop.Backdrop
import com.kashif_e.backdrop.drawBackdrop
import com.kashif_e.backdrop.effects.blur
import com.kashif_e.backdrop.effects.vibrancy
import com.kashif_e.backdrop.highlight.Highlight
import com.kashif_e.backdrop.highlight.HighlightStyle
import com.kashif_e.backdrop.shadow.Shadow

/**
 * Whether the Liquid Glass interface is active.
 *
 * Provided once near the root of the app so every screen can opt into the glass look
 * without threading the preference through each composable.
 */
val LocalLiquidGlass = compositionLocalOf { false }

/**
 * The layer that glass surfaces sample from.
 *
 * A `null` backdrop means there is nothing to refract, so glass surfaces fall back to a
 * translucent tint. This happens on Android < 12 (no real-time blur) and for content that is
 * rendered outside the main shell, such as dialogs.
 */
val LocalGlassBackdrop = compositionLocalOf<Backdrop?> { null }

/**
 * Whether the artwork behind the glass is itself bright.
 *
 * A clear pane carries white labels over a dark frame and disappears into a white one: the
 * material is the artwork, so the artwork decides whether type holds. Panes that carry copy
 * read this and take on a light smoke when the palette behind them is pale, which is the same
 * adjustment iOS makes between the clear and tinted variants of its materials.
 */
val LocalBackdropLight = compositionLocalOf { false }

/**
 * Mean luminance of the artwork behind the glass, 0–1. Zero means the frame is unknown or dark.
 *
 * Glass is transparent by design, which makes white type a bet on whatever happens to be behind
 * it. A boolean "pale" flag answers only the extreme case and leaves the middle unaddressed: a
 * mid-grey frame with detail in it passes for dark, takes no smoke, and the small copy on the
 * pane sits at the edge of legibility. The material therefore ramps its smoke with this number
 * instead of switching it on at a threshold.
 */
val LocalBackdropLuminance = compositionLocalOf { 0f }

/**
 * The shape scale for glass mode.
 *
 * Material's TV scale is nearly square: a focused settings row is a hard-edged block, and the
 * default `Surface` radius is small enough to read as a rectangle. Glass has no sharp corners, so
 * the whole scale is restated around the material's radii. Components that set their own shape
 * (panels, cards, pills) are unaffected; this is what catches the ones that do not.
 */
val GlassShapes =
    Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(16.dp),
        large = RoundedCornerShape(24.dp),
        extraLarge = RoundedCornerShape(30.dp),
    )

/**
 * Draws this element as a pane of liquid glass over the backdrop captured by
 * [LocalGlassBackdrop].
 *
 * The material is the same optical chain as the bar capsules (`liquidGlassMaterial`, ArchiveTune's
 * Liquid Glass bar material), in the library's documented order:
 *  1. `vibrancy` pushes the colours of whatever is behind the pane,
 *  2. `blur` takes the pixel noise off the artwork while keeping it crisp,
 *  3. the shared `clearLens` bends that image along the rim with depth pull and chromatic
 *     dispersion (a prism fringe in the bend band), which is what makes the pane read as a slab
 *     of glass rather than a frosted rectangle,
 *  4. the shared specular `Highlight` lights the rim and the library's `Shadow` lifts the pane
 *     off the artwork.
 *
 * There is no extra colour grading, no gloss ramp, no inner shade and no custom shader: every
 * pane — hero, dialog, card surface, bar capsule — is the same substance under the same lighting
 * model; the only paint this adds is the face (tint, frost, copy scrim).
 *
 * On devices without real-time blur the same call degrades to a translucent pane with the same
 * paint, so the layout still reads as glass instead of turning into a clear window onto the
 * artwork.
 */
@Composable
fun Modifier.glassSurface(
    shape: Shape = GlassTokens.panelShape,
    enabled: Boolean = LocalLiquidGlass.current,
    backdrop: Backdrop? = LocalGlassBackdrop.current,
    tint: Color = Color.Transparent,
    frost: Float = GlassTokens.FROST,
    elevation: Dp = GlassTokens.panelElevation,
    scrim: Float = 0f,
): Modifier {
    if (!enabled) return this

    val luminance = LocalBackdropLuminance.current
    val specular = rememberSukisuSpecularHighlight(-45f)
    // A pane that carries copy takes a smoke only when the frame behind it is pale, and only when
    // the caller has not already smoked it harder: a menu's 52% tint is dark enough for white
    // labels and must not be thinned down to a copy pane's 38%.
    //
    // A pane without copy still gets a light luminance veil, after SimpMusic's `drawGlassVeil`
    // (LiquidGlassContainer.kt, GPL-3.0): the glass darkens gently as the artwork behind it gets
    // brighter, so white labels hold on a bright frame while dark artwork stays completely clear.
    val smoke =
        if (scrim > 0f) {
            GlassTokens.copySmoke(luminance)
        } else {
            0.12f * ((luminance - 0.45f) / 0.35f).coerceIn(0f, 1f)
        }
    val surfaceTint =
        if (smoke > tint.alpha) {
            Color.Black.copy(alpha = smoke)
        } else {
            tint
        }

    if (backdrop == null || !GlassTokens.canBlur) {
        // No backdrop to sample (or no real-time blur): the same paint as the sampled path, just
        // opaque enough to hold labels without any artwork behind it. Clipped to the shape, since
        // a rectangular fill behind a 30dp corner is the one thing that gives a fallback away.
        // Keep a pane that asks for a heavy smoke (the phone dialog's 0.74 over video) at that
        // strength instead of thinning it back to 0.62, which let the picture and the player deck
        // ghost through the playback sheets.
        val fillAlpha =
            if (surfaceTint.alpha > 0.62f) {
                surfaceTint.alpha
            } else {
                (surfaceTint.alpha + 0.22f).coerceAtMost(0.62f)
            }
        val fill = surfaceTint.copy(alpha = fillAlpha)
        val fallback =
            remember(shape, elevation, fill, frost, scrim, specular) {
                Modifier
                    .shadow(elevation = elevation, shape = shape, clip = false)
                    .clip(shape)
                    .drawWithContent {
                        drawGlassFill(fill, frost, scrim)
                        drawContent()
                        // The rim is part of the material, not decoration: without it a dialog
                        // window (which cannot sample a backdrop) was a flat dark rectangle.
                        // Draw the same lit edge the sampled path gets from the specular
                        // Highlight, as a hairline outline following the pane's own shape.
                        val outline = shape.createOutline(size, layoutDirection, this)
                        val rimPaint =
                            Paint().apply {
                                style = PaintingStyle.Stroke
                                strokeWidth = GlassTokens.rimWidth.toPx()
                                shader =
                                    LinearGradientShader(
                                        from = Offset.Zero,
                                        to = Offset(size.width, size.height),
                                        colors =
                                            listOf(
                                                Color.White.copy(alpha = GlassTokens.rimAlpha * GlassTokens.SPECULAR_ALPHA),
                                                Color.White.copy(alpha = 0.07f),
                                            ),
                                    )
                            }
                        drawContext.canvas.drawOutline(outline, rimPaint)
                    }
            }
        return then(fallback)
    }

    // The draw node records its own layer with the optical chain, and callers recompose often
    // (focus, luminance, selection state). Rebuild the modifier only when an optical input
    // actually changes; fresh lambdas on every recomposition would re-record every pane.
    val sampled =
        remember(backdrop, shape, surfaceTint, frost, scrim, elevation, specular) {
            Modifier
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { shape },
                    effects = {
                        // Order matters. Vibrancy before the blur: applied after it just
                        // over-saturates the smear instead of the colours it came from.
                        vibrancy()
                        // One small blur for the whole app, the same 2dp (panelBlur) the capsules
                        // use, so the artwork stays crisp enough for the lens to visibly bend it.
                        blur(GlassTokens.panelBlur.toPx())
                        // The same lens the bar and the selection pill use (clearLens): size-aware,
                        // with depth pull and chromatic dispersion.
                        clearLens(
                            GlassTokens.refractionHeight.toPx(),
                            GlassTokens.refractionAmount.toPx(),
                        )
                    },
                    highlight = { specular.copy(alpha = GlassTokens.SPECULAR_ALPHA) },
                    shadow = {
                        Shadow(
                            radius = elevation,
                            offset = DpOffset(0.dp, elevation / 5),
                            color = Color.Black.copy(alpha = 0.26f),
                        )
                    },
                    onDrawSurface = {},
                ).drawWithContent {
                    // This lives in drawWithContent rather than in `drawBackdrop`'s onDrawSurface
                    // because that callback is not composited above a layer backdrop in
                    // 0.0.1-alpha02: the surface kept its rim, its lens and its blur while every
                    // tint, frost and scrim it was given silently went missing, which is exactly
                    // why panes looked like clear windows over pale artwork.
                    drawGlassFill(surfaceTint, frost, scrim)
                    drawContent()
                }
        }
    return then(sampled)
}

/**
 * The pane's own paint: tint, then frost, then the copy scrim.
 *
 * Shared by the sampled path and the no-backdrop fallback, so both are the same substance rather
 * than two recipes that drift apart. The material supplies the edge, the lens and the light; this
 * supplies only what is laid on the face. It paints *under* the children — drawn after
 * `drawContent()` it would dim every label in the pane.
 */
private fun DrawScope.drawGlassFill(
    tint: Color,
    frost: Float,
    scrim: Float,
) {
    if (tint.alpha > 0f) drawRect(tint)
    if (frost > 0f) drawRect(color = Color.White.copy(alpha = frost))

    // No gloss ramp here: a painted diagonal white mask on the face is the artificial shine
    // the material's own rim is supposed to supply (and it washed out the top-left of every
    // pane and dialog). The face is only tint, frost and the copy scrim.
    //
    // Content scrim. Clear glass over a photograph is a beautiful surface and a terrible
    // background for type, so panels that carry copy darken their lower half and their left edge
    // very slightly. It is a gradient rather than a fill: the top of the pane stays perfectly
    // clear, which is what keeps the material reading as glass instead of smoked plastic.
    if (scrim > 0f) {
        drawRect(
            brush =
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.34f to Color.Transparent,
                    1f to Color.Black.copy(alpha = 0.30f * scrim),
                ),
        )
        drawRect(
            brush =
                Brush.horizontalGradient(
                    0f to Color.Black.copy(alpha = 0.20f * scrim),
                    0.34f to Color.Black.copy(alpha = 0.06f * scrim),
                    0.62f to Color.Transparent,
                ),
        )
    }
}

/**
 * A pane of glass to place behind a group of controls: the same material and lens as
 * [glassSurface], plus the spring entrance.
 */
@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = GlassTokens.panelShape,
    tint: Color = Color.Transparent,
    frost: Float = GlassTokens.FROST,
    elevation: Dp = GlassTokens.panelElevation,
    scrim: Float = 0f,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier =
            modifier
                .glassEnter(fromScale = 0.975f)
                .glassSurface(
                    shape = shape,
                    tint = tint,
                    frost = frost,
                    elevation = elevation,
                    scrim = scrim,
                ),
        content = content,
    )
}

/**
 * The floating chrome: a capsule in the top bar, a sub-navigation strip, the search field, the
 * alphabet rail.
 *
 * ArchiveTune's Liquid Glass navigation-bar material, adapted from its
 * `FloatingNavigationToolbar` / `LiquidGlass.kt` (NatuneGroup/ArchiveTune, GPL-3.0): the same
 * clear 2dp blur, vibrancy, lens with depth pull and dispersion, static white specular rim and
 * 10dp lift as ArchiveTune's own bar. The default silhouette is the rounded square rather than
 * a full pill so the lens has flat faces to bend (see [GlassTokens.barCorner]).
 */
@Composable
fun Modifier.glassCapsule(
    shape: Shape = GlassTokens.barShape,
    enabled: Boolean = LocalLiquidGlass.current,
    backdrop: Backdrop? = LocalLiquidGlassBackdrop.current,
    highlight: (() -> Highlight?)? = null,
): Modifier {
    if (!enabled) return this
    return liquidGlassMaterial(
        backdrop = backdrop,
        shape = shape,
        role = LiquidGlassRole.NavigationBar,
        highlight = highlight,
    )
}

/**
 * ArchiveTune's selection lens (`LiquidGlass.kt`, role `SelectionLens`, NatuneGroup/ArchiveTune,
 * GPL-3.0) with Wholphin tuning: a clear lens with no blur, a base refraction at rest
 * (`selectionLensHeight` 14dp / `selectionLensAmount` 20dp) that deepens with [progress],
 * depthEffect and chromatic aberration, the shared specular rim, and a light dark/light surface
 * tint drawn over the sampled backdrop. Shared by the sub-tab sliding lens and the top bar's
 * selected destination.
 */
@Composable
fun Modifier.glassSelectionLens(
    shape: Shape = GlassTokens.barItemShape,
    progress: () -> Float = { 0f },
    backdrop: Backdrop? = LocalLiquidGlassBackdrop.current,
): Modifier {
    if (!LocalLiquidGlass.current) return this
    val reduced = LocalReduceMotion.current
    val p = { if (reduced) 0f else progress().coerceIn(0f, 1f) }
    val dark = M3MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return liquidGlassMaterial(
        backdrop = backdrop,
        shape = shape,
        role = LiquidGlassRole.SelectionLens,
        progress = p,
        onDrawSurface = {
            val value = p()
            drawRect(
                color = if (dark) Color.Black else Color.White,
                alpha = (if (dark) 0.26f else 0.12f) * (1f - value),
            )
            drawRect(Color.Black.copy(alpha = 0.03f * value))
        },
    )
}

/**
 * The deck behind the playback controls.
 *
 * A floating pane rather than a full-width bar, so the picture keeps its edges and the deck reads
 * as chrome laid over the film. It passes `backdrop = null` for the same reason dialogs do — but
 * here the cause is the video surface: it is composited by the platform, not by Compose, so the
 * sampled layer holds whatever artwork the page behind the player still has, not the film. The
 * tinted fallback is the honest material over video, and the rim and lift still place it.
 */
@Composable
fun Modifier.glassPlayerDeck(
    shape: Shape = GlassTokens.panelShape,
): Modifier =
    glassSurface(
        shape = shape,
        backdrop = null,
        tint = GlassTokens.playerTint,
        scrim = GlassTokens.PLAYER_SCRIM,
        elevation = GlassTokens.islandElevation,
    )

/**
 * The wash palette's crossfade, sampled from the shared clock instead of a per-frame
 * `animateColorAsState`.
 *
 * A focus change retargets three colours; each is interpolated over 1250ms with
 * [FastOutSlowInEasing]. Because the transition is evaluated inside the wash's draw lambda from
 * [BackdropFrameClock.elapsedNanos], palette changes advance at the same ~24fps tick as the drift
 * instead of re-recording the backdrop layer at display rate for 1.25s after every D-pad move.
 * Retargeting mid-flight starts from the colour that is currently displayed, so nothing snaps.
 */
private class GlassWashPalette {
    private var fromPrimary = Color.Transparent
    private var fromSecondary = Color.Transparent
    private var fromTertiary = Color.Transparent
    private var targetPrimary = Color.Transparent
    private var targetSecondary = Color.Transparent
    private var targetTertiary = Color.Transparent
    private var startedAtMs = 0.0
    private var hasPalette = false

    var currentPrimary = Color.Transparent
        private set
    var currentSecondary = Color.Transparent
        private set
    var currentTertiary = Color.Transparent
        private set

    fun update(
        elapsedMs: Double,
        reduced: Boolean,
        primary: Color,
        secondary: Color,
        tertiary: Color,
    ) {
        if (!hasPalette) {
            hasPalette = true
            fromPrimary = primary
            fromSecondary = secondary
            fromTertiary = tertiary
            targetPrimary = primary
            targetSecondary = secondary
            targetTertiary = tertiary
            currentPrimary = primary
            currentSecondary = secondary
            currentTertiary = tertiary
            startedAtMs = elapsedMs
            return
        }
        if (targetPrimary != primary || targetSecondary != secondary || targetTertiary != tertiary) {
            fromPrimary = currentPrimary
            fromSecondary = currentSecondary
            fromTertiary = currentTertiary
            targetPrimary = primary
            targetSecondary = secondary
            targetTertiary = tertiary
            startedAtMs = elapsedMs
        }
        if (reduced) {
            currentPrimary = targetPrimary
            currentSecondary = targetSecondary
            currentTertiary = targetTertiary
            return
        }
        val progress = ((elapsedMs - startedAtMs) / 1250.0).coerceIn(0.0, 1.0).toFloat()
        val eased = FastOutSlowInEasing.transform(progress)
        currentPrimary = lerp(fromPrimary, targetPrimary, eased)
        currentSecondary = lerp(fromSecondary, targetSecondary, eased)
        currentTertiary = lerp(fromTertiary, targetTertiary, eased)
    }
}

/**
 * Paints the focused item's palette over the backdrop.
 *
 * Glass needs something to refract. Stock Wholphin keeps the artwork in the top-right corner and
 * fills the rest with an animated wash of the poster's colours; glass mode bleeds the artwork
 * across the whole frame instead, so this wash goes *on top* of it: the artwork keeps its detail,
 * and the frame still visibly shifts to match whatever is focused, which is the part of the stock
 * backdrop worth keeping. The three colour pools drift slowly and crossfade to the newly focused
 * palette; no specular band crosses the frame.
 */
@Composable
fun GlassBackdropWash(
    primary: Color,
    secondary: Color,
    tertiary: Color,
    modifier: Modifier = Modifier,
) {
    val reduced = LocalReduceMotion.current
    // The shell provides one paced clock that the ambient scene shares. Outside the shell (or in
    // a preview) the wash keeps its own clock; reduced motion holds the field at rest instead.
    val providedClock = LocalBackdropClock.current
    val fallbackClock = rememberBackdropFrameClock(active = providedClock == null && !reduced)
    val clock = if (reduced) null else providedClock ?: fallbackClock
    val drift = remember { GlassWanderDrift() }
    val palette = remember { GlassWashPalette() }
    Box(
        modifier =
            modifier.fillMaxSize().drawBehind {
                // Sampling inside the draw lambda keeps the wash off the composition and the
                // clock state read is what invalidates this draw, once per paced tick. Elapsed
                // time comes from the clock's accumulated nanoseconds (relative to when it became
                // active), not wall-clock uptime, so precision does not decay over long sessions.
                val elapsedMs = if (reduced) 0.0 else (clock?.elapsedNanos ?: 0L) / 1_000_000.0
                palette.update(elapsedMs, reduced, primary, secondary, tertiary)
                val primaryColor = palette.currentPrimary
                val secondaryColor = palette.currentSecondary
                val tertiaryColor = palette.currentTertiary
                val sample = if (reduced) GlassDriftSample.Zero else drift.sample(elapsedMs)
                val dx = sample.x
                val dy = sample.y
                // The colour pools wander the whole frame on ArchiveTune's BlurWanderDrift
                // pattern (random target, raised-cosine glide), so the glass always has fresh
                // moving light to bend even when the focused artwork is still.
                val secondaryCenter =
                    Offset(
                        size.width * (0.30f + 0.34f * dx),
                        size.height * (0.26f + 0.32f * dy),
                    )
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(secondaryColor.copy(alpha = 0.24f), Color.Transparent),
                        center = secondaryCenter,
                        radius = size.width * 0.82f,
                    ),
                )
                val primaryCenter =
                    Offset(
                        size.width * (0.70f - 0.32f * dx),
                        size.height * (0.76f - 0.30f * dy),
                    )
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(primaryColor.copy(alpha = 0.22f), Color.Transparent),
                        center = primaryCenter,
                        radius = size.width * 0.84f,
                    ),
                )
                val tertiaryCenter =
                    Offset(
                        size.width * (0.70f + 0.28f * dy),
                        size.height * (0.18f - 0.26f * dx),
                    )
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(tertiaryColor.copy(alpha = 0.17f), Color.Transparent),
                        center = tertiaryCenter,
                        radius = size.width * 0.64f,
                    ),
                )
                // Vignette: keeps the frame edges quiet so floating chrome reads as the top layer.
                drawRect(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.06f),
                        0.5f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.18f),
                    ),
                )
            },
    )
}
