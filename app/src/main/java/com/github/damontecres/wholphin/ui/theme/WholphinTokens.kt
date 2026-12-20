package com.github.damontecres.wholphin.ui.theme

import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.R

/** The three user-facing looks. There is no fourth look. */
enum class UiLook {
    Classic,
    Expressive,
    Glass,
}

/** Contrast levels for the Expressive look. Standard is the existing palette. */
enum class ExpressiveContrast {
    Standard,
    Medium,
    High,
}

/**
 * The complete visual token set for the active look.
 *
 * Classic and Glass map into the same structure so shared components can read one API without
 * changing their existing values. Expressive reads the full Material 3 Expressive scale.
 */
data class WholphinShapes(
    val none: RoundedCornerShape = RoundedCornerShape(0.dp),
    val extraSmall: RoundedCornerShape = RoundedCornerShape(4.dp),
    val small: RoundedCornerShape = RoundedCornerShape(8.dp),
    val medium: RoundedCornerShape = RoundedCornerShape(12.dp),
    val large: RoundedCornerShape = RoundedCornerShape(16.dp),
    val card: RoundedCornerShape = RoundedCornerShape(20.dp),
    val panel: RoundedCornerShape = RoundedCornerShape(28.dp),
    val hero: RoundedCornerShape = RoundedCornerShape(32.dp),
    val pill: RoundedCornerShape = RoundedCornerShape(percent = 50),
)

data class WholphinSpace(
    val xxs: Dp = 4.dp,
    val xs: Dp = 8.dp,
    val sm: Dp = 12.dp,
    val md: Dp = 16.dp,
    val lg: Dp = 20.dp,
    val xl: Dp = 24.dp,
    val xxl: Dp = 32.dp,
    val xxxl: Dp = 40.dp,
    val huge: Dp = 48.dp,
    val giant: Dp = 64.dp,
    val safeHorizontal: Dp = 48.dp,
    val safeVertical: Dp = 28.dp,
)

data class WholphinSizes(
    val spineCollapsedWidth: Dp = 72.dp,
    val spineExpandedWidth: Dp = 248.dp,
    val contentStart: Dp = 136.dp,
    val switcherStart: Dp = 312.dp,
    val switcherWidth: Dp = 520.dp,
    val headerHeight: Dp = 64.dp,
    val clockWidth: Dp = 96.dp,
    val clockHeight: Dp = 40.dp,
    val clockSlot: Dp = 112.dp,
    val pillPrimary: Dp = 52.dp,
    val pillLarge: Dp = 56.dp,
    val pillSecondary: Dp = 40.dp,
    val cardLandscapeWidth: Dp = 220.dp,
    val cardLandscapeHeight: Dp = 124.dp,
    val cardPosterWidth: Dp = 112.dp,
    val cardPosterHeight: Dp = 168.dp,
    val stageHeight: Dp = 240.dp,
    val settingsRailWidth: Dp = 200.dp,
)

data class WholphinElevation(
    val level0: Dp = 0.dp,
    val level1: Dp = 1.dp,
    val level2: Dp = 3.dp,
    val level3: Dp = 6.dp,
    val level4: Dp = 8.dp,
)

/** Semantic state tokens. Components read these instead of inventing focus or live colours. */
data class WholphinColors(
    val live: Color = Color(0xFFE5484D),
    val onLive: Color = Color.White,
    val liveContainer: Color = Color(0xFF4A1518),
    val onLiveContainer: Color = Color(0xFFFFDAD6),
    val liveText: Color = Color(0xFFFF8A8F),
    val recording: Color = Color(0xFFE5484D),
    val success: Color = Color(0xFF4CAF7A),
    val warning: Color = Color(0xFFE0A030),
    val focusRim: Color = Color.White.copy(alpha = 0.9f),
    val focusRimOnSelected: Color = Color.White.copy(alpha = 0.9f),
    val focusContainer: Color = Color(0xFF2B2831),
    val onFocusContainer: Color = Color(0xFFE8DFF0),
    val selectedContainer: Color = Color(0xFF5F00D6),
    val onSelectedContainer: Color = Color(0xFFEADCFF),
    val selectedIndicator: Color = Color(0xFFD2BCFF),
    val hoverOverlay: Color = Color.White.copy(alpha = 0.08f),
    val pressedOverlay: Color = Color.White.copy(alpha = 0.16f),
    val draggedOverlay: Color = Color.White.copy(alpha = 0.16f),
    val disabledContainer: Color = Color.White.copy(alpha = 0.12f),
    val disabledContent: Color = Color.White.copy(alpha = 0.38f),
    val focusRimWidth: Dp = 2.5.dp,
)

data class WholphinMotion(
    val expressive: Boolean,
    val scheme: MotionScheme,
    val reduced: Boolean,
)

data class WholphinTokens(
    val look: UiLook,
    val contrast: ExpressiveContrast,
    val color: WholphinColors,
    val shape: WholphinShapes,
    val space: WholphinSpace,
    val size: WholphinSizes,
    val elevation: WholphinElevation,
    val motion: WholphinMotion,
)

val LocalUiLook = staticCompositionLocalOf { UiLook.Classic }
val LocalExpressiveContrast = staticCompositionLocalOf { ExpressiveContrast.Standard }
val LocalWholphinTokens = staticCompositionLocalOf { defaultWholphinTokens() }

private fun defaultWholphinTokens(): WholphinTokens =
    wholphinTokens(
        look = UiLook.Classic,
        contrast = ExpressiveContrast.Standard,
        materialScheme = darkColorScheme(),
        motionScheme = MotionScheme.standard(),
        reduced = false,
    )

/** Build the semantic colour set from the active Material colour scheme. */
fun wholphinColors(
    scheme: ColorScheme,
    contrast: ExpressiveContrast,
): WholphinColors {
    // Contrast adjusts the base roles; the semantic live and focus tokens stay distinct from
    // error so a live badge never reads as a failure and vice versa.
    val live = Color(0xFFE5484D)
    val liveContainer = lerp(scheme.surface, live, if (contrast == ExpressiveContrast.Standard) 0.24f else 0.32f)
    return WholphinColors(
        live = live,
        onLive = Color.White,
        liveContainer = liveContainer,
        onLiveContainer = if (contrast == ExpressiveContrast.Standard) scheme.onSurface else scheme.onSurface,
        liveText = lerp(live, scheme.onSurface, 0.25f),
        recording = live,
        success = Color(0xFF4CAF7A),
        warning = Color(0xFFE0A030),
        focusRim = scheme.onSurface.copy(alpha = 0.9f),
        focusRimOnSelected = scheme.onPrimary.copy(alpha = 0.9f),
        focusContainer = scheme.secondaryContainer,
        onFocusContainer = scheme.onSecondaryContainer,
        selectedContainer = scheme.primaryContainer,
        onSelectedContainer = scheme.onPrimaryContainer,
        selectedIndicator = scheme.primary,
        hoverOverlay = scheme.onSurface.copy(alpha = 0.08f),
        pressedOverlay = scheme.onSurface.copy(alpha = 0.12f),
        draggedOverlay = scheme.onSurface.copy(alpha = 0.16f),
        disabledContainer = scheme.onSurface.copy(alpha = 0.12f),
        disabledContent = scheme.onSurface.copy(alpha = 0.38f),
    )
}

fun wholphinTokens(
    look: UiLook,
    contrast: ExpressiveContrast,
    materialScheme: ColorScheme,
    motionScheme: MotionScheme,
    reduced: Boolean,
): WholphinTokens =
    WholphinTokens(
        look = look,
        contrast = contrast,
        color = wholphinColors(materialScheme, contrast),
        shape = WholphinShapes(),
        space = WholphinSpace(),
        size = WholphinSizes(),
        elevation = WholphinElevation(),
        motion = WholphinMotion(expressive = look == UiLook.Expressive, scheme = motionScheme, reduced = reduced),
    )

/**
 * The two contrast levels, expressed as separated role movements.
 *
 * Each pair moves apart, never together: in a dark scheme containers and surfaces darken while
 * their inks lighten toward white; in a light scheme containers and surfaces lighten while their
 * inks darken toward black. Solid accents (primary, secondary, tertiary) move away from the mode
 * background so their on-colours gain contrast, and borders strengthen for focus visibility.
 */
private class ContrastShift(
    val t: Float,
    val dark: Boolean,
) {
    private val inkPole = if (dark) Color.White else Color.Black
    private val awayPole = if (dark) Color.Black else Color.White

    /** Surfaces: slightly deeper in dark, slightly brighter in light. */
    fun surface(c: Color) = lerp(c, awayPole, 0.12f * t)

    /** Text and on-colours: toward the mode's ink pole. */
    fun ink(c: Color) = lerp(c, inkPole, 0.36f * t)

    /** Solid accent containers: a little further from the page background. */
    fun accent(c: Color) = lerp(c, inkPole, 0.14f * t)

    /** On-colours over solid accents: toward the opposite pole from the accent. */
    fun onAccent(c: Color) = lerp(c, if (dark) Color.Black else Color.White, 0.30f * t)

    /** Tonal containers: away from their on-colours. */
    fun container(c: Color) = lerp(c, awayPole, 0.10f * t)

    /** Borders and outlines: stronger separation from the page. */
    fun border(c: Color) = lerp(c, inkPole, 0.22f * t)
}

/** The base scheme with a stronger contrast table applied for the chosen level. */
fun applyExpressiveContrast(
    scheme: ColorScheme,
    contrast: ExpressiveContrast,
    dark: Boolean,
): ColorScheme {
    if (contrast == ExpressiveContrast.Standard) return scheme
    val s = ContrastShift(if (contrast == ExpressiveContrast.Medium) 0.5f else 1f, dark)
    val surface = s.surface(scheme.surface)
    return scheme.copy(
        surface = surface,
        background = s.surface(scheme.background),
        onSurface = s.ink(scheme.onSurface),
        onBackground = s.ink(scheme.onBackground),
        onSurfaceVariant = s.ink(scheme.onSurfaceVariant),
        primary = s.accent(scheme.primary),
        onPrimary = s.onAccent(scheme.onPrimary),
        primaryContainer = s.container(scheme.primaryContainer),
        onPrimaryContainer = s.ink(scheme.onPrimaryContainer),
        secondary = s.accent(scheme.secondary),
        onSecondary = s.onAccent(scheme.onSecondary),
        secondaryContainer = s.container(scheme.secondaryContainer),
        onSecondaryContainer = s.ink(scheme.onSecondaryContainer),
        tertiary = s.accent(scheme.tertiary),
        onTertiary = s.onAccent(scheme.onTertiary),
        tertiaryContainer = s.container(scheme.tertiaryContainer),
        onTertiaryContainer = s.ink(scheme.onTertiaryContainer),
        error = s.accent(scheme.error),
        onError = s.onAccent(scheme.onError),
        errorContainer = s.container(scheme.errorContainer),
        onErrorContainer = s.ink(scheme.onErrorContainer),
        outline = s.border(scheme.outline),
        inversePrimary = s.accent(scheme.inversePrimary),
    )
}

/** Contrast table for the TV Material scheme, mirroring [applyExpressiveContrast]. */
fun applyExpressiveContrastTv(
    scheme: androidx.tv.material3.ColorScheme,
    contrast: ExpressiveContrast,
    dark: Boolean,
): androidx.tv.material3.ColorScheme {
    if (contrast == ExpressiveContrast.Standard) return scheme
    val s = ContrastShift(if (contrast == ExpressiveContrast.Medium) 0.5f else 1f, dark)
    val surface = s.surface(scheme.surface)
    return scheme.copy(
        surface = surface,
        background = s.surface(scheme.background),
        onSurface = s.ink(scheme.onSurface),
        onBackground = s.ink(scheme.onBackground),
        onSurfaceVariant = s.ink(scheme.onSurfaceVariant),
        primary = s.accent(scheme.primary),
        onPrimary = s.onAccent(scheme.onPrimary),
        primaryContainer = s.container(scheme.primaryContainer),
        onPrimaryContainer = s.ink(scheme.onPrimaryContainer),
        secondary = s.accent(scheme.secondary),
        onSecondary = s.onAccent(scheme.onSecondary),
        secondaryContainer = s.container(scheme.secondaryContainer),
        onSecondaryContainer = s.ink(scheme.onSecondaryContainer),
        tertiary = s.accent(scheme.tertiary),
        onTertiary = s.onAccent(scheme.onTertiary),
        tertiaryContainer = s.container(scheme.tertiaryContainer),
        onTertiaryContainer = s.ink(scheme.onTertiaryContainer),
        surfaceVariant = s.surface(scheme.surfaceVariant),
        border = s.border(scheme.border),
        borderVariant = s.border(scheme.borderVariant),
        inversePrimary = s.accent(scheme.inversePrimary),
    )
}

/**
 * The shared Expressive focus rim: 2.5dp onSurface at 90%, or onPrimary on a primary fill.
 * Kept out of Classic and Glass, which carry their own focus signals.
 */
@Composable
fun Modifier.wholphinFocusRim(
    focused: Boolean,
    selected: Boolean = false,
    shape: Shape = ExpressiveTokens.cardShape,
): Modifier {
    if (!LocalMaterialExpressive.current || !focused) return this
    val tokens = LocalWholphinTokens.current
    val color = if (selected) tokens.color.focusRimOnSelected else tokens.color.focusRim
    return border(tokens.color.focusRimWidth, color, shape)
}

/** Human label for a contrast level, used by the settings row. */
fun ExpressiveContrast.labelRes(): Int =
    when (this) {
        ExpressiveContrast.Standard -> R.string.contrast_standard
        ExpressiveContrast.Medium -> R.string.contrast_medium
        ExpressiveContrast.High -> R.string.contrast_high
    }
