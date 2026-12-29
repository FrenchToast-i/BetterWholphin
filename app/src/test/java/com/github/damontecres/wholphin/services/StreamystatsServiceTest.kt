package com.github.damontecres.wholphin.services

import androidx.datastore.core.DataStore
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.JellyfinServer
import com.github.damontecres.wholphin.data.model.JellyfinUser
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.preferences.InterfacePreferences
import com.github.damontecres.wholphin.ui.toServerString
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response as OkHttpResponse
import okhttp3.ResponseBody.Companion.toResponseBody
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.Response
import org.jellyfin.sdk.api.client.extensions.systemApi
import org.jellyfin.sdk.api.operations.SystemApi
import org.jellyfin.sdk.model.UUID
import org.jellyfin.sdk.model.api.PublicSystemInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The network half of Streamystats, with no network.
 *
 * A real OkHttp client answers through a script interceptor so the request is inspected exactly
 * as sent: the viewer's own Jellyfin token, the server name from the connected server's public
 * system info, and the recommendation query parameters. No real token or server is used here.
 */
class StreamystatsServiceTest {
    private val base = "http://192.168.1.88:3000"
    private val userId = UUID.randomUUID()
    private val serverId = UUID.randomUUID()

    private class Script(
        val answer: (Request) -> OkHttpResponse,
    ) : Interceptor {
        val requests = mutableListOf<Request>()

        override fun intercept(chain: Interceptor.Chain): OkHttpResponse {
            requests += chain.request()
            return answer(chain.request())
        }
    }

    private fun respond(
        request: Request,
        code: Int,
        body: String,
    ): OkHttpResponse =
        OkHttpResponse
            .Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code == 200) "OK" else "Error")
            .body(body.toResponseBody())
            .build()

    private fun appPreferences(url: String = base): AppPreferences =
        AppPreferences
            .newBuilder()
            .setInterfacePreferences(
                InterfacePreferences
                    .newBuilder()
                    .setStreamystatsUrl(url),
            ).build()

    private fun user(
        token: String? = "viewer-token",
        id: UUID = userId,
    ) = JellyfinUser(
        rowId = 1,
        id = id,
        name = "Main",
        serverId = serverId,
        accessToken = token,
        pin = null,
    )

    private fun service(
        script: Script,
        currentUser: JellyfinUser? = user(),
        publicServerName: String? = "sullivan-server",
    ): StreamystatsService {
        val prefs = mockk<DataStore<AppPreferences>>(relaxed = true)
        every { prefs.data } returns MutableStateFlow(appPreferences())
        val serverRepository = mockk<ServerRepository>(relaxed = true)
        every { serverRepository.currentUser } returns currentUser
        // A different stored name proves the public system info is the source of truth.
        every { serverRepository.currentServer } returns
            JellyfinServer(serverId, "stored-display-name", "http://192.168.1.88:8096", "10.11.11")
        val apiClient = mockk<ApiClient>()
        val systemApi = mockk<SystemApi>()
        every { apiClient.systemApi } returns systemApi
        coEvery { systemApi.getPublicSystemInfo() } returns
            Response(
                PublicSystemInfo(
                    id = serverId.toServerString(),
                    serverName = publicServerName,
                    version = "10.11.11",
                ),
                200,
                emptyMap(),
            )
        val accountPreferencesService = mockk<AccountPreferencesService>(relaxed = true)
        every { accountPreferencesService.current } returns MutableStateFlow(AccountPreferences.Default)
        return StreamystatsService(
            OkHttpClient.Builder().addInterceptor(script).build(),
            prefs,
            serverRepository,
            apiClient,
            accountPreferencesService,
        )
    }

    @Test
    fun `request carries the viewer token and the public server name`() =
        runTest {
            val itemId = "11111111-1111-1111-1111-111111111111"
            val script =
                Script {
                    respond(
                        it,
                        200,
                        """
                        {"data":[{
                          "item":{"id":"$itemId","name":"Thor: The Dark World","type":"Movie","genres":["Action"]},
                          "similarity":0.91,
                          "basedOn":[{"name":"Thor"}],
                          "reason":"Because you watched Thor: The Dark World"
                        }]}
                        """.trimIndent(),
                    )
                }

            val result = service(script).recommendations(userId)

            val request = script.requests.single()
            assertEquals("/api/recommendations", request.url.encodedPath)
            assertEquals("sullivan-server", request.url.queryParameter("serverName"))
            assertEquals("MediaBrowser Token=\"viewer-token\"", request.header("Authorization"))
            assertNull(request.url.queryParameter("api_key"))
            assertEquals("12", request.url.queryParameter("limit"))
            assertEquals("all", request.url.queryParameter("type"))
            assertEquals("true", request.url.queryParameter("includeBasedOn"))
            assertEquals("true", request.url.queryParameter("includeReasons"))
            assertEquals(1, result.size)
            assertEquals(itemId, result.single().itemId)
            assertEquals("Because you watched Thor: The Dark World", result.single().reason)
        }

    @Test
    fun `no request is sent without the signed-in viewer token`() =
        runTest {
            var fetched = false
            val script =
                Script {
                    fetched = true
                    respond(it, 200, """{"data":[]}""")
                }

            assertEquals(emptyList<StreamystatsRecommendation>(), service(script, currentUser = null).recommendations(userId))
            assertEquals(emptyList<StreamystatsRecommendation>(), service(script, currentUser = user(token = " ")).recommendations(userId))
            assertTrue(script.requests.isEmpty())
            assertEquals(false, fetched)
        }

    @Test
    fun `a different viewer id is not allowed to use the current user's token`() =
        runTest {
            val script = Script { respond(it, 200, """{"data":[]}""") }
            val result =
                service(script, currentUser = user(id = UUID.randomUUID()))
                    .recommendations(userId)
            assertEquals(emptyList<StreamystatsRecommendation>(), result)
            assertTrue(script.requests.isEmpty())
        }
}
