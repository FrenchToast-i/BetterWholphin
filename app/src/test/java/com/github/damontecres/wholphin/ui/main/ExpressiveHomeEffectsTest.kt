package com.github.damontecres.wholphin.ui.main

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import com.github.damontecres.wholphin.services.ExtractedColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpressiveHomeEffectsTest {
    @Test
    fun missingPaletteFallsBackToTheme() {
        val palette = (null as ExtractedColors?).toAmbientPalette()
        assertFalse(palette.primary.isSpecified)
        assertFalse(palette.secondary.isSpecified)
        assertFalse(palette.tertiary.isSpecified)
    }

    @Test
    fun unspecifiedColorsStayUnspecified() {
        val palette = ExtractedColors.DEFAULT.toAmbientPalette()
        assertFalse(palette.primary.isSpecified)
        assertFalse(palette.secondary.isSpecified)
        assertFalse(palette.tertiary.isSpecified)
    }

    @Test
    fun specifiedColorsAreLiftedAndOpaque() {
        val primary = Color(0xFF203040)
        val secondary = Color(0xFF405060)
        val palette = ExtractedColors(primary, secondary, Color.Unspecified).toAmbientPalette()
        assertTrue(palette.primary.isSpecified)
        assertTrue(palette.secondary.isSpecified)
        assertFalse(palette.tertiary.isSpecified)
        assertEquals(1f, palette.primary.alpha, 0.0001f)
        // Lifting moves each channel toward white, never away from it.
        assertTrue(palette.primary.red >= primary.red)
        assertTrue(palette.primary.green >= primary.green)
        assertTrue(palette.primary.blue >= primary.blue)
        assertTrue(palette.primary.red > primary.red)
        assertTrue(palette.primary != palette.secondary)
    }

    @Test
    fun liveFixtureTitleSplitsOnAt() {
        assertEquals("Cavaliers" to "Magic", splitLiveFixtureTitle("Cavaliers at Magic"))
        assertEquals("Dallas Mavericks" to "Brooklyn Nets", splitLiveFixtureTitle("  Dallas Mavericks AT Brooklyn Nets "))
    }

    @Test
    fun liveFixtureTitleWithoutTwoSidesIsNotSplit() {
        assertNull(splitLiveFixtureTitle("NFL GameDay"))
        assertNull(splitLiveFixtureTitle("at Magic"))
        assertNull(splitLiveFixtureTitle("Cavaliers at"))
        assertNull(splitLiveFixtureTitle(""))
    }
}
