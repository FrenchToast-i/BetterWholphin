package com.github.damontecres.wholphin.ui.detail.music

import com.github.damontecres.wholphin.services.StarNowPlaying
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.mayakapps.kache.InMemoryKache
import kotlinx.coroutines.CoroutineScope
import kotlinx.serialization.json.JsonElement
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.exception.InvalidStatusException
import org.jellyfin.sdk.api.client.extensions.get
import org.jellyfin.sdk.api.client.extensions.post
import java.util.UUID

/**
 * The Jellyfin lyric routes as a [LyricsTransport], shared by the Music tab and the Live TV
 * player. The SDK throws on a non-2xx answer (the saved lyric's 404, remote search's 403), so
 * those are handed over as data for the loader to decide from.
 */
internal class JellyfinLyricsTransport(
    private val api: ApiClient,
) : LyricsTransport {
    override suspend fun get(
        path: String,
        pathParameters: Map<String, String>,
    ): LyricsHttpResponse =
        try {
            val response = api.get<JsonElement>(path, pathParameters = pathParameters)
            LyricsHttpResponse(response.status, response.content)
        } catch (ex: InvalidStatusException) {
            LyricsHttpResponse(ex.status, null)
        }

    override suspend fun post(
        path: String,
        pathParameters: Map<String, String>,
    ): LyricsHttpResponse =
        try {
            val response = api.post<JsonElement>(path, pathParameters = pathParameters)
            LyricsHttpResponse(response.status, response.content)
        } catch (ex: InvalidStatusException) {
            LyricsHttpResponse(ex.status, null)
        }
}

/**
 * Per-song lyric answers shared by every screen that plays Star 102.5.
 *
 * The caches live on this object rather than on a view model: the viewer moving between the
 * Music tab and the Live TV player for the same song must not refetch the lyric or repeat the
 * word-timed TTML search. A saved Jellyfin lyric that is line-only is upgraded once per song
 * through [upgrade]; a failed lookup is cached too.
 */
internal object RadioLyricsCache {
    private val lyricCache =
        InMemoryKache<UUID, LyricOutcome>(20) {
            creationScope = CoroutineScope(WholphinDispatchers.IO)
        }

    private val radioTtmlCache =
        InMemoryKache<UUID, LyricOutcome>(20) {
            creationScope = CoroutineScope(WholphinDispatchers.IO)
        }

    suspend fun load(
        itemId: UUID,
        radio: StarNowPlaying?,
        loadBase: suspend () -> LyricOutcome,
        upgrade: suspend (StarNowPlaying) -> LyricOutcome?,
    ): LyricOutcome {
        val base = lyricCache.getOrPut(itemId) { loadBase() } ?: LyricOutcome.Unavailable
        if (radio == null || base !is LyricOutcome.Loaded || WordHighlight.hasCues(base.sheet.lyrics)) {
            return base
        }
        return radioTtmlCache.getOrPut(itemId) {
            val upgraded = upgrade(radio)
            if (upgraded != null) {
                lyricCache.put(itemId, upgraded)
                upgraded
            } else {
                base
            }
        } ?: base
    }
}
