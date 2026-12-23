package com.github.damontecres.wholphin.services

import android.content.Context
import androidx.datastore.core.DataStore
import com.github.damontecres.wholphin.data.JellyfinServerDao
import com.github.damontecres.wholphin.data.MostRecentServerProvider
import com.github.damontecres.wholphin.data.PlaybackLanguageChoiceDao
import com.github.damontecres.wholphin.data.RememberedTabDao
import com.github.damontecres.wholphin.data.SeerrServerDao
import com.github.damontecres.wholphin.data.SeriesTrackChoiceDao
import com.github.damontecres.wholphin.preferences.AppPreference
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.preferences.ChristmasSnowLevel
import com.github.damontecres.wholphin.preferences.updateInterfacePreferences
import com.github.damontecres.wholphin.util.Version
import io.mockk.mockk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** In-memory DataStore so the test never touches the file system. */
private class FakeAppPreferencesStore(
    initial: AppPreferences,
) : DataStore<AppPreferences> {
    private val state = MutableStateFlow(initial)
    override val data: Flow<AppPreferences> = state

    override suspend fun updateData(transform: suspend (t: AppPreferences) -> AppPreferences): AppPreferences {
        val updated = transform(state.value)
        state.value = updated
        return updated
    }
}

/**
 * The Christmas decorations use non-proto3 defaults (lights on, Medium snow). Fresh installs get
 * them from [com.github.damontecres.wholphin.preferences.AppPreferencesSerializer]; upgraded
 * installs must get the same values once, and an install that already ran the migration must keep
 * whatever the household later chose.
 */
class AppUpgradeHandlerMigrationTest {
    private fun handler(store: DataStore<AppPreferences>): AppUpgradeHandler =
        AppUpgradeHandler(
            context = mockk<Context>(relaxed = true),
            appPreferences = store,
            seerrServerDao = mockk<SeerrServerDao>(relaxed = true),
            serverDao = mockk<JellyfinServerDao>(relaxed = true),
            rememberedTabDao = mockk<RememberedTabDao>(relaxed = true),
            mostRecentServerProvider = mockk<MostRecentServerProvider>(relaxed = true),
            playbackLanguageChoiceDao = mockk<PlaybackLanguageChoiceDao>(relaxed = true),
            seriesTrackChoiceDao = mockk<SeriesTrackChoiceDao>(relaxed = true),
        )

    @Test
    fun `upgrade from 1_22 turns Christmas lights on and snow to medium`() =
        runBlocking {
            val store =
                FakeAppPreferencesStore(
                    AppPreferences.getDefaultInstance().updateInterfacePreferences {
                        christmasLights = false
                        christmasSnow = ChristmasSnowLevel.CHRISTMAS_SNOW_LOW
                    },
                )
            handler(store).upgradeApp(
                previous = Version.fromString("1.22.0-0-g0000000"),
                current = Version.fromString("1.23.1"),
                appPreferences = store,
            )
            val prefs = store.data.first()
            assertTrue(prefs.interfacePreferences.christmasLights)
            assertEquals(
                ChristmasSnowLevel.CHRISTMAS_SNOW_MEDIUM,
                prefs.interfacePreferences.christmasSnow,
            )
            assertEquals(AppPreference.ChristmasLights.defaultValue, prefs.interfacePreferences.christmasLights)
        }

    @Test
    fun `upgrade from 1_23 keeps the household's Christmas choices`() =
        runBlocking {
            val store =
                FakeAppPreferencesStore(
                    AppPreferences.getDefaultInstance().updateInterfacePreferences {
                        christmasLights = false
                        christmasSnow = ChristmasSnowLevel.CHRISTMAS_SNOW_HIGH
                    },
                )
            handler(store).upgradeApp(
                previous = Version.fromString("1.23.0-0-g0000000"),
                current = Version.fromString("1.23.1"),
                appPreferences = store,
            )
            val prefs = store.data.first()
            assertFalse(prefs.interfacePreferences.christmasLights)
            assertEquals(
                ChristmasSnowLevel.CHRISTMAS_SNOW_HIGH,
                prefs.interfacePreferences.christmasSnow,
            )
        }
}
