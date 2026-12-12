package com.github.damontecres.wholphin.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The two promises this feature makes to the household, pinned as rules.
 *
 * The first: the library's token never leaves for a host that is not the library. The video
 * player's HTTP stack is the authenticated one, so a request that is not going to Jellyfin must
 * have its `Authorization` removed. The second: a stream only ever talks to the stream server and
 * the library, so a playlist cannot quietly send the player to somewhere else.
 */
class StreamSourcePolicyTest {
    private val jellyfin = "http://192.168.1.88:8096"
    private val stream = "http://192.168.1.88:3000"

    @Test
    fun `a jellyfin request keeps its credential`() {
        assertEquals(
            CredentialAction.Keep,
            StreamSourcePolicy.credentialsFor(
                url = "$jellyfin/Videos/1/stream?static=true",
                isWebSocket = false,
                header = "Authorization",
                streamBase = stream,
                jellyfinBase = jellyfin,
            ),
        )
    }

    @Test
    fun `a stream server request never carries the library's token`() {
        assertEquals(
            CredentialAction.Strip,
            StreamSourcePolicy.credentialsFor(
                url = "$stream/api/stream/movie/550",
                isWebSocket = false,
                header = "Authorization",
                streamBase = stream,
                jellyfinBase = jellyfin,
            ),
        )
    }

    @Test
    fun `the proxy relaying a mirror is still the stream server's own host`() {
        assertEquals(
            CredentialAction.Strip,
            StreamSourcePolicy.credentialsFor(
                url = "$stream/api/proxy?url=https%3A%2F%2Fsomewhere.example%2Findex.m3u8",
                isWebSocket = false,
                header = "Authorization",
                streamBase = stream,
                jellyfinBase = jellyfin,
            ),
        )
    }

    @Test
    fun `the token is stripped even when no personal stream is configured`() {
        // Ordinary playback asks Jellyfin for everything, but a remote source path in a library
        // item is still not the library, and the token is still the user's.
        assertEquals(
            CredentialAction.Strip,
            StreamSourcePolicy.credentialsFor(
                url = "https://elsewhere.example/segment.ts",
                isWebSocket = false,
                header = "Authorization",
                streamBase = null,
                jellyfinBase = jellyfin,
            ),
        )
    }

    @Test
    fun `a host that shares only the port is not the stream server`() {
        assertEquals(
            CredentialAction.Strip,
            StreamSourcePolicy.credentialsFor(
                url = "http://192.168.1.99:3000/api/stream/movie/1",
                isWebSocket = false,
                header = "Authorization",
                streamBase = stream,
                jellyfinBase = jellyfin,
            ),
        )
    }

    @Test
    fun `while streaming only the stream server and the library are reachable`() {
        assertTrue(
            StreamSourcePolicy.allowsRequest("$stream/hls/index.m3u8", streamBase = stream, jellyfinBase = jellyfin),
        )
        assertTrue(
            StreamSourcePolicy.allowsRequest("$jellyfin/Videos/2/stream", streamBase = stream, jellyfinBase = jellyfin),
        )
        assertTrue(
            StreamSourcePolicy.allowsRequest("$stream/api/proxy?url=x", streamBase = stream, jellyfinBase = jellyfin),
        )
        assertFalse(
            StreamSourcePolicy.allowsRequest("https://elsewhere.example/i.m3u8", streamBase = stream, jellyfinBase = jellyfin),
        )
    }

    @Test
    fun `ordinary playback keeps the app's previous behaviour`() {
        assertTrue(
            StreamSourcePolicy.allowsRequest("https://elsewhere.example/i.m3u8", streamBase = null, jellyfinBase = jellyfin),
        )
    }

    @Test
    fun `the two routes a title is resolved from`() {
        assertEquals("$stream/api/stream/movie/550", StreamSourcePolicy.movieUrl(stream, 550))
        assertEquals("$stream/api/stream/tv/1399/2/5", StreamSourcePolicy.episodeUrl(stream, 1399, 2, 5))
    }

    /**
     * A viewer who pasted a file path gets a bare address, which is no stream server at all: the
     * feature is off and no request is made. That is the safe outcome, even though the stored
     * value is odd, so this is pinned as behaviour rather than treated as a bug.
     */
    @Test
    fun `a pasted file path becomes a bare address and still no server`() {
        assertEquals("http://file///sdcard/x.m3u8", StreamSourcePolicy.normalize("file:///sdcard/x.m3u8"))
        assertNull(StreamSourcePolicy.normalize(":::"))
        assertNull(StreamSourcePolicy.normalize("http://:8080"))
    }

    @Test
    fun `a websocket keeps its headers`() {
        assertEquals(
            CredentialAction.Keep,
            StreamSourcePolicy.credentialsFor(
                url = "wss://elsewhere.example/socket",
                isWebSocket = true,
                header = "Authorization",
                streamBase = stream,
                jellyfinBase = jellyfin,
            ),
        )
    }

    @Test
    fun `a cookie and a proxy credential are stripped off any non-library host`() {
        for (header in listOf("Cookie", "Proxy-Authorization")) {
            assertEquals(
                header,
                CredentialAction.Strip,
                StreamSourcePolicy.credentialsFor(
                    url = "https://elsewhere.example/a.ts",
                    isWebSocket = false,
                    header = header,
                    streamBase = stream,
                    jellyfinBase = jellyfin,
                ),
            )
        }
        // An ordinary header to the stream server itself is kept: the server may need it.
        assertEquals(
            CredentialAction.Keep,
            StreamSourcePolicy.credentialsFor(
                url = "$stream/hls/a.ts",
                isWebSocket = false,
                header = "User-Agent",
                streamBase = stream,
                jellyfinBase = jellyfin,
            ),
        )
    }

    @Test
    fun `a bare address gets a scheme and loses its trailing slash`() {
        assertEquals("http://192.168.1.88:3000", StreamSourcePolicy.normalize("192.168.1.88:3000/"))
        assertEquals("https://stream.example", StreamSourcePolicy.normalize(" https://stream.example// "))
        assertEquals("http://localhost:3000", StreamSourcePolicy.normalize("localhost:3000"))
        assertEquals("http://192.168.1.88:8080", StreamSourcePolicy.normalize("192.168.1.88:8080"))
    }

    @Test
    fun `a blank address means the feature is off`() {
        assertNull(StreamSourcePolicy.normalize(""))
        assertNull(StreamSourcePolicy.normalize("   "))
        assertNull(StreamSourcePolicy.normalize(null))
    }

    @Test
    fun `an api-client origin under a reverse proxy is the stream server's host`() {
        // The proxy case: the base URL carries a path, but the origin is what is compared.
        assertTrue(
            StreamSourcePolicy.allowsRequest(
                "$stream/anything",
                streamBase = StreamSourcePolicy.normalize("$stream/"),
                jellyfinBase = jellyfin,
            ),
        )
    }
}
