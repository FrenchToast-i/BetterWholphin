package com.github.damontecres.wholphin.ui.detail.music

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

/**
 * The lyric API flow: parse what the ArchiveTune Lyrics plugin answers, pick the best version,
 * and fall back from the saved lyric to remote search only when there is no saved lyric.
 */
class LyricsLoaderTest {
    private val format =
        Json {
            ignoreUnknownKeys = true
            explicitNulls = false
            coerceInputValues = true
        }

    private val itemId = UUID.fromString("00000000-0000-0000-0000-000000000001")

    private fun syncedSheet(cues: Boolean): JsonElement =
        buildJsonObject {
            putJsonObject("Metadata") { put("IsSynced", true) }
            putJsonArray("Lyrics") {
                add(
                    buildJsonObject {
                        put("Text", "Rocking around the tree")
                        put("Start", 74_600_000L)
                        if (cues) {
                            putJsonArray("Cues") {
                                add(
                                    buildJsonObject {
                                        put("Position", 0)
                                        put("EndPosition", 7)
                                        put("Start", 74_600_000L)
                                        put("End", 79_000_000L)
                                    },
                                )
                            }
                        }
                    },
                )
            }
        }

    private fun plainSheet(): JsonElement =
        buildJsonObject {
            putJsonObject("Metadata") { put("IsSynced", false) }
            putJsonArray("Lyrics") {
                add(
                    buildJsonObject {
                        put("Text", "Let it snow")
                    },
                )
            }
        }

    private fun remoteList(vararg entries: Triple<String, String, JsonElement>): JsonElement =
        buildJsonArray {
            entries.forEach { (id, provider, lyric) ->
                add(
                    buildJsonObject {
                        put("Id", id)
                        put("ProviderName", provider)
                        put("Lyrics", lyric)
                    },
                )
            }
        }

    @Test
    fun `remote search answer keeps provider, id and word cues`() {
        val versions =
            format.decodeFromString<List<RemoteLyricDto>>(
                remoteList(
                    Triple("abc_lrclib", "LRCLIB", syncedSheet(cues = false)),
                    Triple("abc_betterlyrics", "BetterLyrics", syncedSheet(cues = true)),
                ).toString(),
            )
        assertEquals(2, versions.size)
        assertEquals("abc_betterlyrics", versions[1].id)
        assertEquals("BetterLyrics", versions[1].providerName)
        val line = versions[1].lyrics!!.lyrics.first()
        assertEquals("Rocking around the tree", line.text)
        assertEquals(7_460L, line.startMs)
        assertEquals(1, line.cues?.size)
        assertTrue(WordHighlight.hasCues(versions[1].lyrics!!.lyrics))
    }

    @Test
    fun `pick prefers word cues, then synced, then plain, and ignores empty answers`() {
        val empty = RemoteLyricDto(id = "empty", providerName = "Megalobiz", lyrics = LyricSheet())
        val plain = RemoteLyricDto(id = "plain", providerName = "LRCLIB", lyrics = LyricSheet(lyrics = listOf(LyricSheetLine("let it snow"))))
        val synced =
            RemoteLyricDto(
                id = "synced",
                providerName = "KuGou",
                lyrics = LyricSheet(lyrics = listOf(LyricSheetLine("line", start = 10_000_000L))),
            )
        val cued =
            RemoteLyricDto(
                id = "cued",
                providerName = "BetterLyrics",
                lyrics =
                    LyricSheet(
                        lyrics =
                            listOf(
                                LyricSheetLine(
                                    text = "Rocking around",
                                    start = 74_600_000L,
                                    cues = listOf(WordCue(position = 0, endPosition = 7, start = 74_600_000L, end = 79_000_000L)),
                                ),
                            ),
                    ),
            )
        assertEquals("cued", LyricsPick.pickBestVersion(listOf(empty, plain, synced, cued))?.id)
        assertEquals("synced", LyricsPick.pickBestVersion(listOf(empty, plain, synced))?.id)
        assertEquals("plain", LyricsPick.pickBestVersion(listOf(empty, plain))?.id)
        assertNull(LyricsPick.pickBestVersion(listOf(empty)))
        assertNull(LyricsPick.pickBestVersion(emptyList()))
        // Ties keep the server's order.
        assertEquals("first", LyricsPick.pickBestVersion(listOf(plain.copy(id = "first"), plain.copy(id = "second")))?.id)
    }

    private class FakeTransport(
        private val responses: Map<String, LyricsHttpResponse>,
    ) : LyricsTransport {
        val calls = mutableListOf<String>()

        override suspend fun get(
            path: String,
            pathParameters: Map<String, String>,
        ): LyricsHttpResponse {
            calls += "GET $path"
            return responses[path] ?: LyricsHttpResponse(404, null)
        }

        override suspend fun post(
            path: String,
            pathParameters: Map<String, String>,
        ): LyricsHttpResponse {
            calls += "POST $path ${pathParameters["lyricId"]}"
            return responses["POST $path"] ?: LyricsHttpResponse(404, null)
        }
    }

    @Test
    fun `saved lyric is used without remote search`() =
        runBlocking {
            val transport =
                FakeTransport(
                    mapOf(
                        "/Audio/{itemId}/Lyrics" to LyricsHttpResponse(200, syncedSheet(cues = true)),
                        "/Audio/{itemId}/RemoteSearch/Lyrics" to LyricsHttpResponse(403, null),
                    ),
                )
            val outcome = LyricsLoader(transport, format).load(itemId)
            assertTrue(outcome is LyricOutcome.Loaded)
            assertEquals(listOf("GET /Audio/{itemId}/Lyrics"), transport.calls)
            assertTrue(WordHighlight.hasCues((outcome as LyricOutcome.Loaded).sheet.lyrics))
        }

    @Test
    fun `404 saved lyric falls back to remote search and downloads the best version`() =
        runBlocking {
            val transport =
                FakeTransport(
                    mapOf(
                        "/Audio/{itemId}/Lyrics" to LyricsHttpResponse(404, JsonPrimitive("not found")),
                        "/Audio/{itemId}/RemoteSearch/Lyrics" to
                            LyricsHttpResponse(
                                200,
                                remoteList(
                                    Triple("id_plain", "LRCLIB", plainSheet()),
                                    Triple("id_cued", "BetterLyrics", syncedSheet(cues = true)),
                                ),
                            ),
                        "POST /Audio/{itemId}/RemoteSearch/Lyrics/{lyricId}" to
                            LyricsHttpResponse(200, syncedSheet(cues = true)),
                    ),
                )
            val outcome = LyricsLoader(transport, format).load(itemId)
            assertTrue(outcome is LyricOutcome.Loaded)
            outcome as LyricOutcome.Loaded
            assertEquals("BetterLyrics", outcome.provider)
            assertTrue(WordHighlight.hasCues(outcome.sheet.lyrics))
            assertEquals(
                listOf(
                    "GET /Audio/{itemId}/Lyrics",
                    "GET /Audio/{itemId}/RemoteSearch/Lyrics",
                    "POST /Audio/{itemId}/RemoteSearch/Lyrics/{lyricId} id_cued",
                ),
                transport.calls,
            )
        }

    @Test
    fun `remote search 403 reports the permission instead of throwing`() =
        runBlocking {
            val transport =
                FakeTransport(
                    mapOf(
                        "/Audio/{itemId}/Lyrics" to LyricsHttpResponse(404, null),
                        "/Audio/{itemId}/RemoteSearch/Lyrics" to LyricsHttpResponse(403, JsonPrimitive("forbidden")),
                    ),
                )
            val outcome = LyricsLoader(transport, format).load(itemId)
            assertEquals(LyricOutcome.PermissionRequired, outcome)
            assertEquals(2, transport.calls.size)
        }

    @Test
    fun `empty remote search is no lyrics`() =
        runBlocking {
            val transport =
                FakeTransport(
                    mapOf(
                        "/Audio/{itemId}/Lyrics" to LyricsHttpResponse(404, null),
                        "/Audio/{itemId}/RemoteSearch/Lyrics" to LyricsHttpResponse(200, buildJsonArray { }),
                    ),
                )
            assertEquals(LyricOutcome.NoLyrics, LyricsLoader(transport, format).load(itemId))
        }

    @Test
    fun `a failed download still shows the lyric from the search answer`() =
        runBlocking {
            val transport =
                FakeTransport(
                    mapOf(
                        "/Audio/{itemId}/Lyrics" to LyricsHttpResponse(404, null),
                        "/Audio/{itemId}/RemoteSearch/Lyrics" to
                            LyricsHttpResponse(
                                200,
                                remoteList(Triple("id_line", "LRCLIB", syncedSheet(cues = false))),
                            ),
                        "POST /Audio/{itemId}/RemoteSearch/Lyrics/{lyricId}" to LyricsHttpResponse(500, null),
                    ),
                )
            val outcome = LyricsLoader(transport, format).load(itemId)
            assertTrue(outcome is LyricOutcome.Loaded)
            assertEquals("LRCLIB", (outcome as LyricOutcome.Loaded).provider)
        }
}
