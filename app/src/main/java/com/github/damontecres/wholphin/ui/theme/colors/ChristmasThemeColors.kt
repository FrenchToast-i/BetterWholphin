package com.github.damontecres.wholphin.ui.theme.colors

import androidx.compose.ui.graphics.Color
import androidx.tv.material3.darkColorScheme
import androidx.tv.material3.lightColorScheme
import com.github.damontecres.wholphin.ui.theme.ThemeColors

/**
 * Christmas: evergreen by candlelight, brass ribbon and a holly red accent.
 *
 * The dark scheme is the one most people watch on, so it leads: a deep spruce field (not black,
 * which is the OLED theme's job), warm cream type, and a red that only lights focus, progress and
 * small marks — a red surface would read as an error.
 */
val ChristmasThemeColors =
    object : ThemeColors {
        val primaryLight = Color(0xFF1B5E3A)
        val onPrimaryLight = Color(0xFFFFFFFF)
        val primaryContainerLight = Color(0xFF2E7D52)
        val onPrimaryContainerLight = Color(0xFFE6F4EA)
        val secondaryLight = Color(0xFF8C6D1F)
        val onSecondaryLight = Color(0xFFFFFFFF)
        val secondaryContainerLight = Color(0xFFE9D8A6)
        val onSecondaryContainerLight = Color(0xFF3E2F00)
        val tertiaryLight = Color(0xFFB3261E)
        val onTertiaryLight = Color(0xFFFFFFFF)
        val tertiaryContainerLight = Color(0xFFE8B4B0)
        val onTertiaryContainerLight = Color(0xFF5B0B08)
        val errorLight = Color(0xFFBA1A1A)
        val onErrorLight = Color(0xFFFFFFFF)
        val errorContainerLight = Color(0xFFFFDAD6)
        val onErrorContainerLight = Color(0xFF93000A)
        val backgroundLight = Color(0xFFFFFBF4)
        val onBackgroundLight = Color(0xFF231F1A)
        val surfaceLight = Color(0xFFFFFBF4)
        val onSurfaceLight = Color(0xFF231F1A)
        val surfaceVariantLight = Color(0xFFEDE5D6)
        val onSurfaceVariantLight = Color(0xFF4F4639)
        val scrimLight = Color(0xFF000000)
        val inverseSurfaceLight = Color(0xFF3A332B)
        val inverseOnSurfaceLight = Color(0xFFF7F0E4)
        val inversePrimaryLight = Color(0xFF9AD6B2)

        val primaryDark = Color(0xFF9AD6B2)
        val onPrimaryDark = Color(0xFF00391F)
        val primaryContainerDark = Color(0xFF1F5A3C)
        val onPrimaryContainerDark = Color(0xFFC4EED5)
        val secondaryDark = Color(0xFFE9C46A)
        val onSecondaryDark = Color(0xFF3E2F00)
        val secondaryContainerDark = Color(0xFF4A3B10)
        val onSecondaryContainerDark = Color(0xFFF7E2B0)
        val tertiaryDark = Color(0xFFF4B6AE)
        val onTertiaryDark = Color(0xFF5B0B08)
        val tertiaryContainerDark = Color(0xFF7A1D18)
        val onTertiaryContainerDark = Color(0xFFFFDAD6)
        val errorDark = Color(0xFFFFB4AB)
        val onErrorDark = Color(0xFF690005)
        val errorContainerDark = Color(0xFF93000A)
        val onErrorContainerDark = Color(0xFFFFDAD6)
        val backgroundDark = Color(0xFF0E1A14)
        val onBackgroundDark = Color(0xFFEFEAE0)
        val surfaceDark = Color(0xFF0E1A14)
        val onSurfaceDark = Color(0xFFEFEAE0)
        val surfaceVariantDark = Color(0xFF26332B)
        val onSurfaceVariantDark = Color(0xFFCFC8B8)
        val scrimDark = Color(0xFF000000)
        val inverseSurfaceDark = Color(0xFFEFEAE0)
        val inverseOnSurfaceDark = Color(0xFF2A251E)
        val inversePrimaryDark = Color(0xFF2E7D52)

        override val lightSchemeMaterial: androidx.compose.material3.ColorScheme =
            androidx.compose.material3.lightColorScheme(
                primary = primaryLight,
                onPrimary = onPrimaryLight,
                primaryContainer = primaryContainerLight,
                onPrimaryContainer = onPrimaryContainerLight,
                secondary = secondaryLight,
                onSecondary = onSecondaryLight,
                secondaryContainer = secondaryContainerLight,
                onSecondaryContainer = onSecondaryContainerLight,
                tertiary = tertiaryLight,
                onTertiary = onTertiaryLight,
                tertiaryContainer = tertiaryContainerLight,
                onTertiaryContainer = onTertiaryContainerLight,
                error = errorLight,
                onError = onErrorLight,
                errorContainer = errorContainerLight,
                onErrorContainer = onErrorContainerLight,
                background = backgroundLight,
                onBackground = onBackgroundLight,
                surface = surfaceLight,
                onSurface = onSurfaceLight,
                surfaceVariant = surfaceVariantLight,
                onSurfaceVariant = onSurfaceVariantLight,
                scrim = scrimLight,
                inverseSurface = inverseSurfaceLight,
                inverseOnSurface = inverseOnSurfaceLight,
                inversePrimary = inversePrimaryLight,
            )

        override val lightScheme =
            lightColorScheme(
                primary = primaryLight,
                onPrimary = onPrimaryLight,
                primaryContainer = primaryContainerLight,
                onPrimaryContainer = onPrimaryContainerLight,
                secondary = secondaryLight,
                onSecondary = onSecondaryLight,
                secondaryContainer = secondaryContainerLight,
                onSecondaryContainer = onSecondaryContainerLight,
                tertiary = tertiaryLight,
                onTertiary = onTertiaryLight,
                tertiaryContainer = tertiaryContainerLight,
                onTertiaryContainer = onTertiaryContainerLight,
                error = errorLight,
                onError = onErrorLight,
                errorContainer = errorContainerLight,
                onErrorContainer = onErrorContainerLight,
                background = backgroundLight,
                onBackground = onBackgroundLight,
                surface = surfaceLight,
                onSurface = onSurfaceLight,
                surfaceVariant = surfaceVariantLight,
                onSurfaceVariant = onSurfaceVariantLight,
                scrim = scrimLight,
                inverseSurface = inverseSurfaceLight,
                inverseOnSurface = inverseOnSurfaceLight,
                inversePrimary = inversePrimaryLight,
                border = inversePrimaryLight,
            )

        override val darkSchemeMaterial =
            androidx.compose.material3.darkColorScheme(
                primary = primaryDark,
                onPrimary = onPrimaryDark,
                primaryContainer = primaryContainerDark,
                onPrimaryContainer = onPrimaryContainerDark,
                secondary = secondaryDark,
                onSecondary = onSecondaryDark,
                secondaryContainer = secondaryContainerDark,
                onSecondaryContainer = onSecondaryContainerDark,
                tertiary = tertiaryDark,
                onTertiary = onTertiaryDark,
                tertiaryContainer = tertiaryContainerDark,
                onTertiaryContainer = onTertiaryContainerDark,
                error = errorDark,
                onError = onErrorDark,
                errorContainer = errorContainerDark,
                onErrorContainer = onErrorContainerDark,
                background = backgroundDark,
                onBackground = onBackgroundDark,
                surface = surfaceDark,
                onSurface = onSurfaceDark,
                surfaceVariant = surfaceVariantDark,
                onSurfaceVariant = onSurfaceVariantDark,
                scrim = scrimDark,
                inverseSurface = inverseSurfaceDark,
                inverseOnSurface = inverseOnSurfaceDark,
                inversePrimary = inversePrimaryDark,
            )

        override val darkScheme =
            darkColorScheme(
                primary = primaryDark,
                onPrimary = onPrimaryDark,
                primaryContainer = primaryContainerDark,
                onPrimaryContainer = onPrimaryContainerDark,
                secondary = secondaryDark,
                onSecondary = onSecondaryDark,
                secondaryContainer = secondaryContainerDark,
                onSecondaryContainer = onSecondaryContainerDark,
                tertiary = tertiaryDark,
                onTertiary = onTertiaryDark,
                tertiaryContainer = tertiaryContainerDark,
                onTertiaryContainer = onTertiaryContainerDark,
                error = errorDark,
                onError = onErrorDark,
                errorContainer = errorContainerDark,
                onErrorContainer = onErrorContainerDark,
                background = backgroundDark,
                onBackground = onBackgroundDark,
                surface = surfaceDark,
                onSurface = onSurfaceDark,
                surfaceVariant = surfaceVariantDark,
                onSurfaceVariant = onSurfaceVariantDark,
                scrim = scrimDark,
                inverseSurface = inverseSurfaceDark,
                inverseOnSurface = inverseOnSurfaceDark,
                inversePrimary = inversePrimaryDark,
                // Brass, not cream: this is what focus, progress and the seek fill read from,
                // and a ribbon-gold edge says "selected" without the red an error would use.
                border = secondaryDark.copy(alpha = 0.85f),
            )
    }
