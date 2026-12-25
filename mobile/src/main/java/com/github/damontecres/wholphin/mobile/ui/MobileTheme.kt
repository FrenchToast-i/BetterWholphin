package com.github.damontecres.wholphin.mobile.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.mobile.core.JellyfinUrls
import com.github.damontecres.wholphin.mobile.core.SessionSnapshot
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.InterFamily
import com.github.damontecres.wholphin.ui.theme.rememberSukisuSpecularHighlight
import com.kashif_e.backdrop.Backdrop
import com.kashif_e.backdrop.backdrops.layerBackdrop
import com.kashif_e.backdrop.backdrops.rememberLayerBackdrop
import com.kashif_e.backdrop.drawBackdrop
import com.kashif_e.backdrop.effects.blur
import com.kashif_e.backdrop.effects.lens
import com.kashif_e.backdrop.effects.vibrancy
import com.kashif_e.backdrop.highlight.Highlight
import com.kashif_e.backdrop.highlight.HighlightStyle
import com.kashif_e.backdrop.shadow.Shadow

private val MobileColorScheme =
    darkColorScheme(
        primary = Color.White,
        onPrimary = Color.Black,
        primaryContainer = Color.White,
        onPrimaryContainer = Color.Black,
        secondary = Color.White,
        onSecondary = Color.Black,
        tertiary = Color.White,
        onTertiary = Color.Black,
        background = Color(0xFF09090B),
        onBackground = Color.White,
        surface = Color(0xFF111114),
        onSurface = Color.White,
        surfaceVariant = Color(0xFF202025),
        onSurfaceVariant = Color.White.copy(alpha = 0.78f),
        surfaceContainer = Color(0xFF1A1A1F),
        surfaceContainerHigh = Color(0xFF24242A),
        surfaceContainerHighest = Color(0xFF2E2E36),
        outline = Color.White.copy(alpha = 0.28f),
        inverseSurface = Color.Black.copy(alpha = 0.38f),
        inverseOnSurface = Color.White,
        error = Color(0xFFFF8A8F),
    )

private fun textStyle(
    size: Int,
    weight: FontWeight,
    tracking: Float = 0f,
    lineHeight: Int = (size * 1.25f).toInt(),
): TextStyle =
    TextStyle(
        fontFamily = InterFamily,
        fontSize = size.sp,
        fontWeight = weight,
        letterSpacing = tracking.sp,
        lineHeight = lineHeight.sp,
    )

private val MobileTypography =
    Typography().let { base ->
        base.copy(
            displayLarge = textStyle(48, FontWeight.Bold, -1.6f, 52),
            headlineLarge = textStyle(30, FontWeight.Bold, -0.8f, 36),
            headlineMedium = textStyle(24, FontWeight.Bold, -0.5f, 30),
            headlineSmall = textStyle(21, FontWeight.SemiBold, -0.2f, 27),
            titleLarge = textStyle(20, FontWeight.SemiBold, -0.2f, 26),
            titleMedium = textStyle(16, FontWeight.Medium, -0.1f, 22),
            titleSmall = textStyle(14, FontWeight.Medium, 0f, 19),
            bodyLarge = textStyle(16, FontWeight.Normal, 0f, 23),
            bodyMedium = textStyle(14, FontWeight.Normal, 0.1f, 20),
            bodySmall = textStyle(12, FontWeight.Normal, 0.1f, 17),
            labelLarge = textStyle(15, FontWeight.SemiBold, 0.1f, 20),
            labelMedium = textStyle(13, FontWeight.SemiBold, 0.2f, 17),
            labelSmall = textStyle(11, FontWeight.SemiBold, 0.3f, 14),
        )
    }

/**
 * Phone glass measurements, taken from the TV app's [GlassTokens] so both apps share the same
 * Liquid Glass optics (blur, lens depth, rim, frost, smoke and blur support).
 */
object MobileGlassTokens {
    val panelShape: Shape = GlassTokens.panelShape
    val cardShape: Shape = RoundedCornerShape(GlassTokens.cardRadius)
    val pillShape: Shape = GlassTokens.barShape
    val barShape: Shape = GlassTokens.barShape
    val panelBlur: Dp = GlassTokens.panelBlur
    val refractionHeight: Dp = GlassTokens.refractionHeight
    val refractionAmount: Dp = GlassTokens.refractionAmount
    val rimWidth: Dp = GlassTokens.rimWidth
    const val RIM_ALPHA = GlassTokens.rimAlpha
    const val SPECULAR_ALPHA = GlassTokens.SPECULAR_ALPHA
    const val FROST = GlassTokens.FROST

    fun copySmoke(luminance: Float): Float = GlassTokens.copySmoke(luminance)

    val canBlur: Boolean
        get() = GlassTokens.canBlur
}

val LocalMobileBackdrop = compositionLocalOf<Backdrop?> { null }
val LocalMobileBackdropLuminance = compositionLocalOf { 0.35f }

@Composable
fun rememberSpecularHighlight(): Highlight = rememberSukisuSpecularHighlight(extraDegrees = -45f)

@Composable
fun MobileTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MobileColorScheme,
        typography = MobileTypography,
        shapes =
            Shapes(
                extraSmall = RoundedCornerShape(8.dp),
                small = RoundedCornerShape(12.dp),
                medium = RoundedCornerShape(16.dp),
                large = RoundedCornerShape(24.dp),
                extraLarge = RoundedCornerShape(30.dp),
            ),
        content = content,
    )
}

/** Liquid Glass pane for the phone: same optics as the TV app, scaled for a hand-held screen. */
@Composable
fun Modifier.glassSurface(
    shape: Shape = MobileGlassTokens.panelShape,
    tint: Color = Color.Transparent,
    scrim: Float = 0f,
    elevation: Dp = 12.dp,
): Modifier {
    val backdrop = LocalMobileBackdrop.current
    val luminance = LocalMobileBackdropLuminance.current
    val specular = rememberSpecularHighlight()
    val smoke =
        if (scrim > 0f) {
            MobileGlassTokens.copySmoke(luminance)
        } else {
            0.12f * ((luminance - 0.45f) / 0.35f).coerceIn(0f, 1f)
        }
    val surfaceTint =
        if (smoke > tint.alpha) Color.Black.copy(alpha = smoke) else tint

    if (backdrop == null || !MobileGlassTokens.canBlur) {
        val fill = surfaceTint.copy(alpha = (surfaceTint.alpha + 0.22f).coerceAtMost(0.62f))
        return this
            .shadow(elevation, shape, clip = false)
            .clip(shape)
            .background(fill, shape)
            .border(0.75.dp, Color.White.copy(alpha = 0.16f), shape)
    }

    val sampled =
        remember(backdrop, shape, surfaceTint, scrim, elevation, specular) {
            Modifier
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { shape },
                    effects = {
                        vibrancy()
                        blur(MobileGlassTokens.panelBlur.toPx())
                        val height = minOf(MobileGlassTokens.refractionHeight.toPx(), size.minDimension / 2f)
                        val amount =
                            MobileGlassTokens.refractionAmount.toPx().coerceIn(0f, size.minDimension * 0.56f)
                        lens(
                            refractionHeight = height,
                            refractionAmount = amount,
                            depthEffect = true,
                            chromaticAberration = true,
                        )
                    },
                    highlight = { specular.copy(alpha = MobileGlassTokens.SPECULAR_ALPHA) },
                    shadow = {
                        Shadow(
                            radius = elevation,
                            color = Color.Black,
                            alpha = 0.24f,
                        )
                    },
                    onDrawSurface = {},
                ).drawWithContent {
                    if (surfaceTint.alpha > 0f) drawRect(surfaceTint)
                    drawRect(Color.White.copy(alpha = MobileGlassTokens.FROST))
                    if (scrim > 0f) {
                        drawRect(
                            brush =
                                Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    0.38f to Color.Transparent,
                                    1f to Color.Black.copy(alpha = 0.30f * scrim),
                                ),
                        )
                    }
                    drawContent()
                }
        }
    return then(sampled)
}

/**
 * Full-screen artwork with the glass backdrop layer. Every child glass pane samples this layer,
 * exactly like ApplicationContent does on the TV.
 */
@Composable
fun GlassBackground(
    backdropUrl: String?,
    modifier: Modifier = Modifier,
    luminance: Float = 0.35f,
    content: @Composable () -> Unit,
) {
    val layerBackdrop = rememberLayerBackdrop()
    Box(modifier.fillMaxSize().background(Color(0xFF09090B))) {
        Box(Modifier.fillMaxSize().layerBackdrop(layerBackdrop)) {
            if (backdropUrl != null) {
                AsyncImage(
                    model = backdropUrl,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                )
            } else {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                listOf(
                                    Color(0xFF22243A),
                                    Color(0xFF14141E),
                                    Color(0xFF070709),
                                ),
                            ),
                        ),
                )
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.42f),
                            0.35f to Color.Black.copy(alpha = 0.18f),
                            1f to Color.Black.copy(alpha = 0.78f),
                        ),
                    ),
            )
        }
        CompositionLocalProvider(
            LocalMobileBackdrop provides layerBackdrop,
            LocalMobileBackdropLuminance provides luminance,
        ) {
            content()
        }
    }
}

/** Build an absolute image URL for an item id/tag using the saved session. */
fun imageUrlFor(
    serverUrl: String,
    itemId: String,
    imageType: String,
    tag: String?,
    maxWidth: Int,
    token: String?,
): String = JellyfinUrls.imageUrl(serverUrl, itemId, imageType, tag, maxWidth, token)

@Suppress("unused")
private fun unusedSnapshotType(s: SessionSnapshot) = s.id
