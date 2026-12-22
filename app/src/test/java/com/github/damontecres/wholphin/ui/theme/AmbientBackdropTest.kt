package com.github.damontecres.wholphin.ui.theme

import androidx.compose.ui.graphics.luminance
import com.github.damontecres.wholphin.preferences.AppThemeColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the ambient background table.
 *
 * The background is selected by the theme alone, with no user setting to fall back on, so a new
 * theme must get its own complete palette and its own online wallpaper. Copying the purple entry
 * into a new enum entry would look like the theme setting did nothing.
 */
class AmbientBackdropTest {
    private val themes = AppThemeColors.entries.filterNot { it == AppThemeColors.UNRECOGNIZED }

    @Test
    fun everyThemeHasItsOwnPalette() {
        val bases = themes.map { ambientPalette(it).base }
        assertEquals(themes.size, bases.toSet().size)
        val wallpapers = themes.map { ambientWallpaper(it) }
        assertEquals(themes.size, wallpapers.toSet().size)
    }

    @Test
    fun everyThemeHasItsOwnWallpaper() {
        for (url in themes.map { ambientWallpaper(it) }) {
            assertTrue("wallpaper is not https: $url", url.startsWith("https://"))
            assertTrue("wallpaper is not a sized 16:9 crop: $url", url.contains("w=1920") && url.contains("h=1080"))
        }
    }

    @Test
    fun everyPaletteIsComplete() {
        for (theme in themes) {
            val palette = ambientPalette(theme)
            assertTrue("${theme.name} base is too bright", palette.base.luminance() < 0.12f)
            assertTrue("${theme.name} deep is brighter than base", palette.deep.luminance() <= palette.base.luminance())
            assertTrue("${theme.name} glowA is transparent", palette.glowA.alpha == 1f)
            assertTrue("${theme.name} glowB is transparent", palette.glowB.alpha == 1f)
        }
    }

    @Test
    fun unrecognizedFallsBackToPurple() {
        assertEquals(
            ambientPalette(AppThemeColors.PURPLE),
            ambientPalette(AppThemeColors.UNRECOGNIZED),
        )
        assertEquals(
            ambientWallpaper(AppThemeColors.PURPLE),
            ambientWallpaper(AppThemeColors.UNRECOGNIZED),
        )
    }
}
