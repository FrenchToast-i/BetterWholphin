package com.github.damontecres.wholphin.services

import io.mockk.mockk
import kotlinx.serialization.decodeFromString
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Base64

/**
 * The one thing the stream server's answer has to do: become a URL the player can open.
 *
 * The shapes here are the server's own, cut down to a few entries and with the source addresses
 * replaced, so a change in its answer format fails here rather than as a Stream button that does
 * nothing. A real `url` field is base64 of a JSON `[url, headers]` pair; the rest of a real entry
 * (provider, provider name) is not read.
 */
class StreamServerServiceTest {
    private val base = "http://192.168.1.88:8080"

    // Nothing under test reaches the network: only `resolve` uses the client.
    private val service = StreamServerService(OkHttpClient(), mockk(relaxed = true))

    private fun entry(
        url: String,
        headers: Any? = null,
        token: String? = null,
        provider: String = "p1",
    ): String {
        val payload =
            if (headers == null) {
                "[${quote(url)},null]"
            } else {
                "[${quote(url)},$headers]"
            }
        val encoded = Base64.getEncoder().encodeToString(payload.toByteArray())
        return """{"url":"$encoded","type":"hls","provider":"$provider","providerName":"Primary"""" +
            (token?.let { ""","token":"$it"""" } ?: "") + "}"
    }

    private fun quote(s: String) = "\"" + s + "\""

    private fun answer(vararg entries: String) = """{"streams":[${entries.joinToString(",")}]}"""

    @Test
    fun `the first source with an address is chosen, in the server's order`() {
        val json =
            answer(
                entry("$base/api/hls/aaa/master.m3u8"),
                entry("$base/api/file/bbb", provider = "p2"),
            )
        val decoded = service.answerFormat.decodeFromString<StreamResponse>(json)
        val chosen = service.resolved(service.playable(decoded.entries).first())
        assertEquals("$base/api/hls/aaa/master.m3u8", chosen?.url)
    }

    @Test
    fun `the answer decodes to the address, not its base64`() {
        val payload = """["https://cdn.example/x.m3u8",{"Referer":"https://player.example/"}]"""
        val encoded = Base64.getEncoder().encodeToString(payload.toByteArray())
        assertEquals("https://cdn.example/x.m3u8", service.resolvedAddress(encoded))
    }

    @Test
    fun `the entry's token is the header the source asked for`() {
        val json = answer(entry("https://cdn.example/x.m3u8", headers = "null", token = "tok-123"))
        val decoded = service.answerFormat.decodeFromString<StreamResponse>(json)
        val chosen = service.resolved(service.playable(decoded.entries).first())
        assertEquals(listOf("Authorization" to "tok-123"), chosen?.headers)
    }

    @Test
    fun `no token means no headers`() {
        val json = answer(entry("https://cdn.example/x.m3u8"))
        val decoded = service.answerFormat.decodeFromString<StreamResponse>(json)
        assertEquals(emptyList<Pair<String, String>>(), service.resolved(service.playable(decoded.entries).first())?.headers)
    }

    @Test
    fun `an entry with no usable address is skipped`() {
        val json =
            answer(
                """{"url":null,"type":"hls"}""",
                """{"url":"","type":"hls"}""",
                """{"url":"not a url","type":"hls"}""",
                """{"url":"!!!not base64!!!","type":"hls"}""",
                entry("https://cdn.example/ok.m3u8"),
            )
        val decoded = service.answerFormat.decodeFromString<StreamResponse>(json)
        assertEquals(
            "https://cdn.example/ok.m3u8",
            service.resolved(service.playable(decoded.entries).first())?.url,
        )
    }

    /**
     * A real answer's sources are not equally alive, and asking again returns the same order, so
     * every usable one is kept for the player to try in turn.
     */
    @Test
    fun `every usable source is kept in order and unusable ones are dropped`() {
        val json =
            answer(
                entry("$base/api/hls/one/master.m3u8", token = "tok"),
                """{"url":"not a url","type":"hls"}""",
                entry("https://cdn.example/two.m3u8"),
                """{"url":null,"type":"file"}""",
                entry("https://cdn.example/three.m3u8"),
            )
        val decoded = service.answerFormat.decodeFromString<StreamResponse>(json)
        assertEquals(
            listOf("$base/api/hls/one/master.m3u8", "https://cdn.example/two.m3u8", "https://cdn.example/three.m3u8"),
            service.playable(decoded.entries).map { service.resolved(it)!!.url },
        )
    }

    @Test
    fun `an answer with no streams plays nothing`() {
        val decoded = service.answerFormat.decodeFromString<StreamResponse>("""{"streams":[]}""")
        assertNull(service.playable(decoded.entries).firstOrNull())
    }

    @Test
    fun `an older single stream answer still plays`() {
        val legacy = java.util.Base64.getEncoder().encodeToString("[\"$base/api/hls/old/master.m3u8\",null]".toByteArray())
        val decoded = service.answerFormat.decodeFromString<StreamResponse>("""{"stream":"$legacy"}""")
        assertEquals("$base/api/hls/old/master.m3u8", service.resolved(service.playable(decoded.entries).first())?.url)
    }

    /** A stream the server hosts itself is opened as it is; anything else goes through the proxy. */
    @Test
    fun `a local stream is direct and a remote one is proxied`() {
        assertEquals(
            "$base/api/hls/aaa/master.m3u8",
            service.playableUrl(base, "$base/api/hls/aaa/master.m3u8"),
        )
        assertEquals(
            "$base/api/proxy?url=https%3A%2F%2Fcdn.example%2Fx.m3u8",
            service.playableUrl(base, "https://cdn.example/x.m3u8"),
        )
    }

    @Test
    fun `a bare address is plain http and keeps its port`() {
        assertEquals(base, StreamSourcePolicy.normalize("192.168.1.88:8080"))
        assertEquals(base, StreamSourcePolicy.normalize("$base/"))
        assertEquals("https://stream.example", StreamSourcePolicy.normalize("https://stream.example"))
    }
}
