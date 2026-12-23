package com.github.damontecres.wholphin.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.preferences.AppThemeColors
import com.github.damontecres.wholphin.preferences.ChristmasSnowLevel
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass

/**
 * How dense one snow level draws the app-wide field.
 *
 * All three levels are deliberately light: the snow falls over the whole interface, not behind a
 * single hero, so even [ChristmasSnowLevel.CHRISTMAS_SNOW_HIGH] stays a quiet weather layer and
 * never a blizzard over copy. [front] fades the big foreground flakes harder than the rest.
 */
internal data class SnowVisual(
    val count: Int,
    val alpha: Float,
    val front: Float,
)

internal fun snowVisual(level: ChristmasSnowLevel): SnowVisual =
    when (level) {
        ChristmasSnowLevel.CHRISTMAS_SNOW_LOW -> SnowVisual(count = 24, alpha = 0.42f, front = 0.25f)
        ChristmasSnowLevel.CHRISTMAS_SNOW_HIGH -> SnowVisual(count = 64, alpha = 0.62f, front = 0.48f)
        ChristmasSnowLevel.CHRISTMAS_SNOW_MEDIUM,
        ChristmasSnowLevel.UNRECOGNIZED,
        -> SnowVisual(count = 40, alpha = 0.52f, front = 0.38f)
    }

/**
 * Whether the app-wide Christmas decorations are shown.
 *
 * They belong to the Christmas theme and are hidden while the viewer is in a player or another
 * full-screen video surface: snow over a film or a multi-view wall is noise over the picture.
 */
internal fun shouldShowAppChristmasEffects(
    theme: AppThemeColors,
    destination: Destination?,
): Boolean = theme == AppThemeColors.CHRISTMAS && destination?.isPlayerSurface != true

/**
 * The app-wide Christmas dressing: snow across the frame and, when enabled, a string of warm
 * bulbs along the top edge.
 *
 * Composed once over the navigation host so every page (Home, libraries, search, settings) shares
 * one field; the player destinations are excluded by [shouldShowAppChristmasEffects]. Snow is
 * drawn first and the bulbs on top. Neither takes focus or pointer input. When the shell provides
 * a shared backdrop clock (Glass, and every look while these decorations are on), both layers
 * ride it like every other slow moving decoration; reduced motion draws a still snow field and
 * freezes the bulb twinkle. Snow has no glow halo over copy. The top string sits above the nav host so the bulbs
 * hang over the top bar in every look.
 */
@Composable
internal fun AppChristmasEffects(
    lights: Boolean,
    snow: ChristmasSnowLevel,
    modifier: Modifier = Modifier,
) {
    val visual = remember(snow) { snowVisual(snow) }
    // Glass has a floating top bar 20dp below the top edge (the Live TV mini bar starts just
    // below it). The full 30dp string reached down over the bar labels, so Glass hangs a
    // shorter string inside that top margin; the bulbs still twinkle over every page.
    val glass = LocalLiquidGlass.current
    Box(modifier = modifier) {
        Snowfall(
            modifier = Modifier.fillMaxSize(),
            count = visual.count,
            alpha = visual.alpha,
            glow = false,
            front = visual.front,
        )
        if (lights) {
            ChristmasLights(
                modifier =
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth(),
                bulbCount = 26,
                height = if (glass) 12.dp else 30.dp,
            )
        }
    }
}
