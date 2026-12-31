package com.github.damontecres.wholphin.services

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.JellyfinUser
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

class StreamPickerTest {
    @get:Rule
    val temporaryFolder: TemporaryFolder =
        TemporaryFolder
            .builder()
            .assureDeletion()
            .build()

    private class Script(
        val answer: (Request) -> Response,
    ) : Interceptor {
        val requests = AtomicInteger(0)

        override fun intercept(chain: Interceptor.Chain): Response {
            requests.incrementAndGet()
            return answer(chain.request())
        }
    }

    private fun respond(
        request: Request,
        body: String,
    ): Response =
        Response
            .Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(body.toResponseBody())
            .build()

    private val master1080 =
        """
        #EXTM3U
        #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="audio",NAME="English",LANGUAGE="en"
        #EXT-X-STREAM-INF:BANDWIDTH=4615608,RESOLUTION=1920x1080,CODECS="avc1.640028,mp4a.40.2"
        high.m3u8
        """.trimIndent()

    private val master480 =
        """
        #EXTM3U
        #EXT-X-STREAM-INF:BANDWIDTH=900000,RESOLUTION=854x480
        low.m3u8
        """.trimIndent()

    @Test
    fun `probes HLS playlists and puts the real 1080p stream first with codenames`() =
        runBlocking {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val dataStore =
                PreferenceDataStoreFactory.create(
                    scope = scope,
                    produceFile = { File(temporaryFolder.root, "picker.preferences_pb") },
                )
            val userId = UUID.randomUUID()
            val user = mockk<JellyfinUser>(relaxed = true)
            every { user.id } returns userId
            val repository = mockk<ServerRepository>(relaxed = true)
            every { repository.currentUser } returns user
            val script =
                Script { request ->
                    respond(
                        request,
                        if (request.url.toString().contains("good")) master1080 else master480,
                    )
                }
            val picker =
                StreamPicker(
                    OkHttpClient.Builder().addInterceptor(script).build(),
                    KeyValueService(dataStore),
                    repository,
                    scope,
                )
            try {
                val item = TmdbItem(id = 1003596, mediaType = "movie", title = "Avengers: Doomsday")
                val sources =
                    listOf(
                        StreamResult.Playable.Source(
                            url = "http://stream.local/api/proxy?url=bad",
                            upstreamUrl = "https://bad.example/movie/master.m3u8",
                            provider = "n01",
                            providerName = "Primary",
                            protocol = "hls",
                            sourceKey = "n01|bad.example",
                        ),
                        StreamResult.Playable.Source(
                            url = "http://stream.local/api/proxy?url=good",
                            upstreamUrl = "https://good.example/movie/master.m3u8",
                            provider = "n06",
                            providerName = "Edge",
                            protocol = "hls",
                            sourceKey = "n06|good.example",
                        ),
                        StreamResult.Playable.Source(
                            url = "http://stream.local/api/proxy?url=trailer",
                            upstreamUrl = "https://cdn.example/movie/trailer/master.m3u8",
                            provider = "n09",
                            providerName = "Aux",
                            protocol = "hls",
                            sourceKey = "n09|cdn.example",
                            label = "",
                        ),
                    )
                val ranked = picker.rank(item, sources)
                assertEquals(2, ranked.size)
                assertEquals("n06|good.example", ranked.first().sourceKey)
                assertEquals("alpha", ranked.first().codename)
                assertEquals("bravo", ranked[1].codename)
                assertTrue(ranked.first().label.contains("1080p"))
                assertTrue(ranked.first().label.contains("4.6 Mbps"))
                val probesAfterFirstRank = script.requests.get()
                assertTrue(probesAfterFirstRank >= 2)

                // Same title again inside the cache window: same order, no second probe pass.
                val cached = picker.rank(item, sources)
                assertEquals(ranked.map { it.sourceKey }, cached.map { it.sourceKey })
                assertEquals(probesAfterFirstRank, script.requests.get())

                // The viewer picks the lower one; next open starts on it.
                picker.recordChoice(streamTitleKey(item), "n01|bad.example")
                withTimeout(2_000) {
                    while (true) {
                        val history =
                            KeyValueService(dataStore)
                                .get(userId, "streamPickerHistory", StreamHistory())
                                .first()
                        if (history.titleChoice[streamTitleKey(item)] == "n01") break
                        delay(20)
                    }
                }
                val pickedAgain = picker.rank(item, sources)
                assertEquals("n01|bad.example", pickedAgain.first().sourceKey)

                // That source failed; the good one goes back to the front.
                picker.recordFailure(streamTitleKey(item), "n01|bad.example")
                withTimeout(2_000) {
                    while (true) {
                        val history =
                            KeyValueService(dataStore)
                                .get(userId, "streamPickerHistory", StreamHistory())
                                .first()
                        if (history.record("n01", streamTitleKey(item))?.failed == 1) break
                        delay(20)
                    }
                }
                val afterFailure = picker.rank(item, sources)
                assertEquals("n06|good.example", afterFailure.first().sourceKey)
            } finally {
                scope.cancel()
            }
        }
}
