package com.github.damontecres.wholphin.preferences

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The look toggle is exclusive: Liquid Glass wins over an old profile with both flags set. */
class ExpressiveUiTest {
    @Test
    fun expressiveOffWhenToggleOff() {
        assertFalse(resolveExpressiveUi(liquidGlass = false, materialExpressive = false))
    }

    @Test
    fun expressiveOnWhenToggleOnAndGlassOff() {
        assertTrue(resolveExpressiveUi(liquidGlass = false, materialExpressive = true))
    }

    @Test
    fun glassWinsWhenBothAreOn() {
        assertFalse(resolveExpressiveUi(liquidGlass = true, materialExpressive = true))
    }

    @Test
    fun glassOnWithExpressiveOffStaysGlass() {
        assertFalse(resolveExpressiveUi(liquidGlass = true, materialExpressive = false))
    }
}
