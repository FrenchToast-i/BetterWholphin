package com.github.damontecres.wholphin.services

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import com.github.damontecres.wholphin.data.JellyfinServerDao
import com.github.damontecres.wholphin.data.MostRecentServerProvider
import com.github.damontecres.wholphin.data.PlaybackLanguageChoiceDao
import com.github.damontecres.wholphin.data.RememberedTabDao
import com.github.damontecres.wholphin.data.SeerrServerDao
import com.github.damontecres.wholphin.data.SeriesTrackChoiceDao
import com.github.damontecres.wholphin.preferences.AppPreference
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.preferences.AppPreferencesSerializer
import com.github.damontecres.wholphin.preferences.ChristmasSnowLevel
import com.github.damontecres.wholphin.preferences.updateInterfacePreferences
import com.github.damontecres.wholphin.util.Version
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * The Christmas decorations use non-proto3 defaults (lights on, Medium snow). Fresh installs get
 * them from [AppPreferencesSerializer]; upgraded installs must get the same values once, and an
 * install that already ran the migration must keep whatever the household later chose.
 */
class AppUpgradeHandlerMigrationTest {
    @get:Rule
    val temporaryFolder: TemporaryFolder =
        TemporaryFolder
            .builder()
            .assureDeletion()
            .build()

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
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val store =
                DataStoreFactory.create(
                    serializer = AppPreferencesSerializer(),
                    produceFile = { File(temporaryFolder.root, "upgrade_122.pb") },
                    scope = scope,
                )
            try {
                // Simulate a store written before the Christmas settings existed: proto3 zero
                // values for both fields.
                store.updateData {
                    it.updateInterfacePreferences {
                        christmasLights = false
                        christmasSnow = ChristmasSnowLevel.CHRISTMAS_SNOW_LOW
                    }
                }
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
            } finally {
                scope.cancel()
            }
        }

    @Test
    fun `upgrade from 1_23 keeps the household's Christmas choices`() =
        runBlocking {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val store =
                DataStoreFactory.create(
                    serializer = AppPreferencesSerializer(),
                    produceFile = { File(temporaryFolder.root, "upgrade_123.pb") },
                    scope = scope,
                )
            try {
                store.updateData {
                    it.updateInterfacePreferences {
                        christmasLights = false
                        christmasSnow = ChristmasSnowLevel.CHRISTMAS_SNOW_HIGH
                    }
                }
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
            } finally {
                scope.cancel()
            }
        }
}
