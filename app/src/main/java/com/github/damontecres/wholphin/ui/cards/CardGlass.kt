package com.github.damontecres.wholphin.ui.cards

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.CardBorder
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.CardGlow
import androidx.tv.material3.CardScale
import androidx.tv.material3.CardShape
import androidx.tv.material3.Glow
import androidx.tv.material3.MaterialTheme
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.GlassSprings
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.glassInteractive

/**
 * Card styling shared by the poster, banner and episode cards.
 *
 * Glass cards keep their clear edge and white rim. With Material 3 Expressive on, the same helpers
 * return the expressive card treatment: the larger expressive corner radius, no resting outline,
 * a tonal focus border and no glow. Classic keeps the stock TV Material values.
 */
@Composable
fun glassCardShape(radius: Dp = GlassTokens.cardRadius): CardShape =
    when {
        LocalLiquidGlass.current -> CardDefaults.shape(shape = RoundedCornerShape(radius))
        LocalMaterialExpressive.current ->
            CardDefaults.shape(shape = RoundedCornerShape(ExpressiveTokens.cardRadius))
        else -> CardDefaults.shape()
    }

@Composable
fun glassCardBorder(radius: Dp = GlassTokens.cardRadius): CardBorder =
    if (LocalLiquidGlass.current) {
        val shape = RoundedCornerShape(radius)
        CardDefaults.border(
            // No resting outline at all. A hairline around every poster in a row of eight reads
            // as a picture frame: glass mode wants the artwork to sit straight on the backdrop,
            // and the card only gains an edge when it is actually being pointed at.
            border = Border(border = BorderStroke(0.dp, Color.Transparent), shape = shape),
            // A thin, bright rim plus the lift below: heavy 2dp outlines are what make a TV app
            // look like a desktop widget scaled up.
            focusedBorder = Border(border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.95f)), shape = shape),
        )
    } else if (LocalMaterialExpressive.current) {
        val shape = RoundedCornerShape(ExpressiveTokens.cardRadius)
        CardDefaults.border(
            border = Border(border = BorderStroke(0.dp, Color.Transparent), shape = shape),
            focusedBorder = Border(border = BorderStroke(2.dp, MaterialTheme.colorScheme.border), shape = shape),
        )
    } else {
        CardDefaults.border()
    }

/**
 * Cards lift toward the viewer when focused. The scale is what makes a grid feel tactile: the
 * focused card reads as a physical tile rising off the wall rather than a picture with a brighter
 * outline.
 *
 * Callers that want the full Material 3 Expressive spring disable this built-in tween scale and
 * apply [com.github.damontecres.wholphin.ui.theme.expressiveScale] to the same interaction source.
 * Glass cards do the same with [glassCardMotion], so in glass mode this returns a neutral scale;
 * classic keeps the TV Material tween.
 */
@Composable
fun glassCardScale(): CardScale =
    if (LocalLiquidGlass.current) {
        CardDefaults.scale(scale = 1f, focusedScale = 1f, pressedScale = 1f)
    } else if (LocalMaterialExpressive.current) {
        CardDefaults.scale(
            focusedScale = ExpressiveTokens.cardFocusScale,
            pressedScale = ExpressiveTokens.pressScale,
        )
    } else {
        CardDefaults.scale()
    }

/**
 * Spring focus and press feedback for a glass media card.
 *
 * The card is the same physical object as a glass button, just larger, so it moves on the same
 * physics: [GlassSprings] from Kyant0/AndroidLiquidGlass (Apache-2.0). Focus lifts the card with a
 * slightly under-damped settle, a press pushes it back and paints the soft inner shade, and the
 * label row stays crisp because everything is drawn in the layer. Outside glass mode this is a
 * no-op. Pair it with [glassCardScale] so the built-in tween does not fight the spring.
 */
@Composable
fun Modifier.glassCardMotion(
    interactionSource: InteractionSource,
    radius: Dp = GlassTokens.cardRadius,
    focusScale: Float = 1.07f,
    pressScale: Float = 0.95f,
): Modifier {
    if (!LocalLiquidGlass.current) return this
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(radius)
    return glassInteractive(
        interactionSource = interactionSource,
        shape = shape,
        focusScale = focusScale,
        pressScale = pressScale,
    ).then(
        // The white focus rim alone disappears on a bright poster or a snowy thumbnail.
        // A slim dark halo just outside the card gives the rim something to sit on, so the
        // focused tile stays readable over any artwork. It is invisible against dark art,
        // where the rim already reads.
        if (focused) {
            Modifier.drawBehind {
                val halo = 2.dp.toPx()
                drawRoundRect(
                    color = Color.Black.copy(alpha = 0.55f),
                    topLeft = Offset(-halo, -halo),
                    size = Size(size.width + halo * 2f, size.height + halo * 2f),
                    cornerRadius = CornerRadius(radius.toPx() + halo),
                )
            }
        } else {
            Modifier
        },
    )
}

@Composable
fun glassCardGlow(): CardGlow =
    if (LocalLiquidGlass.current) {
        CardDefaults.glow(
            glow = Glow.None,
            focusedGlow = Glow.None,
        )
    } else if (LocalMaterialExpressive.current) {
        CardDefaults.glow(
            glow = Glow.None,
            focusedGlow = Glow.None,
            pressedGlow = Glow.None,
        )
    } else {
        CardDefaults.glow()
    }
