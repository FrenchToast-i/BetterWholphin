package com.github.damontecres.wholphin.preferences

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
}
