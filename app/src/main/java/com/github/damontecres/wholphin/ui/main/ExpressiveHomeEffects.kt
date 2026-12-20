@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.github.damontecres.wholphin.ui.main

import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme as M3MaterialTheme
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.services.ExtractedColors
import com.github.damontecres.wholphin.services.ImageUrlService
import com.github.damontecres.wholphin.ui.theme.LocalMotionScheme
import com.github.damontecres.wholphin.ui.theme.LocalReduceMotion
import com.github.damontecres.wholphin.ui.theme.drawFittedShape
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import org.jellyfin.sdk.model.api.ImageType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Compose blur is a no-op before Android 12, so older devices use the gradient and aurora fallbacks. */
internal val ExpressiveBlurSupported: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** The artwork palette for the Home lighting, already lifted to full-strength usable tones. */
internal data class HomeAmbientPalette(
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
) {
    companion object {
        val None = HomeAmbientPalette(Color.Unspecified, Color.Unspecified, Color.Unspecified)
    }
}

internal fun ExtractedColors?.toAmbientPalette(): HomeAmbientPalette {
    if (this == null) return HomeAmbientPalette.None
    fun lift(color: Color, amount: Float): Color =
        if (color.isSpecified) {
            lerp(color.copy(alpha = 1f), Color.White, amount)
        } else {
            Color.Unspecified
        }
    return HomeAmbientPalette(
        primary = lift(primary, 0.10f),
        secondary = lift(secondary, 0.08f),
        tertiary = lift(tertiary, 0.06f),
    )
}

/** Best available wide image for an item, falling back through thumb and poster artwork. */
internal fun itemBackdropUrl(
    item: BaseItem,
    imageService: ImageUrlService,
    fillWidth: Int = 1280,
): String? =
    item.imageUrlOverride
        ?: imageService.getItemImageUrl(
            item = item,
            imageType = ImageType.BACKDROP,
            fillWidth = fillWidth,
            useSeriesForPrimary = true,
        )
        ?: imageService.getItemImageUrl(
            item = item,
            imageType = ImageType.THUMB,
            fillWidth = fillWidth,
            useSeriesForPrimary = true,
        )
        ?: imageService.getItemImageUrl(
            item = item,
            imageType = ImageType.PRIMARY,
            fillWidth = fillWidth,
            useSeriesForPrimary = true,
        )

/**
 * Focus-following ambient light. Only this holder touches the ambient state, so moving focus
 * recomposes the backdrop layer and never the shelves or cards.
 */
internal class HomeAmbientState(initialItem: BaseItem? = null) {
    val item = mutableStateOf(initialItem)
    val backdropUrl = mutableStateOf<String?>(null)
    val palette = mutableStateOf(HomeAmbientPalette.None)

    /** Point the ambient light at the item that currently owns focus. */
    fun show(newItem: BaseItem) {
        item.value = newItem
    }
}

@Composable
internal fun HomeAmbientLayer(
    state: HomeAmbientState,
    imageService: ImageUrlService,
    onExtractColors: suspend (String?) -> ExtractedColors?,
    modifier: Modifier = Modifier,
) {
    val item = state.item.value
    // A small image is plenty for a 44dp blur and palette extraction.
    val url =
        remember(item?.id, item?.imageUrlOverride) {
            item?.let { itemBackdropUrl(it, imageService, fillWidth = 480) }
        }
    LaunchedEffect(item?.id, url) {
        // Wait out a fast D-pad sweep before swapping the backdrop or decoding colours.
        delay(140)
        if (url == null) {
            // Art-less items (some live fixtures) fall back to the theme palette instead of
            // leaving the previous card's artwork on screen.
            state.backdropUrl.value = null
            state.palette.value = HomeAmbientPalette.None
        } else {
            state.backdropUrl.value = url
            val colors =
                try {
                    onExtractColors(url)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
            state.palette.value = colors.toAmbientPalette()
        }
    }
    HomeAuroraBackdrop(
        backdropUrl = state.backdropUrl.value,
        palette = state.palette.value,
        modifier = modifier,
    )
}

/**
 * The Home canvas: the focused artwork blurred into light, slow aurora colour and Material
 * shapes drifting over it, then a soft readability smoke. Reduced-motion keeps one still frame.
 */
@Composable
internal fun HomeAuroraBackdrop(
    backdropUrl: String?,
    palette: HomeAmbientPalette,
    modifier: Modifier = Modifier,
) {
    val scheme = M3MaterialTheme.colorScheme
    val reduced = LocalReduceMotion.current
    val colorSpec: FiniteAnimationSpec<Color> = if (reduced) snap() else tween(950)
    val primaryGlow =
        animateColorAsState(
            targetValue = if (palette.primary.isSpecified) palette.primary else scheme.primaryContainer,
            animationSpec = colorSpec,
            label = "homeAmbientPrimary",
        )
    val secondaryGlow =
        animateColorAsState(
            targetValue = if (palette.secondary.isSpecified) palette.secondary else scheme.secondary,
            animationSpec = colorSpec,
            label = "homeAmbientSecondary",
        )
    val tertiaryGlow =
        animateColorAsState(
            targetValue = if (palette.tertiary.isSpecified) palette.tertiary else scheme.tertiary,
            animationSpec = colorSpec,
            label = "homeAmbientTertiary",
        )
    val cookie = MaterialShapes.Cookie12Sided.toPath()
    val clover = MaterialShapes.Clover4Leaf.toPath()
    val sunny = MaterialShapes.Sunny.toPath()
    val cookieBounds = remember(cookie) { cookie.getBounds() }
    val cloverBounds = remember(clover) { clover.getBounds() }
    val sunnyBounds = remember(sunny) { sunny.getBounds() }
    val transition = if (reduced) null else rememberInfiniteTransition(label = "homeAurora")
    val phase =
        transition?.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(durationMillis = 34000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
            label = "homeAuroraPhase",
        )

    Box(modifier.fillMaxSize()) {
        // A blurred copy of what is focused: colour and soft light follow the viewer's eye.
        // blur() is a no-op before Android 12, so older devices use the aurora light alone.
        Box(Modifier.matchParentSize()) {
            if (reduced) {
                HomeAmbientArt(backdropUrl)
            } else {
                Crossfade(
                    targetState = backdropUrl,
                    modifier = Modifier.fillMaxSize(),
                    animationSpec = tween(750),
                    label = "homeAmbientArt",
                ) { url ->
                    HomeAmbientArt(url)
                }
            }
        }

        Canvas(Modifier.matchParentSize()) {
            val g1 = primaryGlow.value
            val g2 = secondaryGlow.value
            val g3 = tertiaryGlow.value
            val t = phase?.value ?: 0f
            val a = t * (2f * PI.toFloat())
            val w = size.width
            val h = size.height
            val topRight = Offset(w * (0.86f + 0.05f * sin(a)), h * (0.04f + 0.06f * cos(a)))
            val bottomLeft = Offset(w * (0.12f + 0.05f * cos(a + 1.3f)), h * (0.90f + 0.06f * sin(a + 2.0f)))
            val center =
                Offset(
                    w * (0.48f + 0.08f * sin(a + 4.0f)),
                    h * (0.36f + 0.10f * cos(a + 0.6f)),
                )
            drawRect(
                brush =
                    Brush.radialGradient(
                        colors = listOf(g1.copy(alpha = 0.46f), Color.Transparent),
                        center = topRight,
                        radius = w * (0.74f + 0.05f * sin(a * 0.7f)),
                    ),
            )
            drawRect(
                brush =
                    Brush.radialGradient(
                        colors = listOf(g3.copy(alpha = 0.38f), Color.Transparent),
                        center = bottomLeft,
                        radius = w * (0.80f + 0.05f * cos(a * 0.6f)),
                    ),
            )
            drawRect(
                brush =
                    Brush.radialGradient(
                        colors = listOf(g2.copy(alpha = 0.28f), Color.Transparent),
                        center = center,
                        radius = w * 0.52f,
                    ),
            )

            drawFittedShape(
                path = cookie,
                bounds = cookieBounds,
                color = g1.copy(alpha = 0.13f),
                center = Offset(w * 0.93f + 22.dp.toPx() * sin(a), h * 0.80f + 16.dp.toPx() * cos(a)),
                radius = 180.dp.toPx(),
                rotation = -12f + 26f * t,
            )
            drawFittedShape(
                path = clover,
                bounds = cloverBounds,
                color = g3.copy(alpha = 0.11f),
                center = Offset(w * 0.05f - 16.dp.toPx() * sin(a + 1f), h * 0.12f + 14.dp.toPx() * cos(a + 1f)),
                radius = 120.dp.toPx(),
                rotation = 18f - 32f * t,
            )
            drawFittedShape(
                path = sunny,
                bounds = sunnyBounds,
                color = g2.copy(alpha = 0.10f),
                center = Offset(w * 0.62f + 20.dp.toPx() * cos(a), h * 0.42f + 12.dp.toPx() * sin(a)),
                radius = 56.dp.toPx(),
                rotation = 8f + 40f * t,
            )

            // Soft dust motes catching the light.
            HomeAmbientMotes.forEach { (mx, my, offset) ->
                val x = w * (mx + 0.03f * sin(a + offset))
                val y = h * (my + 0.04f * cos(a + offset))
                val radius = (2.2.dp.toPx() + 1.2.dp.toPx() * sin(a * 1.3f + offset)).coerceAtLeast(1.dp.toPx())
                drawCircle(color = Color.White.copy(alpha = 0.14f), radius = radius, center = Offset(x, y))
            }
        }

        // Readability smoke so cards and copy keep contrast over bright art.
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.04f),
                        0.55f to Color.Black.copy(alpha = 0.12f),
                        1f to Color.Black.copy(alpha = 0.36f),
                    ),
                ),
        )
    }
}

// (x fraction, y fraction, phase offset) for the drifting dust motes.
private val HomeAmbientMotes =
    listOf(
        Triple(0.12f, 0.22f, 0.9f),
        Triple(0.28f, 0.78f, 1.7f),
        Triple(0.54f, 0.16f, 2.4f),
        Triple(0.76f, 0.68f, 3.1f),
        Triple(0.90f, 0.36f, 4.0f),
        Triple(0.40f, 0.52f, 5.2f),
    )

@Composable
private fun HomeAmbientArt(url: String?) {
    if (url != null && ExpressiveBlurSupported) {
        AsyncImage(
            model = url,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier =
                Modifier
                    .fillMaxSize()
                    .blur(44.dp, BlurredEdgeTreatment.Unbounded)
                    .graphicsLayer {
                        alpha = 0.60f
                        scaleX = 1.16f
                        scaleY = 1.16f
                    },
        )
    } else {
        Box(Modifier.fillMaxSize())
    }
}

/**
 * A single light sweep across a card or pill as it gains focus. Runs once, then rests; reduced
 * motion draws nothing.
 */
@Composable
internal fun FocusSheenOverlay(modifier: Modifier = Modifier) {
    if (LocalReduceMotion.current) return
    val sheen = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        sheen.snapTo(0f)
        sheen.animateTo(1f, tween(durationMillis = 820, easing = FastOutSlowInEasing))
    }
    Canvas(modifier) {
        val t = sheen.value
        if (t <= 0f || t >= 1f) return@Canvas
        val band = size.width * 0.30f
        val x = -band + (size.width + band * 2f) * t
        drawRect(
            brush =
                Brush.linearGradient(
                    colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.28f), Color.Transparent),
                    start = Offset(x, 0f),
                    end = Offset(x + band, size.height * 0.35f),
                ),
        )
    }
}

/**
 * Animated progress rail shared by the Stage and the Keep going / live cards. The fill springs
 * from zero on first appearance and settles to new values; a bright dot sits at the play head.
 */
@Composable
internal fun GlowProgressBar(
    progress: Float,
    animateKey: Any?,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp,
    trackColor: Color,
    startColor: Color,
    endColor: Color,
    showKnob: Boolean = true,
) {
    val reduced = LocalReduceMotion.current
    val motion = LocalMotionScheme.current
    val target = progress.coerceIn(0f, 1f)
    val animated = remember(animateKey) { Animatable(if (reduced) target else 0f) }
    LaunchedEffect(animateKey, target, reduced) {
        if (reduced) {
            animated.snapTo(target)
        } else {
            animated.animateTo(target, motion.defaultSpatialSpec())
        }
    }
    Canvas(modifier.height(height)) {
        val radius = size.height / 2f
        drawRoundRect(
            color = trackColor,
            cornerRadius = CornerRadius(radius, radius),
        )
        val fill = size.width * animated.value.coerceIn(0f, 1f)
        if (fill > 0f) {
            drawRoundRect(
                brush =
                    Brush.horizontalGradient(
                        colors = listOf(startColor, endColor),
                        endX = size.width,
                    ),
                size = Size(fill, size.height),
                cornerRadius = CornerRadius(radius, radius),
            )
            if (showKnob && fill > size.height) {
                val knobRadius = radius * 0.78f
                drawCircle(
                    color = Color.White.copy(alpha = 0.92f),
                    radius = knobRadius,
                    center = Offset(fill - radius, radius),
                )
            }
        }
    }
}
