package com.github.damontecres.wholphin.preferences

import com.github.damontecres.wholphin.services.AccountPreferences
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fresh installs start in Liquid Glass mode; the serializer default is what DataStore writes
 * when the preferences file does not exist yet.
 */
class AppPreferencesDefaultTest {
    @Test
    fun `serializer default enables liquid glass`() {
        val defaults = AppPreferencesSerializer().defaultValue
        assertTrue(defaults.interfacePreferences.liquidGlass)
        assertEquals(AppPreference.LiquidGlass.defaultValue, defaults.interfacePreferences.liquidGlass)
        assertTrue(AppPreference.LiquidGlass.defaultValue)
    }

    @Test
    fun `an unmarked old device default resolves to liquid glass`() {
        val oldDevice = InterfacePreferences.getDefaultInstance()
        assertFalse(oldDevice.liquidGlass)
        assertFalse(oldDevice.lookChosen)
        assertTrue(resolveLiquidGlass(AccountPreferences.Default, oldDevice))
        assertFalse(resolveMaterialExpressive(AccountPreferences.Default, oldDevice))
    }

    @Test
    fun `an account choice is kept even when the device is unmarked`() {
        val oldDevice = InterfacePreferences.getDefaultInstance()
        assertFalse(resolveLiquidGlass(AccountPreferences(liquidGlass = false, materialExpressive = false), oldDevice))
        assertTrue(resolveLiquidGlass(AccountPreferences(liquidGlass = true, materialExpressive = false), oldDevice))
        assertFalse(resolveLiquidGlass(AccountPreferences(liquidGlass = false, materialExpressive = true), oldDevice))
        assertTrue(resolveMaterialExpressive(AccountPreferences(liquidGlass = false, materialExpressive = true), oldDevice))
    }

    @Test
    fun `an explicitly chosen device look is kept`() {
        val classic =
            InterfacePreferences
                .newBuilder()
                .setLiquidGlass(false)
                .setLookChosen(true)
                .build()
        assertFalse(resolveLiquidGlass(AccountPreferences.Default, classic))
        val expressive =
            InterfacePreferences
                .newBuilder()
                .setMaterialExpressive(true)
                .build()
        assertFalse(resolveLiquidGlass(AccountPreferences.Default, expressive))
        assertTrue(resolveMaterialExpressive(AccountPreferences.Default, expressive))
    }

    @Test
    fun `serializer default matches the Christmas decoration preferences`() {
        val defaults = AppPreferencesSerializer().defaultValue
        assertEquals(
            AppPreference.ChristmasLights.defaultValue,
            defaults.interfacePreferences.christmasLights,
        )
        assertEquals(
            AppPreference.ChristmasSnow.defaultValue,
            defaults.interfacePreferences.christmasSnow,
        )
        assertTrue(AppPreference.ChristmasLights.defaultValue)
        assertEquals(ChristmasSnowLevel.CHRISTMAS_SNOW_MEDIUM, AppPreference.ChristmasSnow.defaultValue)
    }
}
