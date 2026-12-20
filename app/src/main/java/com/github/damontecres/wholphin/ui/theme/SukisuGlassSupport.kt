/*
 * ArchiveTune (2026)
 * © Rukamori — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Support primitives for the SukiSU liquid glass navigation bar, after SukiSU-Ultra
 * (https://github.com/sukisu-ultra/sukisu-ultra), which adapts them from
 * compose-miuix-ui / miuix-blur (Apache 2.0) on top of the kyant backdrop library.
 *
 * Wholphin: adapted from ArchiveTune
 * app/src/main/kotlin/moe/rukamori/archivetune/ui/component/sukisu/SukisuGlassSupport.kt
 * (NatuneGroup/ArchiveTune, main). Changes: the package, and only the static specular
 * highlight is kept — Wholphin has no pointer input on TV, so the press spotlight
 * (SukisuInteractiveHighlight) is removed. The rim is tuned brighter and wider
 * (GlassTokens.rimWidth / GlassTokens.rimAlpha) so the clear glass reads a lit edge.
 */

package com.github.damontecres.wholphin.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import com.kashif_e.backdrop.highlight.Highlight
import com.kashif_e.backdrop.highlight.HighlightStyle

/** Static shared lighting avoids per-surface sensors and background/0x sensor work. */
@Composable
fun rememberSukisuSpecularHighlight(extraDegrees: Float): Highlight =
    remember(extraDegrees) { sukisuSpecularHighlight(90f - extraDegrees) }

private fun sukisuSpecularHighlight(angleDegrees: Float): Highlight =
    Highlight(
        width = GlassTokens.rimWidth,
        alpha = 1f,
        style =
            HighlightStyle.Default(
                color = Color.White.copy(alpha = GlassTokens.rimAlpha),
                blendMode = BlendMode.Plus,
                angle = angleDegrees,
                falloff = 1f,
            ),
    )
