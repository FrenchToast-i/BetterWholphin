package com.github.damontecres.wholphin.services

import android.app.SearchManager
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import com.github.damontecres.wholphin.data.CurrentUser
import com.github.damontecres.wholphin.data.RestoredSession
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.preferences.update
import com.github.damontecres.wholphin.test.assertIs
import com.github.damontecres.wholphin.test.currentUser
import com.github.damontecres.wholphin.test.movie
import com.github.damontecres.wholphin.test.server
import com.github.damontecres.wholphin.test.user
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.successQueryResult
import com.github.damontecres.wholphin.ui.successResponse
import com.github.damontecres.wholphin.ui.toServerString
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.api.operations.ItemsApi
import org.jellyfin.sdk.api.operations.UserLibraryApi
import org.jellyfin.sdk.model.UUID
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.UserItemDataDto
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import org.jellyfin.sdk.model.api.request.GetResumeItemsRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [30])
class IntentServiceTest {
    private val api: ApiClient = mockk()
    private val serverRepository: ServerRepository = mockk()
    private val userPreferencesService: UserPreferencesService = mockk()
    private val userLibraryApi: UserLibraryApi = mockk()
    private val itemsApi: ItemsApi = mockk()

    lateinit var intentService: IntentService

    private val serverId = UUID.randomUUID()
    private val userId = UUID.randomUUID()
    private val currentUser = currentUser(serverId, userId)
    private val itemId = UUID.randomUUID()

    private val protectedCurrentUser =
        CurrentUser(
            server(serverId),
            user(serverId, userId).copy(pin = "1234"),
        )

    @Before
    fun setup() {
        intentService = IntentService(api, serverRepository, userPreferencesService)
        every { api.userLibraryApi } returns userLibraryApi
        every { api.itemsApi } returns itemsApi
        coEvery { userLibraryApi.getItem(itemId) } returns successResponse(movie(itemId))
    }

    private fun setupPreferences(block: AppPreferences.Builder.() -> Unit) {
        every { userPreferencesService.flow } returns
            flow {
                emit(
                    UserPreferences(
                        AppPreferences.getDefaultInstance().update(block),
                        null,
                    ),
                )
            }
    }

    private fun setupAutoSignInUnprotected() {
        setupPreferences {
            signInAutomatically = true
        }
        every { serverRepository.current } returns MutableStateFlow<CurrentUser?>(currentUser)
        coEvery { serverRepository.restoreLastSession() } returns
            RestoredSession.Success(currentUser)
        coEvery { serverRepository.tryChangeUser(serverId, userId) } returns currentUser
    }

    @Test
    fun `Test auto sign in with unprotected profile`() =
        runTest {
            setupAutoSignInUnprotected()

            val intent = Intent()
            val result = intentService.prepare(intent)
            assertNull(result)

            coVerify { serverRepository.restoreLastSession() }
        }

    @Test
    fun `Test auto sign disabled in with unprotected profile`() =
        runTest {
            setupPreferences {
                signInAutomatically = false
            }
            every { serverRepository.current } returns MutableStateFlow<CurrentUser?>(currentUser)
            coEvery { serverRepository.restoreLastSession() } returns
                RestoredSession.Success(currentUser)
            coEvery { serverRepository.tryChangeUser(serverId, userId) } returns currentUser

            val intent = Intent()
            val result = intentService.prepare(intent)
            assertTrue(result is IntentResult.Error)

            coVerify(exactly = 0) { serverRepository.tryChangeUser(serverId, userId) }
        }

    @Test
    fun `Test auto sign in, hot load, with protected profile`() =
        runTest {
            setupPreferences {
                signInAutomatically = true
            }
            every { serverRepository.current } returns MutableStateFlow<CurrentUser?>(protectedCurrentUser)
            coEvery { serverRepository.tryChangeUser(serverId, userId) } returns null
            coEvery { serverRepository.restoreLastSession() } returns
                RestoredSession.ServerOnly(protectedCurrentUser.server)

            val intent = Intent()
            val result = intentService.prepare(intent)
            assertTrue(result is IntentResult.Error)

            coVerify(exactly = 0) { serverRepository.tryChangeUser(serverId, userId) }
        }

    @Test
    fun `Test auto sign in, cold load, with protected profile`() =
        runTest {
            setupPreferences {
                signInAutomatically = true
            }
            every { serverRepository.current } returns MutableStateFlow<CurrentUser?>(null)
            coEvery { serverRepository.tryChangeUser(serverId, userId) } returns null
            coEvery { serverRepository.restoreLastSession() } returns
                RestoredSession.ServerOnly(protectedCurrentUser.server)

            val intent = Intent()
            val result = intentService.prepare(intent)
            assertTrue(result is IntentResult.Error)

            coVerify(exactly = 1) { serverRepository.restoreLastSession() }
        }

    @Test
    fun `Test auto sign in, no current user`() =
        runTest {
            setupPreferences {
                signInAutomatically = true
            }
            every { serverRepository.current } returns MutableStateFlow<CurrentUser?>(null)
            coEvery { serverRepository.restoreLastSession() } returns RestoredSession.None
//            coEvery { serverRepository.restoreSession(serverId, userId) } returns protectedCurrentUser

            val intent = Intent()
            val result = intentService.prepare(intent)
            assertTrue(result is IntentResult.Error)

            coVerify(exactly = 0) { serverRepository.tryChangeUser(serverId, userId) }
        }

    @Test
    fun `Test user specified with unprotected profile`() =
        runTest {
            setupPreferences {
                signInAutomatically = true
            }
            every { serverRepository.current } returns MutableStateFlow<CurrentUser?>(null)
            coEvery { serverRepository.tryChangeUser(serverId, userId) } returns currentUser
            coEvery { serverRepository.restoreLastSession() } returns
                RestoredSession.Success(currentUser)

            val intent =
                Intent().apply {
                    putExtra(IntentService.INTENT_SERVER_ID, serverId.toServerString())
                    putExtra(IntentService.INTENT_USER_ID, userId.toServerString())
                }
            val result = intentService.prepare(intent)
            assertNull(result)

            coVerify(exactly = 1) { serverRepository.tryChangeUser(serverId, userId) }
        }

    @Test
    fun `Test user specified with protected profile`() =
        runTest {
            setupPreferences {
                signInAutomatically = true
            }
            every { serverRepository.current } returns MutableStateFlow<CurrentUser?>(null)
            coEvery { serverRepository.tryChangeUser(serverId, userId) } returns null
//            coEvery { serverRepository.restoreLastSession() } returns
//                RestoredSession.ServerOnly(protectedCurrentUser.server)

            val intent =
                Intent().apply {
                    putExtra(IntentService.INTENT_SERVER_ID, serverId.toServerString())
                    putExtra(IntentService.INTENT_USER_ID, userId.toServerString())
                }
            val result = intentService.prepare(intent)
            assertTrue(result is IntentResult.Error)

            coVerify(exactly = 1) { serverRepository.tryChangeUser(serverId, userId) }
        }

    @Test
    fun `Test user specified does not exist`() =
        runTest {
            setupPreferences {
                signInAutomatically = true
            }
            every { serverRepository.current } returns MutableStateFlow<CurrentUser?>(null)
            coEvery { serverRepository.tryChangeUser(serverId, userId) } returns null

            val intent =
                Intent().apply {
                    putExtra(IntentService.INTENT_SERVER_ID, serverId.toServerString())
                    putExtra(IntentService.INTENT_USER_ID, userId.toServerString())
                }
            val result = intentService.prepare(intent)
            assertTrue(result is IntentResult.Error)

            coVerify(exactly = 1) { serverRepository.tryChangeUser(serverId, userId) }
        }

    @Test
    fun `Test parseIntent with view item`() =
        runTest {
            setupAutoSignInUnprotected()

            val intent =
                Intent().apply {
                    action = Intent.ACTION_VIEW
                    putExtra("itemId", itemId.toString())
                }
            val result = intentService.parseIntent(intent)
            assertIs<IntentResult.Target>(result)

            val destinations = result.destinations
            assertEquals(1, destinations.size)
            assertTrue(result.addHomeToBackStack)
            val first = destinations.first()
            assertIs<Destination.MediaItem>(first)

            assertEquals(itemId, first.itemId)

            coVerify { userLibraryApi.getItem(itemId) }
        }

    @Test
    fun `Test parseIntent with view and no itemId`() =
        runTest {
            setupAutoSignInUnprotected()

            val intent =
                Intent().apply {
                    action = Intent.ACTION_VIEW
                }
            val result = intentService.parseIntent(intent)
            assertIs<IntentResult.Target>(result)

            val destinations = result.destinations
            assertEquals(0, destinations.size)
            assertTrue(result.addHomeToBackStack)

            coVerify(exactly = 0) { userLibraryApi.getItem(itemId) }
        }

    @Test
    fun `Test parseIntent with view and switch user`() =
        runTest {
            setupAutoSignInUnprotected()

            val newUserId = UUID.randomUUID()
            val newServerId = UUID.randomUUID()
            val newCurrentUser = currentUser(newServerId, newUserId)

            every { serverRepository.current } returns MutableStateFlow<CurrentUser?>(currentUser)
            coEvery {
                serverRepository.tryChangeUser(
                    newServerId,
                    newUserId,
                )
            } returns newCurrentUser

            val intent =
                Intent().apply {
                    action = Intent.ACTION_VIEW
                    putExtra("userId", newUserId.toString())
                    putExtra("serverId", newServerId.toString())
                }
            val result = intentService.parseIntent(intent)
            assertIs<IntentResult.Target>(result)

            val destinations = result.destinations
            assertEquals(0, destinations.size)
            assertTrue(result.addHomeToBackStack)

            coVerify(exactly = 0) { serverRepository.tryChangeUser(serverId, userId) }
            coVerify { serverRepository.tryChangeUser(newServerId, newUserId) }
            coVerify(exactly = 0) { userLibraryApi.getItem(itemId) }
        }

    @Test
    fun `Test parseIntent with view, itemId, and switch user`() =
        runTest {
            setupAutoSignInUnprotected()

            val newUserId = UUID.randomUUID()
            val newServerId = UUID.randomUUID()
            val newCurrentUser = currentUser(newServerId, newUserId)

            every { serverRepository.current } returns MutableStateFlow<CurrentUser?>(currentUser)
            coEvery {
                serverRepository.tryChangeUser(
                    newServerId,
                    newUserId,
                )
            } returns newCurrentUser

            val intent =
                Intent().apply {
                    action = Intent.ACTION_VIEW
                    putExtra("userId", newUserId.toString())
                    putExtra("serverId", newServerId.toString())
                    putExtra("itemId", itemId.toString())
                }
            val result = intentService.parseIntent(intent)
            assertIs<IntentResult.Target>(result)

            val destinations = result.destinations
            assertEquals(1, destinations.size)
            assertTrue(result.addHomeToBackStack)
            val first = destinations.first()
            assertIs<Destination.MediaItem>(first)

            assertEquals(itemId, first.itemId)

            coVerify(exactly = 0) { serverRepository.tryChangeUser(serverId, userId) }
            coVerify { serverRepository.tryChangeUser(newServerId, newUserId) }
            coVerify { userLibraryApi.getItem(itemId) }
        }

    @Test
    fun `Test parseIntent with search`() =
        runTest {
            setupAutoSignInUnprotected()

            val intent =
                Intent().apply {
                    action = Intent.ACTION_SEARCH
                }
            val result = intentService.parseIntent(intent)
            assertIs<IntentResult.Target>(result)

            val destinations = result.destinations
            assertEquals(1, destinations.size)
            assertTrue(result.addHomeToBackStack)
            val first = destinations.first()
            assertIs<Destination.Search>(first)

            assertEquals("", first.query)
        }

    @Test
    fun `Test parseIntent with search data URL`() =
        runTest {
            setupAutoSignInUnprotected()

            val intent =
                Intent().apply {
                    action = Intent.ACTION_VIEW
                    data = "wholphin://search".toUri()
                }
            val result = intentService.parseIntent(intent)
            assertIs<IntentResult.Target>(result)

            val destinations = result.destinations
            assertEquals(1, destinations.size)
            assertTrue(result.addHomeToBackStack)
            val first = destinations.first()
            assertIs<Destination.Search>(first)

            assertEquals("", first.query)
        }

    @Test
    fun `Test parseIntent with search query`() =
        runTest {
            setupAutoSignInUnprotected()

            val query = "query123"
            val intent =
                Intent().apply {
                    action = Intent.ACTION_SEARCH
                    putExtra(SearchManager.QUERY, query)
                }
            val result = intentService.parseIntent(intent)
            assertIs<IntentResult.Target>(result)

            val destinations = result.destinations
            assertEquals(1, destinations.size)
            assertTrue(result.addHomeToBackStack)
            val first = destinations.first()
            assertIs<Destination.Search>(first)

            assertEquals(query, first.query)
        }

    @Test
    fun `Test parseIntent with play but no itemId`() =
        runTest {
            setupAutoSignInUnprotected()

            val intent =
                Intent().apply {
                    action = IntentService.ACTION_PLAYBACK
                }
            val result = intentService.parseIntent(intent)
            assertIs<IntentResult.Error>(result)
        }

    @Test
    fun `Test parseIntent with play itemId`() =
        runTest {
            setupAutoSignInUnprotected()

            val intent =
                Intent().apply {
                    action = IntentService.ACTION_PLAYBACK
                    putExtra("itemId", itemId.toString())
                }
            val result = intentService.parseIntent(intent)
            assertIs<IntentResult.Target>(result)

            val destinations = result.destinations
            assertEquals(2, destinations.size)
            assertTrue(result.addHomeToBackStack)
            val first = destinations.first()
            val second = destinations[1]
            assertIs<Destination.MediaItem>(first)
            assertIs<Destination.Playback>(second)

            assertEquals(itemId, first.itemId)
            assertEquals(itemId, second.itemId)

            coVerify { userLibraryApi.getItem(itemId) }
        }

    @Test
    fun `Test parseIntent with play itemId and params`() =
        runTest {
            setupAutoSignInUnprotected()

            val position = 4_000L
            val shuffle = true
            val intent =
                Intent().apply {
                    action = IntentService.ACTION_PLAYBACK
                    putExtra("itemId", itemId.toString())
                    putExtra("position", position)
                    putExtra("shuffle", shuffle)
                }
            val result = intentService.parseIntent(intent)
            assertIs<IntentResult.Target>(result)

            val destinations = result.destinations
            assertEquals(2, destinations.size)
            assertTrue(result.addHomeToBackStack)
            val first = destinations.first()
            val second = destinations[1]
            assertIs<Destination.MediaItem>(first)
            assertIs<Destination.Playback>(second)

            assertEquals(itemId, first.itemId)
            assertEquals(itemId, second.itemId)
            assertEquals(shuffle, second.shuffle)
            assertEquals(position, second.positionMs)

            coVerify { userLibraryApi.getItem(itemId) }
        }

    @Test
    fun `Test parseIntent with search data uri`() =
        runTest {
            setupAutoSignInUnprotected()

            val intent =
                Intent().apply {
                    data = Uri.parse("wholphin://search?query=Avengers+Endgame")
                }
            val result = intentService.parseIntent(intent)
            assertIs<IntentResult.Target>(result)
            val first = result.destinations.single()
            assertIs<Destination.Search>(first)
            assertEquals("Avengers Endgame", first.query)
        }

    @Test
    fun `Test parseIntent with media play from search voice command`() =
        runTest {
            setupAutoSignInUnprotected()
            every { serverRepository.currentUser } returns currentUser.user
            val voiceMovie = movie(name = "Alien")
            coEvery { itemsApi.getItems(any<GetItemsRequest>()) } returns
                successQueryResult(listOf(movie(name = "Alien Resurrection"), voiceMovie))

            val intent =
                Intent().apply {
                    action = IntentService.ACTION_MEDIA_PLAY_FROM_SEARCH
                    putExtra(SearchManager.QUERY, "Alien")
                }
            val result = intentService.parseIntent(intent)
            assertIs<IntentResult.Target>(result)
            assertEquals(2, result.destinations.size)
            val detail = result.destinations[0]
            val playback = result.destinations[1]
            assertIs<Destination.MediaItem>(detail)
            assertIs<Destination.Playback>(playback)
            assertEquals(voiceMovie.id, detail.itemId)
            assertEquals(voiceMovie.id, playback.itemId)
        }

    @Test
    fun `Test parseIntent with media play from search falls back to search`() =
        runTest {
            setupAutoSignInUnprotected()
            every { serverRepository.currentUser } returns currentUser.user
            coEvery { itemsApi.getItems(any<GetItemsRequest>()) } returns successQueryResult(emptyList())

            val intent =
                Intent().apply {
                    action = IntentService.ACTION_MEDIA_PLAY_FROM_SEARCH
                    putExtra(SearchManager.QUERY, "Not Owned")
                }
            val result = intentService.parseIntent(intent)
            assertIs<IntentResult.Target>(result)
            val first = result.destinations.single()
            assertIs<Destination.Search>(first)
            assertEquals("Not Owned", first.query)
        }

    @Test
    fun `Test parseIntent with resume deep link picks newest continue watching item`() =
        runTest {
            setupAutoSignInUnprotected()
            every { serverRepository.currentUser } returns currentUser.user
            val older = movie(name = "Older")
            val newestId = UUID.randomUUID()
            val positionTicks = 300_000L * 10_000L // 5 minutes in 100ns ticks
            val newest =
                movie(id = newestId, name = "Newest").copy(
                    userData =
                        UserItemDataDto(
                            playbackPositionTicks = positionTicks,
                            playCount = 0,
                            isFavorite = false,
                            lastPlayedDate = LocalDateTime.now(),
                            played = false,
                            key = "",
                            itemId = newestId,
                        ),
                )
            coEvery { itemsApi.getResumeItems(any<GetResumeItemsRequest>()) } returns
                successQueryResult(listOf(older, newest))

            val intent =
                Intent().apply {
                    action = Intent.ACTION_VIEW
                    data = Uri.parse("wholphin://resume")
                }
            val result = intentService.parseIntent(intent)
            assertIs<IntentResult.Target>(result)
            assertEquals(2, result.destinations.size)
            val detail = result.destinations[0]
            val playback = result.destinations[1]
            assertIs<Destination.MediaItem>(detail)
            assertIs<Destination.Playback>(playback)
            assertEquals(newestId, detail.itemId)
            assertEquals(newestId, playback.itemId)
            assertEquals(300_000L, playback.positionMs)
        }

    @Test
    fun `Test parseIntent with view path deep link`() =
        runTest {
            setupAutoSignInUnprotected()

            val intent = Intent().apply { data = Uri.parse("wholphin://movie/$itemId") }
            val result = intentService.parseIntent(intent)
            assertIs<IntentResult.Target>(result)
            val first = result.destinations.single()
            assertIs<Destination.MediaItem>(first)
            assertEquals(itemId, first.itemId)
            coVerify { userLibraryApi.getItem(itemId) }
        }

    @Test
    fun `Test parseIntent with play path deep link`() =
        runTest {
            setupAutoSignInUnprotected()

            val intent = Intent().apply { data = Uri.parse("wholphin://play/$itemId") }
            val result = intentService.parseIntent(intent)
            assertIs<IntentResult.Target>(result)
            assertEquals(2, result.destinations.size)
            val playback = result.destinations[1]
            assertIs<Destination.Playback>(playback)
            assertEquals(itemId, playback.itemId)
        }

    @Test
    fun `Test parseIntent keeps episode resolution for a view link`() =
        runTest {
            setupAutoSignInUnprotected()
            val episodeId = UUID.randomUUID()
            val seriesId = UUID.randomUUID()
            val seasonId = UUID.randomUUID()
            val episodeDto =
                org.jellyfin.sdk.model.api.BaseItemDto(
                    id = episodeId,
                    type = BaseItemKind.EPISODE,
                    name = "Pilot",
                    seriesId = seriesId,
                    seasonId = seasonId,
                    indexNumber = 1,
                    parentIndexNumber = 1,
                )
            coEvery { userLibraryApi.getItem(episodeId) } returns successResponse(episodeDto)

            val intent =
                Intent().apply {
                    action = Intent.ACTION_VIEW
                    data = Uri.parse("wholphin://episode/$episodeId")
                }
            val result = intentService.parseIntent(intent)
            assertIs<IntentResult.Target>(result)
            val first = result.destinations.single()
            assertIs<Destination.SeriesOverview>(first)
            assertEquals(seriesId, first.itemId)
            assertEquals(episodeId, first.seasonEpisode?.episodeId)
        }

    @Test
    fun `Test parseIntent with view link to a missing item falls back to home`() =
        runTest {
            setupAutoSignInUnprotected()
            val missingId = UUID.randomUUID()
            coEvery { userLibraryApi.getItem(missingId) } throws RuntimeException("not found")

            val intent = Intent().apply { data = Uri.parse("wholphin://movie/$missingId") }
            val result = intentService.parseIntent(intent)
            assertIs<IntentResult.Target>(result)
            assertTrue(result.destinations.isEmpty())
            assertTrue(result.addHomeToBackStack)
        }

    @Test
    fun `Test parseIntent with unknown link host falls back to home`() =
        runTest {
            setupAutoSignInUnprotected()

            val intent =
                Intent().apply {
                    action = Intent.ACTION_VIEW
                    data = Uri.parse("wholphin://unknown/thing")
                }
            val result = intentService.parseIntent(intent)
            assertIs<IntentResult.Target>(result)
            assertTrue(result.destinations.isEmpty())
            assertTrue(result.addHomeToBackStack)
        }

    @Test
    fun `Test parseIntent with malformed play link reports an error`() =
        runTest {
            setupAutoSignInUnprotected()

            val intent = Intent().apply { data = Uri.parse("wholphin://play/not-a-uuid") }
            val result = intentService.parseIntent(intent)
            assertIs<IntentResult.Error>(result)
        }

    @Test
    fun `Test parseIntent resume deep link resumes the newest episode at its saved position`() =
        runTest {
            setupAutoSignInUnprotected()
            every { serverRepository.currentUser } returns currentUser.user
            val episodeId = UUID.randomUUID()
            val seriesId = UUID.randomUUID()
            val seasonId = UUID.randomUUID()
            val positionTicks = 300_000L * 10_000L
            val episode =
                org.jellyfin.sdk.model.api.BaseItemDto(
                    id = episodeId,
                    type = BaseItemKind.EPISODE,
                    name = "Pilot",
                    seriesId = seriesId,
                    seasonId = seasonId,
                    indexNumber = 1,
                    parentIndexNumber = 1,
                    userData =
                        UserItemDataDto(
                            playbackPositionTicks = positionTicks,
                            playCount = 0,
                            isFavorite = false,
                            lastPlayedDate = LocalDateTime.now(),
                            played = false,
                            key = "",
                            itemId = episodeId,
                        ),
                )
            coEvery { itemsApi.getResumeItems(any<GetResumeItemsRequest>()) } returns
                successQueryResult(listOf(episode))

            val intent =
                Intent().apply {
                    action = Intent.ACTION_VIEW
                    data = Uri.parse("wholphin://resume")
                }
            val result = intentService.parseIntent(intent)
            assertIs<IntentResult.Target>(result)
            assertEquals(2, result.destinations.size)
            val detail = result.destinations[0]
            val playback = result.destinations[1]
            assertIs<Destination.SeriesOverview>(detail)
            assertEquals(seriesId, detail.itemId)
            assertEquals(episodeId, detail.seasonEpisode?.episodeId)
            assertIs<Destination.Playback>(playback)
            assertEquals(episodeId, playback.itemId)
            assertEquals(300_000L, playback.positionMs)
        }

    @Test
    fun `Test parseIntent with play using URL data and view action`() =
        runTest {
            setupAutoSignInUnprotected()

            val intent =
                Intent().apply {
                    action = Intent.ACTION_VIEW
                    data = "wholphin://play?itemId=$itemId".toUri()
                }
            val result = intentService.parseIntent(intent)
            assertIs<IntentResult.Target>(result)

            val destinations = result.destinations
            assertEquals(2, destinations.size)
            assertTrue(result.addHomeToBackStack)
            val first = destinations.first()
            val second = destinations[1]
            assertIs<Destination.MediaItem>(first)
            assertIs<Destination.Playback>(second)

            assertEquals(itemId, first.itemId)
            assertEquals(itemId, second.itemId)

            coVerify { userLibraryApi.getItem(itemId) }
        }

    @Test
    fun `Test parseIntent with play using URL data and play action`() =
        runTest {
            setupAutoSignInUnprotected()

            val intent =
                Intent().apply {
                    action = IntentService.ACTION_PLAYBACK
                    data = "wholphin://play?itemId=$itemId".toUri()
                }
            val result = intentService.parseIntent(intent)
            assertIs<IntentResult.Target>(result)

            val destinations = result.destinations
            assertEquals(2, destinations.size)
            assertTrue(result.addHomeToBackStack)
            val first = destinations.first()
            val second = destinations[1]
            assertIs<Destination.MediaItem>(first)
            assertIs<Destination.Playback>(second)

            assertEquals(itemId, first.itemId)
            assertEquals(itemId, second.itemId)

            coVerify { userLibraryApi.getItem(itemId) }
        }
}
