package com.github.damontecres.wholphin.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.github.damontecres.wholphin.preferences.AppThemeColors

/**
 * The colours behind a theme's default wallpaper.
 *
 * The ambient background is the default field whenever no artwork is focused (first run, People,
 * empty pages, a cleared backdrop). Each theme pairs an online landscape photo with its own
 * palette: the palette paints the fallback while the photo loads (or when the device is offline)
 * and the soft scrim over the photo, so white interface copy still reads over clear glass.
 */
internal data class AmbientPalette(
    val base: Color,
    val deep: Color,
    val glowA: Color,
    val glowB: Color,
)

/** The per-theme ambient palette table. Base colours follow each theme's dark scheme. */
internal fun ambientPalette(theme: AppThemeColors): AmbientPalette =
    when (theme) {
        AppThemeColors.PURPLE -> AmbientPalette(Color(0xFF120A24), Color(0xFF080313), Color(0xFF7C3AED), Color(0xFFD946EF))
        AppThemeColors.BLUE -> AmbientPalette(Color(0xFF071625), Color(0xFF030A14), Color(0xFF0EA5E9), Color(0xFF2563EB))
        AppThemeColors.GREEN -> AmbientPalette(Color(0xFF07180F), Color(0xFF020C07), Color(0xFF059669), Color(0xFF84CC16))
        AppThemeColors.ORANGE -> AmbientPalette(Color(0xFF240B06), Color(0xFF0F0401), Color(0xFFFF7A2F), Color(0xFFFFB703))
        AppThemeColors.BOLD_BLUE -> AmbientPalette(Color(0xFF050B22), Color(0xFF020413), Color(0xFF2563EB), Color(0xFF06B6D4))
        AppThemeColors.OLED_BLACK -> AmbientPalette(Color(0xFF000000), Color(0xFF000000), Color(0xFF334155), Color(0xFF1E3A5F))
        AppThemeColors.RED -> AmbientPalette(Color(0xFF1D070B), Color(0xFF0B0204), Color(0xFFDC2626), Color(0xFFF43F5E))
        AppThemeColors.BROWN -> AmbientPalette(Color(0xFF1B120B), Color(0xFF0B0603), Color(0xFFB45309), Color(0xFFD97706))
        AppThemeColors.CHRISTMAS -> AmbientPalette(Color(0xFF081912), Color(0xFF030C08), Color(0xFF059669), Color(0xFFB91C1C))
        AppThemeColors.UNRECOGNIZED -> ambientPalette(AppThemeColors.PURPLE)
    }

/**
 * The default online wallpaper for a theme.
 *
 * Each photo is a free Unsplash image that matches the theme's palette: the Christmas theme gets
 * a snowy mountain village lit at dusk, Brown gets desert dunes, and so on. The URLs request a
 * 1920x1080 crop so a television downloads one screen-sized JPEG instead of a full-resolution
 * original, and Coil caches it on disk so returning to the picker costs no network.
 */
internal fun ambientWallpaper(theme: AppThemeColors): String {
    val photo =
        when (theme) {
            AppThemeColors.PURPLE -> "1579398707644-ff84b1e6931f"
            AppThemeColors.BLUE -> "1778513811598-6ac88ef5cdc4"
            AppThemeColors.GREEN -> "1441974231531-c6227db76b6e"
            AppThemeColors.ORANGE -> "1741513543210-c17d608be117"
            AppThemeColors.BOLD_BLUE -> "1682533945500-9e7012432f75"
            AppThemeColors.OLED_BLACK -> "1581610186406-5f6e9f9edbc1"
            AppThemeColors.RED -> "1758391407952-63fa3336b8fc"
            AppThemeColors.BROWN -> "1775321822282-db9fa30688e8"
            AppThemeColors.CHRISTMAS -> "1764067656521-ed9d4994f3d9"
            AppThemeColors.UNRECOGNIZED -> return ambientWallpaper(AppThemeColors.PURPLE)
        }
    return "https://images.unsplash.com/photo-$photo" +
        "?auto=format&fit=crop&crop=entropy&w=1920&h=1080&q=80"
}

/**
 * The default Wholphin background when there is no artwork to show.
 *
 * A theme-matched landscape photograph fills the screen. The photo stays still: a television
 * background sits behind every page for hours, and motion there competes with the interface and
 * keeps the glass pipeline busy on every frame. While the photo loads, or when the device is
 * offline, the theme's palette paints a gradient fallback beneath it, so the background is never
 * black and never flashes. A soft top/bottom scrim keeps white copy and clear glass panes legible.
 */
@Composable
fun WholphinAmbientBackground(
    modifier: Modifier = Modifier,
    theme: AppThemeColors = LocalTheme.current,
) {
    val palette = remember(theme) { ambientPalette(theme) }
    val wallpaper = remember(theme) { ambientWallpaper(theme) }
    val context = LocalContext.current

    Box(modifier.fillMaxSize()) {
        // Palette fallback: visible while the photo loads, and the whole background offline.
        Canvas(Modifier.fillMaxSize()) {
            drawRect(
                Brush.verticalGradient(
                    0f to palette.deep,
                    0.5f to palette.base,
                    1f to palette.deep,
                ),
            )
            val glowA =
                Brush.radialGradient(
                    listOf(palette.glowA.copy(alpha = 0.42f), Color.Transparent),
                    center = Offset(size.width * 0.24f, size.height * 0.28f),
                    radius = size.width * 0.62f,
                )
            drawCircle(glowA, radius = size.width * 0.62f, center = Offset(size.width * 0.24f, size.height * 0.28f))
            val glowB =
                Brush.radialGradient(
                    listOf(palette.glowB.copy(alpha = 0.34f), Color.Transparent),
                    center = Offset(size.width * 0.80f, size.height * 0.72f),
                    radius = size.width * 0.58f,
                )
            drawCircle(glowB, radius = size.width * 0.58f, center = Offset(size.width * 0.80f, size.height * 0.72f))
        }
        AsyncImage(
            model = ImageRequest.Builder(context).data(wallpaper).build(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        // A soft top/bottom scrim keeps white copy and clear glass panes legible over any photo.
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.24f),
                        0.45f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.46f),
                    ),
                ),
        )
    }
}
