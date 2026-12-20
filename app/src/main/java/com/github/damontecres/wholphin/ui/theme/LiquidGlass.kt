/*
 * ArchiveTune (2026)
 * © Rukamori — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Liquid glass / backdrop blur effect, ported from SimpMusic
 * (https://github.com/maxrave-dev/SimpMusic) and simplified for the
 * Android-only ArchiveTune build. The original KMP expect/actual
 * pattern is collapsed into a single file because ArchiveTune does
 * not have a JVM/iOS target.
 * Portions © vossgraves — github.com/vossgraves
 *
 * Wholphin: adapted from ArchiveTune
 * app/src/main/kotlin/moe/rukamori/archivetune/ui/component/LiquidGlass.kt
 * (NatuneGroup/ArchiveTune, main). Changes: the package; the backdrop artifact
 * (`com.kashif_e.backdrop`, the fork this project already ships instead of
 * `com.kyant.backdrop`); the motion/opt-in flags (this app's LocalLiquidGlass /
 * LocalReduceMotion / GlassTokens.canBlur); the lens block, tuned from GlassTokens
 * with depthEffect and chromatic dispersion on every lens (shared with panes through
 * `clearLens`); and the removal of the ArchiveTune wrappers and roles Wholphin does
 * not use (LiquidGlassContainer, LiquidGlassIconButton, LiquidGlassActionPill, the
 * Surface/Card/ActionMenu roles and the pointer spotlight).
 */

package com.github.damontecres.wholphin.ui.theme

import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.kashif_e.backdrop.Backdrop
import com.kashif_e.backdrop.BackdropEffectScope
import com.kashif_e.backdrop.drawBackdrop
import com.kashif_e.backdrop.effects.blur
import com.kashif_e.backdrop.effects.lens
import com.kashif_e.backdrop.effects.vibrancy
import com.kashif_e.backdrop.highlight.Highlight
import com.kashif_e.backdrop.shadow.Shadow

/**
 * The layer the bar capsules and the selection lens sample from.
 *
 * Typed as [Backdrop] rather than `LayerBackdrop` so a chrome owner can provide a
 * `rememberCombinedBackdrop(artLayer, pageContentLayer)`: the bar then bends the artwork and the
 * page content scrolling under it, the way ArchiveTune's bar samples its whole NavHost.
 */
val LocalLiquidGlassBackdrop = compositionLocalOf<Backdrop?> { null }

/** The two glass roles Wholphin uses: a bar capsule and the selection lens inside it. */
enum class LiquidGlassRole { NavigationBar, SelectionLens }

/** Bend band in pixels, never more than half the short side so it stays an edge effect. */
internal fun liquidGlassRefractionHeight(requestedPx: Float, minDimensionPx: Float): Float =
    minOf(requestedPx.coerceAtLeast(0f), minDimensionPx.coerceAtLeast(0f) / 2f)

/** Peak rim displacement: never more than 56% of the short side, so the bend stays a rim. */
internal fun liquidGlassRefractionAmount(requestedPx: Float, minDimensionPx: Float): Float =
    requestedPx.coerceIn(0f, minDimensionPx.coerceAtLeast(0f) * 0.56f)

/**
 * The one lens every glass surface uses: size-aware bend clamped to the surface's short side,
 * with depth pull (the centre magnifies too) and chromatic dispersion (a prism fringe along the
 * bend). Positive magnitudes only; `lens()` rejects zero or negative amounts, and the library
 * skips it on its own below Android 13.
 */
internal fun BackdropEffectScope.clearLens(
    heightPx: Float,
    amountPx: Float,
) {
    lens(
        refractionHeight = liquidGlassRefractionHeight(heightPx, size.minDimension),
        refractionAmount = liquidGlassRefractionAmount(amountPx, size.minDimension),
        depthEffect = true,
        chromaticAberration = true,
    )
}

/**
 * The single optical adapter for chrome (bar capsules) and the selection lens.
 *
 * The material is clear: vibrancy and a small blur, the shared `clearLens`, the shared specular
 * rim, and a dark tint over the sampled backdrop. It falls back to [fallbackColor] when there is
 * no backdrop to sample or no real-time blur.
 */
@Composable
fun Modifier.liquidGlassMaterial(
    backdrop: Backdrop?,
    shape: Shape = GlassTokens.barShape,
    role: LiquidGlassRole = LiquidGlassRole.NavigationBar,
    fallbackColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    progress: () -> Float = { 0f },
    highlight: (() -> Highlight?)? = null,
    onDrawSurface: (DrawScope.() -> Unit)? = null,
): Modifier {
    if (backdrop == null || !GlassTokens.canBlur) return background(fallbackColor, shape)
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val specular = rememberSukisuSpecularHighlight(
        if (role == LiquidGlassRole.SelectionLens) 90f else -45f,
    )
    // Static directional light is deliberate: list items must not own tilt listeners.
    val motion = !LocalReduceMotion.current
    val tint =
        when (role) {
            LiquidGlassRole.NavigationBar -> MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.24f)
            LiquidGlassRole.SelectionLens -> (if (dark) Color.White else Color.Black).copy(alpha = 0.1f)
        }
    // Callers build these lambdas fresh on every recomposition; read them through state so the
    // draw node is only recreated when an optical input changes.
    val currentProgress = rememberUpdatedState(progress)
    val currentHighlight = rememberUpdatedState(highlight)
    val currentOnDrawSurface = rememberUpdatedState(onDrawSurface)
    val material =
        remember(backdrop, shape, role, tint, dark, motion, specular) {
            Modifier.drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                    if (role == LiquidGlassRole.SelectionLens) {
                        val p = if (motion) currentProgress.value().coerceIn(0f, 1f) else 0f
                        clearLens(
                            GlassTokens.selectionLensHeight.toPx() + 8.dp.toPx() * p,
                            GlassTokens.selectionLensAmount.toPx() + 10.dp.toPx() * p,
                        )
                    } else {
                        padding = maxOf(padding, 40.dp.toPx())
                        vibrancy()
                        blur(GlassTokens.panelBlur.toPx())
                        clearLens(
                            GlassTokens.barLensHeight.toPx(),
                            size.minDimension * GlassTokens.BAR_LENS_AMOUNT,
                        )
                    }
                },
                highlight = { currentHighlight.value?.invoke() ?: specular.copy(alpha = GlassTokens.SPECULAR_ALPHA) },
                shadow = {
                    if (role == LiquidGlassRole.NavigationBar) {
                        Shadow(radius = 10.dp, color = Color.Black, alpha = if (dark) 0.2f else 0.1f)
                    } else {
                        null
                    }
                },
                onDrawSurface = {
                    val draw = currentOnDrawSurface.value
                    if (draw != null) draw.invoke(this) else drawRect(tint)
                },
            )
        }
    // `then` keeps the caller's chain (size, weight, padding): this adapter only adds the optics.
    return then(material)
}
