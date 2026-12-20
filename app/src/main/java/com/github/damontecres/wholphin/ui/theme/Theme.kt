package com.github.damontecres.wholphin.ui.theme

import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Shapes
import com.github.damontecres.wholphin.preferences.AppThemeColors
import com.github.damontecres.wholphin.ui.theme.colors.BlueThemeColors
import com.github.damontecres.wholphin.ui.theme.colors.BoldBlueThemeColors
import com.github.damontecres.wholphin.ui.theme.colors.BrownThemeColors
import com.github.damontecres.wholphin.ui.theme.colors.ChristmasThemeColors
import com.github.damontecres.wholphin.ui.theme.colors.GreenThemeColors
import com.github.damontecres.wholphin.ui.theme.colors.OledThemeColors
import com.github.damontecres.wholphin.ui.theme.colors.OrangeThemeColors
import com.github.damontecres.wholphin.ui.theme.colors.PurpleThemeColors
import com.github.damontecres.wholphin.ui.theme.colors.RedThemeColors

val LocalTheme =
    compositionLocalOf<AppThemeColors> { AppThemeColors.PURPLE }

fun getThemeColors(appThemeColors: AppThemeColors): ThemeColors =
    when (appThemeColors) {
        AppThemeColors.PURPLE -> PurpleThemeColors
        AppThemeColors.BLUE -> BlueThemeColors
        AppThemeColors.GREEN -> GreenThemeColors
        AppThemeColors.ORANGE -> OrangeThemeColors
        AppThemeColors.OLED_BLACK -> OledThemeColors
        AppThemeColors.BOLD_BLUE -> BoldBlueThemeColors
        AppThemeColors.RED -> RedThemeColors
        AppThemeColors.BROWN -> BrownThemeColors
        AppThemeColors.CHRISTMAS -> ChristmasThemeColors
        AppThemeColors.UNRECOGNIZED -> PurpleThemeColors
    }

/**
 * Compose Material shapes for Liquid Glass.
 *
 * Glass mode uses the TV shape scale in `androidx.tv.material3`; Material's own components
 * (dialogs, loading, menus) should round their corners to the same radii rather than keeping
 * the nearly square stock scale.
 */
private val GlassMaterialShapes =
    androidx.compose.material3.Shapes(
        extraSmall = GlassShapes.extraSmall,
        small = GlassShapes.small,
        medium = GlassShapes.medium,
        large = GlassShapes.large,
        extraLarge = GlassShapes.extraLarge,
    )

@Composable
fun WholphinTheme(
    darkTheme: Boolean = true,
    appThemeColors: AppThemeColors = AppThemeColors.PURPLE,
    // Glass and Expressive are their own design systems, including typeface and shapes. They
    // are passed in rather than read from composition locals because this theme wraps the
    // providers.
    liquidGlass: Boolean = false,
    materialExpressive: Boolean = false,
    expressiveContrast: ExpressiveContrast = ExpressiveContrast.Standard,
    content: @Composable () -> Unit,
) {
    // Three looks share one palette: Liquid Glass, Material 3 Expressive, and the original
    // classic Material interface. Glass always wins if an old store has both flags set.
    val expressive = materialExpressive && !liquidGlass
    val themeColors = getThemeColors(appThemeColors)

    val baseScheme =
        when {
            darkTheme -> themeColors.darkScheme
            else -> themeColors.lightScheme
        }
    // Glass mode is monochrome by design: focus is a lit white surface with black type, the same
    // signal the top bar uses. Leaving the palette's lavender in place makes the one focusable
    // row inside a glass sheet look like a widget from a different app.
    val colorScheme =
        if (liquidGlass) {
            baseScheme.copy(
                primary = Color.White,
                onPrimary = Color.Black,
                primaryContainer = Color.White,
                onPrimaryContainer = Color.Black,
                // The accent of a monochrome interface is white: progress, sliders and seek bars
                // all read their fill from `border` in this app, and a lavender spinner over
                // glass looks like a widget from the theme the user turned off.
                border = Color.White,
                secondary = Color.White,
                tertiary = Color.White,
                onSurface = Color.White,
                onBackground = Color.White,
                onSurfaceVariant = Color.White.copy(alpha = 0.78f),
                // A focused list row fills with `inverseSurface` (a light slab in the dark
                // scheme), which on a glass sheet reads as a lavender widget from another app.
                // Dark glass plus white type keeps settings part of the material.
                inverseSurface = Color.Black.copy(alpha = 0.38f),
                inverseOnSurface = Color.White,
            )
        } else {
            baseScheme
        }

    val materialScheme =
        if (liquidGlass) {
            themeColors.darkSchemeMaterial
        } else {
            if (darkTheme) themeColors.darkSchemeMaterial else themeColors.lightSchemeMaterial
        }
    // Contrast is an Expressive-only derived table: Standard is the untouched palette, so
    // Classic and Glass keep exactly the colours they always had.
    val contrastedMaterialScheme =
        if (expressive) {
            applyExpressiveContrast(materialScheme, expressiveContrast, darkTheme)
        } else {
            materialScheme
        }
    val contrastedTvScheme =
        if (expressive && expressiveContrast != ExpressiveContrast.Standard) {
            applyExpressiveContrastTv(colorScheme, expressiveContrast, darkTheme)
        } else {
            colorScheme
        }

    // The rest of the app (TV Material) does not read the Compose Material motion scheme, so the
    // same official scheme is provided locally for cards, buttons, tabs and surfaces to ask for.
    // Glass keeps the calmer standard scheme; the expressive interface gets the real thing.
    val motionScheme = if (expressive) MotionScheme.expressive() else MotionScheme.standard()
    val reduceMotion = rememberReduceMotion()
    val look =
        when {
            liquidGlass -> UiLook.Glass
            expressive -> UiLook.Expressive
            else -> UiLook.Classic
        }
    val tokens =
        wholphinTokens(
            look = look,
            contrast = expressiveContrast,
            materialScheme = contrastedMaterialScheme,
            motionScheme = motionScheme,
            reduced = reduceMotion,
        )

    CompositionLocalProvider(
        LocalTheme provides appThemeColors,
        LocalMotionScheme provides motionScheme,
        LocalReduceMotion provides reduceMotion,
        LocalUiLook provides look,
        LocalExpressiveContrast provides expressiveContrast,
        LocalWholphinTokens provides tokens,
    ) {
        // Official Material 3 Expressive theme for the Compose Material components the app uses
        // (dialogs, menus, loading indicators and wavy progress). The TV design system needs its
        // own MaterialTheme because tv-material has a separate theme type; both share the palette.
        // Classic keeps the stock Material 3 type and shape scales; glass uses its own rounded
        // scale; the Expressive toggle uses the Expressive type and shape scales in both.
        MaterialExpressiveTheme(
            colorScheme = contrastedMaterialScheme,
            motionScheme = motionScheme,
            shapes =
                when {
                    liquidGlass -> GlassMaterialShapes
                    expressive -> ExpressiveMaterialShapes
                    else -> androidx.compose.material3.Shapes()
                },
            typography =
                when {
                    liquidGlass -> GlassMaterialTypography
                    expressive -> ExpressiveMaterialTypography
                    else -> androidx.compose.material3.Typography()
                },
        ) {
            MaterialTheme(
                colorScheme = contrastedTvScheme,
                typography =
                    when {
                        liquidGlass -> GlassTypography
                        expressive -> ExpressiveTvTypography
                        else -> AppTypography
                    },
                // Glass has no sharp corners. The scale catches every component that does not set
                // its own shape (settings rows, sliders, plain surfaces); panels, cards and pills
                // already carry their own radii. Classic keeps the stock scale.
                shapes =
                    when {
                        liquidGlass -> GlassShapes
                        expressive -> ExpressiveTvShapes
                        else -> Shapes()
                    },
                content = content,
            )
        }
    }
}
