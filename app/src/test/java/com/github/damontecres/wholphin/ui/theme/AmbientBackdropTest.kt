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
 * theme must get its own complete scene. Copying the purple style into a new enum entry would look
 * like the theme setting did nothing.
 */
class AmbientBackdropTest {
    private val themes = AppThemeColors.entries.filterNot { it == AppThemeColors.UNRECOGNIZED }

    @Test
    fun everyThemeHasItsOwnScene() {
        val scenes = themes.map { ambientStyle(it).scene }
        assertEquals(themes.size, scenes.toSet().size)
        assertEquals(themes.size, AmbientScene.entries.size)
    }

    @Test
    fun everyStyleIsComplete() {
        for (theme in themes) {
            val style = ambientStyle(theme)
            assertTrue("${theme.name} base is too bright", style.base.luminance() < 0.12f)
            assertTrue("${theme.name} deep is brighter than base", style.deep.luminance() <= style.base.luminance())
            assertTrue("${theme.name} loop is too fast", style.durationMillis in 30_000..90_000)
            val colors =
                listOf(
                    style.glowA,
                    style.glowB,
                    style.glowC,
                    style.ribbonA,
                    style.ribbonB,
                    style.ribbonC,
                    style.accent,
                    style.highlight,
                )
            assertTrue("${theme.name} has a transparent accent", colors.all { it.alpha == 1f })
        }
    }

    @Test
    fun unrecognizedFallsBackToPurple() {
        assertEquals(
            ambientStyle(AppThemeColors.PURPLE),
            ambientStyle(AppThemeColors.UNRECOGNIZED),
        )
    }
}
