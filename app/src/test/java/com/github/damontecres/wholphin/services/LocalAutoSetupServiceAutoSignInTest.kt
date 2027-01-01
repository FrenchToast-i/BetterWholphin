package com.github.damontecres.wholphin.services

import androidx.datastore.core.DataStore
import com.github.damontecres.wholphin.data.CurrentUser
import com.github.damontecres.wholphin.data.JellyfinServerDao
import com.github.damontecres.wholphin.data.MostRecentServer
import com.github.damontecres.wholphin.data.MostRecentServerProvider
import com.github.damontecres.wholphin.data.SeerrServerDao
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.JellyfinServer
import com.github.damontecres.wholphin.data.model.JellyfinServerUsers
import com.github.damontecres.wholphin.data.model.JellyfinUser
import com.github.damontecres.wholphin.preferences.AppPreferences
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.jellyfin.sdk.Jellyfin
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime
import java.util.UUID

class LocalAutoSetupServiceAutoSignInTest {
    private val context = mockk<android.content.Context>(relaxed = true)
    private val jellyfin = mockk<Jellyfin>(relaxed = true)
    private val serverRepository = mockk<ServerRepository>(relaxed = true)
    private val serverDao = mockk<JellyfinServerDao>(relaxed = true)
    private val mostRecentServerProvider = mockk<MostRecentServerProvider>(relaxed = true)
    private val seerrServerRepository = mockk<SeerrServerRepository>(relaxed = true)
    private val seerrServerDao = mockk<SeerrServerDao>(relaxed = true)
    private val accountPreferencesService = mockk<AccountPreferencesService>(relaxed = true)
    private val preferencesDataStore = mockk<DataStore<AppPreferences>>(relaxed = true)
    private val okHttpClient = mockk<OkHttpClient>(relaxed = true)

    private val serverId = UUID.randomUUID()
    private val mainId = UUID.randomUUID()
    private val dadId = UUID.randomUUID()
    private val server = JellyfinServer(serverId, "sullivan-server", "http://127.0.0.1:18096", "10.11.0")
    private val now = ZonedDateTime.now()
    private val main =
        JellyfinUser(
            rowId = 1,
            id = mainId,
            name = "Main",
            serverId = serverId,
            accessToken = "main-token",
            lastUsed = now.minusDays(2),
        )
    private val dad =
        JellyfinUser(
            rowId = 2,
            id = dadId,
            name = "Dad",
            serverId = serverId,
            accessToken = "dad-token",
            lastUsed = now,
        )

    private fun create() =
        LocalAutoSetupService(
            context,
            jellyfin,
            serverRepository,
            serverDao,
            mostRecentServerProvider,
            seerrServerRepository,
            seerrServerDao,
            accountPreferencesService,
            preferencesDataStore,
            okHttpClient,
        )

    @Test
    fun `restores remembered Main even when Dad was used more recently`() =
        runTest {
            every { mostRecentServerProvider.get() } returns
                MostRecentServer.ServerAndUser(serverId, server.url, mainId, "main-token")
            coEvery { serverDao.getServer(serverId) } returns JellyfinServerUsers(server, listOf(dad, main))
            coEvery { serverRepository.changeUser(server, main) } returns CurrentUser(server, main)

            val signedIn = create().tryAutoSignIn(server)

            assertTrue(signedIn)
            coVerify(exactly = 1) { serverRepository.changeUser(server, main) }
            coVerify(exactly = 0) { serverRepository.changeUser(server, dad) }
        }

    @Test
    fun `asks instead of signing in Dad when the remembered account is missing`() =
        runTest {
            val missingId = UUID.randomUUID()
            every { mostRecentServerProvider.get() } returns
                MostRecentServer.ServerAndUser(serverId, server.url, missingId, "gone-token")
            coEvery { serverDao.getServer(serverId) } returns
                JellyfinServerUsers(server, listOf(dad.copy(accessToken = null)))

            val signedIn = create().tryAutoSignIn(server)

            assertFalse(signedIn)
            coVerify(exactly = 0) { serverRepository.changeUser(any(), any()) }
        }

    @Test
    fun `asks instead of signing in Dad when nobody is remembered`() =
        runTest {
            every { mostRecentServerProvider.get() } returns MostRecentServer.Server(serverId, server.url)
            coEvery { serverDao.getServer(serverId) } returns JellyfinServerUsers(server, listOf(dad))

            val signedIn = create().tryAutoSignIn(server)

            assertFalse(signedIn)
            coVerify(exactly = 0) { serverRepository.changeUser(any(), any()) }
        }
}
