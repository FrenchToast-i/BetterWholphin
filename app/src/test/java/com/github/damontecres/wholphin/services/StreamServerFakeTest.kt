package com.github.damontecres.wholphin.services

import androidx.datastore.core.DataStore
import com.github.damontecres.wholphin.preferences.AppPreferences
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Base64

/**
 * The network half of the stream server, with no network.
 *
 * There is no MockWebServer in the project's test dependencies, so the client is a real OkHttp
 * client whose only transport answers from a script: the request is recorded and the response is
 * the one the test wrote. That exercises everything between `fetch` and the socket (the route, the
 * status check, the body decode, the proxy URL) without a port or a thread.
 */
class StreamServerFakeTest {
    private val base = "http://192.168.1.88:8080"

    private class Script(
        val answer: (Request) -> Response,
    ) : Interceptor {
        val requests = mutableListOf<Request>()

        override fun intercept(chain: Interceptor.Chain): Response {
            requests += chain.request()
            return answer(chain.request())
        }
    }

    private fun respond(
        request: Request,
        code: Int,
        body: String,
    ): Response =
        Response
            .Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code == 200) "OK" else "No")
            .body(body.toResponseBody())
            .build()

    /** A service whose preferences never answer: a request would wait forever, so the test fails.
     *
     * A relaxed mock used to answer `data` with an empty flow, and `first()` threw out of
     * `resolve` — a test of "the feature is off" that proved a crash instead. The flow is real and
     * blank, which is exactly what an app that never set an address holds.
     */
    private fun service(script: Script): StreamServerService {
        val prefs = mockk<DataStore<AppPreferences>>(relaxed = true)
        every { prefs.data } returns MutableStateFlow(AppPreferences.getDefaultInstance())
        return StreamServerService(
            OkHttpClient.Builder().addInterceptor(script).build(),
            prefs,
            accountPreferencesService(),
            passThroughPicker(),
        )
    }

    /** A picker that keeps the server's order, so these tests cover the answer decoding only. */
    private fun passThroughPicker(): StreamPicker {
        val picker = mockk<StreamPicker>(relaxed = true)
        coEvery { picker.rank(any(), any()) } answers { secondArg() }
        return picker
    }

    private fun accountPreferencesService(): AccountPreferencesService {
        val service = mockk<AccountPreferencesService>(relaxed = true)
        every { service.current } returns MutableStateFlow(AccountPreferences.Default)
        return service
    }

    /** A service whose preferences name [url] as the stream server. */
    private fun configured(
        script: Script,
        url: String = base,
    ): StreamServerService {
        val prefs = mockk<DataStore<AppPreferences>>(relaxed = true)
        every { prefs.data } returns MutableStateFlow(AppPreferences.getDefaultInstance().withStreamUrl(url))
        return StreamServerService(
            OkHttpClient.Builder().addInterceptor(script).build(),
            prefs,
            accountPreferencesService(),
            passThroughPicker(),
        )
    }

    private fun AppPreferences.withStreamUrl(url: String): AppPreferences =
        toBuilder()
            .setInterfacePreferences(interfacePreferences.toBuilder().setStreamServerUrl(url).build())
            .build()

    private fun json(vararg entries: String) = """{"streams":[${entries.joinToString(",")}]}"""

    private fun b64(s: String) = Base64.getEncoder().encodeToString(s.toByteArray())

    @Test
    fun `a 200 answer with a plain address becomes a proxied source`() =
        runTest {
            val script = Script { respond(it, 200, json("""{"url":"https://cdn.example/a.m3u8"}""")) }
            val result = service(script).fetch(base, "$base/api/stream/movie/550")
            assertEquals(
                listOf("$base/api/proxy?url=https%3A%2F%2Fcdn.example%2Fa.m3u8"),
                (result as StreamResult.Playable).sources.map { it.url },
            )
            assertEquals("$base/api/stream/movie/550", script.requests.single().url.toString())
        }

    @Test
    fun `a base64 entry with headers travels inside the proxy address`() =
        runTest {
            val encoded = b64("""["https://cdn.example/b.m3u8",{"Referer":"https://player.example/"}]""")
            val script = Script { respond(it, 200, json("""{"url":"$encoded"}""")) }
            val result = service(script).fetch(base, "$base/api/stream/movie/1") as StreamResult.Playable
            val url = result.sources.single().url
            assertTrue(url.startsWith("$base/api/proxy?url="))
            val headers = URLDecoder.decode(url.substringAfter("&headers="), "UTF-8")
            assertEquals("""{"Referer":"https://player.example/"}""", headers)
        }

    @Test
    fun `a url-safe base64 entry without padding is decoded`() =
        runTest {
            // Two-byte payloads that change under the standard alphabet, so the flavour matters.
            val payload = """["https://cdn.example/c.m3u8",{"X-Forwarded-Host":"a~b?c"}]"""
            val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(payload.toByteArray())
            val script = Script { respond(it, 200, json("""{"url":"$encoded"}""")) }
            val result = service(script).fetch(base, "$base/api/stream/movie/2") as StreamResult.Playable
            assertEquals(
                "$base/api/proxy?url=https%3A%2F%2Fcdn.example%2Fc.m3u8&headers=%7B%22X-Forwarded-Host%22%3A%22a%7Eb%3Fc%22%7D",
                result.sources.single().url,
            )
        }

    @Test
    fun `a mixed answer keeps every usable source in order`() =
        runTest {
            val script =
                Script {
                    respond(
                        it,
                        200,
                        json(
                            """{"url":"https://pp.example/play/aaa?token=t1"}""",
                            """{"url":"not a url"}""",
                            """{"url":null}""",
                            """{"url":"${b64("""["https://cdn.example/z.m3u8",null]""")}"}""",
                        ),
                    )
                }
            val result = service(script).fetch(base, "$base/api/stream/tv/9/1/3") as StreamResult.Playable
            assertEquals(2, result.sources.size)
            assertEquals("$base/api/proxy?url=https%3A%2F%2Fpp.example%2Fplay%2Faaa%3Ftoken%3Dt1", result.sources[0].url)
        }

    @Test
    fun `an older single stream answer still plays`() =
        runTest {
            val script = Script { respond(it, 200, """{"stream":"${b64("""["$base/api/hls/old/master.m3u8",null]""")}"}""") }
            val result = service(script).fetch(base, "$base/api/stream/movie/3") as StreamResult.Playable
            assertEquals(
                "$base/api/proxy?url=${URLEncoder.encode("$base/api/hls/old/master.m3u8", "UTF-8")}",
                result.sources.single().url,
            )
        }

    @Test
    fun `an empty streams list plays nothing`() =
        runTest {
            val script = Script { respond(it, 200, """{"streams":[]}""") }
            assertEquals(StreamResult.Unavailable, service(script).fetch(base, "$base/api/stream/movie/4"))
        }

    @Test
    fun `a 404 plays nothing`() =
        runTest {
            val script = Script { respond(it, 404, """{"error":"none"}""") }
            assertEquals(StreamResult.Unavailable, service(script).fetch(base, "$base/api/stream/movie/5"))
        }

    @Test
    fun `a 500 plays nothing`() =
        runTest {
            val script = Script { respond(it, 500, "upstream broke") }
            assertEquals(StreamResult.Unavailable, service(script).fetch(base, "$base/api/stream/movie/6"))
        }

    @Test
    fun `a body that is not the server's json plays nothing`() =
        runTest {
            val script = Script { respond(it, 200, "<html>gateway</html>") }
            assertEquals(StreamResult.Unavailable, service(script).fetch(base, "$base/api/stream/movie/7"))
        }

    @Test
    fun `a body with an empty url plays nothing`() =
        runTest {
            val script = Script { respond(it, 200, json("""{"url":""}""")) }
            assertEquals(StreamResult.Unavailable, service(script).fetch(base, "$base/api/stream/movie/8"))
        }

    @Test
    fun `an exception from the transport plays nothing`() =
        runTest {
            val script = Script { throw IOException("no route") }
            assertEquals(StreamResult.Unavailable, service(script).fetch(base, "$base/api/stream/movie/9"))
        }

    @Test
    fun `a show with no episode number is not asked for`() =
        runTest {
            var fetched = false
            val script =
                Script {
                    fetched = true
                    respond(it, 200, json())
                }
            assertEquals(
                StreamResult.Unavailable,
                configured(script).resolve(TmdbItem(id = 1399, mediaType = "tv", name = "Show")),
            )
            assertEquals(false, fetched)
        }

    @Test
    fun `a movie and an episode resolve to their own routes`() =
        runTest {
            val script = Script { respond(it, 200, json("""{"url":"https://cdn.example/m.m3u8"}""")) }
            val service = configured(script)
            service.resolve(TmdbItem(id = 550, mediaType = "movie", title = "Film"))
            service.resolve(TmdbItem(id = 1399, mediaType = "tv", name = "Show", season = 2, episode = 5))
            assertEquals(
                listOf("$base/api/stream/movie/550", "$base/api/stream/tv/1399/2/5"),
                script.requests.map { it.url.toString() },
            )
        }

    @Test
    fun `the service is off without a configured address`() =
        runTest {
            var fetched = false
            val script =
                Script {
                    fetched = true
                    respond(it, 200, json())
                }
            assertEquals(
                StreamResult.Unavailable,
                service(script).resolve(TmdbItem(id = 1, mediaType = "movie", title = "x")),
            )
            assertEquals(false, fetched)
        }
}
