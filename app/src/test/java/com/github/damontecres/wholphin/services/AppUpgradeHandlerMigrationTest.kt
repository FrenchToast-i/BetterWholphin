package com.github.damontecres.wholphin.services

import android.content.Context
import androidx.datastore.core.DataStore
import com.github.damontecres.wholphin.data.CurrentUser
import com.github.damontecres.wholphin.data.JellyfinServerDao
import com.github.damontecres.wholphin.data.MostRecentServerProvider
import com.github.damontecres.wholphin.data.PlaybackLanguageChoiceDao
import com.github.damontecres.wholphin.data.RememberedTabDao
import com.github.damontecres.wholphin.data.SeerrServerDao
import com.github.damontecres.wholphin.data.SeriesTrackChoiceDao
import com.github.damontecres.wholphin.preferences.AppPreference
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.data.model.JellyfinServerUsers
import com.github.damontecres.wholphin.preferences.ChristmasSnowLevel
import com.github.damontecres.wholphin.preferences.update
import com.github.damontecres.wholphin.preferences.updateInterfacePreferences
import com.github.damontecres.wholphin.test.server
import com.github.damontecres.wholphin.test.user
import com.github.damontecres.wholphin.util.Version
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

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

    /**
     * An in-app update can jump from 1.0.7 straight to the current version. The migration of the
     * most recent server must key on the old version, not the new one, or every skipped update
     * forgets the signed-in profile.
     */
    @Test
    fun `upgrade from 1_0_7 migrates the most recent server when skipping releases`() =
        runBlocking {
            val serverId = UUID.randomUUID()
            val userId = UUID.randomUUID()
            val server = server(serverId)
            val user = user(serverId, userId)
            val store =
                FakeAppPreferencesStore(
                    AppPreferences.getDefaultInstance().update {
                        currentServerId = serverId.toString()
                        currentUserId = userId.toString()
                    },
                )
            val serverDao = mockk<JellyfinServerDao>(relaxed = true)
            every { serverDao.getServer(serverId) } returns JellyfinServerUsers(server, listOf(user))
            val provider = mockk<MostRecentServerProvider>(relaxed = true)
            val handler =
                AppUpgradeHandler(
                    context = mockk<Context>(relaxed = true),
                    appPreferences = store,
                    seerrServerDao = mockk<SeerrServerDao>(relaxed = true),
                    serverDao = serverDao,
                    rememberedTabDao = mockk<RememberedTabDao>(relaxed = true),
                    mostRecentServerProvider = provider,
                    playbackLanguageChoiceDao = mockk<PlaybackLanguageChoiceDao>(relaxed = true),
                    seriesTrackChoiceDao = mockk<SeriesTrackChoiceDao>(relaxed = true),
                )
            handler.upgradeApp(
                previous = Version.fromString("1.0.7"),
                current = Version.fromString("1.25.2"),
                appPreferences = store,
            )
            coVerify { provider.save(CurrentUser(server, user)) }
            val prefs = store.data.first()
            assertEquals("", prefs.currentServerId)
            assertEquals("", prefs.currentUserId)
        }
}
